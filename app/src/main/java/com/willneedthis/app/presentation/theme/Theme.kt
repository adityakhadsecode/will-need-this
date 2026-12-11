@file:OptIn(ExperimentalTextApi::class)

package com.willneedthis.app.presentation.theme

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.willneedthis.app.R
import com.willneedthis.app.presentation.components.WntOverscrollFactory

/**
 * Design tokens from the approved redesign (temp/redesign). Neutral greys, one brand green,
 * a yellow highlighter reserved for the person's own words and lavender for what the AI wrote.
 */
@Immutable
data class WntColors(
    val bg: Color,
    /** Cards and other surfaces. */
    val surface: Color,
    /** Raised fills inside a surface: chips, secondary buttons, panels. */
    val surface2: Color,
    val surface3: Color,
    val border: Color,
    val borderStrong: Color,
    val text1: Color,
    val text2: Color,
    val text3: Color,
    /** The main action colour: deep green-black in light, brand green in dark. */
    val accent: Color,
    val accentFg: Color,
    /** A quiet container for the accent (green tint). */
    val accentSurface: Color,
    val accentBorder: Color,
    val success: Color,
    val successSurface: Color,
    /** The floating navbar. */
    val tabBg: Color,
    /** Brand green: selection (picked chip, switch thumb, centre action in dark). */
    val brand: Color,
    val onBrand: Color,
    /** Highlighter yellow, only behind the person's own words. */
    val highlight: Color,
    val onHighlight: Color,
    /** Lavender: anything the AI wrote. */
    val ai: Color,
    val onAi: Color,
    val aiLabel: Color,
    val danger: Color,
    val dangerSurface: Color,
    /** The recorder sheet, tinted toward the glow. */
    val sheet: Color,
    val scrim: Color,
    val isDark: Boolean,
)

/** Brand constants that don't change with the theme. */
object WntBrand {
    val green = Color(0xFFDEF2C2)
    val yellow = Color(0xFFF1FF9D)
    val lavender = Color(0xFFE7E8FE)
    val deep = Color(0xFF1C221F)
    val ink = Color(0xFF171717)
}

val LightWntColors = WntColors(
    bg = Color(0xFFFAFAFA),
    surface = Color(0xFFFFFFFF),
    surface2 = Color(0xFFF2F2F3),
    surface3 = Color(0xFFE6E6E8),
    border = Color(0x14171717),
    borderStrong = Color(0x24171717),
    text1 = Color(0xFF171717),
    text2 = Color(0xFF525252),
    text3 = Color(0xFF737373),
    accent = WntBrand.deep,
    accentFg = Color(0xFFFFFFFF),
    accentSurface = WntBrand.green,
    accentBorder = Color(0x2E1C221F),
    success = Color(0xFF2F7A4B),
    successSurface = Color(0xFFE6F3D8),
    tabBg = Color(0xFFFFFFFF),
    brand = WntBrand.green,
    onBrand = WntBrand.ink,
    highlight = WntBrand.yellow,
    onHighlight = WntBrand.ink,
    ai = WntBrand.lavender,
    onAi = WntBrand.ink,
    aiLabel = Color(0xFF4B4C7A),
    danger = Color(0xFFD5432F),
    dangerSurface = Color(0x14D5432F),
    sheet = Color(0xFFF2F5F1),
    scrim = Color(0x6B141614),
    isDark = false,
)

val DarkWntColors = WntColors(
    bg = Color(0xFF141415),
    surface = Color(0xFF1C1C1E),
    surface2 = Color(0xFF262628),
    surface3 = Color(0xFF303033),
    border = Color(0x14EDEDED),
    borderStrong = Color(0x24EDEDED),
    text1 = Color(0xFFEDEDED),
    text2 = Color(0xFFA1A1A6),
    text3 = Color(0xFF8B8B91),
    accent = WntBrand.green,
    accentFg = WntBrand.ink,
    accentSurface = Color(0x1FDEF2C2),
    accentBorder = Color(0x47DEF2C2),
    success = Color(0xFF8FD0A5),
    successSurface = Color(0x248FD0A5),
    tabBg = Color(0xFF232325),
    brand = WntBrand.green,
    onBrand = WntBrand.ink,
    highlight = WntBrand.yellow,
    onHighlight = WntBrand.ink,
    ai = Color(0xFF27283A),
    onAi = Color(0xFFE7E8FE),
    aiLabel = Color(0xFFA9ABE0),
    danger = Color(0xFFFF7A68),
    dangerSurface = Color(0x1FFF7A68),
    sheet = Color(0xFF151816),
    scrim = Color(0x9E000000),
    isDark = true,
)

/**
 * Shape lock. Controls are fully round, surfaces are 32, anything inside a surface is 16
 * (32 minus its 16 padding). Grid tiles pad by 8, so their image takes 24.
 */
object WntShapes {
    val sheet = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    val card = RoundedCornerShape(32.dp)
    val inner = RoundedCornerShape(16.dp)
    val tileInner = RoundedCornerShape(24.dp)
    val pill = RoundedCornerShape(percent = 50)
}

/** Spacing on a 4dp grid, and the side gutter (20, or 16 on compact phones). */
@Immutable
data class WntSpace(val gutter: Dp) {
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 12.dp
    val s4 = 16.dp
    val s5 = 20.dp
    val s6 = 24.dp
    val s8 = 32.dp
}

