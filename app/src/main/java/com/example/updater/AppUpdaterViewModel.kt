package com.example.updater

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * App-scoped ViewModel orchestrating GitHub Releases update checks (manual & 12-hour app-open),
 * resumable APK downloads with size + SHA-256 + signing certificate verification, and
 * FileProvider-backed installation via Android's system Package Installer.
 */
class AppUpdaterViewModel(
    application: Application,
    private val preferencesRepository: UserPreferencesRepository,
) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val _uiState = MutableStateFlow(AppUpdateUiState())
    val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var autoCheckTriggeredThisLaunch = false

    init {
        viewModelScope.launch {
            preferencesRepository.userPreferences.collect { prefs ->
                _uiState.update { it.copy(lastCheckedAtMillis = prefs.lastUpdateCheckAtMillis) }
            }
        }
    }

    /**
     * Called once after app launch / unlock. Respects the user's "Check automatically on app open"
     * setting and strictly limits automatic checks to at most once every 12 hours.
     */
    fun maybeAutoCheckOnAppOpen(preferences: UserPreferences) {
        if (autoCheckTriggeredThisLaunch) return
        if (!UpdaterConfig.shouldRunAutoCheckOnOpen(
                autoCheckEnabled = preferences.autoCheckUpdatesOnOpen,
                lastCheckAtMillis = preferences.lastUpdateCheckAtMillis,
            )
        ) {
            return
        }
        autoCheckTriggeredThisLaunch = true
        checkForUpdates(manual = false)
    }

    fun checkForUpdates(manual: Boolean = true) {
        val currentStage = _uiState.value.stage
        if (currentStage is AppUpdateStage.Downloading || currentStage is AppUpdateStage.Verifying) {
            return
        }
        checkJob?.cancel()
        checkJob = viewModelScope.launch {
            if (!isNetworkAvailable(appContext)) {
                if (manual) {
                    _uiState.update { it.copy(stage = AppUpdateStage.Error(UpdateFailureReason.NoInternet)) }
                }
                return@launch
            }
            if (!UpdaterConfig.isConfigured()) {
                if (manual) {
                    _uiState.update { it.copy(stage = AppUpdateStage.Error(UpdateFailureReason.RepoNotConfigured)) }
                }
                return@launch
            }

            if (manual) {
                _uiState.update { it.copy(stage = AppUpdateStage.Checking) }
            }

            val result = GitHubReleasesClient.checkLatestRelease(
                installedVersionName = BuildConfig.VERSION_NAME,
            )
            val now = System.currentTimeMillis()
            when (result) {
                is UpdateCheckResult.UpToDate -> {
                    preferencesRepository.setLastUpdateCheckAtMillis(now)
                    if (manual || _uiState.value.stage !is AppUpdateStage.Idle) {
                        _uiState.update {
                            it.copy(
                                stage = AppUpdateStage.UpToDate(result.latestTag),
                                lastCheckedAtMillis = now,
                            )
                        }
                    } else {
                        _uiState.update { it.copy(lastCheckedAtMillis = now) }
                    }
                }
                is UpdateCheckResult.UpdateAvailable -> {
                    preferencesRepository.setLastUpdateCheckAtMillis(now)
                    val release = result.release
                    val existingFinalApk = resolveFinalApkFile(release.tagName)
                    val apkAsset = release.apkAsset
                    val alreadyDownloadedAndValid = existingFinalApk.exists() &&
                        apkAsset != null &&
                        (apkAsset.sizeBytes <= 0L || existingFinalApk.length() == apkAsset.sizeBytes)

                    if (alreadyDownloadedAndValid) {
                        val sigCheck = withContext(Dispatchers.IO) {
                            ApkSignatureVerifier.verifyDownloadedApk(appContext, existingFinalApk)
                        }
                        if (sigCheck is ApkVerificationResult.Verified) {
                            _uiState.update {
                                it.copy(
                                    stage = AppUpdateStage.ReadyToInstall(
                                        release = release,
                                        apkFilePath = existingFinalApk.absolutePath,
                                        checksumVerified = release.checksumAsset != null,
                                    ),
                                    lastCheckedAtMillis = now,
                                )
                            }
                            return@launch
                        } else {
                            existingFinalApk.delete()
                        }
                    }

                    val partial = inspectPartialDownload(release)
                    _uiState.update {
                        it.copy(
                            stage = AppUpdateStage.UpdateAvailable(
                                release = release,
                                partialDownload = partial,
                            ),
                            lastCheckedAtMillis = now,
                        )
                    }
                }
                is UpdateCheckResult.Failure -> {
                    if (manual) {
                        _uiState.update { it.copy(stage = AppUpdateStage.Error(result.reason)) }
                    }
                }
            }
        }
    }

    /**
     * Starts a fresh download or resumes from an existing `.part` file for the detected release.
     */
    fun startOrResumeDownload(release: GitHubReleaseInfo) {
        val apkAsset = release.apkAsset ?: run {
            _uiState.update { it.copy(stage = AppUpdateStage.Error(UpdateFailureReason.NoApkAsset, release)) }
            return
        }
        if (!isNetworkAvailable(appContext)) {
            _uiState.update {
                it.copy(
                    stage = AppUpdateStage.Error(
                        reason = UpdateFailureReason.NoInternet,
                        release = release,
                        partialDownload = inspectPartialDownload(release),
                    ),
                )
            }
            return
        }

        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            val partFile = resolvePartApkFile(release.tagName)
            val finalFile = resolveFinalApkFile(release.tagName)
            cleanupStaleUpdateFiles(keepBaseName = finalFile.name)

            val initialBytes = if (partFile.exists()) partFile.length() else 0L
            _uiState.update {
                it.copy(
                    stage = AppUpdateStage.Downloading(
                        release = release,
                        progress = DownloadProgress(
                            downloadedBytes = initialBytes,
                            totalBytes = apkAsset.sizeBytes,
                            resumedFromBytes = initialBytes,
                        ),
                    ),
                )
            }

            try {
                // Fetch optional SHA-256 checksum text before or during verification
                val expectedSha256 = release.checksumAsset?.let { checksumAsset ->
                    GitHubReleasesClient.fetchExpectedSha256(
                        checksumAsset = checksumAsset,
                        apkFileName = apkAsset.name,
                    )
                }

                val downloadResult = GitHubReleasesClient.downloadApkWithResume(
                    apkAsset = apkAsset,
                    partFile = partFile,
                    targetApkFile = finalFile,
                    expectedSha256 = expectedSha256,
                    onProgress = { progress ->
                        _uiState.update { state ->
                            if (state.stage is AppUpdateStage.Downloading) {
                                state.copy(stage = AppUpdateStage.Downloading(release, progress))
                            } else {
                                state
                            }
                        }
                    },
                    onVerifying = {
                        _uiState.update {
                            it.copy(
                                stage = AppUpdateStage.Verifying(
                                    release = release,
                                    verifyingChecksum = !expectedSha256.isNullOrBlank(),
                                ),
                            )
                        }
                    },
                )

                val verifiedFile = downloadResult.getOrElse { throwable ->
                    val failureReason = (throwable as? UpdateException)?.reason
                        ?: UpdateFailureReason.DownloadFailed(
                            detail = throwable.localizedMessage,
                            canResume = partFile.exists() && partFile.length() > 0L,
                        )
                    _uiState.update {
                        it.copy(
                            stage = AppUpdateStage.Error(
                                reason = failureReason,
                                release = release,
                                partialDownload = inspectPartialDownload(release),
                            ),
                        )
                    }
                    return@launch
                }

                // Verify package name AND signing certificate match the currently installed Just Us APK
                val signatureCheck = withContext(Dispatchers.IO) {
                    ApkSignatureVerifier.verifyDownloadedApk(appContext, verifiedFile)
                }
                when (signatureCheck) {
                    ApkVerificationResult.Verified -> {
                        val checksumVerified = !expectedSha256.isNullOrBlank()
                        if (ApkInstaller.canRequestPackageInstalls(appContext)) {
                            _uiState.update {
                                it.copy(
                                    stage = AppUpdateStage.ReadyToInstall(
                                        release = release,
                                        apkFilePath = verifiedFile.absolutePath,
                                        checksumVerified = checksumVerified,
                                    ),
                                )
                            }
                            launchInstaller(verifiedFile, release)
                        } else {
                            _uiState.update {
                                it.copy(
                                    stage = AppUpdateStage.NeedsInstallPermission(
                                        release = release,
                                        apkFilePath = verifiedFile.absolutePath,
                                        checksumVerified = checksumVerified,
                                    ),
                                )
                            }
                        }
                    }
                    is ApkVerificationResult.PackageNameMismatch -> {
                        verifiedFile.delete()
                        _uiState.update {
                            it.copy(
                                stage = AppUpdateStage.Error(
                                    reason = UpdateFailureReason.PackageNameMismatch(signatureCheck.foundPackageName),
                                    release = release,
                                ),
                            )
                        }
                    }
                    ApkVerificationResult.SignatureMismatch -> {
                        verifiedFile.delete()
                        _uiState.update {
                            it.copy(
                                stage = AppUpdateStage.Error(
                                    reason = UpdateFailureReason.SignatureMismatch,
                                    release = release,
                                ),
                            )
                        }
                    }
                    is ApkVerificationResult.UnreadableApk -> {
                        verifiedFile.delete()
                        _uiState.update {
                            it.copy(
                                stage = AppUpdateStage.Error(
                                    reason = UpdateFailureReason.DownloadFailed(signatureCheck.detail, canResume = false),
                                    release = release,
                                ),
                            )
                        }
                    }
                }
            } catch (_: CancellationException) {
                // Preserves partial `.part` file so user sees a Resume button immediately
                _uiState.update {
                    it.copy(
                        stage = AppUpdateStage.UpdateAvailable(
                            release = release,
                            partialDownload = inspectPartialDownload(release),
                        ),
                    )
                }
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
    }

    fun discardPartialDownload(release: GitHubReleaseInfo) {
        downloadJob?.cancel()
        viewModelScope.launch(Dispatchers.IO) {
            resolvePartApkFile(release.tagName).delete()
            resolveFinalApkFile(release.tagName).delete()
            _uiState.update {
                it.copy(
                    stage = AppUpdateStage.UpdateAvailable(
                        release = release,
                        partialDownload = null,
                    ),
                )
            }
        }
    }

    fun installReadyUpdate() {
        val stage = _uiState.value.stage
        val (release, apkPath, checksumVerified) = when (stage) {
            is AppUpdateStage.ReadyToInstall -> Triple(stage.release, stage.apkFilePath, stage.checksumVerified)
            is AppUpdateStage.NeedsInstallPermission -> Triple(stage.release, stage.apkFilePath, stage.checksumVerified)
            else -> return
        }
        val apkFile = File(apkPath)
        if (!apkFile.exists()) {
            _uiState.update { it.copy(stage = AppUpdateStage.UpdateAvailable(release)) }
            return
        }
        if (!ApkInstaller.canRequestPackageInstalls(appContext)) {
            _uiState.update {
                it.copy(stage = AppUpdateStage.NeedsInstallPermission(release, apkPath, checksumVerified))
            }
            return
        }
        _uiState.update {
            it.copy(stage = AppUpdateStage.ReadyToInstall(release, apkPath, checksumVerified))
        }
        launchInstaller(apkFile, release)
    }

    /**
     * Re-checks `canRequestPackageInstalls()` after returning from System Settings and
     * automatically opens Android's Package Installer once permission is granted.
     */
    fun onReturnedFromInstallPermissionSettings() {
        val stage = _uiState.value.stage as? AppUpdateStage.NeedsInstallPermission ?: return
        if (ApkInstaller.canRequestPackageInstalls(appContext)) {
            installReadyUpdate()
        }
    }

    fun dismissInstallPermissionPrompt() {
        val stage = _uiState.value.stage as? AppUpdateStage.NeedsInstallPermission ?: return
        _uiState.update {
            it.copy(
                stage = AppUpdateStage.ReadyToInstall(
                    release = stage.release,
                    apkFilePath = stage.apkFilePath,
                    checksumVerified = stage.checksumVerified,
                ),
            )
        }
    }

    private fun launchInstaller(apkFile: File, release: GitHubReleaseInfo) {
        val launched = ApkInstaller.launchPackageInstaller(appContext, apkFile)
        if (launched.isFailure) {
            _uiState.update {
                it.copy(
                    stage = AppUpdateStage.Error(
                        reason = UpdateFailureReason.InstallerLaunchFailed(launched.exceptionOrNull()?.localizedMessage),
                        release = release,
                    ),
                )
            }
        }
    }

    private fun resolveFinalApkFile(tagName: String): File {
        val dir = ApkInstaller.getUpdatesCacheDir(appContext)
        return File(dir, GitHubReleasesClient.buildSafeApkFileName(tagName))
    }

    private fun resolvePartApkFile(tagName: String): File {
        val dir = ApkInstaller.getUpdatesCacheDir(appContext)
        return File(dir, GitHubReleasesClient.buildSafeApkFileName(tagName) + ".part")
    }

    private fun inspectPartialDownload(release: GitHubReleaseInfo): PartialDownloadInfo? {
        val apkAsset = release.apkAsset ?: return null
        val partFile = resolvePartApkFile(release.tagName)
        if (!partFile.exists()) return null
        val length = partFile.length()
        if (length <= 0L) return null
        if (apkAsset.sizeBytes > 0L && length > apkAsset.sizeBytes) {
            partFile.delete()
            return null
        }
        return PartialDownloadInfo(
            tagName = release.tagName,
            assetName = apkAsset.name,
            downloadedBytes = length,
            totalBytes = apkAsset.sizeBytes,
        )
    }

    private fun cleanupStaleUpdateFiles(keepBaseName: String) {
        val dir = ApkInstaller.getUpdatesCacheDir(appContext)
        dir.listFiles()?.forEach { file ->
            if (file.name != keepBaseName && file.name != "$keepBaseName.part") {
                file.delete()
            }
        }
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    class Factory(
        private val application: Application,
        private val preferencesRepository: UserPreferencesRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(AppUpdaterViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return AppUpdaterViewModel(application, preferencesRepository) as T
        }
    }
}
