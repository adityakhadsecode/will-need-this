package com.willneedthis.app.presentation.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Shader
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/** The redesign's single easing for timed motion: quick out, long settle. */
val WntEaseOutSoft = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** Slow, even in-out for ambient loops (the recorder glow, folder smoke). */
val WntEaseAmbient = CubicBezierEasing(0.45f, 0f, 0.55f, 1f)

// ---------------------------------------------------------------------------------------------
// Overscroll: lists stretch and rubber-band at their ends, then spring back with a small settle.
// ---------------------------------------------------------------------------------------------

class WntOverscrollFactory(private val density: Density) : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = StretchOverscrollEffect(density)
    override fun equals(other: Any?): Boolean = other is WntOverscrollFactory && other.density == density
    override fun hashCode(): Int = density.hashCode()
}

private class StretchOverscrollEffect(density: Density) : OverscrollEffect {
    private val maxPx = with(density) { 180.dp.toPx() }

    /** Displacement along the scroll axis, in px. Positive pulls content toward the end. */
    private var offset by mutableFloatStateOf(0f)
    private var vertical = true

    override val isInProgress: Boolean get() = offset != 0f

    override fun applyToScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset {
        val isVertical = abs(delta.y) >= abs(delta.x)
        val d = if (isVertical) delta.y else delta.x
        if (d == 0f) return performScroll(delta)
        vertical = isVertical

        // Dragging back while stretched gives the stretch back first.
        var released = 0f
        if (offset != 0f && sign(d) != sign(offset)) {
            val next = offset + d
            if (next == 0f || sign(next) != sign(offset)) {
                released = -offset
                offset = 0f
            } else {
                released = d
                offset = next
            }
        }
        val remaining = d - released
        val consumed = if (remaining != 0f) performScroll(axis(remaining)) else Offset.Zero
        val consumedAxis = if (isVertical) consumed.y else consumed.x
        val leftover = remaining - consumedAxis
        if (source == NestedScrollSource.UserInput && abs(leftover) > 0.5f) {
            // Rubber band: the further it's pulled, the harder it gets.
            val resistance = 0.5f * (1f - abs(offset) / maxPx).coerceIn(0f, 1f)
            offset = (offset + leftover * resistance).coerceIn(-maxPx, maxPx)
            return delta
        }
        return axis(released + consumedAxis)
    }