val Figtree = FontFamily(
    Font(R.font.figtree, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.figtree, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.figtree, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    // Nothing in the app goes past 600; a stray Bold renders as SemiBold instead of faking weight.
    Font(R.font.figtree, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
)

val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.jetbrains_mono, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
)

/** Type ramp. Weights 400 to 600, sentence case everywhere, tabular numerals where things count. */
object WntType {
    private const val TNUM = "tnum"

    val display = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.01).em)
    val headline = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.01).em)
    val title = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.005).em)
    val cardTitle = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp)
    val body = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp)
    val bodyStrong = body.copy(fontWeight = FontWeight.Medium)
    val bodySmall = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 20.sp)
    /** The person's own words on a card ("said"). */
    val intent = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp)
    val meta = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, fontFeatureSettings = TNUM)
    val caption = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, fontFeatureSettings = TNUM)
    /** Group label above a section: sentence case, never tracked. */
    val sectionLabel = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 16.sp, fontFeatureSettings = TNUM)
    val button = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp)
    val buttonSmall = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp, fontFeatureSettings = TNUM)
    val chip = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp, fontFeatureSettings = TNUM)
    val tab = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, lineHeight = 14.sp)
    val wordmark = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 20.sp)
    val timer = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Normal, fontSize = 34.sp, lineHeight = 40.sp, fontFeatureSettings = TNUM)
    val mono = TextStyle(fontFamily = JetBrainsMono, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp)
    val monoSmall = TextStyle(fontFamily = JetBrainsMono, fontWeight = FontWeight.Normal, fontSize = 11.5.sp, lineHeight = 15.sp)
}

val LocalWntColors = staticCompositionLocalOf { LightWntColors }
val LocalWntSpace = staticCompositionLocalOf { WntSpace(gutter = 20.dp) }

object Wnt {
    val colors: WntColors
        @Composable @ReadOnlyComposable get() = LocalWntColors.current

    val space: WntSpace
        @Composable @ReadOnlyComposable get() = LocalWntSpace.current

    /** Side gutter: 20dp, 16dp on compact phones. */
    val gutter: Dp
        @Composable @ReadOnlyComposable get() = LocalWntSpace.current.gutter
}

@Composable
fun WntTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val c = if (darkTheme) DarkWntColors else LightWntColors
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = c.accent, onPrimary = c.accentFg, primaryContainer = c.accentSurface, onPrimaryContainer = c.text1,
            secondary = c.accent, onSecondary = c.accentFg, secondaryContainer = c.surface2, onSecondaryContainer = c.text1,
            tertiary = c.success, onTertiary = c.accentFg,
            background = c.bg, onBackground = c.text1, surface = c.surface, onSurface = c.text1,
            surfaceVariant = c.surface2, onSurfaceVariant = c.text2, surfaceTint = Color.Transparent,
            surfaceContainerLowest = c.bg, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
            surfaceContainerHigh = c.surface2, surfaceContainerHighest = c.surface3, surfaceBright = c.surface3, surfaceDim = c.bg,
            inverseSurface = c.text1, inverseOnSurface = c.bg, inversePrimary = c.accent,
            outline = c.borderStrong, outlineVariant = c.border, error = c.danger, onError = Color.White,
            errorContainer = c.dangerSurface, onErrorContainer = c.danger, scrim = c.scrim,
        )
    } else {
        lightColorScheme(
            primary = c.accent, onPrimary = c.accentFg, primaryContainer = c.accentSurface, onPrimaryContainer = c.text1,
            secondary = c.accent, onSecondary = c.accentFg, secondaryContainer = c.surface2, onSecondaryContainer = c.text1,
            tertiary = c.success, onTertiary = c.accentFg,
            background = c.bg, onBackground = c.text1, surface = c.surface, onSurface = c.text1,
            surfaceVariant = c.surface2, onSurfaceVariant = c.text2, surfaceTint = Color.Transparent,
            surfaceContainerLowest = c.surface, surfaceContainerLow = c.bg, surfaceContainer = c.surface,
            surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surface2, surfaceBright = c.surface, surfaceDim = c.surface3,
            inverseSurface = c.text1, inverseOnSurface = c.bg, inversePrimary = c.accent,
            outline = c.borderStrong, outlineVariant = c.border, error = c.danger, onError = Color.White,
            errorContainer = c.dangerSurface, onErrorContainer = c.danger, scrim = c.scrim,
        )
    }
    val typography = Typography(
        displaySmall = WntType.display,
        headlineSmall = WntType.headline,
        titleLarge = WntType.title,
        titleMedium = WntType.cardTitle,
        titleSmall = WntType.buttonSmall,
        bodyLarge = WntType.body,
        bodyMedium = WntType.bodySmall,
        bodySmall = WntType.caption,
        labelLarge = WntType.button,
        labelMedium = WntType.meta,
        labelSmall = WntType.tab,
    )
    val shapes = Shapes(
        extraSmall = WntShapes.inner,
        small = WntShapes.inner,
        medium = WntShapes.inner,
        large = WntShapes.card,
        extraLarge = WntShapes.card,
    )
    val widthDp = LocalConfiguration.current.screenWidthDp
    val space = remember(widthDp) { WntSpace(gutter = if (widthDp < 360) 16.dp else 20.dp) }
    val density = LocalDensity.current
    val overscroll = remember(density) { WntOverscrollFactory(density) }
    CompositionLocalProvider(LocalWntColors provides c, LocalWntSpace provides space) {
        MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes) {
            CompositionLocalProvider(LocalOverscrollFactory provides overscroll, content = content)
        }
    }
}
