package com.willneedthis.app.presentation.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.willneedthis.app.R
import com.willneedthis.app.presentation.theme.Wnt
import com.willneedthis.app.presentation.theme.WntShapes
import com.willneedthis.app.presentation.theme.WntType

/** Strong ease-out used for every timed motion in the app. */
val WntEaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/**
 * Press feedback for cards and buttons: scales to [pressedScale] on press-in, settles back
 * on release. Long-press fires a haptic, since it opens a menu.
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
        animationSpec = tween(durationMillis = if (pressed) 100 else 160, easing = WntEaseOut),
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

@Composable
fun WntCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    highlighted: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Wnt.colors
    val base = modifier
        .clip(WntShapes.card)
        .background(c.surface)
        .border(1.dp, if (highlighted) c.accentBorder else c.border, WntShapes.card)
    val clickable = if (onClick != null) Modifier.pressable(pressedScale = 0.985f, onLongClick = onLongClick, onClick = onClick) else Modifier
    Column(modifier = clickable.then(base).padding(contentPadding), content = content)
}

/** Inner surface (surface-2) for transcripts, key fields and grouped rows. */
@Composable
fun InnerSurface(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Wnt.colors
    Column(
        modifier = modifier
            .clip(WntShapes.inner)
            .background(c.surface2)
            .border(1.dp, c.border, WntShapes.inner)
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Wnt.colors.text3,
    trailing: String? = null,
    onTrailing: (() -> Unit)? = null,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = WntType.sectionLabel, color = color, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Text(
                trailing,
                style = WntType.buttonSmall,
                color = Wnt.colors.accent,
                modifier = Modifier
                    .clip(WntShapes.pill)
                    .then(if (onTrailing != null) Modifier.pressable(onClick = onTrailing) else Modifier)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }
    }
}

enum class PillStyle { Neutral, Outline, Accent, AccentSolid, Success, Inverse, Dashed }

@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    style: PillStyle = PillStyle.Neutral,
    textStyle: TextStyle = WntType.meta,
    height: Dp = 30.dp,
    onClick: (() -> Unit)? = null,
    contentDescription: String? = null,
) {
    val c = Wnt.colors
    val (bg, fg, border) = when (style) {
        PillStyle.Neutral -> Triple(c.surface2, c.text2, Color.Transparent)
        PillStyle.Outline -> Triple(Color.Transparent, c.text1, c.borderStrong)
        PillStyle.Accent -> Triple(c.accentSurface, c.accent, c.accentBorder)
        PillStyle.AccentSolid -> Triple(c.accent, c.accentFg, Color.Transparent)
        PillStyle.Success -> Triple(c.successSurface, c.success, Color.Transparent)
        PillStyle.Inverse -> Triple(c.text1, c.bg, Color.Transparent)
        PillStyle.Dashed -> Triple(Color.Transparent, c.text3, c.borderStrong)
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
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = contentDescription, tint = fg, modifier = Modifier.size(15.dp))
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

/** Filter chip: selected is the inverse pill (as in the Vault mockups). */
@Composable
fun FilterPill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Wnt.colors
    Box(
        modifier = modifier
            .pressable(role = Role.Tab, onClick = onClick)
            .height(36.dp)
            .clip(WntShapes.pill)
            .background(if (selected) c.text1 else Color.Transparent)
            .border(1.dp, if (selected) Color.Transparent else c.borderStrong, WntShapes.pill)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = WntType.chip, color = if (selected) c.bg else c.text2)
    }
}