    override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
        val v = if (vertical) velocity.y else velocity.x
        if (offset != 0f) {
            animate(offset, 0f, initialVelocity = v * 0.5f, animationSpec = spring(dampingRatio = 0.74f, stiffness = 280f)) { value, _ ->
                offset = value
            }
            return
        }
        val left = performFling(velocity)
        val lv = if (vertical) left.y else left.x
        if (abs(lv) > 120f) {
            // Hit an end mid-fling: bounce off it.
            val kick = lv.coerceIn(-5200f, 5200f) * 0.32f
            animate(0f, 0f, initialVelocity = kick, animationSpec = spring(dampingRatio = 0.62f, stiffness = 300f)) { value, _ ->
                offset = value.coerceIn(-maxPx * 0.4f, maxPx * 0.4f)
            }
        }
    }

    private fun axis(value: Float): Offset = if (vertical) Offset(0f, value) else Offset(value, 0f)

    override val node: DelegatableNode = object : Modifier.Node(), LayoutModifierNode {
        override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
            val placeable = measurable.measure(constraints)
            return layout(placeable.width, placeable.height) {
                placeable.placeWithLayer(0, 0) {
                    val o = offset
                    if (o == 0f) return@placeWithLayer
                    val extent = (if (vertical) size.height else size.width).coerceAtLeast(1f)
                    // Half the pull moves the content, the rest stretches it from the far edge.
                    val stretch = 1f + (abs(o) / extent) * 0.22f
                    if (vertical) {
                        translationY = o * 0.55f
                        scaleY = stretch
                        transformOrigin = TransformOrigin(0.5f, if (o > 0f) 0f else 1f)
                    } else {
                        translationX = o * 0.55f
                        scaleX = stretch
                        transformOrigin = TransformOrigin(if (o > 0f) 0f else 1f, 0.5f)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Gooey (metaball) drawing: blur, then a hard alpha threshold, so nearby shapes melt together.
// Android 12+; older phones draw the same shapes without the melt.
// ---------------------------------------------------------------------------------------------

@RequiresApi(Build.VERSION_CODES.S)
private fun gooRenderEffect(blurPx: Float, softenPx: Float): RenderEffect {
    val threshold = ColorMatrix(
        floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 24f, -11f * 255f,
        ),
    )
    val blur = android.graphics.RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.DECAL)
    val goo = android.graphics.RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(threshold), blur)
    val out = if (softenPx > 0f) android.graphics.RenderEffect.createBlurEffect(softenPx, softenPx, goo, Shader.TileMode.DECAL) else goo
    return out.asComposeRenderEffect()
}

/**
 * Draws [onDraw] through the goo filter. The canvas bleeds past its bounds by [bleed] so shapes
 * near the edge don't get eaten by the blur; draw in the parent's coordinates as usual.
 * [soften] blurs the result again (for soft goo shadows).
 */
@Composable
fun GooeyCanvas(
    modifier: Modifier = Modifier,
    blur: Dp = 7.dp,
    bleed: Dp = 20.dp,
    soften: Dp = 0.dp,
    onDraw: DrawScope.() -> Unit,
) {
    val density = LocalDensity.current
    val bleedPx = with(density) { bleed.roundToPx() }
    val blurPx = with(density) { blur.toPx() }
    val softenPx = with(density) { soften.toPx() }
    val effect = remember(blurPx, softenPx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) gooRenderEffect(blurPx, softenPx) else null
    }
    Canvas(
        modifier
            .layout { measurable, constraints ->
                val w = constraints.maxWidth
                val h = constraints.maxHeight
                val placeable = measurable.measure(Constraints.fixed(w + 2 * bleedPx, h + 2 * bleedPx))
                layout(w, h) { placeable.place(-bleedPx, -bleedPx) }
            }
            .graphicsLayer {
                renderEffect = effect
                compositingStrategy = CompositingStrategy.Offscreen
            },
    ) {
        // inset, not translate: it also gives onDraw the parent's size rather than the bled one.
        inset(bleedPx.toFloat()) { onDraw() }
    }
}

