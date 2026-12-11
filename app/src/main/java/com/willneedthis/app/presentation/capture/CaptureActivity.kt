package com.willneedthis.app.presentation.capture

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.willneedthis.app.MainActivity
import com.willneedthis.app.core.notifications.Notifications
import com.willneedthis.app.core.settings.SettingsRepository
import com.willneedthis.app.core.settings.ThemeMode
import com.willneedthis.app.domain.usecase.SharedPayload
import com.willneedthis.app.presentation.theme.WntTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * The share target. Floats a sheet over whatever app the person is sharing from, and
 * doubles as the in-app "add" flow (paste a link, record a memo, pick files, write a note).
 */
@AndroidEntryPoint
class CaptureActivity : ComponentActivity() {

    @Inject lateinit var settings: SettingsRepository

    private val vm: CaptureViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val (mode, payload) = parse(intent)
        // The launcher's Record shortcut starts listening straight away; the in-app button waits.
        vm.start(mode, payload, autoRecord = intent?.action == ACTION_RECORD)

        setContent {
            val appSettings by settings.settings.collectAsStateWithLifecycle(initialValue = null)
            val systemDark = isSystemInDarkTheme()
            // Wait for the stored theme so the sheet never slides in with the wrong colours.
            val loaded = appSettings ?: return@setContent
            val dark = when (loaded.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> systemDark
            }
            // The sheet runs under the navigation bar, so that bar follows the app's theme (the
            // default follows the phone's, which leaves a light bar under a dark sheet). The status
            // bar sits over the dark scrim in either theme, so its icons stay light.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                )
                onDispose {}
            }
            WntTheme(darkTheme = dark) {
                CaptureSheet(vm = vm, onClose = ::finish, onOpenItem = ::openInApp, onOpenSettings = ::openSettings)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) vm.onBackgrounded()
    }

    private fun openInApp(itemId: String) {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(Notifications.EXTRA_ITEM_ID, itemId),
        )
        finish()
    }

    private fun openSettings() {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_OPEN_SETTINGS, true),
        )
        finish()
    }

    private fun parse(intent: Intent?): Pair<CaptureMode, SharedPayload> {
        if (intent == null) return CaptureMode.SHARE to SharedPayload()
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT) ?: intent.getStringExtra(Intent.EXTRA_TITLE)
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                val stream = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                CaptureMode.SHARE to SharedPayload(
                    text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
                    subject = subject,
                    uris = listOfNotNull(stream),
                    mimeType = intent.type,
                )
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val streams = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                CaptureMode.SHARE to SharedPayload(
                    text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
                    subject = subject,
                    uris = streams.filterNotNull(),
                    mimeType = intent.type,
                )
            }
            Intent.ACTION_PROCESS_TEXT -> CaptureMode.SHARE to SharedPayload(
                text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString(),
            )
            ACTION_RECORD, ACTION_QUICK -> CaptureMode.RECORD to SharedPayload()
            ACTION_NOTE -> CaptureMode.NOTE to SharedPayload()
            else -> CaptureMode.SHARE to SharedPayload()
        }
    }

    companion object {
        private const val ACTION_RECORD = "com.willneedthis.app.action.RECORD"
        private const val ACTION_NOTE = "com.willneedthis.app.action.NOTE"
        private const val ACTION_QUICK = "com.willneedthis.app.action.QUICK"

        /** The best single type for a set of files, as the share sheet expects it. */
        fun mimeFor(context: Context, uris: List<Uri>): String {
            val types = uris.mapNotNull { context.contentResolver.getType(it) }.distinct()
            return when {
                types.size == 1 -> types.first()
                types.isNotEmpty() && types.all { it.startsWith("image/") } -> "image/*"
                else -> "*/*"
            }
        }

        fun forText(context: Context, text: String): Intent =
            Intent(context, CaptureActivity::class.java)
                .setAction(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text)

        fun forFiles(context: Context, uris: List<Uri>): Intent {
            val mime = mimeFor(context, uris)
            val clip = ClipData.newRawUri(null, uris.first()).apply {
                uris.drop(1).forEach { addItem(ClipData.Item(it)) }
            }
            return Intent(context, CaptureActivity::class.java)
                .setAction(Intent.ACTION_SEND_MULTIPLE)
                .setType(mime)
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .also { it.clipData = clip }
        }

        fun forRecording(context: Context): Intent = Intent(context, CaptureActivity::class.java).setAction(ACTION_RECORD)

        fun forNote(context: Context): Intent = Intent(context, CaptureActivity::class.java).setAction(ACTION_NOTE)

        /** The navbar's centre button: the recorder, ready but not listening yet. */
        fun forQuickCapture(context: Context): Intent = Intent(context, CaptureActivity::class.java).setAction(ACTION_QUICK)
    }
}
