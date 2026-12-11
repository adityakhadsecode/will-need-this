package com.willneedthis.app.presentation.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.PixelCopy
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import com.willneedthis.app.presentation.components.WntEaseOutSoft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Runs a theme change behind a fade: the screen as it looks now is copied, the change is
 * applied under the copy, and the copy fades away. Every colour in the app moves at once,
 * in one soft step, without recomposing the tree on every frame.
 */
val LocalThemeFade = staticCompositionLocalOf<(apply: () -> Unit) -> Unit> { { it() } }

@Composable
fun ThemeFadeHost(dark: Boolean, content: @Composable () -> Unit) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val darkNow by rememberUpdatedState(dark)
    var shot by remember { mutableStateOf<ImageBitmap?>(null) }
    val alpha = remember { Animatable(1f) }

    val fade: (() -> Unit) -> Unit = remember(view) {
        fun(apply: () -> Unit) {
            val window = view.context.findActivity()?.window
            val reduced = Settings.Global.getFloat(view.context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            if (window == null || reduced || shot != null || view.width <= 0 || view.height <= 0) {
                apply()
                return
            }
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            val at = IntArray(2).also(view::getLocationInWindow)
            val area = Rect(at[0], at[1], at[0] + view.width, at[1] + view.height)
            val copied = runCatching {
                PixelCopy.request(window, area, bitmap, { result ->
                    if (result != PixelCopy.SUCCESS) {
                        apply()
                        return@request
                    }
                    val before = darkNow
                    shot = bitmap.asImageBitmap()
                    scope.launch {
                        alpha.snapTo(1f)
                        apply()
                        // The setting is saved first and comes back a moment later; wait for it,
                        // and for one frame of the new colours, before showing them.
                        withTimeoutOrNull(800) { snapshotFlow { darkNow }.first { it != before } }
                        withFrameNanos {}
                        withFrameNanos {}
                        alpha.animateTo(0f, tween(460, easing = WntEaseOutSoft))
                        shot = null
                    }
                }, Handler(Looper.getMainLooper()))
            }.isSuccess
            if (!copied) apply()
        }
    }

    CompositionLocalProvider(LocalThemeFade provides fade) {
        Box(Modifier.fillMaxSize()) {
            content()
            shot?.let { image ->
                Image(
                    image,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value },
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
