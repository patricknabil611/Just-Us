package com.example.ui.screens.settings

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.data.export.AppCacheManager
import com.example.data.preferences.UserPreferences
import com.example.updater.AppUpdateStage
import com.example.updater.AppUpdateUiState
import com.example.updater.GitHubReleaseInfo
import com.example.updater.PartialDownloadInfo
import com.example.updater.UpdateFailureReason
import com.example.updater.UpdaterConfig

@Composable
internal fun UpdatesSettingsSection(
    preferences: UserPreferences,
    updateState: AppUpdateUiState,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onAutoCheckOnOpenChange: (Boolean) -> Unit,
    onDailyBackgroundCheckChange: (Boolean) -> Unit,
    onStartOrResumeDownload: (GitHubReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onDiscardPartialDownload: (GitHubReleaseInfo) -> Unit,
    onInstallReadyUpdate: () -> Unit,
    onOpenUnknownSourcesSettings: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current

    val sectionSummary = when (val stage = updateState.stage) {
        is AppUpdateStage.UpdateAvailable -> stringResource(
            R.string.updates_summary_available,
            stage.release.displayVersion,
        )
        is AppUpdateStage.Downloading -> stringResource(
            R.string.updates_summary_downloading,
            stage.release.displayVersion,
        )
        is AppUpdateStage.ReadyToInstall -> stringResource(
            R.string.updates_summary_available,
            stage.release.displayVersion,
        )
        is AppUpdateStage.NeedsInstallPermission -> stringResource(
            R.string.updates_summary_available,
            stage.release.displayVersion,
        )
        else -> stringResource(
            R.string.settings_updates_summary,
            BuildConfig.VERSION_NAME,
            BuildConfig.VERSION_CODE,
        )
    }

    ExpandableSettingsSection(
        title = stringResource(R.string.settings_section_updates),
        summary = sectionSummary,
        icon = Icons.Outlined.SystemUpdate,
        iconContainerColor = if (updateState.hasUpdateAvailable) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        iconTint = if (updateState.hasUpdateAvailable) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        },
        expanded = expanded,
        onToggleExpanded = onToggleExpanded,
        testTagPrefix = "updates",
    ) {
        // Current version & last checked header
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.settings_updates_current_version,
                        BuildConfig.VERSION_NAME,
                        BuildConfig.VERSION_CODE,
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val lastCheckedText = if (updateState.lastCheckedAtMillis > 0L) {
                    val relative = DateUtils.getRelativeTimeSpanString(
                        updateState.lastCheckedAtMillis,
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS,
                    ).toString()
                    stringResource(R.string.updates_last_checked, relative)
                } else {
                    stringResource(R.string.updates_never_checked)
                }
                Text(
                    text = lastCheckedText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.updates_source_repo, UpdaterConfig.repoSlug),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Check for updates button
        val isChecking = updateState.stage is AppUpdateStage.Checking
        val isBusyDownloading = updateState.stage is AppUpdateStage.Downloading ||
            updateState.stage is AppUpdateStage.Verifying
        FilledTonalButton(
            onClick = onCheckForUpdates,
            enabled = !isChecking && !isBusyDownloading,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("updates_check_button"),
        ) {
            if (isChecking) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(text = stringResource(R.string.updates_checking_label))
            } else {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.updates_check_now_button))
            }
        }

        // Dynamic status card (Up to date / Update available / Downloading / Verifying / Ready / Error)
        AnimatedContent(
            targetState = updateState.stage,
            transitionSpec = {
                JustUsMotion.fadeThroughEnter(reduceMotion) togetherWith
                    JustUsMotion.fadeThroughExit(reduceMotion)
            },
            label = "updater_stage_card",
        ) { stage ->
            when (stage) {
                AppUpdateStage.Idle, AppUpdateStage.Checking -> {
                    Spacer(modifier = Modifier.height(4.dp))
                }
                is AppUpdateStage.UpToDate -> {
                    UpToDateBanner(latestTag = stage.latestTag)
                }
                is AppUpdateStage.UpdateAvailable -> {
                    UpdateAvailableCard(
                        release = stage.release,
                        partialDownload = stage.partialDownload,
                        onUpdateNow = { onStartOrResumeDownload(stage.release) },
                        onDiscardPartial = { onDiscardPartialDownload(stage.release) },
                    )
                }
                is AppUpdateStage.Downloading -> {
                    DownloadingUpdateCard(
                        release = stage.release,
                        downloadedBytes = stage.progress.downloadedBytes,
                        totalBytes = stage.progress.totalBytes,
                        percent = stage.progress.percent,
                        fraction = stage.progress.fraction,
                        onCancel = onCancelDownload,
                    )
                }
                is AppUpdateStage.Verifying -> {
                    VerifyingUpdateCard(verifyingChecksum = stage.verifyingChecksum)
                }
                is AppUpdateStage.ReadyToInstall -> {
                    ReadyToInstallCard(
                        release = stage.release,
                        checksumVerified = stage.checksumVerified,
                        needsPermissionHint = false,
                        onInstall = onInstallReadyUpdate,
                        onOpenPermissionSettings = onOpenUnknownSourcesSettings,
                    )
                }
                is AppUpdateStage.NeedsInstallPermission -> {
                    ReadyToInstallCard(
                        release = stage.release,
                        checksumVerified = stage.checksumVerified,
                        needsPermissionHint = true,
                        onInstall = onInstallReadyUpdate,
                        onOpenPermissionSettings = onOpenUnknownSourcesSettings,
                    )
                }
                is AppUpdateStage.Error -> {
                    UpdateErrorCard(
                        reason = stage.reason,
                        release = stage.release,
                        partialDownload = stage.partialDownload,
                        onRetryCheck = onCheckForUpdates,
                        onResumeDownload = { rel -> onStartOrResumeDownload(rel) },
                    )
                }
            }
        }

        SettingsDivider()

        // Automatic check on app open (at most once every 12 hours)
        SettingsSwitchRow(
            title = stringResource(R.string.updates_auto_check_title),
            subtitle = stringResource(R.string.updates_auto_check_subtitle),
            checked = preferences.autoCheckUpdatesOnOpen,
            onCheckedChange = onAutoCheckOnOpenChange,
            switchTestTag = "updates_auto_check_switch",
        )

        SettingsDivider()

        // Optional daily background WorkManager check
        SettingsSwitchRow(
            title = stringResource(R.string.updates_daily_worker_title),
            subtitle = stringResource(R.string.updates_daily_worker_subtitle),
            checked = preferences.dailyBackgroundUpdateCheck,
            onCheckedChange = onDailyBackgroundCheckChange,
            switchTestTag = "updates_daily_worker_switch",
        )
    }
}

