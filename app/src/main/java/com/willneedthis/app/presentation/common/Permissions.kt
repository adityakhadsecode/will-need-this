package com.willneedthis.app.presentation.common

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.core.content.ContextCompat

fun Context.hasMicPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

/** Returns a function that runs [onGranted] now if the mic is allowed, or after the person allows it. */
@Composable
fun rememberMicAction(onGranted: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onGranted)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            latest()
        } else {
            Toast.makeText(context, "Microphone access is needed to record voice notes", Toast.LENGTH_SHORT).show()
        }
    }
    return {
        if (context.hasMicPermission()) latest() else launcher.launch(Manifest.permission.RECORD_AUDIO)
    }
}

/** Lets a horizontally scrolling row bleed past the parent's side padding to the screen edge. */
fun Modifier.bleedHorizontally(amount: Dp): Modifier = layout { measurable, constraints ->
    val px = amount.roundToPx()
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = constraints.minWidth + px * 2,
            maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + px * 2 else constraints.maxWidth,
        ),
    )
    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
    layout(width, placeable.height) { placeable.place(-px, 0) }
}
