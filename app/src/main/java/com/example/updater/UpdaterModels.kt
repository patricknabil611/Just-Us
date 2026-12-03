package com.example.updater

import androidx.compose.runtime.Immutable

@Immutable
data class GitHubReleaseAsset(
    val id: Long,
    val name: String,
    val sizeBytes: Long,
    val apiUrl: String,
    val browserDownloadUrl: String,
    val contentType: String,
)

@Immutable
data class GitHubReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val body: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkAsset: GitHubReleaseAsset?,
    val checksumAsset: GitHubReleaseAsset?,
) {
    val displayVersion: String
        get() = tagName.trim().ifEmpty { releaseName.trim() }
}

@Immutable
data class DownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val resumedFromBytes: Long = 0L,
) {
    val fraction: Float?
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }

    val percent: Int?
        get() = fraction?.let { (it * 100f).toInt().coerceIn(0, 100) }
}

@Immutable
data class PartialDownloadInfo(
    val tagName: String,
    val assetName: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
)

@Immutable
sealed interface UpdateFailureReason {
    data object NoInternet : UpdateFailureReason
    data class RateLimited(val retryAfterMinutes: Int?) : UpdateFailureReason
    data object RepoNotConfigured : UpdateFailureReason
    data object RepoNotFoundOrUnauthorized : UpdateFailureReason
    data object NoApkAsset : UpdateFailureReason
    data class DownloadFailed(val detail: String? = null, val canResume: Boolean = false) : UpdateFailureReason
    data class FileSizeMismatch(val expectedBytes: Long, val actualBytes: Long) : UpdateFailureReason
    data object ChecksumMismatch : UpdateFailureReason
    data class PackageNameMismatch(val foundPackageName: String?) : UpdateFailureReason
    data object SignatureMismatch : UpdateFailureReason
    data class InstallerLaunchFailed(val detail: String? = null) : UpdateFailureReason
}

sealed interface UpdateCheckResult {
    data class UpToDate(val latestTag: String) : UpdateCheckResult
    data class UpdateAvailable(val release: GitHubReleaseInfo) : UpdateCheckResult
    data class Failure(val reason: UpdateFailureReason) : UpdateCheckResult
}

@Immutable
sealed interface AppUpdateStage {
    data object Idle : AppUpdateStage
    data object Checking : AppUpdateStage
    data class UpToDate(val latestTag: String) : AppUpdateStage
    data class UpdateAvailable(
        val release: GitHubReleaseInfo,
        val partialDownload: PartialDownloadInfo? = null,
    ) : AppUpdateStage
    data class Downloading(
        val release: GitHubReleaseInfo,
        val progress: DownloadProgress,
    ) : AppUpdateStage
    data class Verifying(
        val release: GitHubReleaseInfo,
        val verifyingChecksum: Boolean,
    ) : AppUpdateStage
    data class ReadyToInstall(
        val release: GitHubReleaseInfo,
        val apkFilePath: String,
        val checksumVerified: Boolean,
    ) : AppUpdateStage
    data class NeedsInstallPermission(
        val release: GitHubReleaseInfo,
        val apkFilePath: String,
        val checksumVerified: Boolean,
    ) : AppUpdateStage
    data class Error(
        val reason: UpdateFailureReason,
        val release: GitHubReleaseInfo? = null,
        val partialDownload: PartialDownloadInfo? = null,
    ) : AppUpdateStage
}

@Immutable
data class AppUpdateUiState(
    val stage: AppUpdateStage = AppUpdateStage.Idle,
    val lastCheckedAtMillis: Long = 0L,
) {
    val hasUpdateAvailable: Boolean
        get() = stage is AppUpdateStage.UpdateAvailable ||
            stage is AppUpdateStage.Downloading ||
            stage is AppUpdateStage.Verifying ||
            stage is AppUpdateStage.ReadyToInstall ||
            stage is AppUpdateStage.NeedsInstallPermission
}
