package com.willneedthis.app.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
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
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.willneedthis.app.R
import com.willneedthis.app.presentation.common.VoiceInput
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType
import com.willneedthis.app.presentation.util.Formatters
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The pill search field: 52 tall, fully round, ink mic at the end. While listening the field
 * shows a live waveform and the mic turns into a gooey stop button.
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
            .height(52.dp)
            .clip(WntShapes.pill)
            .background(c.surface)
            .border(1.dp, c.borderStrong, WntShapes.pill)
            .padding(start = 20.dp, end = if (showMic) 4.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_search), contentDescription = null, tint = c.text3, modifier = Modifier.size(20.dp))
        Box(Modifier.weight(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
            AnimatedContent(
                targetState = voice is VoiceInput.State.Listening || voice is VoiceInput.State.Transcribing,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "search-mode",
            ) { listening ->
                if (listening) {
                    when (voice) {
                        is VoiceInput.State.Listening -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Waveform(voice.levels, modifier = Modifier.weight(1f).height(24.dp), barWidth = 2.dp, gap = 3.dp, activeColor = c.text1)
                            Text(Formatters.timer(voice.elapsedMs), style = WntType.mono, color = c.text2, modifier = Modifier.padding(start = 10.dp))
                        }
                        else -> SpinnerLine("Transcribing on this phone")
                    }
                } else {
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        textStyle = WntType.body.copy(color = c.text1),
                        cursorBrush = SolidColor(c.text1),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, capitalization = KeyboardCapitalization.None),
                        keyboardActions = KeyboardActions(onSearch = { onSubmit?.invoke() }),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (value.isEmpty()) Text(placeholder, style = WntType.body, color = c.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                // 32dp circle inside a 48dp touch target
                modifier = Modifier.minimumInteractiveComponentSize(),
                size = 32.dp,
                bordered = false,
                background = c.surface2,
                tint = c.text2,
            )
        }
        if (showMic) MicButton(voice, onMic)
    }
}

/**
 * Round ink mic. While listening, droplets bud off it and melt back in (goo), and the mic
 * becomes a stop square.
 */
@Composable
fun MicButton(
    voice: VoiceInput.State,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    background: Color = Wnt.colors.accent,
    foreground: Color = Wnt.colors.accentFg,
) {
    val listening = voice is VoiceInput.State.Listening
    val busy = voice is VoiceInput.State.Transcribing
    val level = (voice as? VoiceInput.State.Listening)?.levels?.lastOrNull() ?: 0f
    Box(
        modifier = modifier
            .pressable(enabled = !busy, pressedScale = 0.9f, onClick = onClick)
            .size(size)
            .semantics { contentDescription = if (listening) "Stop and search" else "Search by voice" },
        contentAlignment = Alignment.Center,
    ) {
        if (listening) {
            GooeyPulse(color = background, level = level, modifier = Modifier.size(size))
        } else {
            Box(Modifier.size(size).clip(CircleShape).background(background))
        }
        AnimatedContent(
            targetState = when {
                busy -> 2
                listening -> 1
                else -> 0
            },
            transitionSpec = { (fadeIn(tween(160)) + scaleIn(initialScale = 0.6f)) togetherWith fadeOut(tween(100)) },
            label = "mic-icon",
        ) { mode ->
            when (mode) {
                2 -> GooeyDots(color = foreground, dot = 4.dp)
                1 -> Box(Modifier.size(14.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp)).background(foreground))
                else -> Icon(painterResource(R.drawable.ic_mic), contentDescription = null, tint = foreground, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** A round button with droplets orbiting it that merge back in; [level] (0..1) pushes them out. */
@Composable
fun GooeyPulse(color: Color, level: Float, modifier: Modifier = Modifier) {
    val t by rememberInfiniteTransition(label = "goo-pulse").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "t",
    )
    Box(modifier) {
        // Droplets reach about 1.1 radii past the edge at full level; the bleed has to cover that.
        GooeyCanvas(Modifier.matchParentSize(), blur = 5.dp, bleed = 24.dp) {
            val r = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(color, r, center)
            val reach = r * (0.55f + 0.5f * level.coerceIn(0f, 1f))
            for (k in 0 until 3) {
                val a = (t + k / 3f) * 2f * PI.toFloat()
                val wobble = 0.5f + 0.5f * sin(a * 2f + k)
                val dist = r * 0.65f + reach * wobble
                drawCircle(color, r * (0.26f + 0.1f * wobble), Offset(center.x + cos(a) * dist, center.y + sin(a) * dist))
            }
        }
    }
}

/** Multi-line field on a raised inner panel (notes, keys, base URLs). */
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
        cursorBrush = SolidColor(c.text1),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(if (singleLine && minLines <= 1) WntShapes.pill else WntShapes.inner)
            .background(c.surface2)
            .padding(horizontal = if (singleLine) 20.dp else 16.dp, vertical = 14.dp),
        decorationBox = { inner ->
            Box(contentAlignment = if (minLines > 1) Alignment.TopStart else Alignment.CenterStart) {
                if (value.isEmpty()) Text(placeholder, style = style.copy(color = c.text3), maxLines = 1)
                inner()
            }
        },
    )
}
