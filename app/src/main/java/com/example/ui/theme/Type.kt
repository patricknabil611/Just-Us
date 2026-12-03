package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.preferences.AppTextSize

/**
 * Locally bundled Google Fonts:
 * - Plus Jakarta Sans: crisp geometric humanist sans for Latin display & titles
 * - Readex Pro: bilingual Arabic + Latin geometric sans designed for clean RTL harmony
 */
val PlusJakartaSansFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold),
)

val ReadexProFontFamily = FontFamily(
    Font(R.font.readex_pro, FontWeight.Normal),
    Font(R.font.readex_pro, FontWeight.Medium),
    Font(R.font.readex_pro, FontWeight.SemiBold),
    Font(R.font.readex_pro, FontWeight.Bold),
)

/**
 * Builds the full Material 3 Typography scale adjusted by the user's selected
 * [AppTextSize] (Small, Medium, Large, Extra Large) and active script direction.
 */
fun createJustUsTypography(
    textSize: AppTextSize = AppTextSize.MEDIUM,
    isArabic: Boolean = false,
): Typography {
    val scale = textSize.scale
    val displayFamily = if (isArabic) ReadexProFontFamily else PlusJakartaSansFontFamily
    val bodyFamily = ReadexProFontFamily

    fun scaledStyle(
        family: FontFamily,
        weight: FontWeight,
        sizeSp: Float,
        lineHeightSp: Float,
        letterSpacingSp: Float = 0f,
    ): TextStyle = TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = (sizeSp * scale).sp,
        lineHeight = (lineHeightSp * scale).sp,
        letterSpacing = if (isArabic) 0.sp else letterSpacingSp.sp,
    )

    return Typography(
        displayLarge = scaledStyle(displayFamily, FontWeight.SemiBold, 57f, 64f, -0.25f),
        displayMedium = scaledStyle(displayFamily, FontWeight.SemiBold, 45f, 52f, 0f),
        displaySmall = scaledStyle(displayFamily, FontWeight.SemiBold, 36f, 44f, 0f),

        headlineLarge = scaledStyle(displayFamily, FontWeight.SemiBold, 32f, 40f, -0.15f),
        headlineMedium = scaledStyle(displayFamily, FontWeight.SemiBold, 28f, 36f, 0f),
        headlineSmall = scaledStyle(displayFamily, FontWeight.Medium, 24f, 32f, 0f),

        titleLarge = scaledStyle(displayFamily, FontWeight.SemiBold, 22f, 28f, 0f),
        titleMedium = scaledStyle(displayFamily, FontWeight.Medium, 16f, 24f, 0.1f),
        titleSmall = scaledStyle(displayFamily, FontWeight.Medium, 14f, 20f, 0.1f),

        bodyLarge = scaledStyle(bodyFamily, FontWeight.Normal, 16f, 24f, 0.2f),
        bodyMedium = scaledStyle(bodyFamily, FontWeight.Normal, 14f, 20f, 0.2f),
        bodySmall = scaledStyle(bodyFamily, FontWeight.Normal, 12f, 16f, 0.3f),

        labelLarge = scaledStyle(displayFamily, FontWeight.Medium, 14f, 20f, 0.1f),
        labelMedium = scaledStyle(displayFamily, FontWeight.Medium, 12f, 16f, 0.35f),
        labelSmall = scaledStyle(displayFamily, FontWeight.Medium, 11f, 16f, 0.35f),
    )
}
