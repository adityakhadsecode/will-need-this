package com.willneedthis.app.presentation.capture

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.willneedthis.app.R
import com.willneedthis.app.presentation.components.GooeyCanvas
import com.willneedthis.app.presentation.components.WntEaseAmbient
import com.willneedthis.app.presentation.components.pressable
import com.willneedthis.app.presentation.components.rememberLiquidEdges
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntBrand
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType
import com.willneedthis.app.presentation.util.Formatters
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The recorder has its own palette: a green-grey sheet, a green cloud, frosted mode buttons. */
@Immutable
internal class RecorderColors(
    val glow1: Color,
    val glow2: Color,
    val glow2Alpha: Float,
    val modeIdle: Color,
    val modeIdleIcon: Color,
    val modeOn: Color,
    val modeOnIcon: Color,
    val modeOnRing: Color,
    val round: Color,
    val roundIcon: Color,
    val roundRing: Color,
    val roundShadow: Boolean,
    val bar: Color,
    val dot: Color,
    val sub: Color,
    val grab: Color,
)

@Composable
internal fun recorderColors(): RecorderColors {
    val c = Wnt.colors
    return remember(c.isDark, c.text1, c.text2) {
        if (c.isDark) {
            RecorderColors(
                glow1 = Color(0xFF5E9270).copy(alpha = 0.8f),
                glow2 = Color(0xFF89B894),
                glow2Alpha = 0.35f,
                modeIdle = Color(0xFFEDEDED).copy(alpha = 0.05f),
                modeIdleIcon = Color(0xFF9DA39F),
                modeOn = Color(0xFF232A25),
                modeOnIcon = Color(0xFFEDEDED),
                modeOnRing = WntBrand.green.copy(alpha = 0.22f),
                round = Color(0xFF232A25),
                roundIcon = Color(0xFFEDEDED),
                roundRing = Color(0xFFEDEDED).copy(alpha = 0.08f),
                roundShadow = false,
                bar = Color(0xFFEDEDED),
                dot = Color(0xFF4A4F4C),
                sub = Color(0xFF9DA39F),
                grab = Color(0xFFEDEDED).copy(alpha = 0.22f),
            )
        } else {
            RecorderColors(
                glow1 = Color(0xFF527F61),
                glow2 = Color(0xFF3C6A4C),
                glow2Alpha = 0.5f,
                modeIdle = Color.White.copy(alpha = 0.5f),
                modeIdleIcon = c.text2,
                modeOn = Color.White,
                modeOnIcon = c.text1,
                modeOnRing = Color.Transparent,
                round = Color.White,
                roundIcon = c.text1,
                roundRing = Color.Transparent,
                roundShadow = true,
                bar = WntBrand.ink,
                dot = Color(0xFFA3A3A3),
                sub = c.text2,
                grab = c.text1.copy(alpha = 0.18f),
            )
        }
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/** Three keyframes at 0%, 50% and 100%, eased per segment the way CSS keyframes are. */
private fun keyframes(p: Float, a: Float, b: Float, c: Float): Float =
    if (p < 0.5f) lerp(a, b, WntEaseAmbient.transform(p * 2f)) else lerp(b, c, WntEaseAmbient.transform((p - 0.5f) * 2f))

/**
 * A soft blob: a radial falloff shaped like a rounded square under a gaussian blur of [blur].
 * Slightly oval, so its turning shows.
 */
private fun DrawScope.glowBlob(center: Offset, width: Float, blur: Float, color: Color, alpha: Float, scale: Float, rotation: Float) {
    val r = width / 2f
    val total = r + blur * 2.2f
    val a = color.alpha * alpha.coerceIn(0f, 1f)
    val brush = Brush.radialGradient(
        0f to color.copy(alpha = a),
        ((r - blur * 1.5f) / total).coerceAtLeast(0.01f) to color.copy(alpha = a * 0.97f),
        (r / total) to color.copy(alpha = a * 0.5f),
        ((r + blur) / total) to color.copy(alpha = a * 0.16f),
        1f to color.copy(alpha = 0f),
        center = center,
        radius = total,
    )
    withTransform({
        rotate(rotation, center)
        scale(scale * 1.06f, scale * 0.95f, center)
    }) {
        drawCircle(brush, total, center)
    }
}

/**
 * The green cloud behind the recorder's mark. At rest it breathes on two slow loops that never
 * line up; while recording it sways and swells with [level], the mic amplitude (0..1).
 */
@Composable
internal fun RecorderGlow(
    live: Boolean,
    level: Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val rc = recorderColors()
    val transition = rememberInfiniteTransition(label = "glow")
    val breathe = transition.animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Reverse), label = "breathe")
    val wander = transition.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "wander")
    val smooth = animateFloatAsState(
        targetValue = if (live) level.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 160f),
        label = "glow-level",
    )
    val mix = animateFloatAsState(if (live) 1f else 0f, tween(700, easing = WntEaseAmbient), label = "glow-live")
    // A continuous clock for the live sway (a looping animation would jump when it wraps).
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(live) {
        if (!live) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                clock.floatValue += (now - last) / 1_000_000_000f
                last = now
            }
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val w1 = min(184.dp.toPx(), size.width * 0.54f)
            val w2 = min(112.dp.toPx(), size.width * 0.34f)
            val b = breathe.value
            val wd = wander.value
            val t = clock.floatValue
            val lv = smooth.value
            val m = mix.value

            val x1 = lerp(keyframes(b, -0.04f, 0.03f, -0.02f), sin(t * 1.3f) * 0.04f, m)
            val y1 = lerp(keyframes(b, -0.03f, 0.02f, 0.04f), cos(t * 1.1f) * 0.04f, m)
            val s1 = lerp(keyframes(b, 0.94f, 1.06f, 0.97f), 0.88f + lv * 0.24f, m)
            val r1 = lerp(keyframes(b, 0f, 18f, -10f), 0f, m)

            val x2 = lerp(keyframes(wd, -0.22f, 0.16f, 0.10f), cos(t * 1.7f) * 0.14f, m)
            val y2 = lerp(keyframes(wd, 0.12f, -0.14f, 0.18f), sin(t * 1.4f) * 0.10f, m)
            val s2 = lerp(keyframes(wd, 0.9f, 1.12f, 0.94f), 0.75f + lv * 0.45f, m)
            val a2 = lerp(rc.glow2Alpha, 0.25f + lv * 0.35f, m)

            glowBlob(Offset(cx + x1 * w1, cy + y1 * w1), w1, 28.dp.toPx(), rc.glow1, 1f, s1, r1)
            glowBlob(Offset(cx + x2 * w2, cy + y2 * w2), w2, 20.dp.toPx(), rc.glow2, a2, s2, 0f)
        }
        content()
    }
}

