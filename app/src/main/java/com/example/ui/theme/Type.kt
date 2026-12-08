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
 * - Arimo: Google's metrically compatible open-source Arial typeface, designed for clear, effortless screen reading
 * - Noto Sans Arabic: clean, neutral sans-serif for crisp Arabic (RTL) readability
 */
val ArialFontFamily = FontFamily(
    Font(R.font.arimo, FontWeight.Normal),
    Font(R.font.arimo, FontWeight.Medium),
    Font(R.font.arimo, FontWeight.SemiBold),
    Font(R.font.arimo, FontWeight.Bold),
)

val NotoSansArabicFontFamily = FontFamily(
    Font(R.font.noto_sans_arabic, FontWeight.Normal),
    Font(R.font.noto_sans_arabic, FontWeight.Medium),
    Font(R.font.noto_sans_arabic, FontWeight.SemiBold),
    Font(R.font.noto_sans_arabic, FontWeight.Bold),
)

/**
 * Builds the full Material 3 Typography scale adjusted by the user's selected
 * [AppTextSize] (Small, Medium, Large, Extra Large) and active script direction,
 * tuned for comfortable, high-legibility reading.
 */
fun createJustUsTypography(
    textSize: AppTextSize = AppTextSize.MEDIUM,
    isArabic: Boolean = false,
): Typography {
    val scale = textSize.scale
    val activeFamily = if (isArabic) NotoSansArabicFontFamily else ArialFontFamily

    fun scaledStyle(
        weight: FontWeight,
        sizeSp: Float,
        lineHeightSp: Float,
        letterSpacingSp: Float = 0f,
    ): TextStyle = TextStyle(
        fontFamily = activeFamily,
        fontWeight = weight,
        fontSize = (sizeSp * scale).sp,
        lineHeight = (lineHeightSp * scale).sp,
        letterSpacing = if (isArabic) 0.sp else letterSpacingSp.sp,
    )

    return Typography(
        displayLarge = scaledStyle(FontWeight.Bold, 54f, 62f, 0f),
        displayMedium = scaledStyle(FontWeight.Bold, 42f, 50f, 0f),
        displaySmall = scaledStyle(FontWeight.Bold, 34f, 42f, 0f),

        headlineLarge = scaledStyle(FontWeight.Bold, 30f, 38f, 0f),
        headlineMedium = scaledStyle(FontWeight.Bold, 26f, 34f, 0f),
        headlineSmall = scaledStyle(FontWeight.SemiBold, 22f, 30f, 0f),

        titleLarge = scaledStyle(FontWeight.Bold, 21f, 28f, 0f),
        titleMedium = scaledStyle(FontWeight.SemiBold, 16.5f, 24f, 0.1f),
        titleSmall = scaledStyle(FontWeight.SemiBold, 14.5f, 21f, 0.1f),

        bodyLarge = scaledStyle(FontWeight.Normal, 16f, 24f, 0.15f),
        bodyMedium = scaledStyle(FontWeight.Normal, 14.5f, 22f, 0.15f),
        bodySmall = scaledStyle(FontWeight.Normal, 13f, 19f, 0.2f),

        labelLarge = scaledStyle(FontWeight.SemiBold, 14.5f, 20f, 0.1f),
        labelMedium = scaledStyle(FontWeight.Medium, 12.5f, 18f, 0.2f),
        labelSmall = scaledStyle(FontWeight.Medium, 11.5f, 16f, 0.2f),
    )
}

