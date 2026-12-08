package com.example.updater

import com.example.BuildConfig
import java.net.URI

/**
 * Single configuration file for Just Us GitHub Releases self-updates.
 *
 * Update [GITHUB_OWNER] and [GITHUB_REPO] to point at your repository.
 * - Public repos need no token.
 * - Private repos: add a read-only fine-grained token (`Contents: Read-only`)
 *   named `GITHUB_RELEASES_TOKEN` in the AI Studio Secrets panel.
 */
object UpdaterConfig {

    /** GitHub username or organization that owns the Just Us repository. */
    const val GITHUB_OWNER: String = "patricknabil611"

    /** GitHub repository name hosting Just Us Releases with signed .apk assets. */
    const val GITHUB_REPO: String = "Just-Us"

    /** GitHub REST API base URL (HTTPS only). */
    const val GITHUB_API_BASE_URL: String = "https://api.github.com"

    /** GitHub REST API version header. */
    const val GITHUB_API_VERSION: String = "2022-11-28"

    /** App-open automatic check throttle: at most once every 12 hours. */
    const val AUTO_CHECK_INTERVAL_MILLIS: Long = 12L * 60L * 60L * 1000L

    /** Daily WorkManager background check interval. */
    const val DAILY_WORK_INTERVAL_HOURS: Long = 24L

    /** Unique WorkManager job name for daily background update checks. */
    const val DAILY_UPDATE_WORK_NAME: String = "just_us_daily_update_check"

    /** Private cache subdirectory strictly matched in res/xml/updater_file_paths.xml. */
    const val UPDATE_CACHE_SUBDIR: String = "app_updates"

    /** Placeholder value written in .env.example; treated as unconfigured (public repo mode). */
    private const val TOKEN_PLACEHOLDER: String = "GITHUB_RELEASES_TOKEN_OPTIONAL_PRIVATE_REPO"

    /** Network connect / read timeouts for API and asset downloads. */
    const val CONNECT_TIMEOUT_MS: Int = 15_000
    const val READ_TIMEOUT_MS: Int = 30_000

    /** Maximum HTTP redirects allowed when following GitHub asset CDN redirects. */
    const val MAX_REDIRECTS: Int = 5

    val repoSlug: String
        get() = "$GITHUB_OWNER/$GITHUB_REPO"

    val latestReleaseApiUrl: String
        get() = "$GITHUB_API_BASE_URL/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    fun isConfigured(): Boolean =
        GITHUB_OWNER.isNotBlank() &&
            GITHUB_REPO.isNotBlank() &&
            !GITHUB_OWNER.contains("your-", ignoreCase = true) &&
            !GITHUB_REPO.contains("your-", ignoreCase = true)

    /**
     * Returns the configured read-only GitHub token from BuildConfig (via Secrets panel / .env),
     * or null when using a public repository without a token.
     */
    fun resolveAuthToken(): String? {
        val raw = runCatching { BuildConfig.GITHUB_RELEASES_TOKEN }.getOrDefault("").trim()
        if (raw.isEmpty() || raw == TOKEN_PLACEHOLDER) return null
        return raw
    }

    /**
     * Allowlist check for HTTPS download URLs and redirects from GitHub Releases.
     */
    fun isAllowedDownloadUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        return host == "api.github.com" ||
            host == "github.com" ||
            host == "objects.githubusercontent.com" ||
            host == "release-assets.githubusercontent.com" ||
            host.endsWith(".githubusercontent.com")
    }

    /**
     * Auth token must ONLY be sent to api.github.com — never forwarded to S3/Azure/CDN redirects.
     */
    fun shouldAttachAuthHeader(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) &&
            uri.host.equals("api.github.com", ignoreCase = true)
    }

    /**
     * Returns true when an automatic app-open check is permitted (enabled and at least 12h elapsed).
     */
    fun shouldRunAutoCheckOnOpen(
        autoCheckEnabled: Boolean,
        lastCheckAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        if (!autoCheckEnabled) return false
        if (lastCheckAtMillis <= 0L) return true
        return (nowMillis - lastCheckAtMillis) >= AUTO_CHECK_INTERVAL_MILLIS
    }
}