@Composable
private fun UpToDateBanner(latestTag: String) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .testTag("updates_up_to_date_card"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Column {
                Text(
                    text = stringResource(R.string.updates_up_to_date_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                    text = stringResource(
                        R.string.updates_up_to_date_subtitle,
                        BuildConfig.VERSION_NAME,
                        latestTag,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                )
            }
        }
    }
}

@Composable
private fun UpdateAvailableCard(
    release: GitHubReleaseInfo,
    partialDownload: PartialDownloadInfo?,
    onUpdateNow: () -> Unit,
    onDiscardPartial: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .testTag("updates_available_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudDownload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.updates_available_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = stringResource(R.string.updates_available_version_pill, release.displayVersion),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            // Metadata chips: APK size + SHA-256 verification badge
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val apkSize = release.apkAsset?.sizeBytes ?: -1L
                if (apkSize > 0L) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.updates_apk_size_label,
                                AppCacheManager.formatBytes(apkSize),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
                if (release.checksumAsset != null) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = stringResource(R.string.updates_checksum_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            // GitHub Release Notes body
            Text(
                text = stringResource(R.string.updates_release_notes_heading),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                val notesScroll = rememberScrollState()
                Text(
                    text = release.body.ifBlank {
                        stringResource(R.string.updates_release_notes_empty)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .verticalScroll(notesScroll)
                        .padding(12.dp),
                )
            }

            // Primary Update now / Resume download CTA
            Button(
                onClick = onUpdateNow,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("updates_update_now_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (partialDownload != null) {
                        stringResource(
                            R.string.updates_resume_download_button,
                            AppCacheManager.formatBytes(partialDownload.downloadedBytes),
                        )
                    } else {
                        stringResource(R.string.updates_update_now_button)
                    },
                )
            }

            if (partialDownload != null) {
                TextButton(
                    onClick = onDiscardPartial,
                    modifier = Modifier
                        .align(Alignment.End)
                        .testTag("updates_discard_partial_button"),
                ) {
                    Text(text = stringResource(R.string.updates_discard_partial_button))
                }
            }
        }
    }
}

@Composable
private fun DownloadingUpdateCard(
    release: GitHubReleaseInfo,
    downloadedBytes: Long,
    totalBytes: Long,
    percent: Int?,
    fraction: Float?,
    onCancel: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .testTag("updates_downloading_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.updates_downloading_title, release.displayVersion),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (fraction != null) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (totalBytes > 0L && percent != null) {
                        stringResource(
                            R.string.updates_downloading_progress,
                            AppCacheManager.formatBytes(downloadedBytes),
                            AppCacheManager.formatBytes(totalBytes),
                            percent,
                        )
                    } else {
                        stringResource(
                            R.string.updates_downloading_indeterminate,
                            AppCacheManager.formatBytes(downloadedBytes),
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = onCancel,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.testTag("updates_cancel_download_button"),
                ) {
                    Text(text = stringResource(R.string.updates_cancel_download_button))
                }
            }
        }
    }
}

