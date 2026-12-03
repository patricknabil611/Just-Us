package com.example.ui.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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

/**
 * Builds the 12 partner tag swatches harmonized toward [schemePrimary] and adapted for [darkTheme].
 */
fun buildHarmonizedPartnerPalette(
    schemePrimary: Color,
    darkTheme: Boolean,
): HarmonizedPartnerPalette {
    val swatches = PartnerColorId.entries.map { id ->
        val harmonizedSeed = harmonizeHue(
            designColor = Color(id.seedHex),
            sourceColor = schemePrimary,
        )
        if (darkTheme) {
            val accent = lerp(harmonizedSeed, Color.White, 0.24f)
            val container = lerp(harmonizedSeed, Color(0xFF161722), 0.72f)
            val onContainer = lerp(harmonizedSeed, Color.White, 0.78f)
            PartnerColorSwatch(
                id = id,
                accent = accent,
                container = container,
                onContainer = onContainer,
            )
        } else {
            val accent = harmonizedSeed
            val container = lerp(harmonizedSeed, Color.White, 0.84f)
            val onContainer = lerp(harmonizedSeed, Color(0xFF12131C), 0.56f)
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
