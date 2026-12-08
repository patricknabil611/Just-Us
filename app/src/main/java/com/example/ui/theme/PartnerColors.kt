package com.example.ui.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.example.R
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Fixed 12-color partner identity palette.
 * Unlike the app surface scheme, partner colors keep their recognizable hue identity
 * across wallpaper changes while gently harmonizing with the active theme primary.
 */
enum class PartnerColorId(
    val seedHex: Long,
    @StringRes val labelRes: Int,
) {
    COBALT(0xFF2F5BEA, R.string.partner_color_cobalt),
    ROSE(0xFFFF6FA5, R.string.partner_color_rose),
    CORAL(0xFFF26B4E, R.string.partner_color_coral),
    AMBER(0xFFD99100, R.string.partner_color_amber),
    EMERALD(0xFF1E9E6B, R.string.partner_color_emerald),
    TEAL(0xFF0E9AA7, R.string.partner_color_teal),
    SKY(0xFF2B8AE2, R.string.partner_color_sky),
    VIOLET(0xFF7C5CFA, R.string.partner_color_violet),
    BERRY(0xFFC84B9E, R.string.partner_color_berry),
    TERRACOTTA(0xFFC2654A, R.string.partner_color_terracotta),
    SAGE(0xFF5E8C61, R.string.partner_color_sage),
    SLATE(0xFF5A6B8C, R.string.partner_color_slate),
}

@Immutable
data class PartnerColorSwatch(
    val id: PartnerColorId,
    val accent: Color,
    val container: Color,
    val onContainer: Color,
)

@Immutable
data class HarmonizedPartnerPalette(
    val swatches: List<PartnerColorSwatch>,
) {
    operator fun get(id: PartnerColorId): PartnerColorSwatch {
        return swatches.first { it.id == id }
    }
}

internal const val WCAG_AA_TEXT_CONTRAST = 4.5f
internal const val WCAG_AA_UI_CONTRAST = 3.0f
private val DARK_INK = Color(0xFF10121B)

/**
 * Computes WCAG 2.1 relative contrast ratio in [1.0, 21.0] between two opaque colors.
 */
