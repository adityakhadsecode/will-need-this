@file:OptIn(ExperimentalTextApi::class)

package com.willneedthis.app.presentation.theme

import androidx.compose.ui.text.ExperimentalTextApi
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.willneedthis.app.R

/** Design tokens from the approved mockups (docs/ui). One accent, one warm grey family. */
@Immutable
data class WntColors(
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val surface3: Color,
    val border: Color,
    val borderStrong: Color,
    val text1: Color,
    val text2: Color,
    val text3: Color,
    val accent: Color,
    val accentFg: Color,
    val accentSurface: Color,
    val accentBorder: Color,
    val success: Color,
    val successSurface: Color,
    val tabBg: Color,
    val isDark: Boolean,
)

val DarkWntColors = WntColors(
    bg = Color(0xFF121110),
    surface = Color(0xFF1C1A18),
    surface2 = Color(0xFF25221F),
    surface3 = Color(0xFF2E2A26),
    border = Color(0x14F5F2EE),
    borderStrong = Color(0x24F5F2EE),
    text1 = Color(0xFFF5F2EE),
    text2 = Color(0xFFA8A29A),
    text3 = Color(0xFF787169),
    accent = Color(0xFFF06449),
    accentFg = Color(0xFFFFFFFF),
    accentSurface = Color(0x24F06449),
    accentBorder = Color(0x4DF06449),
    success = Color(0xFF4EAD7B),
    successSurface = Color(0x244EAD7B),
    tabBg = Color(0xF0181614),
    isDark = true,
)

val LightWntColors = WntColors(
    bg = Color(0xFFFAF8F5),
    surface = Color(0xFFFFFFFF),
    surface2 = Color(0xFFF1EDE7),
    surface3 = Color(0xFFE7E1D9),
    border = Color(0x14191715),
    borderStrong = Color(0x24191715),
    text1 = Color(0xFF191715),
    text2 = Color(0xFF666059),
    text3 = Color(0xFF968F86),
    accent = Color(0xFFDC4A2D),
    accentFg = Color(0xFFFFFFFF),
    accentSurface = Color(0x17DC4A2D),
    accentBorder = Color(0x3DDC4A2D),
    success = Color(0xFF2E7D54),
    successSurface = Color(0x1A2E7D54),
    tabBg = Color(0xF2FFFFFF),
    isDark = false,
)

/** Shape lock: sheets 24, cards 16, inner surfaces / thumbnails / inputs 12, actions are pills. */
object WntShapes {
    val sheet = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val card = RoundedCornerShape(16.dp)
    val inner = RoundedCornerShape(12.dp)
    val pill = RoundedCornerShape(percent = 50)
    val intent = RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp)
}

val Inter = FontFamily(
    Font(R.font.inter, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.inter, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.inter, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.inter, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.jetbrains_mono, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
)

/** Type ramp. One display size per screen; tabular numerals wherever something counts. */
object WntType {
    private const val TNUM = "tnum"

    val display = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 33.sp, letterSpacing = (-0.025).em)
    val headline = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 26.sp, letterSpacing = (-0.015).em)
    val title = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 23.sp, letterSpacing = (-0.01).em)
    val cardTitle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = (-0.005).em)
    val body = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp)
    val bodyStrong = body.copy(fontWeight = FontWeight.SemiBold)
    val bodySmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.5.sp, lineHeight = 19.sp)
    val intent = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp)
    val meta = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, lineHeight = 16.sp, fontFeatureSettings = TNUM)
    val caption = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, fontFeatureSettings = TNUM)
    val sectionLabel = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.06.em, fontFeatureSettings = TNUM)
    val button = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp)
    val buttonSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, lineHeight = 18.sp, fontFeatureSettings = TNUM)
    val chip = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 13.5.sp, lineHeight = 18.sp, fontFeatureSettings = TNUM)
    val tab = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, lineHeight = 14.sp)
    val mono = TextStyle(fontFamily = JetBrainsMono, fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 17.sp)
    val monoSmall = TextStyle(fontFamily = JetBrainsMono, fontWeight = FontWeight.Normal, fontSize = 11.5.sp, lineHeight = 15.sp)
}

val LocalWntColors = staticCompositionLocalOf { DarkWntColors }

object Wnt {
    val colors: WntColors
        @Composable @ReadOnlyComposable get() = LocalWntColors.current
}

@Composable
fun WntTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val c = if (darkTheme) DarkWntColors else LightWntColors
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = c.accent, onPrimary = c.accentFg, primaryContainer = c.accentSurface, onPrimaryContainer = c.accent,
            secondary = c.accent, onSecondary = c.accentFg, secondaryContainer = c.surface2, onSecondaryContainer = c.text1,
            tertiary = c.success, onTertiary = c.accentFg,
            background = c.bg, onBackground = c.text1, surface = c.surface, onSurface = c.text1,
            surfaceVariant = c.surface2, onSurfaceVariant = c.text2, surfaceTint = Color.Transparent,
            surfaceContainerLowest = c.bg, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
            surfaceContainerHigh = c.surface2, surfaceContainerHighest = c.surface3, surfaceBright = c.surface3, surfaceDim = c.bg,
            inverseSurface = c.text1, inverseOnSurface = c.bg, inversePrimary = c.accent,
            outline = c.borderStrong, outlineVariant = c.border, error = c.accent, onError = c.accentFg,
            errorContainer = c.accentSurface, onErrorContainer = c.accent, scrim = Color(0x99000000),
        )
    } else {
        lightColorScheme(
            primary = c.accent, onPrimary = c.accentFg, primaryContainer = c.accentSurface, onPrimaryContainer = c.accent,
            secondary = c.accent, onSecondary = c.accentFg, secondaryContainer = c.surface2, onSecondaryContainer = c.text1,
            tertiary = c.success, onTertiary = c.accentFg,
            background = c.bg, onBackground = c.text1, surface = c.surface, onSurface = c.text1,
            surfaceVariant = c.surface2, onSurfaceVariant = c.text2, surfaceTint = Color.Transparent,
            surfaceContainerLowest = c.surface, surfaceContainerLow = c.bg, surfaceContainer = c.surface,
            surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surface2, surfaceBright = c.surface, surfaceDim = c.surface3,
            inverseSurface = c.text1, inverseOnSurface = c.bg, inversePrimary = c.accent,
            outline = c.borderStrong, outlineVariant = c.border, error = c.accent, onError = c.accentFg,
            errorContainer = c.accentSurface, onErrorContainer = c.accent, scrim = Color(0x66000000),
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
        medium = WntShapes.card,
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(24.dp),
    )
    CompositionLocalProvider(LocalWntColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes, content = content)
    }
}
