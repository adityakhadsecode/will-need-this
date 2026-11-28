package com.willneedthis.app.presentation.settings

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import com.google.android.gms.common.api.ApiException
import com.willneedthis.app.core.ai.AiException
import com.willneedthis.app.core.ai.AiGateway
import com.willneedthis.app.core.ai.ModelList
import com.willneedthis.app.core.ai.ProviderId
import com.willneedthis.app.core.security.SecretStore
import com.willneedthis.app.core.settings.AppSettings
import com.willneedthis.app.core.settings.SettingsRepository
import com.willneedthis.app.core.settings.ThemeMode
import com.willneedthis.app.core.sync.BackupManager
import com.willneedthis.app.core.sync.DriveAuth
import com.willneedthis.app.core.sync.DriveAuthRequiredException
import com.willneedthis.app.core.sync.DriveClient
import com.willneedthis.app.core.sync.DriveSetupException
import com.willneedthis.app.core.whisper.WhisperEngine
import com.willneedthis.app.core.whisper.WhisperModelManager
import com.willneedthis.app.data.repository.ItemRepository
import com.willneedthis.app.work.BackupWorker
import com.willneedthis.app.work.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import java.io.IOException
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

    /** The chip being looked at; defaults to the provider in use. */
    private val _selected = MutableStateFlow<ProviderId?>(null)

    val selectedProvider: StateFlow<ProviderId> =
        combine(_selected, settingsRepo.settings) { selected, s -> selected ?: s.provider ?: ProviderId.GEMINI }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProviderId.GEMINI)

    data class KeyState(
        val provider: ProviderId,
        val savedKey: String?,
        val verified: Boolean,
        val active: Boolean,
        val activeProvider: ProviderId?,
    ) {
        val ready: Boolean get() = verified && (!provider.requiresKey || savedKey != null)
    }

    val keyState: StateFlow<KeyState?> =
        combine(selectedProvider, settingsRepo.settings, secrets.version) { provider, s, _ ->
            KeyState(
                provider = provider,
                savedKey = secrets.get(provider.secretName),
                verified = provider in s.verifiedProviders,
                active = s.provider == provider,
                activeProvider = s.provider,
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

    private val _liveModels = MutableStateFlow<Map<ProviderId, ModelList>>(emptyMap())
    val liveModels: StateFlow<Map<ProviderId, ModelList>> = _liveModels.asStateFlow()

    /** Shows a provider's settings; one that's already verified is switched to straight away. */
    fun selectProvider(provider: ProviderId) {
        _selected.value = provider
        _keyError.value = null
        viewModelScope.launch {
            val s = settingsRepo.current()
            val hasKey = !provider.requiresKey || secrets.has(provider.secretName)
            if (hasKey && provider in s.verifiedProviders && s.provider != provider) settingsRepo.setProvider(provider)
        }
    }

    /** Checks the key against the provider's model list (costs no tokens), then stores and uses it. */
    fun verifyAndSave(provider: ProviderId, key: String, baseUrl: String?) {
        if (_verifying.value) return
        _verifying.value = true
        _keyError.value = null
        viewModelScope.launch {
            try {
                if (provider == ProviderId.CUSTOM && baseUrl != null) settingsRepo.setCustomBaseUrl(baseUrl)
                val base = settingsRepo.current().customBaseUrl
                val apiKey = key.trim().ifEmpty { null } ?: secrets.get(provider.secretName)
                val list = ai.verify(provider, apiKey, base)
                if (key.isNotBlank()) secrets.put(provider.secretName, key)
                settingsRepo.setVerified(provider, true)
                settingsRepo.setProvider(provider)
                _liveModels.update { it + (provider to list) }
                _message.value = "${provider.label} connected"
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                _keyError.value = e.userMessage
            } catch (e: Exception) {
                _keyError.value = e.message ?: "Couldn't reach ${provider.label}"
            } finally {
                _verifying.value = false
            }
        }
    }

    fun removeKey(provider: ProviderId) {
        viewModelScope.launch {
            secrets.put(provider.secretName, null)
            settingsRepo.setVerified(provider, false)
            if (settingsRepo.current().provider == provider) settingsRepo.setProvider(null)
            _liveModels.update { it - provider }
        }
    }

    /** Fetches the live model list for the picker when the key is already saved. */
    fun loadModels(provider: ProviderId) {
        if (_liveModels.value.containsKey(provider)) return
        viewModelScope.launch {
            val key = secrets.get(provider.secretName)
            if (provider.requiresKey && key == null) return@launch
            runCatching { ai.verify(provider, key, settingsRepo.current().customBaseUrl) }
                .onSuccess { list -> _liveModels.update { it + (provider to list) } }
        }
    }

    fun setModel(provider: ProviderId, model: String) {
        viewModelScope.launch { settingsRepo.setModel(provider, model) }
    }

    fun setEmbeddingChoice(choice: String) {
        viewModelScope.launch { settingsRepo.setEmbeddingChoice(choice) }
    }

    fun setCustomBaseUrl(url: String) {
        viewModelScope.launch { settingsRepo.setCustomBaseUrl(url) }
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
        // Voice notes recorded before there was a model get transcribed in the background.
        scheduler.sweep(replace = true)
    }

    fun setAutoTranscribe(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAutoTranscribe(enabled) }
    }

    fun setWhisperLanguage(code: String) {
        viewModelScope.launch { settingsRepo.setWhisperLanguage(code) }
    }

    // ---- Google Drive ---------------------------------------------------------------------

    val manualBackup: StateFlow<WorkInfo?> =
        scheduler.observeManualBackup().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _driveBusy = MutableStateFlow(false)
    val driveBusy: StateFlow<Boolean> = _driveBusy.asStateFlow()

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
        viewModelScope.launch {
            try {
                val result = driveAuth.authorize(uiContext)
                val consent = result.pendingIntent
                if (result.hasResolution() && consent != null) {
                    launchConsent(consent)
                } else {
                    finishDriveConnection(result.accessToken)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: DriveSetupException) {
                _message.value = e.message
                _driveBusy.value = false
            } catch (e: Exception) {
                _message.value = e.message ?: "Couldn't connect to Google Drive"
                _driveBusy.value = false
            }
        }
    }

    fun onDriveConsent(data: Intent?) {
        viewModelScope.launch {
            try {
                finishDriveConnection(driveAuth.resultFromIntent(data).accessToken)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _message.value = "Google Drive wasn't connected."
                _driveBusy.value = false
            }
        }
    }

    private suspend fun finishDriveConnection(token: String?) {
        try {
            if (token == null) {
                _message.value = "Google Drive wasn't connected."
                return
            }
            val email = drive.accountEmail(token) ?: "Google Drive"
            settingsRepo.setDriveEmail(email)
            val s = settingsRepo.current()
            scheduler.configureAutoBackup(s.autoBackup, s.backupWifiOnly)
            val existing = runCatching { backups.driveBackupInfo() }.getOrNull()
            if (existing != null && repo.observeCount().first() == 0) {
                _offerRestore.value = existing
            } else {
                _message.value = "Connected to $email"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _message.value = e.message ?: "Couldn't connect to Google Drive"
        } finally {
            _driveBusy.value = false
        }
    }

    fun dismissRestoreOffer() {
        _offerRestore.value = null
    }

    fun disconnectDrive() {
        viewModelScope.launch {
            settingsRepo.setDriveEmail(null)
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
            } catch (e: IOException) {
                _message.value = e.message ?: "Restore failed"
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

    fun manualBackupError(info: WorkInfo?): String? =
        info?.takeIf { it.state == WorkInfo.State.FAILED }?.outputData?.getString(BackupWorker.KEY_ERROR)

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
}
