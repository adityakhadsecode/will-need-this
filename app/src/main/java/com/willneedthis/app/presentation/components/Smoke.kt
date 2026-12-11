package com.willneedthis.app.presentation.components

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.willneedthis.app.R
import com.willneedthis.app.core.database.entities.FolderEntity
import com.willneedthis.app.domain.model.ItemType
import kotlin.random.Random

/** base, smoke (darker) and light, from the folder reference. */
@Immutable
private class SmokeTone(val base: Color, val smoke: Color, val light: Color)

/** Ordered so that neighbours differ: warm, green, blue, warm, purple, grey-blue. */
private val TONES = listOf(
    SmokeTone(Color(0xFFA8786A), Color(0xFF7A4F44), Color(0xFFC99D8F)), // rose
    SmokeTone(Color(0xFF5F8A6C), Color(0xFF3F6A4E), Color(0xFF8DB496)), // sage
    SmokeTone(Color(0xFF6E78C0), Color(0xFF4A529A), Color(0xFF98A0DE)), // periwinkle
    SmokeTone(Color(0xFF9C7B52), Color(0xFF735634), Color(0xFFC0A27A)), // sand
    SmokeTone(Color(0xFF8E6FB0), Color(0xFF634587), Color(0xFFB297D0)), // lavender
    SmokeTone(Color(0xFF5E7F96), Color(0xFF3F5E74), Color(0xFF8DA9BC)), // mist
)

/**
 * Each folder's colour, by id. Colours go round in the order the folders were made, so
 * folders made one after another never share one (a hash of the id often did).
 */
fun folderTones(folders: List<FolderEntity>): Map<String, Int> =
    folders.sortedWith(compareBy<FolderEntity>({ it.createdAt }, { it.id }))
        .withIndex()
        .associate { (index, folder) -> folder.id to index }

/** One drifting puff: size as a share of the surface width, a path, a period and a start phase. */
@Immutable
private class Puff(
    val light: Boolean,
    val size: Float,
    val alpha: Float,
    val x0: Float,
    val y0: Float,
    val x1: Float,
    val y1: Float,
    val period: Float,
    val phase: Float,
)

private fun puffsFor(seed: Int): List<Puff> {
    val r = Random(seed)
    fun between(a: Int, b: Int) = r.nextInt(a, b + 1) / 100f
    fun period(a: Int, b: Int) = r.nextInt(a, b + 1).toFloat()
    return listOf(
        Puff(false, 0.78f, 0.85f, between(-6, 14), between(4, 20), between(-18, 4), between(-6, 10), period(16, 22), r.nextFloat()),
        Puff(true, 0.62f, 0.90f, between(-34, -18), between(-34, -18), between(-10, 6), between(-26, -10), period(18, 26), r.nextFloat()),
        Puff(false, 0.44f, 0.55f, between(18, 34), between(-20, 0), between(4, 20), between(10, 28), period(20, 28), r.nextFloat()),
    )
}

/** Film-grain tile, made once: soft-light over the smoke it keeps the colour from looking flat. */
private val GRAIN: ImageBitmap by lazy {
    val size = 128
    val r = Random(7)
    val pixels = IntArray(size * size) {
        val v = (128 + (r.nextFloat() + r.nextFloat() + r.nextFloat() - 1.5f) * 110f).toInt().coerceIn(0, 255)
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun pingPong(x: Float): Float {
    val f = x % 2f
    return if (f > 1f) 2f - f else f
}

private fun DrawScope.drawPuff(puff: Puff, color: Color, t: Float) {
    val p = WntEaseAmbient.transform(pingPong(t / puff.period + puff.phase * 2f))
    val d = size.width * puff.size
    val scale = 1f + 0.16f * p
    val cx = size.width / 2f + (puff.x0 + (puff.x1 - puff.x0) * p) * d
    val cy = size.height / 2f + (puff.y0 + (puff.y1 - puff.y0) * p) * d
    // A disc under a 22dp blur: solid core, soft shoulder.
    val blur = 22.dp.toPx()
    val radius = d / 2f * scale + blur * 2f
    val core = (d / 2f * scale) / radius
    val a = puff.alpha
    // Filled over the whole surface, not as a circle: the gradient clamps to clear past its
    // radius, so there is no circle edge to anti-alias into a faint ring.
    drawRect(
        brush = Brush.radialGradient(
            0f to color.copy(alpha = a),
            (core - blur * 1.4f / radius).coerceAtLeast(0.01f) to color.copy(alpha = a * 0.95f),
            core to color.copy(alpha = a * 0.5f),
            ((core + blur / radius)).coerceAtMost(0.99f) to color.copy(alpha = a * 0.15f),
            1f to color.copy(alpha = 0f),
            center = Offset(cx, cy),
            radius = radius,
        ),
    )
}

/**
 * A folder's colour with slow smoke drifting through it. [tone] (from [folderTones]) picks the
 * colour and [seed] the smoke, so a folder looks alike on its tile and on its own screen.
 * [clock] is seconds; it is read only while drawing, so the smoke never recomposes anything.
 */
@Composable
fun SmokeSurface(seed: Int, tone: Int, clock: State<Float>, modifier: Modifier = Modifier) {
    val colors = TONES[Math.floorMod(tone, TONES.size)]
    val puffs = remember(seed) { puffsFor(seed) }
    val grain = remember { ShaderBrush(ImageShader(GRAIN, TileMode.Repeated, TileMode.Repeated)) }
    Canvas(modifier) {
        drawRect(colors.base)
        val t = clock.value
        puffs.forEach { puff -> drawPuff(puff, if (puff.light) colors.light else colors.smoke, t) }
        drawRect(grain, alpha = 0.22f, blendMode = BlendMode.Softlight)
    }
}

/** The glyph on a folder: what most of its saves are. */
@DrawableRes
fun folderGlyph(type: ItemType?): Int = when (type) {
    ItemType.INSTAGRAM_REEL, ItemType.YOUTUBE_VIDEO, ItemType.YOUTUBE_SHORT, ItemType.VIDEO -> R.drawable.ic_film
    ItemType.INSTAGRAM_POST, ItemType.IMAGE -> R.drawable.ic_image_line
    ItemType.INSTAGRAM_PROFILE, ItemType.YOUTUBE_CHANNEL -> R.drawable.ic_tv
    ItemType.AUDIO, ItemType.VOICE_MEMO -> R.drawable.ic_lines
    ItemType.DOCUMENT -> R.drawable.ic_text_doc
    ItemType.NOTE -> R.drawable.ic_pen_line
    ItemType.LINK, ItemType.X_POST -> R.drawable.ic_link_line
    null -> R.drawable.ic_nav_folders
}
