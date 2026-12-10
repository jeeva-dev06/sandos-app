package com.sandos.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sandos.app.R
import com.sandos.app.i18n.tr

data class SandosColors(
    val canvas: Color,
    val card: Color,
    val cardSunken: Color,
    val hairline: Color,
    val ink: Color,
    val inkMuted: Color,
    val accent: Color,
    val accentTint: Color,
    val onAccent: Color,
    val veg: Color,
    val vegTint: Color,
    val nonVeg: Color,
    val nonVegTint: Color,
    val amber: Color,
    val amberTint: Color,
    val isDark: Boolean,
)

val LightColors = SandosColors(
    canvas = Color(0xFFFAF8F5), card = Color(0xFFFFFFFF), cardSunken = Color(0xFFF3F0EA), hairline = Color(0xFFECE8E1),
    ink = Color(0xFF141413), inkMuted = Color(0xFF6B6862), accent = Color(0xFFE8501A), accentTint = Color(0xFFFFF2EC),
    onAccent = Color(0xFFFFFFFF), veg = Color(0xFF168A4B), vegTint = Color(0xFFE9F5EE), nonVeg = Color(0xFFC92A2A),
    nonVegTint = Color(0xFFFBECEC), amber = Color(0xFFD97706), amberTint = Color(0xFFFDF3E3), isDark = false,
)

val DarkColors = SandosColors(
    canvas = Color(0xFF121110), card = Color(0xFF1C1A18), cardSunken = Color(0xFF171513), hairline = Color(0xFF2C2926),
    ink = Color(0xFFF7F4EF), inkMuted = Color(0xFFADA79E), accent = Color(0xFFF0612C), accentTint = Color(0xFF2E1C14),
    onAccent = Color(0xFFFFFFFF), veg = Color(0xFF34B26A), vegTint = Color(0xFF14261B), nonVeg = Color(0xFFE05252),
    nonVegTint = Color(0xFF2B1616), amber = Color(0xFFF59E0B), amberTint = Color(0xFF2B2113), isDark = true,
)

val LocalColors = staticCompositionLocalOf { LightColors }
val LocalLanguage = staticCompositionLocalOf { "en" }

/** Translated copy for the current language. */
@Composable
fun t(key: String, vararg vars: Pair<String, Any>): String = tr(LocalLanguage.current, key, *vars)

val colors: SandosColors
    @Composable get() = LocalColors.current

private val Jakarta = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal),
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.jakarta_bold, FontWeight.Bold),
    Font(R.font.jakarta_extrabold, FontWeight.ExtraBold),
)

private fun style(weight: FontWeight, size: Int, line: Int, spacing: Double = 0.0) = TextStyle(
    fontFamily = Jakarta, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp,
    fontFeatureSettings = "tnum",
)

private val SandosType = Typography(
    displayLarge = style(FontWeight.ExtraBold, 40, 46, -0.8),
    displaySmall = style(FontWeight.ExtraBold, 28, 34, -0.6),
    headlineSmall = style(FontWeight.Bold, 22, 28, -0.4),
    titleLarge = style(FontWeight.Bold, 22, 28, -0.4),
    titleMedium = style(FontWeight.Bold, 17, 22, -0.2),
    titleSmall = style(FontWeight.SemiBold, 15, 20, -0.1),
    bodyLarge = style(FontWeight.Normal, 15, 22),
    bodyMedium = style(FontWeight.Normal, 14, 20),
    bodySmall = style(FontWeight.Medium, 12, 16, 0.1),
    labelLarge = style(FontWeight.Bold, 14, 18, 0.2),
    labelMedium = style(FontWeight.SemiBold, 12, 16, 0.1),
    labelSmall = style(FontWeight.Bold, 10, 12, 0.8),
)

@Composable
fun SandosTheme(themeSetting: String, language: String, content: @Composable () -> Unit) {
    val dark = when (themeSetting) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val c = if (dark) DarkColors else LightColors
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = c.accent, onPrimary = c.onAccent, primaryContainer = c.accentTint, onPrimaryContainer = c.accent,
        secondary = c.accent, onSecondary = c.onAccent, secondaryContainer = c.accentTint, onSecondaryContainer = c.accent,
        background = c.canvas, onBackground = c.ink, surface = c.card, onSurface = c.ink, surfaceVariant = c.cardSunken,
        onSurfaceVariant = c.inkMuted, outline = c.hairline, outlineVariant = c.hairline, error = c.nonVeg,
        surfaceContainerLowest = c.card, surfaceContainerLow = c.card, surfaceContainer = c.card,
        surfaceContainerHigh = c.card, surfaceContainerHighest = c.cardSunken,
    )
    CompositionLocalProvider(LocalColors provides c, LocalLanguage provides language) {
        MaterialTheme(colorScheme = scheme, typography = SandosType, content = content)
    }
}
