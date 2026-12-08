package com.example

import com.example.updater.GitHubReleasesClient
import com.example.updater.SemanticVersion
import com.example.updater.UpdaterConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterLogicTest {

    @Test
    fun semanticVersion_comparesTagsCorrectly() {
        assertTrue(SemanticVersion.isNewerVersion("v1.3.0", "1.2"))
        assertTrue(SemanticVersion.isNewerVersion("v1.10.0", "1.2.9"))
        assertTrue(SemanticVersion.isNewerVersion("2.0", "1.9.9"))
        assertTrue(SemanticVersion.isNewerVersion("v1.2.1", "1.2"))
        assertFalse(SemanticVersion.isNewerVersion("v1.2.0", "1.2"))
        assertFalse(SemanticVersion.isNewerVersion("v1.2", "1.2.0"))
        assertFalse(SemanticVersion.isNewerVersion("v1.1.9", "1.2"))

        // Pre-release versions are older than final release of the same X.Y.Z
        assertFalse(SemanticVersion.isNewerVersion("v1.2.0-beta.1", "1.2.0"))
        assertTrue(SemanticVersion.isNewerVersion("v1.2.0", "1.2.0-beta.1"))
        assertTrue(SemanticVersion.isNewerVersion("v1.2.0-beta.2", "1.2.0-beta.1"))
        assertTrue(SemanticVersion.isNewerVersion("v1.2.0-rc.1", "1.2.0-beta.9"))

        // 4-part calendar/build version numbers (e.g. 26.06.26.0 -> 26.06.26.1)
        assertTrue(SemanticVersion.isNewerVersion("26.06.26.1", "26.06.26.0"))
        assertTrue(SemanticVersion.isNewerVersion("v26.06.26.10", "26.06.26.2"))
        assertTrue(SemanticVersion.isNewerVersion("26.06.26.0", "1.3"))
        assertFalse(SemanticVersion.isNewerVersion("26.06.26.0", "26.06.26.0"))
        assertFalse(SemanticVersion.isNewerVersion("v26.06.26.0", "26.06.26.1"))
    }

    @Test
    fun parseLatestReleaseJson_extractsApkAndMatchingSha256Asset() {
        val raw = """
            {
              "tag_name": "v1.3.0",
              "name": "Just Us v1.3.0",
              "body": "### What's New\n- Faster sync\n- New widget",
              "published_at": "2026-12-10T10:00:00Z",
              "html_url": "https://github.com/patricknabil/just-us/releases/tag/v1.3.0",
              "assets": [
                {
                  "id": 101,
                  "name": "just-us-v1.3.0-release.apk",
                  "size": 18432000,
                  "url": "https://api.github.com/repos/patricknabil/just-us/releases/assets/101",
                  "browser_download_url": "https://github.com/patricknabil/just-us/releases/download/v1.3.0/just-us-v1.3.0-release.apk",
                  "content_type": "application/vnd.android.package-archive"
                },
                {
                  "id": 102,
                  "name": "just-us-v1.3.0-release.apk.sha256",
                  "size": 96,
                  "url": "https://api.github.com/repos/patricknabil/just-us/releases/assets/102",
                  "browser_download_url": "https://github.com/patricknabil/just-us/releases/download/v1.3.0/just-us-v1.3.0-release.apk.sha256",
                  "content_type": "text/plain"
                }
              ]
            }
        """.trimIndent()

        val release = GitHubReleasesClient.parseLatestReleaseJson(raw)
        assertNotNull(release)
        assertEquals("v1.3.0", release!!.tagName)
        assertEquals("just-us-v1.3.0-release.apk", release.apkAsset?.name)
        assertEquals(18_432_000L, release.apkAsset?.sizeBytes)
        assertEquals("just-us-v1.3.0-release.apk.sha256", release.checksumAsset?.name)
        assertTrue(release.body.contains("Faster sync"))
    }

    @Test
    fun parseSha256Checksum_supportsMultiLineAndSingleLineFormats() {
        val hashA = "a".repeat(64)
        val hashB = "b".repeat(64)

        val multiLine = """
            $hashA  other-file.zip
            $hashB *just-us-v1.3.0-release.apk
        """.trimIndent()
        assertEquals(
            hashB,
            GitHubReleasesClient.parseSha256Checksum(multiLine, "just-us-v1.3.0-release.apk"),
        )

        val singleLine = hashA.uppercase()
        assertEquals(
            hashA,
            GitHubReleasesClient.parseSha256Checksum(singleLine, "just-us-v1.3.0-release.apk"),
        )

        assertNull(GitHubReleasesClient.parseSha256Checksum("not-a-valid-hash", "app.apk"))
    }

    @Test
    fun updaterConfig_enforcesHttpsHostAllowlistAuthBoundaryAnd12HourThrottle() {
        // Allowed GitHub HTTPS hosts
        assertTrue(UpdaterConfig.isAllowedDownloadUrl("https://api.github.com/repos/a/b/releases/latest"))
        assertTrue(UpdaterConfig.isAllowedDownloadUrl("https://github.com/a/b/releases/download/v1.2/app.apk"))
        assertTrue(UpdaterConfig.isAllowedDownloadUrl("https://objects.githubusercontent.com/signed-url"))
        assertTrue(UpdaterConfig.isAllowedDownloadUrl("https://release-assets.githubusercontent.com/file"))

        // Rejected non-HTTPS or untrusted hosts
        assertFalse(UpdaterConfig.isAllowedDownloadUrl("http://github.com/a/b/app.apk"))
        assertFalse(UpdaterConfig.isAllowedDownloadUrl("https://evil.example.com/app.apk"))
        assertFalse(UpdaterConfig.isAllowedDownloadUrl("https://github.com.evil.com/app.apk"))

        // Auth header only attached to api.github.com, never CDN redirects
        assertTrue(UpdaterConfig.shouldAttachAuthHeader("https://api.github.com/repos/a/b/releases/assets/1"))
        assertFalse(UpdaterConfig.shouldAttachAuthHeader("https://objects.githubusercontent.com/signed-url"))
        assertFalse(UpdaterConfig.shouldAttachAuthHeader("https://github.com/a/b/releases/download/v1.2/app.apk"))

        // 12-hour app-open check throttle
        val now = 1_750_000_000_000L
        assertTrue(UpdaterConfig.shouldRunAutoCheckOnOpen(true, 0L, now))
        assertFalse(UpdaterConfig.shouldRunAutoCheckOnOpen(false, 0L, now))
        assertFalse(
            UpdaterConfig.shouldRunAutoCheckOnOpen(
                autoCheckEnabled = true,
                lastCheckAtMillis = now - (11L * 60 * 60 * 1000),
                nowMillis = now,
            ),
        )
        assertTrue(
            UpdaterConfig.shouldRunAutoCheckOnOpen(
                autoCheckEnabled = true,
                lastCheckAtMillis = now - (12L * 60 * 60 * 1000),
                nowMillis = now,
            ),
        )
    }

    @Test
    fun buildSafeApkFileName_preventsPathTraversal() {
        val safe = GitHubReleasesClient.buildSafeApkFileName("../../etc/passwd")
        assertFalse(safe.contains("/"))
        assertFalse(safe.contains(".."))
        assertTrue(safe.endsWith(".apk"))
    }
}