/** What the recorder can add besides a voice note. */
internal enum class RecorderMode(@DrawableRes val icon: Int, val label: String, val shortLabel: String) {
    VOICE(R.drawable.ic_lines, "Voice note", "Voice"),
    NOTE(R.drawable.ic_pen_line, "Write a note", "Write"),
    FILES(R.drawable.ic_image_line, "Photos and files", "Photos"),
    LINK(R.drawable.ic_link_line, "Paste the copied link", "Link"),
}

/**
 * Four frosted buttons with one solid pill that moves between them like a drop of liquid: it
 * stretches toward the next mode, and a bead trails behind and melts back in.
 */
@Composable
internal fun ModeSwitch(
    selected: RecorderMode,
    onSelect: (RecorderMode) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val rc = recorderColors()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val itemW = 64.dp
    val itemH = 48.dp
    val gap = 8.dp
    val stepPx = with(density) { (itemW + gap).toPx() }
    val itemPx = with(density) { itemW.toPx() }
    val from = selected.ordinal * stepPx
    val edges = rememberLiquidEdges(from, from + itemPx)
    val goo = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(width = itemW * 4 + gap * 3, height = itemH)) {
        Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            repeat(RecorderMode.entries.size) {
                Box(Modifier.size(itemW, itemH).clip(WntShapes.pill).background(rc.modeIdle))
            }
        }
        GooeyCanvas(Modifier.matchParentSize(), blur = 6.dp, bleed = 18.dp) {
            val s = edges.start.value
            val e = edges.end.value
            val h = size.height
            drawRoundRect(rc.modeOn, Offset(s, 0f), Size(max(e - s, h), h), CornerRadius(h / 2f))
            // Without the goo filter the bead would show as a separate dot, so it only exists with it.
            if (goo) drawCircle(rc.modeOn, h * 0.3f, Offset(edges.drop.value, h / 2f))
        }
        if (rc.modeOnRing.alpha > 0f) {
            Canvas(Modifier.matchParentSize()) {
                val s = edges.start.value
                val e = edges.end.value
                val stroke = 1.dp.toPx()
                drawRoundRect(
                    rc.modeOnRing,
                    topLeft = Offset(s + stroke / 2f, stroke / 2f),
                    size = Size(max(e - s, size.height) - stroke, size.height - stroke),
                    cornerRadius = CornerRadius((size.height - stroke) / 2f),
                    style = Stroke(stroke),
                )
            }
        }
        Row(Modifier.matchParentSize().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            RecorderMode.entries.forEach { mode ->
                val on = mode == selected
                val tint by animateColorAsState(if (on) rc.modeOnIcon else rc.modeIdleIcon, tween(200), label = "mode-tint")
                Box(
                    Modifier
                        .size(itemW, itemH)
                        .clip(WntShapes.pill)
                        .selectable(
                            selected = on,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = enabled,
                            role = Role.Tab,
                        ) {
                            if (!on) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(mode)
                        }
                        .semantics { contentDescription = mode.label },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(mode.icon), contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
    // A word under each icon, so the four modes don't have to be guessed.
    Row(Modifier.padding(top = 6.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(gap)) {
        RecorderMode.entries.forEach { mode ->
            Text(
                mode.shortLabel,
                style = WntType.meta,
                color = if (mode == selected) Wnt.colors.text1 else rc.sub,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.width(itemW),
            )
        }
    }
    }
}

/**
 * Live level bars, 2dp wide with a 3dp gap. The newest level sits where the bars meet the
 * dotted remainder; older ones scroll off to the left.
 */
@Composable
internal fun LiveWave(levels: List<Float>, modifier: Modifier = Modifier, height: Dp = 40.dp, barShare: Float = 2f / 3f) {
    val rc = recorderColors()
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .clearAndSetSemantics { contentDescription = "Sound level" },
    ) {
        val bar = 2.dp.toPx()
        val gap = 3.dp.toPx()
        val step = bar + gap
        val slots = max(1, ((size.width + gap) / step).toInt())
        val barSlots = (slots * barShare).toInt()
        val left = (size.width - (slots * step - gap)) / 2f
        val cy = size.height / 2f
        val minH = 4.dp.toPx()
        val maxH = size.height * 0.85f
        for (i in 0 until slots) {
            val x = left + i * step + bar / 2f
            val li = levels.size - barSlots + i
            if (i < barSlots && li >= 0) {
                val h = minH + (maxH - minH) * levels[li].coerceIn(0f, 1f)
                drawLine(rc.bar, Offset(x, cy - h / 2f), Offset(x, cy + h / 2f), strokeWidth = bar, cap = StrokeCap.Round)
            } else {
                drawCircle(rc.dot, bar / 2f, Offset(x, cy))
            }
        }
    }
}

/** "0:02:32", the hour part dimmed. */
@Composable
internal fun RecorderTimer(ms: Long, modifier: Modifier = Modifier) {
    val c = Wnt.colors
    val seconds = ms / 1000
    val text = remember(seconds, c.text3) {
        buildAnnotatedString {
            withStyle(SpanStyle(color = c.text3)) { append("0:") }
            append(Formatters.timer(ms))
        }
    }
    Text(
        text,
        style = WntType.timer,
        color = c.text1,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = "Recorded ${Formatters.duration(ms)}" },
    )
}