/** Quoted note or intent, with the accent rule on the left. */
@Composable
fun IntentBox(text: String, modifier: Modifier = Modifier, maxLines: Int = 3, content: (@Composable () -> Unit)? = null) {
    val c = Wnt.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(WntShapes.intent)
            .background(c.surface2)
            .drawBehind { drawRect(c.accent, size = Size(3.dp.toPx(), size.height)) }
            .padding(start = 15.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
    ) {
        if (content != null) {
            content()
        } else {
            Text("“$text”", style = WntType.intent, color = c.text1, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun IconCircleButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    tint: Color = Wnt.colors.text2,
    background: Color = Wnt.colors.surface,
    bordered: Boolean = true,
) {
    val c = Wnt.colors
    Box(
        modifier = modifier
            .pressable(onClick = onClick)
            .size(size)
            .clip(CircleShape)
            .background(background)
            .then(if (bordered) Modifier.border(1.dp, c.border, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = contentDescription, tint = tint, modifier = Modifier.size(size * 0.5f))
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
    height: Dp = 50.dp,
) {
    val c = Wnt.colors
    Row(
        modifier = modifier
            .pressable(enabled = enabled && !loading, onClick = onClick)
            .height(height)
            .clip(WntShapes.pill)
            .background(if (enabled) c.accent else c.surface3)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(color = c.accentFg, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        } else {
            if (icon != null) {
                Icon(painterResource(icon), contentDescription = null, tint = c.accentFg, modifier = Modifier.size(19.dp))
                Box(Modifier.width(8.dp))
            }
            Text(text, style = WntType.button, color = if (enabled) c.accentFg else c.text3, maxLines = 1)
        }
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    height: Dp = 50.dp,
    textColor: Color = Wnt.colors.text1,
) {
    val c = Wnt.colors
    Row(
        modifier = modifier
            .pressable(enabled = enabled && !loading, onClick = onClick)
            .height(height)
            .clip(WntShapes.pill)
            .background(c.surface)
            .border(1.dp, c.borderStrong, WntShapes.pill)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(color = c.text2, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
        } else {
            if (icon != null) {
                Icon(painterResource(icon), contentDescription = null, tint = if (enabled) textColor else c.text3, modifier = Modifier.size(18.dp))
                Box(Modifier.width(8.dp))
            }
            Text(text, style = if (height < 44.dp) WntType.buttonSmall else WntType.button, color = if (enabled) textColor else c.text3, maxLines = 1)
        }
    }
}

@Composable
fun WntSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Wnt.colors
    val haptics = LocalHapticFeedback.current
    Switch(
        checked = checked,
        onCheckedChange = {
            haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            onCheckedChange(it)
        },
        enabled = enabled,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = c.accent,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = if (c.isDark) c.text2 else Color.White,
            uncheckedTrackColor = c.surface3,
            uncheckedBorderColor = Color.Transparent,
        ),
    )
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
            .heightIn(min = 48.dp)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = WntType.body, color = c.text2, maxLines = 1, modifier = Modifier.padding(end = 12.dp))
        // The value takes what's left, sits flush right and ellipsizes when it can't fit.
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (value != null) {
                Text(value, style = valueStyle, color = c.text1, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
            }
        }
        trailing?.invoke(this)
        if (onClick != null && trailing == null) {
            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = c.text3, modifier = Modifier.padding(start = 6.dp).size(18.dp))
        }
    }
}

/** List-row press feedback: a background highlight, no scale. */
fun Modifier.rowClickable(onClick: () -> Unit, onLongClick: (() -> Unit)? = null): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val c = Wnt.colors
    this
        .background(if (pressed) c.surface2 else Color.Transparent)
        .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick, onLongClick = onLongClick)
}

@Composable
fun SpinnerLine(text: String, modifier: Modifier = Modifier, color: Color = Wnt.colors.text2) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CircularProgressIndicator(color = Wnt.colors.accent, strokeWidth = 1.75.dp, modifier = Modifier.size(13.dp))
        Text(text, style = WntType.meta, color = color)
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
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(c.accentSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = c.accent, modifier = Modifier.size(30.dp))
        }
        Text(title, style = WntType.title, color = c.text1, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(body, style = WntType.bodySmall, color = c.text2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            PrimaryButton(actionLabel, onAction, modifier = Modifier.padding(top = 8.dp), height = 46.dp)
        }
        if (secondaryLabel != null && onSecondary != null) {
            SecondaryButton(secondaryLabel, onSecondary, height = 42.dp)
        }
    }
}

/** Inline, specific error with an optional retry. */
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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(WntShapes.inner)
            .background(if (accent) c.accentSurface else c.surface2)
            .border(1.dp, if (accent) c.accentBorder else c.border, WntShapes.inner)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = if (accent) c.accent else c.text2, modifier = Modifier.size(18.dp))
        Text(text, style = WntType.bodySmall, color = c.text1, modifier = Modifier.weight(1f))
        if (actionLabel != null && onAction != null) {
            Text(
                actionLabel,
                style = WntType.buttonSmall,
                color = c.accent,
                modifier = Modifier.clip(WntShapes.pill).pressable(onClick = onAction).padding(horizontal = 6.dp, vertical = 6.dp),
            )
        }
    }
}
