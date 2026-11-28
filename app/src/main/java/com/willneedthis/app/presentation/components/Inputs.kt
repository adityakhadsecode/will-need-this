package com.willneedthis.app.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.willneedthis.app.R
import com.willneedthis.app.presentation.common.VoiceInput
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType
import com.willneedthis.app.presentation.util.Formatters

/**
 * Pill search field with the accent mic from the Vault mockup. While listening, the field
 * shows a live waveform and the mic becomes a stop button.
 */
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    voice: VoiceInput.State,
    onMic: () -> Unit,
    modifier: Modifier = Modifier,
    onSubmit: (() -> Unit)? = null,
    showMic: Boolean = true,
) {
    val c = Wnt.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(WntShapes.pill)
            .background(c.surface)
            .border(1.dp, c.borderStrong, WntShapes.pill)
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_search), contentDescription = null, tint = c.text3, modifier = Modifier.size(22.dp))
        Box(Modifier.weight(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
            AnimatedContent(
                targetState = voice is VoiceInput.State.Listening || voice is VoiceInput.State.Transcribing,
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                label = "search-mode",
            ) { listening ->
                if (listening) {
                    when (voice) {
                        is VoiceInput.State.Listening -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Waveform(voice.levels, modifier = Modifier.weight(1f).height(24.dp), barWidth = 2.5.dp, gap = 3.dp)
                            Text(Formatters.timer(voice.elapsedMs), style = WntType.mono, color = c.text2, modifier = Modifier.padding(start = 10.dp))
                        }
                        else -> SpinnerLine("Transcribing on device…")
                    }
                } else {
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        textStyle = WntType.body.copy(color = c.text1),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, capitalization = KeyboardCapitalization.None),
                        keyboardActions = KeyboardActions(onSearch = { onSubmit?.invoke() }),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (value.isEmpty()) Text(placeholder, style = WntType.body, color = c.text3, maxLines = 1)
                            inner()
                        },
                    )
                }
            }
        }
        if (value.isNotEmpty() && voice !is VoiceInput.State.Listening) {
            IconCircleButton(
                R.drawable.ic_close,
                contentDescription = "Clear search",
                onClick = { onValueChange("") },
                size = 34.dp,
                bordered = false,
                background = c.surface2,
            )
            Box(Modifier.width(6.dp))
        }
        if (showMic) MicButton(voice, onMic)
    }
}

@Composable
fun MicButton(voice: VoiceInput.State, onClick: () -> Unit, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 42.dp) {
    val c = Wnt.colors
    val listening = voice is VoiceInput.State.Listening
    val busy = voice is VoiceInput.State.Transcribing
    Box(
        modifier = modifier
            .pressable(enabled = !busy, onClick = onClick)
            .size(size)
            .clip(CircleShape)
            .background(c.accent)
            .semantics { contentDescription = if (listening) "Stop and search" else "Search by voice" },
        contentAlignment = Alignment.Center,
    ) {
        when {
            busy -> CircularProgressIndicator(color = c.accentFg, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            listening -> Icon(painterResource(R.drawable.ic_stop), contentDescription = null, tint = c.accentFg, modifier = Modifier.size(20.dp))
            else -> Icon(painterResource(R.drawable.ic_mic), contentDescription = null, tint = c.accentFg, modifier = Modifier.size(22.dp))
        }
    }
}

/** Multi-line field on a surface-2 inner box (notes, keys, base URLs). */
@Composable
fun InnerTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    mono: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 5,
    enabled: Boolean = true,
) {
    val c = Wnt.colors
    val style = (if (mono) WntType.mono.copy(fontSize = WntType.body.fontSize) else WntType.body).copy(color = c.text1)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        enabled = enabled,
        textStyle = style,
        cursorBrush = SolidColor(c.accent),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(WntShapes.inner)
            .background(c.surface2)
            .border(1.dp, c.border, WntShapes.inner)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        decorationBox = { inner ->
            Box(contentAlignment = if (minLines > 1) Alignment.TopStart else Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, style = style.copy(color = c.text3), maxLines = 1)
                inner()
            }
        },
    )
}
