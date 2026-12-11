package com.willneedthis.app.presentation.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.willneedthis.app.R
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntBrand
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType
import kotlin.math.abs
import kotlin.math.sin

/** Strong ease-out used for every timed motion in the app. */
val WntEaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/**
 * Press feedback for cards and buttons: dips to [pressedScale] on press, springs back with a
 * little give on release. Long-press fires a haptic, since it opens a menu.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pressable(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    role: Role = Role.Button,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (pressed) tween(110, easing = WntEaseOut) else spring(dampingRatio = 0.48f, stiffness = 520f),
        label = "press",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            role = role,
            onLongClick = onLongClick?.let {
                {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    it()
                }
            },
            onClick = onClick,
        )
}

/** A surface: 32 corners, 16 padding, hairline border. */
@Composable
fun WntCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    highlighted: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    background: Color = Wnt.colors.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Wnt.colors
    val base = modifier
        .clip(WntShapes.card)
        .background(background)
        .border(1.dp, if (highlighted) c.accentBorder else c.border, WntShapes.card)
    val clickable = if (onClick != null) Modifier.pressable(pressedScale = 0.985f, onLongClick = onLongClick, onClick = onClick) else Modifier
    Column(modifier = clickable.then(base).padding(contentPadding), content = content)
}

/** A panel inside a surface: 16 corners, raised fill. */
@Composable
fun InnerSurface(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Wnt.colors
    Column(
        modifier = modifier
            .clip(WntShapes.inner)
            .background(c.surface2)
            .padding(contentPadding),
        content = content,
    )
}

/** What the AI wrote: a lavender panel, optionally with a small label. */
@Composable
fun AiPanel(
    modifier: Modifier = Modifier,
    label: String? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Wnt.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(WntShapes.inner)
            .background(c.ai)
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (label != null) Text(label, style = WntType.meta.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = c.aiLabel)
        content()
    }
}