@Composable
private fun VerifyingUpdateCard(verifyingChecksum: Boolean) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .testTag("updates_verifying_card"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            CircularProgressIndicator(
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.updates_verifying_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(
                        if (verifyingChecksum) {
                            R.string.updates_verifying_checksum_subtitle
                        } else {
                            R.string.updates_verifying_signature_subtitle
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ReadyToInstallCard(
    release: GitHubReleaseInfo,
    checksumVerified: Boolean,
    needsPermissionHint: Boolean,
    onInstall: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .testTag("updates_ready_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.InstallMobile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.updates_ready_title, release.displayVersion),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        text = stringResource(
                            if (needsPermissionHint) {
                                R.string.updates_permission_banner_hint
                            } else {
                                R.string.updates_ready_subtitle
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                    )
                }
            }
            if (checksumVerified) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.updates_checksum_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            if (needsPermissionHint) {
                Button(
                    onClick = onOpenPermissionSettings,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("updates_open_permission_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Security,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.updates_permission_open_settings))
                }
            } else {
                Button(
                    onClick = onInstall,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("updates_install_now_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.InstallMobile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.updates_install_now_button))
                }
            }
        }
    }
}

@Composable
private fun UpdateErrorCard(
    reason: UpdateFailureReason,
    release: GitHubReleaseInfo?,
    partialDownload: PartialDownloadInfo?,
    onRetryCheck: () -> Unit,
    onResumeDownload: (GitHubReleaseInfo) -> Unit,
) {
    val message = when (reason) {
        UpdateFailureReason.NoInternet -> stringResource(R.string.updates_error_no_internet)
        is UpdateFailureReason.RateLimited -> {
            if (reason.retryAfterMinutes != null) {
                stringResource(R.string.updates_error_rate_limited_minutes, reason.retryAfterMinutes)
            } else {
                stringResource(R.string.updates_error_rate_limited)
            }
        }
        UpdateFailureReason.RepoNotConfigured -> stringResource(R.string.updates_error_repo_not_configured)
        UpdateFailureReason.RepoNotFoundOrUnauthorized -> stringResource(
            R.string.updates_error_repo_not_found,
            UpdaterConfig.repoSlug,
        )
        UpdateFailureReason.NoApkAsset -> stringResource(R.string.updates_error_no_apk)
        is UpdateFailureReason.DownloadFailed -> {
            if (reason.canResume || partialDownload != null) {
                stringResource(R.string.updates_error_download_failed)
            } else {
                stringResource(R.string.updates_error_download_failed_fresh)
            }
        }
        is UpdateFailureReason.FileSizeMismatch -> stringResource(R.string.updates_error_size_mismatch)
        UpdateFailureReason.ChecksumMismatch -> stringResource(R.string.updates_error_checksum_mismatch)
        is UpdateFailureReason.PackageNameMismatch -> stringResource(R.string.updates_error_package_mismatch)
        UpdateFailureReason.SignatureMismatch -> stringResource(R.string.updates_error_signature_mismatch)
        is UpdateFailureReason.InstallerLaunchFailed -> stringResource(R.string.updates_error_installer_failed)
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .testTag("updates_error_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.updates_error_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            if (release != null && partialDownload != null) {
                Button(
                    onClick = { onResumeDownload(release) },
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("updates_error_resume_button"),
                ) {
                    Text(
                        text = stringResource(
                            R.string.updates_resume_download_button,
                            AppCacheManager.formatBytes(partialDownload.downloadedBytes),
                        ),
                    )
                }
            } else {
                OutlinedButton(
                    onClick = {
                        if (release != null && reason is UpdateFailureReason.DownloadFailed) {
                            onResumeDownload(release)
                        } else {
                            onRetryCheck()
                        }
                    },
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("updates_error_retry_button"),
                ) {
                    Text(text = stringResource(R.string.updates_retry_button))
                }
            }
        }
    }
}

@Composable
internal fun InstallUnknownAppsPermissionDialog(
    versionLabel: String,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(text = stringResource(R.string.updates_permission_dialog_title)) },
        text = { Text(text = stringResource(R.string.updates_permission_dialog_body, versionLabel)) },
        confirmButton = {
            Button(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("updates_permission_dialog_confirm"),
            ) {
                Text(text = stringResource(R.string.updates_permission_open_settings))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.settings_cancel))
            }
        },
    )
}