/** Three dots with a fourth drop that rolls through them, melting into each one. */
@Composable
fun GooeyDots(color: Color, modifier: Modifier = Modifier, dot: Dp = 6.dp) {
    val t by rememberInfiniteTransition(label = "goo-dots").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing)),
        label = "t",
    )
    Box(modifier.size(width = dot * 5, height = dot * 2)) {
        // The blur stays well under the dot radius, or the threshold would erase the dots.
        GooeyCanvas(Modifier.matchParentSize(), blur = dot * 0.3f, bleed = dot) {
            val unit = size.height / 2f // one dot, in px
            val cy = size.height / 2f
            val xs = floatArrayOf(unit, size.width / 2f, size.width - unit)
            xs.forEach { drawCircle(color, unit * 0.5f, Offset(it, cy)) }
            // Ping-pong across with an ease, so it lingers where it merges.
            val p = (1f - cos(t * 2f * PI.toFloat())) / 2f
            val x = xs[0] + (xs[2] - xs[0]) * p
            drawCircle(color, unit * 0.62f, Offset(x, cy + sin(t * 4f * PI.toFloat()) * unit * 0.15f))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Liquid indicator: the leading edge snaps ahead, the trailing edge catches up, so the selection
// stretches like a drop on its way to the next item.
// ---------------------------------------------------------------------------------------------

class LiquidEdges(val start: State<Float>, val end: State<Float>, val drop: State<Float>)

@Composable
fun rememberLiquidEdges(targetStart: Float, targetEnd: Float): LiquidEdges {
    val start = remember { Animatable(targetStart) }
    val end = remember { Animatable(targetEnd) }
    val drop = remember { Animatable((targetStart + targetEnd) / 2f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(targetStart, targetEnd) {
        // First placement (or sizes not known yet): jump there, no slide-in from zero.
        if (first || end.value - start.value <= 0f) {
            first = false
            start.snapTo(targetStart)
            end.snapTo(targetEnd)
            drop.snapTo((targetStart + targetEnd) / 2f)
            return@LaunchedEffect
        }
        val forward = targetStart > start.value
        val fast = spring<Float>(dampingRatio = 0.78f, stiffness = 900f)
        val slow = spring<Float>(dampingRatio = 0.7f, stiffness = 240f)
        launch { start.animateTo(targetStart, if (forward) slow else fast) }
        launch { end.animateTo(targetEnd, if (forward) fast else slow) }
        launch { drop.animateTo((targetStart + targetEnd) / 2f, spring(dampingRatio = 0.62f, stiffness = 110f)) }
    }
    return LiquidEdges(start.asState(), end.asState(), drop.asState())
}

// ---------------------------------------------------------------------------------------------
// Swipe actions on a card or row.
// ---------------------------------------------------------------------------------------------

class SwipeAction(
    @DrawableRes val icon: Int,
    val label: String,
    val background: Color,
    val tint: Color,
    val onTrigger: () -> Unit,
)

/**
 * Swipe right for [start], left for [end]. Past the threshold it ticks and the icon pops;
 * letting go there runs the action and the card springs home.
 */
@Composable
fun SwipeActions(
    modifier: Modifier = Modifier,
    start: SwipeAction? = null,
    end: SwipeAction? = null,
    shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(32.dp),
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var offset by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(0) }
    var armed by remember { mutableStateOf(false) }
    val threshold = max(width * 0.32f, with(density) { 96.dp.toPx() })

    Box(modifier.onSizeChanged { width = it.width }) {
        val o = offset
        val action = when {
            o > 0f -> start
            o < 0f -> end
            else -> null
        }
        if (action != null) {
            val progress = (abs(o) / threshold).coerceIn(0f, 1f)
            Box(
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(action.background.copy(alpha = 0.35f + 0.65f * progress)),
            ) {
                val iconScale by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (armed) 1.18f else 0.7f + 0.3f * progress,
                    animationSpec = spring(dampingRatio = 0.5f, stiffness = 700f),
                    label = "swipe-icon",
                )
                Icon(
                    painterResource(action.icon),
                    contentDescription = null,
                    tint = action.tint,
                    modifier = Modifier
                        .align(if (o > 0f) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = 28.dp)
                        .size(24.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                            alpha = progress
                        },
                )
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    enabled = enabled && (start != null || end != null),
                    state = rememberDraggableState { delta ->
                        var next = offset + delta
                        if (next > 0f && start == null) next = 0f
                        if (next < 0f && end == null) next = 0f
                        // Past the threshold it still follows the finger, but grudgingly.
                        val limit = threshold * 1.35f
                        if (abs(next) > threshold) {
                            val over = abs(next) - threshold
                            next = sign(next) * (threshold + over * 0.45f).coerceAtMost(limit)
                        }
                        offset = next
                        val nowArmed = abs(next) >= threshold
                        if (nowArmed != armed) {
                            armed = nowArmed
                            haptics.performHapticFeedback(
                                if (nowArmed) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.SegmentTick,
                            )
                        }
                    },
                    onDragStopped = { velocity ->
                        val fire = if (armed) (if (offset > 0f) start else end) else null
                        armed = false
                        if (fire != null) {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            scope.launch { fire.onTrigger() }
                        }
                        animate(offset, 0f, initialVelocity = velocity, animationSpec = spring(dampingRatio = 0.62f, stiffness = 380f)) { value, _ ->
                            offset = value
                        }
                    },
                ),
            content = content,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Ambient helpers.
// ---------------------------------------------------------------------------------------------

/** A soft breathing alpha for skeletons while the first page loads. */
@Composable
fun rememberPulse(): State<Float> = rememberInfiniteTransition(label = "pulse").animateFloat(
    initialValue = 0.55f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(900, easing = WntEaseAmbient), repeatMode = androidx.compose.animation.core.RepeatMode.Reverse),
    label = "pulse-alpha",
)

/** The person turned animations off (Developer options or Accessibility "Remove animations"). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}

/**
 * Seconds since this first composed, ticking every frame while [running]. Read it only in
 * draw or layer blocks so a running clock redraws without recomposing.
 */
@Composable
fun rememberSecondsClock(running: Boolean = true): State<Float> {
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = androidx.compose.runtime.withFrameNanos { it }
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                clock.floatValue += (now - last) / 1_000_000_000f
                last = now
            }
        }
    }
    return clock
}