/** Group label above a section: sentence case, with an optional count and action. */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Wnt.colors.text2,
    count: Int? = null,
    trailing: String? = null,
    @DrawableRes trailingIcon: Int? = null,
    onTrailing: (() -> Unit)? = null,
) {
    val c = Wnt.colors
    Row(modifier = modifier.fillMaxWidth().heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = WntType.sectionLabel, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null) {
            Text(count.toString(), style = WntType.mono, color = c.text3, modifier = Modifier.padding(start = 6.dp))
        }
        Box(Modifier.weight(1f))
        if (trailing != null) {
            Row(
                Modifier
                    .clip(WntShapes.pill)
                    .then(if (onTrailing != null) Modifier.pressable(onClick = onTrailing) else Modifier)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(trailing, style = WntType.buttonSmall.copy(fontSize = WntType.sectionLabel.fontSize), color = c.text1)
                if (trailingIcon != null) {
                    Icon(painterResource(trailingIcon), contentDescription = null, tint = c.text1, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

enum class PillStyle { Neutral, Raised, Outline, Accent, AccentSolid, Success, Inverse, Dashed, Ai, White, Danger }

@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    style: PillStyle = PillStyle.Neutral,
    textStyle: TextStyle = WntType.chip,
    height: Dp = 32.dp,
    onClick: (() -> Unit)? = null,
    contentDescription: String? = null,
) {
    val c = Wnt.colors
    val (bg, fg, border) = when (style) {
        PillStyle.Neutral -> Triple(c.surface2, c.text2, Color.Transparent)
        PillStyle.Raised -> Triple(c.surface2, c.text1, Color.Transparent)
        PillStyle.Outline -> Triple(Color.Transparent, c.text1, c.borderStrong)
        PillStyle.Accent -> Triple(c.brand, c.onBrand, Color.Transparent)
        PillStyle.AccentSolid -> Triple(c.accent, c.accentFg, Color.Transparent)
        PillStyle.Success -> Triple(c.successSurface, c.success, Color.Transparent)
        PillStyle.Inverse -> Triple(c.text1, c.bg, Color.Transparent)
        PillStyle.Dashed -> Triple(Color.Transparent, c.text2, c.borderStrong)
        PillStyle.Ai -> Triple(c.ai, c.onAi, Color.Transparent)
        PillStyle.White -> Triple(Color.White, WntBrand.ink, Color.Transparent)
        PillStyle.Danger -> Triple(c.dangerSurface, c.danger, Color.Transparent)
    }
    Row(
        modifier = modifier
            .then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier)
            .heightIn(min = height)
            .clip(WntShapes.pill)
            .background(bg)
            .then(
                when {
                    style == PillStyle.Dashed -> Modifier.dashedPillBorder(border)
                    border != Color.Transparent -> Modifier.border(1.dp, border, WntShapes.pill)
                    else -> Modifier
                },
            )
            .padding(horizontal = if (height < 30.dp) 10.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = contentDescription, tint = fg, modifier = Modifier.size(16.dp))
        }
        Text(text, style = textStyle, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** "Something could go here" outline: a 1dp dashed stadium. */
private fun Modifier.dashedPillBorder(color: Color): Modifier = drawBehind {
    val stroke = 1.dp.toPx()
    val inset = stroke / 2f
    drawRoundRect(
        color = color,
        topLeft = Offset(inset, inset),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius((size.height - stroke) / 2f),
        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
    )
}

/** Filter chip: the picked one turns brand green. */
@Composable
fun FilterPill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Wnt.colors
    val bg by animateColorAsState(if (selected) c.brand else c.surface2, tween(220, easing = WntEaseOut), label = "chip-bg")
    val fg by animateColorAsState(if (selected) c.onBrand else c.text2, tween(220, easing = WntEaseOut), label = "chip-fg")
    Box(
        modifier = modifier
            .pressable(role = Role.Tab, onClick = onClick)
            .height(36.dp)
            .clip(WntShapes.pill)
            .background(bg)
            .padding(horizontal = 16.dp)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = WntType.chip, color = fg)
    }
}

/**
 * Text with a highlighter stroke behind each line, the way the mockups mark the person's own
 * words. With [sweep] the marker draws itself in, left to right, line by line.
 */
@Composable
fun HighlightedText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle = WntType.intent,
    maxLines: Int = Int.MAX_VALUE,
    sweep: Boolean = false,
) {
    val c = Wnt.colors
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val progress = remember { Animatable(if (sweep) 0f else 1f) }
    LaunchedEffect(sweep) {
        if (sweep) progress.animateTo(1f, tween(720, delayMillis = 120, easing = WntEaseOutSoft))
    }
    Text(
        text,
        style = style,
        color = c.onHighlight,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layout = it },
        modifier = modifier.drawBehind {
            val l = layout ?: return@drawBehind
            val padH = 3.dp.toPx()
            val radius = CornerRadius(4.dp.toPx())
            var total = 0f
            for (i in 0 until l.lineCount) total += (l.getLineRight(i) - l.getLineLeft(i)).coerceAtLeast(0f)
            var budget = total * progress.value
            for (i in 0 until l.lineCount) {
                val left = l.getLineLeft(i)
                val width = (l.getLineRight(i) - left).coerceAtLeast(0f)
                if (width <= 0f || budget <= 0f) continue
                val shown = minOf(width, budget)
                budget -= shown
                val top = l.getLineTop(i)
                val h = l.getLineBottom(i) - top
                drawRoundRect(
                    color = c.highlight,
                    topLeft = Offset(left - padH, top + h * 0.1f),
                    size = Size(shown + padH * 2, h * 0.82f),
                    cornerRadius = radius,
                )
            }
        },
    )
}

@Composable
fun HighlightedText(text: String, modifier: Modifier = Modifier, style: TextStyle = WntType.intent, maxLines: Int = Int.MAX_VALUE, sweep: Boolean = false) =
    HighlightedText(AnnotatedString(text), modifier, style, maxLines, sweep)

/**
 * A quote on a card. The person's own words get the highlighter; anything the AI wrote sits in
 * a lavender panel instead.
 */
@Composable
fun IntentBox(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = 3,
    own: Boolean = true,
    content: (@Composable () -> Unit)? = null,
) {
    val c = Wnt.colors
    when {
        content != null -> Box(modifier.fillMaxWidth()) { content() }
        own -> HighlightedText(text, modifier = modifier, maxLines = maxLines)
        else -> AiPanel(modifier) {
            Text(text, style = WntType.intent, color = c.onAi, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun IconCircleButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    tint: Color = Wnt.colors.text1,
    background: Color = Wnt.colors.surface,
    bordered: Boolean = true,
) {
    val c = Wnt.colors
    Box(
        modifier = modifier
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
                role = Role.Button
            }
            .pressable(onClick = onClick, pressedScale = 0.92f)
            .size(size)
            .clip(CircleShape)
            .background(background)
            .then(if (bordered) Modifier.border(1.dp, c.borderStrong, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(if (size >= 44.dp) 20.dp else size * 0.48f))
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    height: Dp = 52.dp,
    background: Color = Wnt.colors.accent,
    contentColor: Color = Wnt.colors.accentFg,
) {
    val c = Wnt.colors
    val bg by animateColorAsState(if (enabled || loading) background else c.surface2, tween(200), label = "primary-bg")
    Row(
        modifier = modifier
            .pressable(enabled = enabled && !loading, onClick = onClick)
            .height(height)
            .clip(WntShapes.pill)
            .background(bg)
            .padding(horizontal = if (height < 44.dp) 16.dp else 24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            GooeyDots(color = contentColor, dot = 5.dp)
        } else {
            if (icon != null) {
                Icon(painterResource(icon), contentDescription = null, tint = if (enabled) contentColor else c.text3, modifier = Modifier.size(18.dp))
                Box(Modifier.width(8.dp))
            }
            Text(
                text,
                style = if (height < 44.dp) WntType.buttonSmall else WntType.button,
                color = if (enabled) contentColor else c.text3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Raised (grey) button for the second choice. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    height: Dp = 52.dp,
    textColor: Color = Wnt.colors.text1,
) {
    val c = Wnt.colors
    Row(
        modifier = modifier
            .pressable(enabled = enabled && !loading, onClick = onClick)
            .height(height)
            .clip(WntShapes.pill)
            .background(c.surface2)
            .padding(horizontal = if (height < 44.dp) 16.dp else 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            GooeyDots(color = c.text2, dot = 5.dp)
        } else {
            if (icon != null) {
                Icon(painterResource(icon), contentDescription = null, tint = if (enabled) textColor else c.text3, modifier = Modifier.size(18.dp))
                Box(Modifier.width(8.dp))
            }
            Text(
                text,
                style = if (height < 44.dp) WntType.buttonSmall else WntType.button,
                color = if (enabled) textColor else c.text3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The switch from the mockups, with a liquid thumb: on the way across its leading edge runs
 * ahead and the trailing edge catches up, so it stretches like a drop and settles round.
 */
@Composable
fun WntSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, label: String? = null) {
    val c = Wnt.colors
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val trackW = 52.dp
    val thumb = 24.dp
    val pad = 4.dp
    val offX = with(density) { pad.toPx() }
    val onX = with(density) { (trackW - pad - thumb).toPx() }
    val thumbPx = with(density) { thumb.toPx() }
    val grow = with(density) { if (pressed) 5.dp.toPx() else 0f }
    val edges = rememberLiquidEdges(
        targetStart = if (checked) onX - (if (pressed) grow else 0f) else offX,
        targetEnd = (if (checked) onX else offX) + thumbPx + (if (!checked) grow else 0f),
    )
    val trackOn = if (c.isDark) c.brand else WntBrand.deep
    val thumbOn = if (c.isDark) WntBrand.ink else c.brand
    val track by animateColorAsState(if (checked) trackOn else c.surface2, tween(240, easing = WntEaseOut), label = "sw-track")
    val knob by animateColorAsState(if (checked) thumbOn else c.text3, tween(240, easing = WntEaseOut), label = "sw-thumb")
    Canvas(
        modifier
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
            .minimumInteractiveComponentSize()
            .size(width = trackW, height = 32.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = {
                    haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                    onCheckedChange(it)
                },
            ),
    ) {
        val h = size.height
        drawRoundRect(track, cornerRadius = CornerRadius(h / 2f))
        if (!checked) {
            val s = 1.dp.toPx()
            drawRoundRect(c.borderStrong, topLeft = Offset(s / 2, s / 2), size = Size(size.width - s, h - s), cornerRadius = CornerRadius(h / 2f), style = Stroke(s))
        }
        val start = edges.start.value
        val end = edges.end.value
        val stretch = ((end - start) - thumbPx).coerceAtLeast(0f) / thumbPx
        // Stretching thins it a touch, like a drop being pulled.
        val tH = thumbPx * (1f - 0.16f * stretch.coerceAtMost(1f))
        drawRoundRect(knob, topLeft = Offset(start, (h - tH) / 2f), size = Size(end - start, tH), cornerRadius = CornerRadius(tH / 2f))
    }
}

/**
 * Segmented choice with a gooey selection: the green blob slides between options, stretching,
 * and a trailing drop melts back into it when it arrives.
 */
@Composable
fun <T> LiquidSegmented(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
) {
    val c = Wnt.colors
    val haptics = LocalHapticFeedback.current
    var width by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val pad = with(density) { 4.dp.toPx() }
    val index = options.indexOf(selected).coerceAtLeast(0)
    val cell = if (width > 0) (width - pad * 2) / options.size else 0f
    val edges = rememberLiquidEdges(pad + cell * index, pad + cell * (index + 1))
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(WntShapes.pill)
            .background(c.surface2)
            .onSizeChanged { width = it.width },
    ) {
        if (width > 0) {
            GooeyCanvas(Modifier.matchParentSize(), blur = 6.dp, bleed = 12.dp) {
                val top = pad
                val h = size.height - pad * 2
                val s = edges.start.value
                val e = edges.end.value
                drawRoundRect(c.brand, topLeft = Offset(s, top), size = Size(e - s, h), cornerRadius = CornerRadius(h / 2f))
                // The drop lags behind and gets pulled back in.
                val d = edges.drop.value
                val gap = abs(d - (s + e) / 2f)
                if (gap > 1f) drawCircle(c.brand, radius = h * 0.32f, center = Offset(d, top + h / 2f))
            }
        }
        Row(Modifier.matchParentSize().padding(4.dp)) {
            options.forEachIndexed { i, option ->
                val isSelected = i == index
                val fg by animateColorAsState(if (isSelected) c.onBrand else c.text2, tween(200), label = "seg-fg")
                Box(
                    Modifier
                        .weight(1f)
                        .height(height - 8.dp)
                        .clip(WntShapes.pill)
                        .pressable(role = Role.RadioButton, onClick = {
                            if (!isSelected) {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelect(option)
                            }
                        })
                        .semantics { this.selected = isSelected },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label(option), style = WntType.buttonSmall, color = fg, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun WntDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Wnt.colors.border))
}

/** A tappable settings-style row: label left, value and chevron right. Rows highlight, never scale. */
@Composable
fun ValueRow(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = WntType.bodyStrong,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val c = Wnt.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(WntShapes.inner)
            .then(if (onClick != null) Modifier.rowClickable(onClick) else Modifier)
            .heightIn(min = 52.dp)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isTextCrowded()) {
            // Narrow screen / large text: label above value, so neither gets cut off.
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(label, style = WntType.bodySmall, color = c.text2)
                if (value != null) Text(value, style = valueStyle, color = c.text1, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Text(label, style = WntType.body, color = c.text2, maxLines = 1, modifier = Modifier.padding(end = 12.dp))
            // The value takes what's left, sits flush right and ellipsizes when it can't fit.
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (value != null) {
                    Text(value, style = valueStyle, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
                }
            }
        }
        trailing?.invoke(this)
        if (onClick != null && trailing == null) {
            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = c.text3, modifier = Modifier.padding(start = 6.dp).size(18.dp))
        }
    }
}

/** List-row press feedback: a background highlight, no scale. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.rowClickable(onClick: () -> Unit, onLongClick: (() -> Unit)? = null): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val c = Wnt.colors
    val bg by animateColorAsState(if (pressed) c.surface2 else Color.Transparent, tween(if (pressed) 60 else 220), label = "row-press")
    this
        .background(bg)
        .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick, onLongClick = onLongClick)
}

/** A line of status with the gooey loader in front of it. */
@Composable
fun SpinnerLine(text: String, modifier: Modifier = Modifier, color: Color = Wnt.colors.text2) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GooeyDots(color = Wnt.colors.text1, dot = 4.dp)
        Text(text, style = WntType.meta, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun EmptyState(
    @DrawableRes icon: Int,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    val c = Wnt.colors
    // Tighter on small screens / large text so the message and its button fit above the navbar.
    val crowded = isTextCrowded()
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = if (crowded) 8.dp else 24.dp, vertical = if (crowded) 12.dp else 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (crowded) 8.dp else 12.dp),
    ) {
        Box(
            Modifier.size(if (crowded) 48.dp else 64.dp).clip(CircleShape).background(c.accentSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = c.accent, modifier = Modifier.size(28.dp))
        }
        Text(title, style = WntType.title, color = c.text1, textAlign = TextAlign.Center)
        Text(body, style = WntType.bodySmall, color = c.text2, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            PrimaryButton(actionLabel, onAction, modifier = Modifier.padding(top = 8.dp), height = 48.dp)
        }
        if (secondaryLabel != null && onSecondary != null) {
            SecondaryButton(secondaryLabel, onSecondary, height = 44.dp)
        }
    }
}

/** Inline, specific notice with an optional action. Errors (the error icon) turn red. */
@Composable
fun InlineNotice(
    text: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = R.drawable.ic_info,
    accent: Boolean = true,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = Wnt.colors
    val danger = icon == R.drawable.ic_error
    val bg = when {
        danger -> c.dangerSurface
        accent -> c.accentSurface
        else -> c.surface2
    }
    val tint = when {
        danger -> c.danger
        accent -> c.accent
        else -> c.text2
    }
    val action: (@Composable () -> Unit)? = if (actionLabel != null && onAction != null) {
        {
            Text(
                actionLabel,
                style = WntType.buttonSmall,
                color = if (danger) c.danger else c.text1,
                maxLines = 1,
                modifier = Modifier
                    .clip(WntShapes.pill)
                    .pressable(onClick = onAction)
                    .heightIn(min = 48.dp)
                    .wrapContentHeight(Alignment.CenterVertically)
                    .padding(horizontal = 10.dp),
            )
        }
    } else {
        null
    }
    val container = modifier
        .fillMaxWidth()
        .clip(WntShapes.inner)
        .background(bg)
    if (isTextCrowded()) {
        // Narrow screen / large text: the action moves under the text instead of squeezing it.
        Column(container.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.padding(top = 2.dp).size(18.dp))
                Text(text, style = WntType.bodySmall, color = c.text1, modifier = Modifier.weight(1f).padding(end = 8.dp, bottom = if (action == null) 8.dp else 0.dp))
            }
            if (action != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { action() }
        }
    } else {
        Row(
            modifier = container.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(text, style = WntType.bodySmall, color = c.text1, modifier = Modifier.weight(1f))
            action?.invoke()
        }
    }
}

/**
 * The app's mark (logo A): five voice bars whose bottoms cut a bookmark notch, on a round
 * green badge. With [speaking] the bars move a little, like a level meter.
 */
@Composable
fun LogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    background: Color = WntBrand.green,
    bars: Color = WntBrand.ink,
    speaking: Boolean = false,
) {
    // The bars only animate while speaking; otherwise no clock runs at all.
    if (speaking) {
        val phase = androidx.compose.animation.core.rememberInfiniteTransition(label = "mark").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(tween(1400, easing = androidx.compose.animation.core.LinearEasing)),
            label = "mark-phase",
        )
        LogoCanvas(modifier, size, background, bars) { phase.value }
    } else {
        LogoCanvas(modifier, size, background, bars) { -1f }
    }
}

@Composable
private fun LogoCanvas(modifier: Modifier, size: Dp, background: Color, bars: Color, phase: () -> Float) {
    Canvas(modifier.size(size).clip(CircleShape).background(background)) {
        drawLogoBars(bars, glyphHeight = this.size.height * 0.48f, phase = phase())
    }
}

/** Bar geometry of logo A in its 108-unit artboard: centre x, top and bottom of each bar. */
private val LOGO_BARS = arrayOf(
    floatArrayOf(31f, 25f, 86f),
    floatArrayOf(41.5f, 20f, 78f),
    floatArrayOf(52f, 23f, 67f),
    floatArrayOf(62.5f, 20f, 78f),
    floatArrayOf(73f, 25f, 86f),
)

/** Draws logo A centred, [glyphHeight] tall. [phase] >= 0 animates the bars. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLogoBars(color: Color, glyphHeight: Float, phase: Float = -1f) {
    val unit = glyphHeight / 66f
    val cx = size.width / 2f
    val cy = size.height / 2f
    val barW = 7f * unit
    LOGO_BARS.forEachIndexed { i, (x, top, bottom) ->
        var t = top
        if (phase >= 0f) {
            // Tops bob gently, out of step with each other.
            t += (sin((phase * 2f * Math.PI + i * 1.3).toFloat()) * 0.5f + 0.5f) * 9f
        }
        val px = cx + (x - 52f) * unit
        val y0 = cy + (t + barW / unit / 2f - 53f) * unit
        val y1 = cy + (bottom - barW / unit / 2f - 53f) * unit
        drawLine(color, Offset(px, y0), Offset(px, y1), strokeWidth = barW, cap = StrokeCap.Round)
    }
}

/**
 * True when the screen is narrow for its text size: a small phone, a large font scale, or both.
 * Layouts use it to drop secondary labels so primary text isn't cut off.
 */
@Composable
fun isTextCrowded(): Boolean {
    val width = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    return width / fontScale < 330f
}
