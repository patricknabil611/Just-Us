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
