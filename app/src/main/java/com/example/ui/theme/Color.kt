package com.example.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Brand & B · APART emblem tokens
val BrandBlue = Color(0xFF2F5BEA)
val BrandPink = Color(0xFFFF6FA5)
val BrandLavender = Color(0xFFF4F1FF)
val BrandIndigo = Color(0xFF2A2A4A)
val BrandBlueDark = Color(0xFF7596FF)
val BrandPinkDark = Color(0xFFFF8AB7)

// Hand-tuned Material You Pro Light Fallback Scheme (Seed Primary #2F5BEA, Tertiary #FF6FA5)
val JustUsLightColorScheme = lightColorScheme(
    primary = Color(0xFF2F5BEA),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE2FF),
    onPrimaryContainer = Color(0xFF00164E),

    secondary = Color(0xFF595D7A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDFE0FF),
    onSecondaryContainer = Color(0xFF161A34),

    tertiary = Color(0xFFC43B74),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD8E6),
    onTertiaryContainer = Color(0xFF3E001E),

    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),

    background = Color(0xFFFAF8FF),
    onBackground = Color(0xFF1A1B24),

    surface = Color(0xFFFAF8FF),
    onSurface = Color(0xFF1A1B24),
    surfaceVariant = Color(0xFFE3E1F0),
    onSurfaceVariant = Color(0xFF464654),

    surfaceDim = Color(0xFFDAD8E6),
    surfaceBright = Color(0xFFFAF8FF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F1FF),
    surfaceContainer = Color(0xFFEEEBF9),
    surfaceContainerHigh = Color(0xFFE8E5F3),
    surfaceContainerHighest = Color(0xFFE2DFED),

    outline = Color(0xFF767686),
    outlineVariant = Color(0xFFC7C5D6),

    inverseSurface = Color(0xFF2F303A),
    inverseOnSurface = Color(0xFFF2EFFA),
    inversePrimary = Color(0xFFB5C4FF),
    scrim = Color(0xFF000000),
)

// Hand-tuned Material You Pro Dark Fallback Scheme (Seed Primary #2F5BEA, Tertiary #FF6FA5)
val JustUsDarkColorScheme = darkColorScheme(
    primary = Color(0xFFB5C4FF),
    onPrimary = Color(0xFF00297B),
    primaryContainer = Color(0xFF1942C2),
    onPrimaryContainer = Color(0xFFDCE2FF),

    secondary = Color(0xFFC2C5E6),
    onSecondary = Color(0xFF2B2F4A),
    secondaryContainer = Color(0xFF424562),
    onSecondaryContainer = Color(0xFFDFE0FF),

    tertiary = Color(0xFFFF8AB7),
    onTertiary = Color(0xFF630033),
    tertiaryContainer = Color(0xFF9E1E55),
    onTertiaryContainer = Color(0xFFFFD8E6),

    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),

    background = Color(0xFF12131C),
    onBackground = Color(0xFFE4E2EE),

    surface = Color(0xFF12131C),
    onSurface = Color(0xFFE4E2EE),
    surfaceVariant = Color(0xFF464654),
    onSurfaceVariant = Color(0xFFC7C5D6),

    surfaceDim = Color(0xFF12131C),
    surfaceBright = Color(0xFF383846),
    surfaceContainerLowest = Color(0xFF0D0E16),
    surfaceContainerLow = Color(0xFF1A1B25),
    surfaceContainer = Color(0xFF1F202B),
    surfaceContainerHigh = Color(0xFF292A36),
    surfaceContainerHighest = Color(0xFF343542),

    outline = Color(0xFF9190A0),
    outlineVariant = Color(0xFF464654),

    inverseSurface = Color(0xFFE4E2EE),
    inverseOnSurface = Color(0xFF2F303A),
    inversePrimary = Color(0xFF2F5BEA),
    scrim = Color(0xFF000000),
)

/**
 * Semantic color tokens for the Tonal Notes list screen.
 * Uses a warm paper-like background in light mode and a matching deep warm neutral in dark mode,
 * paired with soft dark-mode-safe row tints for "You" (blue) and "Partner" (pink) assignments.
 */
@androidx.compose.runtime.Immutable
data class TonalNotesColors(
    val paperBackground: Color,
    val paperSurfaceElevated: Color,
    val paperDivider: Color,
    val youRowTint: Color,
    val youDot: Color,
    val partnerRowTint: Color,
    val partnerDot: Color,
    val bothRowTint: Color,
    val swipeDoneBackground: Color,
    val swipeDoneContent: Color,
    val swipeDeleteBackground: Color,
    val swipeDeleteContent: Color,
    val checkboxCheckedFill: Color,
    val checkboxCheckedIcon: Color,
    val checkboxUncheckedBorder: Color,
    val progressTrack: Color,
    val progressIndicator: Color,
    val toolbarContainer: Color,
    val toolbarBorder: Color,
    val shimmerBase: Color,
    val shimmerHighlight: Color,
)

val LightTonalNotesColors = TonalNotesColors(
    paperBackground = Color(0xFFFAF7F2),
    paperSurfaceElevated = Color(0xFFF3EFE8),
    paperDivider = Color(0xFFE7E1D8),
    youRowTint = Color(0xFFECF2FF),
    youDot = Color(0xFF2F5BEA),
    partnerRowTint = Color(0xFFFFEEF4),
    partnerDot = Color(0xFFE9528B),
    bothRowTint = Color(0xFFF2EEFD),
    swipeDoneBackground = Color(0xFFD8F3E5),
    swipeDoneContent = Color(0xFF13633F),
    swipeDeleteBackground = Color(0xFFFFDAD6),
    swipeDeleteContent = Color(0xFF93000A),
    checkboxCheckedFill = Color(0xFF2F5BEA),
    checkboxCheckedIcon = Color(0xFFFFFFFF),
    checkboxUncheckedBorder = Color(0xFF8C867C),
    progressTrack = Color(0xFFE6E0D6),
    progressIndicator = Color(0xFF2F5BEA),
    toolbarContainer = Color(0xFFF5F1EA),
    toolbarBorder = Color(0xFFE3DDD3),
    shimmerBase = Color(0xFFECE7DF),
    shimmerHighlight = Color(0xFFF7F4EE),
)

val DarkTonalNotesColors = TonalNotesColors(
    paperBackground = Color(0xFF161513),
    paperSurfaceElevated = Color(0xFF211F1C),
    paperDivider = Color(0xFF2E2C28),
    youRowTint = Color(0xFF1B2436),
    youDot = Color(0xFF7B9CFF),
    partnerRowTint = Color(0xFF311E28),
    partnerDot = Color(0xFFFF82B2),
    bothRowTint = Color(0xFF252035),
    swipeDoneBackground = Color(0xFF173D2B),
    swipeDoneContent = Color(0xFF8CE2B7),
    swipeDeleteBackground = Color(0xFF5C1518),
    swipeDeleteContent = Color(0xFFFFB4AB),
    checkboxCheckedFill = Color(0xFF7B9CFF),
    checkboxCheckedIcon = Color(0xFF0A1B47),
    checkboxUncheckedBorder = Color(0xFF7E7A72),
    progressTrack = Color(0xFF2E2C28),
    progressIndicator = Color(0xFF7B9CFF),
    toolbarContainer = Color(0xFF201F1C),
    toolbarBorder = Color(0xFF32302B),
    shimmerBase = Color(0xFF24221F),
    shimmerHighlight = Color(0xFF312E2A),
)

val LocalTonalNotesColors = androidx.compose.runtime.staticCompositionLocalOf {
    LightTonalNotesColors
}

