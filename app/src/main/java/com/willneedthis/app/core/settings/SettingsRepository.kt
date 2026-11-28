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

data class AppSettings(
    val provider: ProviderId? = null,
    val models: Map<ProviderId, String> = emptyMap(),
    val customBaseUrl: String = ProviderCatalog.DEFAULT_CUSTOM_BASE_URL,
    /** [EMBEDDING_AUTO], [EMBEDDING_OFF] or "<PROVIDER>|<model>". */
    val embeddingChoice: String = EMBEDDING_AUTO,
    val verifiedProviders: Set<ProviderId> = emptySet(),
    val whisperModel: String? = null,
    val whisperLanguage: String = "auto",
    val autoTranscribe: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val vaultLayout: VaultLayout = VaultLayout.LIST,
    val backupWifiOnly: Boolean = true,
    val autoBackup: Boolean = true,
    val driveEmail: String? = null,
    val lastBackupAt: Long? = null,
    val lastBackupBytes: Long? = null,
    val notificationsPrompted: Boolean = false,
    val pendingModelDownloadId: Long? = null,
) {
    fun modelFor(provider: ProviderId): String =
        models[provider]?.takeIf { it.isNotBlank() } ?: ProviderCatalog.defaultModel(provider)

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
            embeddingChoice = this[EMBEDDING_CHOICE] ?: AppSettings.EMBEDDING_AUTO,
            verifiedProviders = this[VERIFIED].orEmpty()
                .mapNotNull { name -> ProviderId.entries.firstOrNull { it.name == name } }.toSet(),
            whisperModel = this[WHISPER_MODEL],
            whisperLanguage = this[WHISPER_LANGUAGE] ?: "auto",
            autoTranscribe = this[AUTO_TRANSCRIBE] ?: true,
            themeMode = this[THEME_MODE]?.let { n -> ThemeMode.entries.firstOrNull { it.name == n } } ?: ThemeMode.SYSTEM,
            vaultLayout = this[VAULT_LAYOUT]?.let { n -> VaultLayout.entries.firstOrNull { it.name == n } } ?: VaultLayout.LIST,
            backupWifiOnly = this[BACKUP_WIFI_ONLY] ?: true,
            autoBackup = this[AUTO_BACKUP] ?: true,
            driveEmail = this[DRIVE_EMAIL],
            lastBackupAt = this[LAST_BACKUP_AT],
            lastBackupBytes = this[LAST_BACKUP_BYTES],
            notificationsPrompted = this[NOTIFICATIONS_PROMPTED] ?: false,
            pendingModelDownloadId = this[PENDING_MODEL_DOWNLOAD],
        )
    }

    private companion object {
        val PROVIDER = stringPreferencesKey("provider")
        val CUSTOM_BASE_URL = stringPreferencesKey("custom_base_url")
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
