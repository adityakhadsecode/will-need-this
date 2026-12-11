package com.willneedthis.app

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.willneedthis.app.core.notifications.Notifications
import com.willneedthis.app.core.settings.SettingsRepository
import com.willneedthis.app.core.settings.ThemeMode
import com.willneedthis.app.data.repository.ItemRepository
import com.willneedthis.app.presentation.navigation.AppRoot
import com.willneedthis.app.presentation.theme.ThemeFadeHost
import com.willneedthis.app.presentation.theme.WntTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var items: ItemRepository

    private val pendingItemId = MutableStateFlow<String?>(null)
    private val pendingSettings = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)

        setContent {
            val appSettings by settings.settings.collectAsStateWithLifecycle(initialValue = null)
            val itemCount by items.observeCount().collectAsStateWithLifecycle(initialValue = 0)
            val systemDark = isSystemInDarkTheme()
            val dark = when (appSettings?.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                else -> systemDark
            }

            // Status/nav bar icons follow the app theme, not just the system one.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                )
                onDispose {}
            }

            // Ask for notifications once, in context: after the first save (reminders need it).
            val scope = rememberCoroutineScope()
            val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
            LaunchedEffect(itemCount, appSettings?.notificationsPrompted) {
                val s = appSettings ?: return@LaunchedEffect
                if (Build.VERSION.SDK_INT >= 33 && itemCount > 0 && !s.notificationsPrompted) {
                    scope.launch { settings.setNotificationsPrompted() }
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            val openItem by pendingItemId.collectAsStateWithLifecycle()
            val openSettings by pendingSettings.collectAsStateWithLifecycle()
            ThemeFadeHost(dark) {
                WntTheme(darkTheme = dark) {
                    AppRoot(
                        openItemId = openItem,
                        onItemOpened = { pendingItemId.value = null },
                        openSettings = openSettings,
                        onSettingsOpened = { pendingSettings.value = false },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent?.getStringExtra(Notifications.EXTRA_ITEM_ID)?.let { pendingItemId.value = it }
        if (intent?.getBooleanExtra(EXTRA_OPEN_SETTINGS, false) == true) pendingSettings.value = true
    }

    companion object {
        const val EXTRA_OPEN_SETTINGS = "com.willneedthis.app.extra.OPEN_SETTINGS"
    }
}
