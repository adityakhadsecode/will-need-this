package com.willneedthis.app.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.willneedthis.app.R
import com.willneedthis.app.core.database.entities.SavedItemEntity
import com.willneedthis.app.domain.model.ItemType
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType
import com.willneedthis.app.presentation.util.Formatters
import com.willneedthis.app.presentation.util.iconRes
import java.io.File
import kotlin.math.max

/** The best local-or-remote image for an item, or null when it has none. */
fun SavedItemEntity.previewModel(): Any? = when {
    thumbnailPath != null && File(thumbnailPath).exists() -> File(thumbnailPath)
    type == ItemType.IMAGE && mediaPath != null -> File(mediaPath)
    thumbnailUrl != null -> thumbnailUrl
    else -> null
}

/** Square (or round for profiles) preview; falls back to the type icon until/unless an image paints. */
@Composable
fun ItemThumbnail(
    item: SavedItemEntity,
    modifier: Modifier = Modifier,
    size: Dp = 66.dp,
    round: Boolean = item.type.isProfile,
) {
    val c = Wnt.colors
    val shape = if (round) CircleShape else WntShapes.inner
    Box(
        modifier = modifier.size(size).clip(shape).background(c.surface2),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(item.type.iconRes), contentDescription = null, tint = c.text3, modifier = Modifier.size(size * 0.38f))
        val model = item.previewModel()
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Bar waveform. Bars left of [progress] use [activeColor]; tapping reports a seek fraction.
 * Levels are resampled to however many bars fit the width.
 */
@Composable
fun Waveform(
    levels: List<Float>,
    modifier: Modifier = Modifier,
    progress: Float = 1f,
    activeColor: Color = Wnt.colors.text1,
    inactiveColor: Color = Wnt.colors.text1.copy(alpha = 0.22f),
    barWidth: Dp = 3.dp,
    gap: Dp = 3.dp,
    onSeek: ((Float) -> Unit)? = null,
) {
    val seekModifier = if (onSeek != null) {
        Modifier.pointerInput(onSeek) {
            detectTapGestures { offset -> onSeek((offset.x / size.width).coerceIn(0f, 1f)) }
        }
    } else {
        Modifier
    }
    Canvas(modifier = modifier.then(seekModifier).semantics { contentDescription = "Waveform" }) {
        val bar = barWidth.toPx()
        val space = gap.toPx()
        val count = max(1, ((size.width + space) / (bar + space)).toInt())
        val source = if (levels.isEmpty()) List(count) { 0.08f } else levels
        val centerY = size.height / 2f
        for (i in 0 until count) {
            val sourceIndex = (i.toFloat() / count * source.size).toInt().coerceIn(0, source.lastIndex)
            val level = source[sourceIndex].coerceIn(0f, 1f)
            val h = max(bar, size.height * (0.12f + 0.88f * level))
            val x = i * (bar + space) + bar / 2f
            val played = (i + 0.5f) / count <= progress
            drawLine(
                color = if (played) activeColor else inactiveColor,
                start = Offset(x, centerY - h / 2f),
                end = Offset(x, centerY + h / 2f),
                strokeWidth = bar,
                cap = StrokeCap.Round,
            )
        }
    }
}

/** Raised duration pill with a small play glyph, e.g. "▶ 0:09" in mono. */
@Composable
fun PlayPill(durationMs: Long, playing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, positionMs: Long = 0) {
    val c = Wnt.colors
    Row(
        modifier = modifier
            .pressable(onClick = onClick, pressedScale = 0.92f)
            .height(32.dp)
            .clip(WntShapes.pill)
            .background(if (playing) c.text1 else c.surface2)
            .padding(horizontal = 12.dp)
            .semantics { contentDescription = if (playing) "Pause voice note" else "Play voice note" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val fg = if (playing) c.bg else c.text1
        Icon(
            painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(14.dp),
        )
        Text(
            Formatters.duration(if (playing && positionMs > 0) positionMs else durationMs),
            style = WntType.mono.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
            color = fg,
        )
    }
}

/** Round ink play/pause button used by voice-note players. */
@Composable
fun PlayButton(playing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 52.dp) {
    val c = Wnt.colors
    Box(
        modifier = modifier
            .pressable(onClick = onClick)
            .size(size)
            .clip(CircleShape)
            .background(c.accent)
            .semantics { contentDescription = if (playing) "Pause" else "Play" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
            contentDescription = null,
            tint = c.accentFg,
            modifier = Modifier.size(size * 0.46f),
        )
    }
}
