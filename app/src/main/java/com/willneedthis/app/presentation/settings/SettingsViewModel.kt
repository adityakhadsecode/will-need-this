package com.willneedthis.app.presentation.settings

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.willneedthis.app.core.ai.AiException
import com.willneedthis.app.core.ai.AiGateway
import com.willneedthis.app.core.ai.EndpointConfig
import com.willneedthis.app.core.ai.ModelList
import com.willneedthis.app.core.ai.ProviderCatalog
import com.willneedthis.app.core.ai.ProviderId
import com.willneedthis.app.core.security.SecretStore
import com.willneedthis.app.core.settings.AppSettings
import com.willneedthis.app.core.settings.SettingsRepository
import com.willneedthis.app.core.settings.ThemeMode
import com.willneedthis.app.core.sync.BackupManager
import com.willneedthis.app.core.sync.DriveAuth
import com.willneedthis.app.core.sync.DriveAuthRequiredException
import com.willneedthis.app.core.sync.DriveClient
import com.willneedthis.app.core.sync.DriveConnectCancelledException
import com.willneedthis.app.core.sync.DriveSetupException
import com.willneedthis.app.core.whisper.WhisperEngine
import com.willneedthis.app.core.whisper.WhisperModelManager
import com.willneedthis.app.data.repository.ItemRepository
import com.willneedthis.app.work.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val settingsRepo: SettingsRepository,
    private val secrets: SecretStore,
    private val ai: AiGateway,
    private val models: WhisperModelManager,
    private val whisper: WhisperEngine,
    private val driveAuth: DriveAuth,
    private val drive: DriveClient,
    private val backups: BackupManager,
    private val scheduler: WorkScheduler,
    private val repo: ItemRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings?> =
        settingsRepo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** One-off feedback ("Backed up", errors). */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun dismissMessage() {
        _message.value = null
    }

    // ---- AI provider ----------------------------------------------------------------------

    enum class ProviderStatus { ACTIVE, READY, NOT_SET_UP }

    /** One row of the provider dropdown. */
    data class ProviderOption(val provider: ProviderId, val name: String, val status: ProviderStatus)

    val providerOptions: StateFlow<List<ProviderOption>> =
        combine(settingsRepo.settings, secrets.version) { s, _ ->
            ProviderId.entries.map { p ->
                val hasKey = !p.requiresKey || secrets.has(p.secretName)
                val usable = hasKey && p in s.verifiedProviders && (p != ProviderId.ENDPOINT || s.endpoint.isConfigured)
                val status = when {
                    usable && s.provider == p -> ProviderStatus.ACTIVE
                    usable -> ProviderStatus.READY
                    else -> ProviderStatus.NOT_SET_UP
                }
                ProviderOption(p, s.providerName(p), status)
            }
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The provider being looked at; defaults to the provider in use. */
    private val _selected = MutableStateFlow<ProviderId?>(null)

    val selectedProvider: StateFlow<ProviderId> =
        combine(_selected, settingsRepo.settings) { selected, s -> selected ?: s.provider ?: ProviderId.GEMINI }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProviderId.GEMINI)

    data class KeyState(
        val provider: ProviderId,
        /** What the UI calls the provider (a custom endpoint's own name). */
        val name: String,
        val savedKey: String?,
        val verified: Boolean,
        val active: Boolean,
        val activeProvider: ProviderId?,
        val activeName: String?,
        /** The saved custom endpoint (meaningful for [ProviderId.ENDPOINT]). */
        val endpoint: EndpointConfig,
    ) {
        val ready: Boolean
            get() = verified && (!provider.requiresKey || savedKey != null) &&
                (provider != ProviderId.ENDPOINT || endpoint.isConfigured)
    }

    val keyState: StateFlow<KeyState?> =
        combine(selectedProvider, settingsRepo.settings, secrets.version) { provider, s, _ ->
            KeyState(
                provider = provider,
                name = s.providerName(provider),
                savedKey = secrets.get(provider.secretName),
                verified = provider in s.verifiedProviders,
                active = s.provider == provider,
                activeProvider = s.provider,
                activeName = s.provider?.let { s.providerName(it) },
                endpoint = s.endpoint,
            )
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val chatTarget: StateFlow<AiGateway.ChatTarget?> =
        ai.chatTargetFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val embeddingTarget: StateFlow<AiGateway.EmbeddingTarget?> =
        ai.embeddingTargetFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _verifying = MutableStateFlow(false)
    val verifying: StateFlow<Boolean> = _verifying.asStateFlow()

    private val _keyError = MutableStateFlow<String?>(null)
    val keyError: StateFlow<String?> = _keyError.asStateFlow()

    /** The custom endpoint answered, but not with a model list: it can still be saved as is. */
    private val _canSaveUnverified = MutableStateFlow(false)
    val canSaveUnverified: StateFlow<Boolean> = _canSaveUnverified.asStateFlow()

    private val _liveModels = MutableStateFlow<Map<ProviderId, ModelList>>(emptyMap())
    val liveModels: StateFlow<Map<ProviderId, ModelList>> = _liveModels.asStateFlow()

    private val _modelsLoading = MutableStateFlow<Set<ProviderId>>(emptySet())
    val modelsLoading: StateFlow<Set<ProviderId>> = _modelsLoading.asStateFlow()

    private val _modelsError = MutableStateFlow<Map<ProviderId, String>>(emptyMap())
    val modelsError: StateFlow<Map<ProviderId, String>> = _modelsError.asStateFlow()

    private var verifyJob: Job? = null
    private var verifyRun = 0
    private var autoVerifyJob: Job? = null

    /** Shows a provider's settings; one that's already verified is switched to straight away. */
    fun selectProvider(provider: ProviderId) {
        _selected.value = provider
        _keyError.value = null
        _canSaveUnverified.value = false
        autoVerifyJob?.cancel()
        viewModelScope.launch {
            val s = settingsRepo.current()
            val hasKey = !provider.requiresKey || secrets.has(provider.secretName)
            val usable = hasKey && provider in s.verifiedProviders && (provider != ProviderId.ENDPOINT || s.endpoint.isConfigured)
            if (usable && s.provider != provider) settingsRepo.setProvider(provider)
            if (usable) loadModels(provider)
        }
    }

    /**
     * Called as the person types or pastes. Once the input looks complete (a whole key, or a
     * valid address plus key for a custom endpoint) it is verified on its own, which loads
     * the provider's models and picks one, so pasting a key is all it takes.
     */
    fun onDraftChanged(provider: ProviderId, key: String, baseUrl: String, endpoint: EndpointConfig) {
        autoVerifyJob?.cancel()
        _keyError.value = null
        _canSaveUnverified.value = false
        val trimmed = key.trim()
        val complete = when (provider) {
            ProviderId.ENDPOINT -> endpoint.isConfigured && trimmed.length >= MIN_ENDPOINT_KEY_LENGTH
            ProviderId.CUSTOM -> ProviderCatalog.isValidBaseUrl(baseUrl) && trimmed.isNotEmpty()
            else -> trimmed.length >= MIN_KEY_LENGTH && trimmed.none { it.isWhitespace() }
        }
        if (!complete) return
        autoVerifyJob = viewModelScope.launch {
            delay(AUTO_VERIFY_DELAY_MS)
            verifyAndSave(provider, trimmed, baseUrl, endpoint, auto = true)
        }
    }

    /**
     * Checks the key against the provider's model list (costs no tokens), then stores it,
     * switches to the provider and picks a model from the list when none is chosen yet.
     */
    fun verifyAndSave(
        provider: ProviderId,
        key: String,
        baseUrl: String?,
        endpoint: EndpointConfig? = null,
        auto: Boolean = false,
    ) {
        if (!auto) autoVerifyJob?.cancel()
        verifyJob?.cancel()
        val run = ++verifyRun
        _verifying.value = true
        _keyError.value = null
        _canSaveUnverified.value = false
        verifyJob = viewModelScope.launch {
            var name = provider.label
            try {
                if (provider == ProviderId.CUSTOM && baseUrl != null) settingsRepo.setCustomBaseUrl(baseUrl)
                val s = settingsRepo.current()
                val config = if (provider == ProviderId.ENDPOINT) normalized(endpoint ?: s.endpoint) else s.endpoint
                name = if (provider == ProviderId.ENDPOINT) config.displayName else s.providerName(provider)
                val apiKey = key.trim().ifEmpty { null } ?: secrets.get(provider.secretName)
                val list = ai.verify(provider, apiKey, s.customBaseUrl, config)
                if (provider == ProviderId.ENDPOINT) settingsRepo.setEndpoint(config.copy(baseUrl = list.resolvedBaseUrl ?: config.baseUrl))
                if (key.isNotBlank()) secrets.put(provider.secretName, key.trim())
                // The model is settled before switching, so the switch happens in one step.
                adoptModels(provider, list)
                settingsRepo.setVerified(provider, true)
                settingsRepo.setProvider(provider)
                _modelsError.update { it - provider }
                val count = list.chat.size
                _message.value = "$name connected" + if (count > 0) " · $count models" else ""
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                _keyError.value = verifyMessage(e, name)
                _canSaveUnverified.value = provider == ProviderId.ENDPOINT &&
                    (e.kind == AiException.Kind.BAD_REQUEST || e.kind == AiException.Kind.BAD_RESPONSE)
            } catch (e: Exception) {
                _keyError.value = e.message ?: "Couldn't reach $name"
            } finally {
                if (verifyRun == run) _verifying.value = false
            }
        }
    }

    /** Saves a custom endpoint whose model list couldn't be read; the model id is typed in. */
    fun saveEndpointWithoutModels(key: String, endpoint: EndpointConfig) {
        viewModelScope.launch {
            val config = normalized(endpoint)
            settingsRepo.setEndpoint(config)
            if (key.isNotBlank()) secrets.put(ProviderId.ENDPOINT.secretName, key.trim())
            settingsRepo.setVerified(ProviderId.ENDPOINT, true)
            settingsRepo.setProvider(ProviderId.ENDPOINT)
            _keyError.value = null
            _canSaveUnverified.value = false
            _message.value = "${config.displayName} saved. Type the model id under Reasoning model."
        }
    }

    fun removeKey(provider: ProviderId) {
        viewModelScope.launch {
            secrets.put(provider.secretName, null)
            settingsRepo.setVerified(provider, false)
            if (provider == ProviderId.ENDPOINT) {
                settingsRepo.setEndpoint(EndpointConfig())
                settingsRepo.setModel(provider, "")
            }
            if (settingsRepo.current().provider == provider) settingsRepo.setProvider(null)
            _liveModels.update { it - provider }
            _modelsError.update { it - provider }
        }
    }

    /** Fetches the provider's live model list (for the picker) when its key is saved. */
    fun loadModels(provider: ProviderId, force: Boolean = false) {
        if (!force && _liveModels.value.containsKey(provider)) return
        if (provider in _modelsLoading.value) return
        viewModelScope.launch {
            val s = settingsRepo.current()
            val key = secrets.get(provider.secretName)
            if (provider.requiresKey && key == null) return@launch
            if (provider == ProviderId.ENDPOINT && !s.endpoint.isConfigured) return@launch
            _modelsLoading.update { it + provider }
            try {
                adoptModels(provider, ai.verify(provider, key, s.customBaseUrl, s.endpoint))
                _modelsError.update { it - provider }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                _modelsError.update { it + (provider to verifyMessage(e, s.providerName(provider))) }
            } catch (e: Exception) {
                _modelsError.update { it + (provider to (e.message ?: "Couldn't load the models")) }
            } finally {
                _modelsLoading.update { it - provider }
            }
        }
    }

    /**
     * Keeps the fetched list for the picker, and chooses a model when there's nothing usable
     * yet: none picked for this provider, or (for a custom endpoint, which has no default)
     * the picked one isn't offered any more.
     */
    private suspend fun adoptModels(provider: ProviderId, list: ModelList) {
        _liveModels.update { it + (provider to list) }
        val chat = list.chat.filter { ProviderCatalog.isChatModel(provider, it) }
        if (chat.isEmpty()) return
        val s = settingsRepo.current()
        val saved = s.models[provider]?.takeIf { it.isNotBlank() }
        if (saved != null && (provider != ProviderId.ENDPOINT || saved in chat)) return
        val pick = ProviderCatalog.pickModel(provider, saved ?: s.modelFor(provider), chat) ?: return
        if (pick != s.modelFor(provider)) settingsRepo.setModel(provider, pick)
    }

    private fun normalized(config: EndpointConfig) =
        config.copy(name = config.name.trim(), baseUrl = ProviderCatalog.normalizeBaseUrl(config.baseUrl))

    private fun verifyMessage(e: AiException, name: String): String = when (e.kind) {
        AiException.Kind.NOT_CONFIGURED -> e.message ?: "Fill in the details first"
        AiException.Kind.AUTH -> "$name didn't accept that key. Check it and try again."
        AiException.Kind.NETWORK -> "Couldn't reach $name. Check the address and your connection."
        AiException.Kind.RATE_LIMIT -> "$name is rate limiting requests. Try again in a minute."
        AiException.Kind.SERVER -> "$name had a problem answering. Try again shortly."
        AiException.Kind.BAD_REQUEST -> if (e.httpCode == 404) {
            "$name has no model list at that address. Check the base URL; it usually ends in /v1."
        } else {
            e.message ?: "$name rejected the request."
        }
        AiException.Kind.BAD_RESPONSE -> e.message ?: "$name answered with something that isn't an API response."
        AiException.Kind.REFUSED -> e.userMessage
    }

    fun setModel(provider: ProviderId, model: String) {
        viewModelScope.launch { settingsRepo.setModel(provider, model) }
    }

    fun setEmbeddingChoice(choice: String) {
        viewModelScope.launch { settingsRepo.setEmbeddingChoice(choice) }
    }

    fun hasKey(provider: ProviderId): Boolean = secrets.has(provider.secretName)

    // ---- On-device speech -----------------------------------------------------------------

    val speechSupported: Boolean get() = whisper.isSupported

    private val modelsChanged = MutableStateFlow(0)

    val installedModels: StateFlow<List<WhisperModelManager.InstalledModel>> =
        combine(settingsRepo.settings.map { it.whisperModel }.distinctUntilChanged(), modelsChanged) { active, _ -> active }
            .mapLatest { active -> withContext(Dispatchers.IO) { models.installed(active) } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val catalog: List<WhisperModelManager.CatalogModel> get() = models.catalog

    private val _download = MutableStateFlow<WhisperModelManager.DownloadState?>(null)
    val download: StateFlow<WhisperModelManager.DownloadState?> = _download.asStateFlow()

    private val _modelBusy = MutableStateFlow(false)
    val modelBusy: StateFlow<Boolean> = _modelBusy.asStateFlow()

    init {
        // Follows a running model download (it survives the app closing) until it settles.
        viewModelScope.launch {
            settingsRepo.settings.map { it.pendingModelDownloadId }.distinctUntilChanged().collectLatest { id ->
                if (id == null) {
                    _download.value = null
                    return@collectLatest
                }
                while (true) {
                    val state = models.reconcileDownload()
                    _download.value = state
                    when (state?.status) {
                        null -> break
                        WhisperModelManager.DownloadState.Status.SUCCESSFUL -> {
                            onModelReady()
                            break
                        }
                        WhisperModelManager.DownloadState.Status.FAILED -> {
                            _message.value = "The model download failed. Check your connection and try again."
                            modelsChanged.value++
                            break
                        }
                        else -> delay(700)
                    }
                }
            }
        }
    }

    fun downloadModel(model: WhisperModelManager.CatalogModel) {
        viewModelScope.launch {
            try {
                models.startDownload(model)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = e.message ?: "Couldn't start the download"
            }
        }
    }

    fun cancelDownload() {
        viewModelScope.launch { models.cancelDownload() }
    }

    fun importModel(uri: Uri) {
        if (_modelBusy.value) return
        _modelBusy.value = true
        viewModelScope.launch {
            try {
                val installed = models.import(uri)
                settingsRepo.setWhisperModel(installed.file.name)
                onModelReady()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = e.message ?: "That file isn't a whisper.cpp model"
            } finally {
                _modelBusy.value = false
            }
        }
    }

    fun useModel(file: File) {
        viewModelScope.launch {
            settingsRepo.setWhisperModel(file.name)
            modelsChanged.value++
        }
    }

    fun deleteModel(file: File) {
        viewModelScope.launch {
            val wasActive = installedModels.value.firstOrNull { it.file == file }?.isActive == true
            whisper.release()
            models.delete(file)
            if (wasActive) settingsRepo.setWhisperModel(null)
            modelsChanged.value++
        }
    }

    private fun onModelReady() {
        modelsChanged.value++
        _message.value = "Speech model ready. Voice notes are transcribed on this phone now."
        // Voice notes (and reels) saved before there was a model get transcribed in the background.
        scheduler.sweep(replace = true)
    }

    fun setAutoTranscribe(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAutoTranscribe(enabled) }
    }

    /**
     * Off: a voice note's recording is deleted once it has been transcribed (the text stays).
     * Applies straight away to notes already transcribed.
     */
    fun setKeepVoiceRecordings(keep: Boolean) {
        viewModelScope.launch {
            settingsRepo.setKeepVoiceRecordings(keep)
            if (!keep) {
                val dropped = withContext(Dispatchers.IO) { repo.dropTranscribedRecordings() }
                if (dropped > 0) {
                    _message.value = "Deleted $dropped transcribed ${if (dropped == 1) "recording" else "recordings"}. The text stays."
                }
            }
        }
    }

    fun setWhisperLanguage(code: String) {
        viewModelScope.launch { settingsRepo.setWhisperLanguage(code) }
    }

    // ---- Google Drive ---------------------------------------------------------------------

    val manualBackup: StateFlow<WorkInfo?> =
        scheduler.observeManualBackup().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _driveBusy = MutableStateFlow(false)
    val driveBusy: StateFlow<Boolean> = _driveBusy.asStateFlow()

    /** Why connecting failed, shown on the card until the next attempt. */
    private val _driveError = MutableStateFlow<String?>(null)
    val driveError: StateFlow<String?> = _driveError.asStateFlow()

    /** What to register in Google Cloud so sign-in works for this exact build. */
    data class DriveSetupHelp(val reason: String?, val packageName: String, val sha1: String?)

    private val _driveSetup = MutableStateFlow<DriveSetupHelp?>(null)
    val driveSetup: StateFlow<DriveSetupHelp?> = _driveSetup.asStateFlow()

    /** A Drive backup was found right after connecting an empty vault: offer to restore it. */
    private val _offerRestore = MutableStateFlow<BackupManager.DriveBackupInfo?>(null)
    val offerRestore: StateFlow<BackupManager.DriveBackupInfo?> = _offerRestore.asStateFlow()

    private val _restoring = MutableStateFlow(false)
    val restoring: StateFlow<Boolean> = _restoring.asStateFlow()

    /** Data was replaced on disk; the app must restart to load it. */
    private val _restartRequired = MutableStateFlow(false)
    val restartRequired: StateFlow<Boolean> = _restartRequired.asStateFlow()

    /** Starts Drive sign-in; [launchConsent] shows Google's consent screen when one is needed. */
    fun connectDrive(uiContext: Context, launchConsent: (PendingIntent) -> Unit) {
        if (_driveBusy.value) return
        _driveBusy.value = true
        _driveError.value = null
        viewModelScope.launch {
            try {
                val result = driveAuth.authorize(uiContext)
                val consent = result.pendingIntent
                if (result.hasResolution() && consent != null) {
                    // Stays busy until the consent screen reports back in onDriveConsent.
                    launchConsent(consent)
                } else {
                    finishDriveConnection(result)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onDriveFailure(e)
            }
        }
    }

    /** Google's consent screen closed: whatever happened, the button stops spinning. */
    fun onDriveConsent(data: Intent?) {
        viewModelScope.launch {
            try {
                finishDriveConnection(driveAuth.resultFromIntent(data))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onDriveFailure(e)
            }
        }
    }

    private suspend fun finishDriveConnection(result: AuthorizationResult) {
        try {
            val token = result.accessToken
            if (token == null || !driveAuth.grantsDrive(result)) {
                _driveError.value = "Drive access wasn't allowed. Tap Connect again and allow access to the app's Drive folder."
                return
            }
            // Proves the token works and the Drive API is on before calling it connected.
            val existing = backups.driveBackupInfo(token)
            val email = runCatching { drive.accountEmail(token) }.getOrNull() ?: "Google Drive"
            settingsRepo.setDriveEmail(email)
            settingsRepo.recordBackupError(null)
            val s = settingsRepo.current()
            scheduler.configureAutoBackup(s.autoBackup, s.backupWifiOnly)
            when {
                existing != null && repo.observeCount().first() == 0 -> _offerRestore.value = existing
                existing == null -> {
                    scheduler.backupNow()
                    _message.value = "Connected to $email. Backing up now."
                }
                else -> _message.value = "Connected to $email"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onDriveFailure(e)
        } finally {
            _driveBusy.value = false
        }
    }

    private fun onDriveFailure(e: Exception) {
        _driveBusy.value = false
        when (e) {
            is DriveConnectCancelledException -> _message.value = e.message
            is DriveSetupException -> {
                _driveError.value = e.message
                if (e.oauthClientMissing) showDriveSetupHelp(e.message)
            }
            is DriveAuthRequiredException -> _driveError.value = "Google didn't allow Drive access. Try connecting again."
            else -> _driveError.value = e.message ?: "Couldn't connect to Google Drive"
        }
    }

    fun showDriveSetupHelp(reason: String? = null) {
        _driveSetup.value = DriveSetupHelp(reason, driveAuth.packageName, driveAuth.signingSha1())
    }

    fun dismissDriveSetupHelp() {
        _driveSetup.value = null
    }

    fun dismissRestoreOffer() {
        _offerRestore.value = null
    }

    fun disconnectDrive() {
        viewModelScope.launch {
            settingsRepo.setDriveEmail(null)
            settingsRepo.recordBackupError(null)
            scheduler.configureAutoBackup(enabled = false, wifiOnly = true)
        }
    }

    fun syncNow() = scheduler.backupNow()

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setBackupWifiOnly(enabled)
            val s = settingsRepo.current()
            scheduler.configureAutoBackup(s.autoBackup && s.driveEmail != null, enabled)
        }
    }

    fun setAutoBackup(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setAutoBackup(enabled)
            val s = settingsRepo.current()
            scheduler.configureAutoBackup(enabled && s.driveEmail != null, s.backupWifiOnly)
        }
    }

    fun restoreFromDrive() = restore { backups.restoreFromDrive() }

    fun restoreFromFile(uri: Uri) = restore { backups.restoreFrom(uri) }

    private fun restore(block: suspend () -> Unit) {
        if (_restoring.value) return
        _restoring.value = true
        _offerRestore.value = null
        viewModelScope.launch {
            try {
                block()
                _restartRequired.value = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: DriveAuthRequiredException) {
                _message.value = "Reconnect Google Drive, then try again."
            } catch (e: DriveSetupException) {
                showDriveSetupHelp(e.message)
            } catch (e: Exception) {
                _message.value = e.message ?: "Restore failed"
            } finally {
                _restoring.value = false
            }
        }
    }

    private val _exporting = MutableStateFlow(false)
    val exporting: StateFlow<Boolean> = _exporting.asStateFlow()

    fun exportBackup(uri: Uri) {
        if (_exporting.value) return
        _exporting.value = true
        viewModelScope.launch {
            try {
                backups.exportTo(uri)
                _message.value = "Backup file saved"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = e.message ?: "Couldn't save the backup file"
            } finally {
                _exporting.value = false
            }
        }
    }

    // ---- Appearance & maintenance -----------------------------------------------------------

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    }

    val indexing: StateFlow<Boolean> =
        scheduler.observeSweepRunning().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun rebuildIndex() = scheduler.sweep(replace = true)

    /** Relaunches into the restored data. */
    fun restartApp() {
        val launch = appContext.packageManager.getLaunchIntentForPackage(appContext.packageName) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        appContext.startActivity(launch)
        Runtime.getRuntime().exit(0)
    }

    private companion object {
        /** Shorter than any real key from the built-in providers (Gemini's are 39 characters). */
        const val MIN_KEY_LENGTH = 20
        const val MIN_ENDPOINT_KEY_LENGTH = 8
        /** Long enough that a pasted key isn't checked half-typed. */
        const val AUTO_VERIFY_DELAY_MS = 900L
    }
}
