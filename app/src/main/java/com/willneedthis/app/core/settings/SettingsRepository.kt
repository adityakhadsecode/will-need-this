package com.willneedthis.app.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.willneedthis.app.core.ai.ApiFormat
import com.willneedthis.app.core.ai.EndpointConfig
import com.willneedthis.app.core.ai.ProviderCatalog
import com.willneedthis.app.core.ai.ProviderId
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

enum class VaultLayout { LIST, GRID }

/** What fixes a failed backup: reconnecting, setup in Google Cloud, or just trying again. */
enum class BackupErrorKind { AUTH, SETUP, OTHER }

data class AppSettings(
    val provider: ProviderId? = null,
    val models: Map<ProviderId, String> = emptyMap(),
    val customBaseUrl: String = ProviderCatalog.DEFAULT_CUSTOM_BASE_URL,
    /** The person's own provider (name, base URL, protocol). */
    val endpoint: EndpointConfig = EndpointConfig(),
    /** [EMBEDDING_AUTO], [EMBEDDING_OFF] or "<PROVIDER>|<model>". */
    val embeddingChoice: String = EMBEDDING_AUTO,
    val verifiedProviders: Set<ProviderId> = emptySet(),
    val whisperModel: String? = null,
    val whisperLanguage: String = "auto",
    val autoTranscribe: Boolean = true,
    /** Off: a voice note's audio is deleted once it has been transcribed; the text stays. */
    val keepVoiceRecordings: Boolean = true,
    /** Last choice of "transcribe the reel's audio" in the share sheet. */
    val transcribeReels: Boolean = false,
    /** Hashtags the person added to the Vault's hashtag row, in their order. */
    val pinnedTags: List<String> = emptyList(),
    /** Popular hashtags the person removed from the row. */
    val hiddenTags: Set<String> = emptySet(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val vaultLayout: VaultLayout = VaultLayout.LIST,
    val backupWifiOnly: Boolean = true,
    val autoBackup: Boolean = true,
    val driveEmail: String? = null,
    val lastBackupAt: Long? = null,
    val lastBackupBytes: Long? = null,
    /** Why the most recent backup attempt failed; cleared by the next successful one. */
    val lastBackupError: String? = null,
    val lastBackupErrorKind: BackupErrorKind = BackupErrorKind.OTHER,
    val notificationsPrompted: Boolean = false,
    val pendingModelDownloadId: Long? = null,
) {
    fun modelFor(provider: ProviderId): String =
        models[provider]?.takeIf { it.isNotBlank() } ?: ProviderCatalog.defaultModel(provider)

    /** What the UI calls [provider]: a custom endpoint shows the name the person gave it. */
    fun providerName(provider: ProviderId): String =
        if (provider == ProviderId.ENDPOINT) endpoint.displayName else provider.label

    companion object {
        const val EMBEDDING_AUTO = "auto"
        const val EMBEDDING_OFF = "off"
    }
}

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext context: Context) {

    private val store = context.settingsStore

    val settings: Flow<AppSettings> = store.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { it.toSettings() }
        .distinctUntilChanged()

    suspend fun current(): AppSettings = settings.first()

    suspend fun setProvider(provider: ProviderId?) = edit {
        if (provider == null) it.remove(PROVIDER) else it[PROVIDER] = provider.name
    }

    suspend fun setModel(provider: ProviderId, model: String) = edit { it[modelKey(provider)] = model.trim() }

    suspend fun setCustomBaseUrl(url: String) = edit { it[CUSTOM_BASE_URL] = url.trim().trimEnd('/') }

    suspend fun setEndpoint(config: EndpointConfig) = edit {
        it[ENDPOINT_NAME] = config.name.trim()
        it[ENDPOINT_BASE_URL] = ProviderCatalog.normalizeBaseUrl(config.baseUrl)
        it[ENDPOINT_FORMAT] = config.format.name
    }

    suspend fun setEmbeddingChoice(choice: String) = edit { it[EMBEDDING_CHOICE] = choice }

    suspend fun setVerified(provider: ProviderId, verified: Boolean) = edit {
        val current = it[VERIFIED].orEmpty()
        it[VERIFIED] = if (verified) current + provider.name else current - provider.name
    }

    suspend fun setWhisperModel(fileName: String?) = edit {
        if (fileName == null) it.remove(WHISPER_MODEL) else it[WHISPER_MODEL] = fileName
    }

    suspend fun setWhisperLanguage(language: String) = edit { it[WHISPER_LANGUAGE] = language }

    suspend fun setAutoTranscribe(enabled: Boolean) = edit { it[AUTO_TRANSCRIBE] = enabled }

    suspend fun setKeepVoiceRecordings(enabled: Boolean) = edit { it[KEEP_VOICE_RECORDINGS] = enabled }

    suspend fun setTranscribeReels(enabled: Boolean) = edit { it[TRANSCRIBE_REELS] = enabled }

    /** Adds [tag] to the end of the hashtag row (and un-hides it). */
    suspend fun pinTag(tag: String) = edit {
        val pinned = decodeTags(it[PINNED_TAGS])
        if (tag !in pinned) it[PINNED_TAGS] = encodeTags(pinned + tag)
        it[HIDDEN_TAGS] = it[HIDDEN_TAGS].orEmpty() - tag
    }

    /** Takes [tag] off the hashtag row, whether the person added it or it was popular. */
    suspend fun removeTag(tag: String) = edit {
        it[PINNED_TAGS] = encodeTags(decodeTags(it[PINNED_TAGS]) - tag)
        it[HIDDEN_TAGS] = it[HIDDEN_TAGS].orEmpty() + tag
    }

    suspend fun setThemeMode(mode: ThemeMode) = edit { it[THEME_MODE] = mode.name }

    suspend fun setVaultLayout(layout: VaultLayout) = edit { it[VAULT_LAYOUT] = layout.name }

    suspend fun setBackupWifiOnly(enabled: Boolean) = edit { it[BACKUP_WIFI_ONLY] = enabled }

    suspend fun setAutoBackup(enabled: Boolean) = edit { it[AUTO_BACKUP] = enabled }

    suspend fun setDriveEmail(email: String?) = edit {
        if (email == null) it.remove(DRIVE_EMAIL) else it[DRIVE_EMAIL] = email
    }

    suspend fun recordBackup(at: Long, bytes: Long) = edit {
        it[LAST_BACKUP_AT] = at
        it[LAST_BACKUP_BYTES] = bytes
        it.remove(LAST_BACKUP_ERROR)
        it.remove(LAST_BACKUP_ERROR_KIND)
    }

    /** Remembers why a backup failed (shown in Settings until one succeeds); null clears it. */
    suspend fun recordBackupError(message: String?, kind: BackupErrorKind = BackupErrorKind.OTHER) = edit {
        if (message == null) {
            it.remove(LAST_BACKUP_ERROR)
            it.remove(LAST_BACKUP_ERROR_KIND)
        } else {
            it[LAST_BACKUP_ERROR] = message
            it[LAST_BACKUP_ERROR_KIND] = kind.name
        }
    }

    suspend fun setNotificationsPrompted() = edit { it[NOTIFICATIONS_PROMPTED] = true }

    suspend fun setPendingModelDownload(id: Long?) = edit {
        if (id == null) it.remove(PENDING_MODEL_DOWNLOAD) else it[PENDING_MODEL_DOWNLOAD] = id
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        store.edit { block(it) }
    }

    private fun Preferences.toSettings(): AppSettings {
        val models = ProviderId.entries.mapNotNull { p -> this[modelKey(p)]?.let { p to it } }.toMap()
        return AppSettings(
            provider = this[PROVIDER]?.let { name -> ProviderId.entries.firstOrNull { it.name == name } },
            models = models,
            customBaseUrl = this[CUSTOM_BASE_URL] ?: ProviderCatalog.DEFAULT_CUSTOM_BASE_URL,
            endpoint = EndpointConfig(
                name = this[ENDPOINT_NAME].orEmpty(),
                baseUrl = this[ENDPOINT_BASE_URL].orEmpty(),
                format = this[ENDPOINT_FORMAT]?.let { n -> ApiFormat.entries.firstOrNull { it.name == n } } ?: ApiFormat.OPENAI,
            ),
            embeddingChoice = this[EMBEDDING_CHOICE] ?: AppSettings.EMBEDDING_AUTO,
            verifiedProviders = this[VERIFIED].orEmpty()
                .mapNotNull { name -> ProviderId.entries.firstOrNull { it.name == name } }.toSet(),
            whisperModel = this[WHISPER_MODEL],
            whisperLanguage = this[WHISPER_LANGUAGE] ?: "auto",
            autoTranscribe = this[AUTO_TRANSCRIBE] ?: true,
            keepVoiceRecordings = this[KEEP_VOICE_RECORDINGS] ?: true,
            transcribeReels = this[TRANSCRIBE_REELS] ?: false,
            pinnedTags = decodeTags(this[PINNED_TAGS]),
            hiddenTags = this[HIDDEN_TAGS].orEmpty(),
            themeMode = this[THEME_MODE]?.let { n -> ThemeMode.entries.firstOrNull { it.name == n } } ?: ThemeMode.SYSTEM,
            vaultLayout = this[VAULT_LAYOUT]?.let { n -> VaultLayout.entries.firstOrNull { it.name == n } } ?: VaultLayout.LIST,
            backupWifiOnly = this[BACKUP_WIFI_ONLY] ?: true,
            autoBackup = this[AUTO_BACKUP] ?: true,
            driveEmail = this[DRIVE_EMAIL],
            lastBackupAt = this[LAST_BACKUP_AT],
            lastBackupBytes = this[LAST_BACKUP_BYTES],
            lastBackupError = this[LAST_BACKUP_ERROR],
            lastBackupErrorKind = this[LAST_BACKUP_ERROR_KIND]
                ?.let { n -> BackupErrorKind.entries.firstOrNull { it.name == n } } ?: BackupErrorKind.OTHER,
            notificationsPrompted = this[NOTIFICATIONS_PROMPTED] ?: false,
            pendingModelDownloadId = this[PENDING_MODEL_DOWNLOAD],
        )
    }

    private companion object {
        val PROVIDER = stringPreferencesKey("provider")
        val CUSTOM_BASE_URL = stringPreferencesKey("custom_base_url")
        val ENDPOINT_NAME = stringPreferencesKey("endpoint_name")
        val ENDPOINT_BASE_URL = stringPreferencesKey("endpoint_base_url")
        val ENDPOINT_FORMAT = stringPreferencesKey("endpoint_format")
        val KEEP_VOICE_RECORDINGS = booleanPreferencesKey("keep_voice_recordings")
        val TRANSCRIBE_REELS = booleanPreferencesKey("transcribe_reels")
        val PINNED_TAGS = stringPreferencesKey("pinned_tags")
        val HIDDEN_TAGS = stringSetPreferencesKey("hidden_tags")
        val LAST_BACKUP_ERROR = stringPreferencesKey("last_backup_error")
        val LAST_BACKUP_ERROR_KIND = stringPreferencesKey("last_backup_error_kind")
        val EMBEDDING_CHOICE = stringPreferencesKey("embedding_choice")
        val VERIFIED = stringSetPreferencesKey("verified_providers")
        val WHISPER_MODEL = stringPreferencesKey("whisper_model")
        val WHISPER_LANGUAGE = stringPreferencesKey("whisper_language")
        val AUTO_TRANSCRIBE = booleanPreferencesKey("auto_transcribe")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val VAULT_LAYOUT = stringPreferencesKey("vault_layout")
        val BACKUP_WIFI_ONLY = booleanPreferencesKey("backup_wifi_only")
        val AUTO_BACKUP = booleanPreferencesKey("auto_backup")
        val DRIVE_EMAIL = stringPreferencesKey("drive_email")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
        val LAST_BACKUP_BYTES = longPreferencesKey("last_backup_bytes")
        val NOTIFICATIONS_PROMPTED = booleanPreferencesKey("notifications_prompted")
        val PENDING_MODEL_DOWNLOAD = longPreferencesKey("pending_model_download")

        fun modelKey(provider: ProviderId) = stringPreferencesKey("model_${provider.name}")
    }
}

private const val TAG_SEPARATOR = "\n"

/** An ordered tag list stored in one string; tags never contain a newline. */
internal fun encodeTags(tags: List<String>): String = tags.joinToString(TAG_SEPARATOR)

internal fun decodeTags(raw: String?): List<String> =
    raw.orEmpty().split(TAG_SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
