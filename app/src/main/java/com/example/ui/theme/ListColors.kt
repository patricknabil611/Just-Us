package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 16 curated Material You Pro preset list colors.
 * Stored in Firestore as their chosen hex string (#RRGGBB), and harmonized with the active
 * dynamic/fallback theme primary in the UI.
 */
@Immutable
data class ListColorPreset(
    val hex: String,
    val name: String,
)

object ListColorPresets {
    val entries: List<ListColorPreset> = listOf(
        ListColorPreset("#2F5BEA", "Cobalt"),
        ListColorPreset("#FF6FA5", "Rose"),
        ListColorPreset("#F26B4E", "Coral"),
        ListColorPreset("#D99100", "Amber"),
        ListColorPreset("#1E9E6B", "Emerald"),
        ListColorPreset("#0E9AA7", "Teal"),
        ListColorPreset("#2B8AE2", "Sky"),
        ListColorPreset("#7C5CFA", "Violet"),
        ListColorPreset("#C84B9E", "Berry"),
        ListColorPreset("#C2654A", "Terracotta"),
        ListColorPreset("#5E8C61", "Sage"),
        ListColorPreset("#5A6B8C", "Slate"),
        ListColorPreset("#4B4DED", "Indigo"),
        ListColorPreset("#17A589", "Mint"),
        ListColorPreset("#E67E22", "Marigold"),
        ListColorPreset("#8E44AD", "Plum"),
    )

    const val DEFAULT_HEX = "#2F5BEA"
}

@Immutable
data class HarmonizedListColorTokens(
    val sourceHex: String,
    val accent: Color,
    val onAccent: Color,
    val container: Color,
    val onContainer: Color,
    val cardSurface: Color,
    val appBarSurface: Color,
    val appBarScrolledSurface: Color,
)

private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")

fun isValidHexColor(hex: String): Boolean = HEX_COLOR_REGEX.matches(hex.trim())

fun normalizeHexColor(hex: String, fallback: String = ListColorPresets.DEFAULT_HEX): String {
    val trimmed = hex.trim()
    val prefixed = if (trimmed.startsWith("#")) trimmed else "#$trimmed"
    return if (HEX_COLOR_REGEX.matches(prefixed)) {
        prefixed.uppercase(Locale.US)
    } else {
        fallback
    }
}

fun parseHexColor(hex: String, fallback: Color = BrandBlue): Color {
    val normalized = normalizeHexColor(hex, fallback = "")
    if (normalized.isEmpty()) return fallback
    return try {
        val rgb = normalized.substring(1).toLong(16)
        Color(0xFF000000L or rgb)
    } catch (_: NumberFormatException) {
        fallback
    }
}

fun colorToHex(color: Color): String {
    val r = (color.red * 255f).roundToInt().coerceIn(0, 255)
    val g = (color.green * 255f).roundToInt().coerceIn(0, 255)
    val b = (color.blue * 255f).roundToInt().coerceIn(0, 255)
    return String.format(Locale.US, "#%02X%02X%02X", r, g, b)
}

/**
 * Returns a sortable hue value [0f..360f] for ordering lists visually by color spectrum.
 */
fun listColorHueSortKey(colorHex: String): Float {
    val color = parseHexColor(colorHex)
    val hsl = colorToHsl(color)
    return if (hsl[1] < 0.08f) 361f + hsl[2] else hsl[0]
}

/**
 * Harmonizes a stored list hex color toward the current Material 3 color scheme primary
 * and builds tonal surfaces for cards and the list detail collapsing top app bar.
 */
@Composable
fun rememberHarmonizedListColors(colorHex: String): HarmonizedListColorTokens {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    val schemePrimary = scheme.primary
    val surfaceLow = scheme.surfaceContainerLow
    val surfaceHigh = scheme.surfaceContainerHigh

    return remember(colorHex, schemePrimary, isDark, surfaceLow, surfaceHigh) {
        harmonizeListColor(
            colorHex = colorHex,
            schemePrimary = schemePrimary,
            darkTheme = isDark,
            baseSurfaceLow = surfaceLow,
            baseSurfaceHigh = surfaceHigh,
        )
    }
}

fun harmonizeListColor(
    colorHex: String,
    schemePrimary: Color,
    darkTheme: Boolean,
    baseSurfaceLow: Color,
    baseSurfaceHigh: Color,
): HarmonizedListColorTokens {
    val normalized = normalizeHexColor(colorHex)
    val rawColor = parseHexColor(normalized)
    val harmonized = harmonizeHue(designColor = rawColor, sourceColor = schemePrimary)

    return if (darkTheme) {
        val cardSurface = lerp(baseSurfaceLow, harmonized, 0.14f)
        val rawAccent = lerp(harmonized, Color.White, 0.26f)
        val accent = ensureMinContrast(
            foreground = rawAccent,
            background = cardSurface,
            minRatio = WCAG_AA_TEXT_CONTRAST,
            preferLighten = true,
        )
        val onAccent = pickAccessibleOnColor(accent)
        val container = lerp(harmonized, Color(0xFF151722), 0.72f)
        val onContainer = ensureMinContrast(
            foreground = lerp(harmonized, Color.White, 0.82f),
            background = container,
            minRatio = WCAG_AA_TEXT_CONTRAST,
            preferLighten = true,
        )
        val appBarSurface = lerp(baseSurfaceLow, harmonized, 0.24f)
        val appBarScrolledSurface = lerp(baseSurfaceHigh, harmonized, 0.32f)
        HarmonizedListColorTokens(
            sourceHex = normalized,
            accent = accent,
            onAccent = onAccent,
            container = container,
            onContainer = onContainer,
            cardSurface = cardSurface,
            appBarSurface = appBarSurface,
            appBarScrolledSurface = appBarScrolledSurface,
        )
    } else {
        val cardSurface = lerp(baseSurfaceLow, harmonized, 0.08f)
        // Ensure accent itself is readable as text & iconography on cardSurface (AA 4.5:1)
        val accent = ensureMinContrast(
            foreground = harmonized,
            background = cardSurface,
            minRatio = WCAG_AA_TEXT_CONTRAST,
            preferLighten = false,
        )
        val onAccent = pickAccessibleOnColor(accent)
        val container = lerp(harmonized, Color.White, 0.85f)
        val onContainer = ensureMinContrast(
            foreground = lerp(harmonized, Color(0xFF10121B), 0.58f),
            background = container,
            minRatio = WCAG_AA_TEXT_CONTRAST,
            preferLighten = false,
        )
        val appBarSurface = lerp(Color.White, harmonized, 0.14f)
        val appBarScrolledSurface = lerp(Color.White, harmonized, 0.22f)
        HarmonizedListColorTokens(
            sourceHex = normalized,
            accent = accent,
            onAccent = onAccent,
            container = container,
            onContainer = onContainer,
            cardSurface = cardSurface,
            appBarSurface = appBarSurface,
            appBarScrolledSurface = appBarScrolledSurface,
        )
    }
}