/** The solid action pill (ink in light, green in dark): stop, play, record. */
@Composable
internal fun ActionPill(
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    width: Dp = 72.dp,
    height: Dp = 52.dp,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val c = Wnt.colors
    Box(
        modifier
            .pressable(enabled = enabled, pressedScale = 0.92f, role = Role.Button, onClick = onClick)
            .size(width, height)
            .clip(WntShapes.pill)
            .background(c.accent)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
internal fun StopMark(size: Dp = 16.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(Wnt.colors.accentFg))
}

/** The round white button beside the recorder's main action (settings, delete). */
@Composable
internal fun SheetRoundButton(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val rc = recorderColors()
    val shadow = Color.Black.copy(alpha = 0.10f)
    Box(
        modifier
            .pressable(enabled = enabled, pressedScale = 0.92f, role = Role.Button, onClick = onClick)
            .size(52.dp)
            .then(if (rc.roundShadow) Modifier.shadow(6.dp, CircleShape, ambientColor = shadow, spotColor = shadow) else Modifier)
            .clip(CircleShape)
            .background(rc.round)
            .then(if (rc.roundRing.alpha > 0f) Modifier.border(1.dp, rc.roundRing, CircleShape) else Modifier)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = rc.roundIcon, modifier = Modifier.size(22.dp))
    }
}

/** The small mono line under recordings: where the words come from. */
@Composable
internal fun QuietLine(text: String, modifier: Modifier = Modifier, center: Boolean = false) {
    Text(
        text,
        style = WntType.mono,
        color = Wnt.colors.text3,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth(),
    )
}
