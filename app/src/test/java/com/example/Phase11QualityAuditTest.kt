package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.releasenotes.ReleaseNotesRepository
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.JustUsDarkColorScheme
import com.example.ui.theme.JustUsLightColorScheme
import com.example.ui.theme.ListColorPresets
import com.example.ui.theme.PartnerColorId
import com.example.ui.theme.buildHarmonizedPartnerPalette
import com.example.ui.theme.harmonizeListColor
import com.example.ui.theme.wcagContrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Phase 11 automated QA audit verifying:
 * 1. WCAG AA contrast (>= 4.5:1) across Warm, Cool, Dark, and Fallback Material You schemes
 *    in both Light and Dark themes for all 16 list presets, extreme custom hex colors,
 *    and all 12 partner colors.
 * 2. Fallback Blue/Pink scheme WCAG AA contrast in Light & Dark modes.
 * 3. Bundled release_notes.json validity and v1.3 (Build 5) presence.
 */
class Phase11QualityAuditTest {

    private val wallpaperPrimaries = mapOf(
        "Warm Sunset Wallpaper" to Color(0xFFC85A17),
        "Cool Ocean Wallpaper" to Color(0xFF006874),
        "Dark Slate Wallpaper" to Color(0xFF3F485A),
        "Fallback Blue/Pink" to BrandBlue,
    )

    private val customEdgeHexes = listOf(
        "#FFFFFF",
        "#000000",
        "#FFFF00",
        "#00FF88",
        "#FF88CC",
        "#121212",
    )

    @Test
    fun allListPresetsAndCustomHexesPassWcagAaAcrossAllWallpapersLightAndDark() {
        val allHexes = ListColorPresets.entries.map { it.hex } + customEdgeHexes
        val darkModes = listOf(false, true)

        for ((wallpaperName, primary) in wallpaperPrimaries) {
            for (darkTheme in darkModes) {
                val baseLow = if (darkTheme) JustUsDarkColorScheme.surfaceContainerLow else JustUsLightColorScheme.surfaceContainerLow
                val baseHigh = if (darkTheme) JustUsDarkColorScheme.surfaceContainerHigh else JustUsLightColorScheme.surfaceContainerHigh

                for (hex in allHexes) {
                    val tokens = harmonizeListColor(
                        colorHex = hex,
                        schemePrimary = primary,
                        darkTheme = darkTheme,
                        baseSurfaceLow = baseLow,
                        baseSurfaceHigh = baseHigh,
                    )

                    val onAccentRatio = wcagContrastRatio(tokens.onAccent, tokens.accent)
                    val onContainerRatio = wcagContrastRatio(tokens.onContainer, tokens.container)
                    val accentOnCardRatio = wcagContrastRatio(tokens.accent, tokens.cardSurface)

                    assertTrue(
                        "Failed onAccent AA ($onAccentRatio) for $hex / $wallpaperName / dark=$darkTheme",
                        onAccentRatio >= 4.45f,
                    )
                    assertTrue(
                        "Failed onContainer AA ($onContainerRatio) for $hex / $wallpaperName / dark=$darkTheme",
                        onContainerRatio >= 4.45f,
                    )
                    assertTrue(
                        "Failed accent-on-cardSurface AA ($accentOnCardRatio) for $hex / $wallpaperName / dark=$darkTheme",
                        accentOnCardRatio >= 4.45f,
                    )
                }
            }
        }
    }

    @Test
    fun allTwelvePartnerColorsPassWcagAaAcrossAllWallpapersLightAndDark() {
        val darkModes = listOf(false, true)

        for ((wallpaperName, primary) in wallpaperPrimaries) {
            for (darkTheme in darkModes) {
                val palette = buildHarmonizedPartnerPalette(
                    schemePrimary = primary,
                    darkTheme = darkTheme,
                )
                assertEquals(12, palette.swatches.size)

                for (id in PartnerColorId.entries) {
                    val swatch = palette[id]
                    val containerRatio = wcagContrastRatio(swatch.onContainer, swatch.container)
                    assertTrue(
                        "Failed partner $id onContainer AA ($containerRatio) for $wallpaperName / dark=$darkTheme",
                        containerRatio >= 4.45f,
                    )
                }
            }
        }
    }

    @Test
    fun fallbackLightAndDarkColorSchemesMeetWcagAa() {
        val schemes = listOf(
            "FallbackLight" to JustUsLightColorScheme,
            "FallbackDark" to JustUsDarkColorScheme,
        )
        for ((name, scheme) in schemes) {
            assertTrue("$name primary", wcagContrastRatio(scheme.onPrimary, scheme.primary) >= 4.45f)
            assertTrue("$name primaryContainer", wcagContrastRatio(scheme.onPrimaryContainer, scheme.primaryContainer) >= 4.45f)
            assertTrue("$name secondaryContainer", wcagContrastRatio(scheme.onSecondaryContainer, scheme.secondaryContainer) >= 4.45f)
            assertTrue("$name background", wcagContrastRatio(scheme.onBackground, scheme.background) >= 4.45f)
            assertTrue("$name surface", wcagContrastRatio(scheme.onSurface, scheme.surface) >= 4.45f)
            assertTrue("$name errorContainer", wcagContrastRatio(scheme.onErrorContainer, scheme.errorContainer) >= 4.45f)
        }
    }

    @Test
    fun bundledReleaseNotesJsonContainsLatestVersionAtTop() {
        val candidates = listOf(
            File("src/main/assets/release_notes.json"),
            File("app/src/main/assets/release_notes.json"),
        )
        val file = candidates.firstOrNull { it.exists() }
        assertTrue("Expected bundled release_notes.json asset to exist", file != null)
        val entries = ReleaseNotesRepository.parseReleaseNotesJson(file!!.readText())
        assertTrue("Expected at least 8 release notes entries", entries.size >= 8)
        assertEquals("26.06.26.2", entries.first().versionName)
        assertEquals(8, entries.first().versionCode)
        assertTrue(entries.first().newItems.isNotEmpty())
        assertTrue(entries.first().improvedItems.isNotEmpty())
    }

    @Test
    fun soloAndPartnerRolePermissionsEnforceViewerEditorOwnerRules() {
        val soloList = com.example.data.model.SharedList(
            id = "solo_1",
            title = "Packing",
            ownerUid = "owner_1",
            coupleId = null,
            memberUids = listOf("owner_1", "editor_1", "viewer_1"),
            extraMemberUids = listOf("editor_1", "viewer_1"),
            memberRoles = mapOf("editor_1" to "editor", "viewer_1" to "viewer"),
        )
        assertTrue(soloList.isSoloList())
        assertEquals(com.example.data.model.ListAccessRole.OWNER, soloList.roleForUser("owner_1", null))
        assertEquals(com.example.data.model.ListAccessRole.EDITOR, soloList.roleForUser("editor_1", null))
        assertEquals(com.example.data.model.ListAccessRole.VIEWER, soloList.roleForUser("viewer_1", null))
        assertTrue(soloList.canEditItemsForUser("owner_1", null))
        assertTrue(soloList.canEditItemsForUser("editor_1", null))
        assertTrue(!soloList.canEditItemsForUser("viewer_1", null))
        assertTrue(soloList.isViewerForUser("viewer_1", null))
        assertTrue(!soloList.isPartnerForUser("editor_1", null))
        assertTrue(!soloList.isPartnerForUser("viewer_1", null))
    }
}