fun wcagContrastRatio(foreground: Color, background: Color): Float {
    val l1 = foreground.luminance()
    val l2 = background.luminance()
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/**
 * Picks dark ink or pure white depending on whichever yields higher WCAG contrast on [background].
 */
internal fun pickAccessibleOnColor(background: Color): Color {
    val darkContrast = wcagContrastRatio(DARK_INK, background)
    val whiteContrast = wcagContrastRatio(Color.White, background)
    return if (darkContrast >= whiteContrast) DARK_INK else Color.White
}

/**
 * Nudges [foreground] toward [targetExtreme] (dark ink or white) until WCAG contrast against
 * [background] reaches at least [minRatio], preserving as much hue saturation as possible.
 */
internal fun ensureMinContrast(
    foreground: Color,
    background: Color,
    minRatio: Float = WCAG_AA_TEXT_CONTRAST,
    preferLighten: Boolean = background.luminance() < 0.5f,
): Color {
    if (wcagContrastRatio(foreground, background) >= minRatio) return foreground
    val target = if (preferLighten) Color.White else DARK_INK
    var low = 0f
    var high = 1f
    var best = target
    repeat(12) {
        val mid = (low + high) * 0.5f
        val candidate = lerp(foreground, target, mid)
        if (wcagContrastRatio(candidate, background) >= minRatio) {
            best = candidate
            high = mid
        } else {
            low = mid
        }
    }
    return if (wcagContrastRatio(best, background) >= minRatio) {
        best
    } else {
        pickAccessibleOnColor(background)
    }
}

/**
 * Builds the 12 partner tag swatches harmonized toward [schemePrimary] and adapted for [darkTheme],
 * with mathematically verified WCAG AA contrast on every container and surface.
 */
fun buildHarmonizedPartnerPalette(
    schemePrimary: Color,
    darkTheme: Boolean,
): HarmonizedPartnerPalette {
    val referenceSurface = if (darkTheme) Color(0xFF141520) else Color(0xFFF6F7FB)
    val swatches = PartnerColorId.entries.map { id ->
        val harmonizedSeed = harmonizeHue(
            designColor = Color(id.seedHex),
            sourceColor = schemePrimary,
        )
        if (darkTheme) {
            val rawAccent = lerp(harmonizedSeed, Color.White, 0.28f)
            val accent = ensureMinContrast(
                foreground = rawAccent,
                background = referenceSurface,
                minRatio = WCAG_AA_TEXT_CONTRAST,
                preferLighten = true,
            )
            val container = lerp(harmonizedSeed, Color(0xFF161722), 0.74f)
            val onContainer = ensureMinContrast(
                foreground = lerp(harmonizedSeed, Color.White, 0.82f),
                background = container,
                minRatio = WCAG_AA_TEXT_CONTRAST,
                preferLighten = true,
            )
            PartnerColorSwatch(
                id = id,
                accent = accent,
                container = container,
                onContainer = onContainer,
            )
        } else {
            val accent = ensureMinContrast(
                foreground = harmonizedSeed,
                background = referenceSurface,
                minRatio = WCAG_AA_UI_CONTRAST,
                preferLighten = false,
            )
            val container = lerp(harmonizedSeed, Color.White, 0.85f)
            val onContainer = ensureMinContrast(
                foreground = lerp(harmonizedSeed, DARK_INK, 0.58f),
                background = container,
                minRatio = WCAG_AA_TEXT_CONTRAST,
                preferLighten = false,
            )
            PartnerColorSwatch(
                id = id,
                accent = accent,
                container = container,
                onContainer = onContainer,
            )
        }
    }
    return HarmonizedPartnerPalette(swatches)
}

/**
 * Shifts the hue of [designColor] up to 15 degrees toward [sourceColor] (Material color
 * harmonization principle), preserving identity while feeling native to the active wallpaper scheme.
 */
internal fun harmonizeHue(designColor: Color, sourceColor: Color): Color {
    val designHsl = colorToHsl(designColor)
    val sourceHsl = colorToHsl(sourceColor)

    val diff = shortestHueDelta(designHsl[0], sourceHsl[0])
    val shift = (diff * 0.35f).coerceIn(-15f, 15f)
    val harmonizedHue = (designHsl[0] + shift + 360f) % 360f

    return hslToColor(
        hue = harmonizedHue,
        saturation = designHsl[1],
        lightness = designHsl[2],
    )
}

private fun shortestHueDelta(fromHue: Float, toHue: Float): Float {
    val raw = ((toHue - fromHue) % 360f + 540f) % 360f - 180f
    return raw
}

internal fun colorToHsl(color: Color): FloatArray {
    val r = color.red
    val g = color.green
    val b = color.blue
    val maxVal = max(r, max(g, b))
    val minVal = min(r, min(g, b))
    val delta = maxVal - minVal
    val lightness = (maxVal + minVal) / 2f

    if (delta == 0f) {
        return floatArrayOf(0f, 0f, lightness)
    }

    val saturation = delta / (1f - abs(2f * lightness - 1f))
    val rawHue = when (maxVal) {
        r -> ((g - b) / delta) % 6f
        g -> ((b - r) / delta) + 2f
        else -> ((r - g) / delta) + 4f
    }
    val hue = ((rawHue * 60f) + 360f) % 360f
    return floatArrayOf(hue, saturation.coerceIn(0f, 1f), lightness.coerceIn(0f, 1f))
}

internal fun hslToColor(hue: Float, saturation: Float, lightness: Float): Color {
    val c = (1f - abs(2f * lightness - 1f)) * saturation
    val x = c * (1f - abs(((hue / 60f) % 2f) - 1f))
    val m = lightness - c / 2f

    val (r1, g1, b1) = when {
        hue < 60f -> Triple(c, x, 0f)
        hue < 120f -> Triple(x, c, 0f)
        hue < 180f -> Triple(0f, c, x)
        hue < 240f -> Triple(0f, x, c)
        hue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

val LocalPartnerColors = staticCompositionLocalOf {
    buildHarmonizedPartnerPalette(
        schemePrimary = BrandBlue,
        darkTheme = false,
    )
}
