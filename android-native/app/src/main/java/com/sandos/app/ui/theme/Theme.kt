package com.sandos.app.ui.theme

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.sandos.app.R
import com.sandos.app.i18n.plural
import com.sandos.app.i18n.tr
import java.util.Locale

data class SandosColors(
    /** Screen background. */
    val canvas: Color,
    /** Primary card surface. */
    val card: Color,
    /** Secondary surface: tracks, wells, placeholders. */
    val cardSunken: Color,
    /** Raised surface: sheets' inner cards, pressed pills, the ADD button in dark mode. */
    val elevated: Color,
    val hairline: Color,
    val ink: Color,
    val inkMuted: Color,
    val accent: Color,
    /** Gradient partner of [accent]. */
    val accentDeep: Color,
    val accentTint: Color,
    val onAccent: Color,
    val veg: Color,
    val vegTint: Color,
    val nonVeg: Color,
    val nonVegTint: Color,
    val amber: Color,
    val amberTint: Color,
    val star: Color,
    /** Resting fill of the dish-card ADD button. */
    val addButton: Color,
    /** Soft drop-shadow colour; dark mode relies on borders instead. */
    val shadow: Color,
    val isDark: Boolean,
) {
    val accentGradient: Brush get() = Brush.linearGradient(listOf(accent, accentDeep))
    val warmGradient: Brush get() = Brush.linearGradient(listOf(accentTint, amberTint))
}

/** "Warm Alabaster". */
val LightColors = SandosColors(
    canvas = Color(0xFFF7F5F2), card = Color(0xFFFFFFFF), cardSunken = Color(0xFFEFECE7), elevated = Color(0xFFFFFFFF),
    hairline = Color(0xFFEAE4DC), ink = Color(0xFF171412), inkMuted = Color(0xFF6E6760),
    accent = Color(0xFFE8501A), accentDeep = Color(0xFFD13E0E), accentTint = Color(0xFFFFF0E8), onAccent = Color(0xFFFFFFFF),
    veg = Color(0xFF15803D), vegTint = Color(0xFFE7F4EC), nonVeg = Color(0xFFC81E1E), nonVegTint = Color(0xFFFBEBEB),
    amber = Color(0xFFB45309), amberTint = Color(0xFFFDF2E1), star = Color(0xFFD97706),
    addButton = Color(0xFFFFFFFF), shadow = Color(0x2E3A2A1C), isDark = false,
)

/**
 * "Warm Obsidian", v3.2: a deep #090A0D canvas, #14161D cards on #232733 hairlines. Ember (#FF5722) is kept
 * for primary actions and active states; Emerald (#22C55E) only for veg, success and savings.
 */
val DarkColors = SandosColors(
    canvas = Color(0xFF090A0D), card = Color(0xFF14161D), cardSunken = Color(0xFF1A1D25), elevated = Color(0xFF1E212B),
    hairline = Color(0xFF232733), ink = Color(0xFFF5F5F4), inkMuted = Color(0xFF9CA0AB),
    accent = Color(0xFFFF5722), accentDeep = Color(0xFFE64A19), accentTint = Color(0xFF2A1710), onAccent = Color(0xFFFFFFFF),
    veg = Color(0xFF22C55E), vegTint = Color(0xFF0E2418), nonVeg = Color(0xFFF05252), nonVegTint = Color(0xFF2A1416),
    amber = Color(0xFFF5A524), amberTint = Color(0xFF261E10), star = Color(0xFFF5A524),
    addButton = Color(0xFF1E212B), shadow = Color(0x00000000), isDark = true,
)

val LocalColors = staticCompositionLocalOf { LightColors }
val LocalLanguage = staticCompositionLocalOf { "en" }
val LocalBasementLite = staticCompositionLocalOf { false }

/** Translated copy for the current language. */
@Composable
fun t(key: String, vararg vars: Pair<String, Any>): String = tr(LocalLanguage.current, key, *vars)

/** "1 item" / "3 items" in the current language. */
@Composable
fun itemCount(n: Int): String = plural(LocalLanguage.current, n, "cart.item", "cart.items")

val colors: SandosColors
    @Composable get() = LocalColors.current

val Jakarta = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal),
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.jakarta_bold, FontWeight.Bold),
    Font(R.font.jakarta_extrabold, FontWeight.ExtraBold),
)

private val Trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** Every style carries tabular figures so prices, countdowns and counts never jitter. */
private fun style(weight: FontWeight, size: Int, line: Int, spacing: Double = 0.0) = TextStyle(
    fontFamily = Jakarta, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp,
    fontFeatureSettings = "tnum", lineHeightStyle = Trim,
)

/** Tabular price/number style, for places that build their own TextStyle. */
fun numeric(size: Int, weight: FontWeight = FontWeight.Bold, line: Int = size + 4) = style(weight, size, line, -0.2)

private val SandosType = Typography(
    displayLarge = style(FontWeight.ExtraBold, 40, 44, -0.8),
    displaySmall = style(FontWeight.ExtraBold, 28, 32, -0.6),
    headlineSmall = style(FontWeight.ExtraBold, 22, 26, -0.4),
    titleLarge = style(FontWeight.Bold, 20, 24, -0.3),
    titleMedium = style(FontWeight.Bold, 16, 20, -0.3),
    titleSmall = style(FontWeight.SemiBold, 14, 18, -0.1),
    bodyLarge = style(FontWeight.Normal, 15, 21),
    bodyMedium = style(FontWeight.Normal, 14, 20),
    bodySmall = style(FontWeight.Medium, 12, 16),
    labelLarge = style(FontWeight.Bold, 14, 18, 0.1),
    labelMedium = style(FontWeight.SemiBold, 12, 16),
    labelSmall = style(FontWeight.Bold, 11, 14, 0.2),
)

@Composable
fun SandosTheme(
    themeSetting: String,
    language: String,
    seniorSimpleMode: Boolean = false,
    basementLite: Boolean = false,
    content: @Composable () -> Unit,
) {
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
        surfaceContainerHigh = c.elevated, surfaceContainerHighest = c.cardSunken,
        inverseSurface = c.ink, inverseOnSurface = c.canvas, inversePrimary = c.accent,
    )
    val baseDensity = LocalDensity.current
    val effectiveDensity = if (seniorSimpleMode) {
        Density(baseDensity.density, fontScale = baseDensity.fontScale * 1.2f)
    } else {
        baseDensity
    }
    CompositionLocalProvider(
        LocalColors provides c,
        LocalLanguage provides language,
        LocalBasementLite provides basementLite,
        LocalDensity provides effectiveDensity,
    ) {
        MaterialTheme(colorScheme = scheme, typography = SandosType, content = content)
    }
}

/**
 * [this] with its resources in [language] ("ta" or "en"), so Material's own labels (read by TalkBack) follow the
 * in-app language rather than the phone's. It stays a wrapper of the original context.
 */
fun Context.withAppLanguage(language: String): Context {
    val config = Configuration(resources.configuration).apply { setLocale(Locale.forLanguageTag(if (language == "ta") "ta" else "en")) }
    val localized = createConfigurationContext(config).resources
    return object : ContextWrapper(this) {
        override fun getResources(): Resources = localized
    }
}
