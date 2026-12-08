package com.example.ui.screens.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.core.ui.JustUsErrorState
import com.example.core.ui.JustUsLoadingState
import com.example.core.ui.UiState
import com.example.data.auth.findActivity
import com.example.data.export.AppCacheManager
import com.example.data.export.ListsExportFormatter
import com.example.data.model.AppMode
import com.example.data.model.ListCategory
import com.example.data.model.ListItem
import com.example.data.model.SharedList
import com.example.data.model.UserNotificationPrefs
import com.example.data.preferences.ThemeMode
import com.example.data.releasenotes.ReleaseNotesRepository
import com.example.notifications.JustUsNotificationHelper
import com.example.security.AppLockViewModel
import com.example.security.BiometricAuthManager
import com.example.security.BiometricAuthResult
import com.example.security.DeviceLockStatus
import com.example.ui.screens.lock.NoDeviceSecurityDialog
import com.example.ui.screens.onboarding.ModeSwitchConfirmDialog
import com.example.ui.screens.onboarding.SwitchModeBottomSheet
import com.example.ui.session.SessionData
import com.example.ui.theme.PartnerColorId
import com.example.updater.ApkInstaller
import com.example.updater.AppUpdateStage
import com.example.updater.AppUpdaterViewModel
import com.example.updater.UpdateWorkScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SettingsSectionId {
    ACCOUNT,
    APPEARANCE,
    NOTIFICATIONS,
    SECURITY,
    CATEGORIES,
    DATA,
    UPDATES,
    ABOUT,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    updaterViewModel: AppUpdaterViewModel,
    appLockViewModel: AppLockViewModel,
    sessionData: SessionData,
    isUpdatingColor: Boolean,
    activeRefreshRateHz: Int,
    notificationPrefs: UserNotificationPrefs,
    visibleLists: List<SharedList>,
    listItemsMap: Map<String, List<ListItem>>,
    categories: List<ListCategory>,
    autoExpandUpdatesNonce: Int = 0,
    isSavingMode: Boolean = false,
    onSwitchAppMode: (AppMode) -> Unit = {},
    onUserColorSelected: (PartnerColorId) -> Unit,
    onOpenInviteSheet: () -> Unit,
    onUpdateNotificationPrefs: (UserNotificationPrefs) -> Unit,
    onHideNotificationContentSynced: (Boolean) -> Unit,
    onOpenCategoryManager: () -> Unit,
    onOpenImportList: () -> Unit = {},
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val updateUiState by updaterViewModel.uiState.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val localizedContext = LocalContext.current
    val view = LocalView.current

    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }
    var showNoDeviceSecurityDialog by rememberSaveable { mutableStateOf(false) }
    var showClearCacheDialog by rememberSaveable { mutableStateOf(false) }
    var showReleaseNotesSheet by rememberSaveable { mutableStateOf(false) }
    var showSwitchModeSheet by rememberSaveable { mutableStateOf(false) }
    var pendingSwitchTargetModeName by rememberSaveable { mutableStateOf<String?>(null) }
    var securityFeedbackMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var isDataWorking by remember { mutableStateOf(false) }
    var cacheSizeBytes by remember { mutableLongStateOf(0L) }

    // Grouped animated expand/collapse state — Account & About start expanded for immediate context
    val expandedSections = remember {
        mutableStateMapOf(
            SettingsSectionId.ACCOUNT to true,
            SettingsSectionId.APPEARANCE to false,
            SettingsSectionId.NOTIFICATIONS to false,
            SettingsSectionId.SECURITY to false,
            SettingsSectionId.CATEGORIES to false,
            SettingsSectionId.DATA to false,
            SettingsSectionId.UPDATES to false,
            SettingsSectionId.ABOUT to true,
        )
    }

    val releaseNotes = remember(localizedContext) {
        ReleaseNotesRepository.loadFromAssets(localizedContext)
    }

    LaunchedEffect(Unit) {
        cacheSizeBytes = AppCacheManager.computeCacheSizeBytes(localizedContext)
    }

    // Auto-expand Updates section when opened from an update notification or when an update is ready
    LaunchedEffect(autoExpandUpdatesNonce, updateUiState.hasUpdateAvailable) {
        if (autoExpandUpdatesNonce > 0 || updateUiState.hasUpdateAvailable) {
            expandedSections[SettingsSectionId.UPDATES] = true
        }
    }

    // Launcher for Android "Install unknown apps" system settings screen
    val installPermissionSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        updaterViewModel.onReturnedFromInstallPermissionSettings()
    }

    val dailyUpdateNotifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* Daily check still runs; notification displays if user grants permission */ }

    val showMessage: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    // Zero-permission SAF JSON export launcher
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isDataWorking = true
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val payload = ListsExportFormatter.exportToJson(
                        lists = visibleLists,
                        itemsByListId = listItemsMap,
                        categories = categories,
                        appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    )
                    localizedContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Output stream unavailable")
                }.isSuccess
            }
            isDataWorking = false
            showMessage(
                if (saved) {
                    localizedContext.getString(R.string.settings_export_success_snackbar, visibleLists.size)
                } else {
                    localizedContext.getString(R.string.settings_export_failed_snackbar)
                },
            )
        }
    }

    // Zero-permission SAF CSV export launcher
    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isDataWorking = true
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val payload = ListsExportFormatter.exportToCsv(
                        lists = visibleLists,
                        itemsByListId = listItemsMap,
                    )
                    localizedContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Output stream unavailable")
                }.isSuccess
            }
            isDataWorking = false
            showMessage(
                if (saved) {
                    localizedContext.getString(R.string.settings_export_success_snackbar, visibleLists.size)
                } else {
                    localizedContext.getString(R.string.settings_export_failed_snackbar)
                },
            )
        }
    }

    // Runtime notification permission request for the Test Notification button on Android 13+
    val testNotificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val sent = JustUsNotificationHelper.postTestNotification(localizedContext, notificationPrefs)
            showMessage(
                localizedContext.getString(
                    if (sent) R.string.notif_test_sent_snackbar else R.string.notif_test_permission_denied_snackbar,
                ),
            )
        } else {
            showMessage(localizedContext.getString(R.string.notif_test_permission_denied_snackbar))
        }
    }

    val triggerTestNotification: () -> Unit = {
        if (JustUsNotificationHelper.hasNotificationPermission(localizedContext)) {
            val sent = JustUsNotificationHelper.postTestNotification(localizedContext, notificationPrefs)
            showMessage(
                localizedContext.getString(
                    if (sent) R.string.notif_test_sent_snackbar else R.string.notif_test_permission_denied_snackbar,
                ),
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            testNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            showMessage(localizedContext.getString(R.string.notif_test_permission_denied_snackbar))
        }
    }

    if (showNoDeviceSecurityDialog) {
        NoDeviceSecurityDialog(
            onDismiss = { showNoDeviceSecurityDialog = false },
            onOpenSettings = { BiometricAuthManager.openSystemSecuritySettings(localizedContext) },
        )
    }

    if (showClearCacheDialog) {
        val formattedCache = AppCacheManager.formatBytes(cacheSizeBytes)
        AlertDialog(
            onDismissRequest = { showClearCacheDialog = false },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(text = stringResource(R.string.settings_clear_cache_dialog_title)) },
            text = { Text(text = stringResource(R.string.settings_clear_cache_dialog_body, formattedCache)) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearCacheDialog = false
                        isDataWorking = true
                        scope.launch {
                            val freedBytes = AppCacheManager.clearAppCache(localizedContext)
                            cacheSizeBytes = AppCacheManager.computeCacheSizeBytes(localizedContext)
                            isDataWorking = false
                            showMessage(
                                localizedContext.getString(
                                    R.string.settings_clear_cache_done_snackbar,
                                    AppCacheManager.formatBytes(freedBytes),
                                ),
                            )
                        }
                    },
                    modifier = Modifier.testTag("settings_confirm_clear_cache_button"),
                ) {
                    Text(text = stringResource(R.string.settings_clear_cache_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheDialog = false }) {
                    Text(text = stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(text = stringResource(R.string.settings_sign_out_dialog_title)) },
            text = { Text(text = stringResource(R.string.settings_sign_out_dialog_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    modifier = Modifier.testTag("settings_confirm_sign_out_button"),
                ) {
                    Text(text = stringResource(R.string.settings_sign_out))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSignOutDialog = false },
                    modifier = Modifier.testTag("settings_cancel_sign_out_button"),
                ) {
                    Text(text = stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    if (showReleaseNotesSheet) {
        ReleaseNotesHistorySheet(
            entries = releaseNotes,
            currentVersionCode = BuildConfig.VERSION_CODE,
            onDismiss = { showReleaseNotesSheet = false },
        )
    }

    if (showSwitchModeSheet) {
        SwitchModeBottomSheet(
            currentMode = sessionData.profile.resolvedMode(),
            isSaving = isSavingMode,
            onDismiss = { showSwitchModeSheet = false },
            onRequestSwitchTo = { targetMode ->
                showSwitchModeSheet = false
                pendingSwitchTargetModeName = targetMode.wireValue
            },
        )
    }

    val pendingSwitchTarget = pendingSwitchTargetModeName?.let { AppMode.fromWireOrNull(it) }
    if (pendingSwitchTarget != null) {
        ModeSwitchConfirmDialog(
            targetMode = pendingSwitchTarget,
            isPaired = sessionData.couple != null,
            onConfirm = {
                pendingSwitchTargetModeName = null
                onSwitchAppMode(pendingSwitchTarget)
            },
            onDismiss = { pendingSwitchTargetModeName = null },
        )
    }

    val needsInstallPermissionStage = updateUiState.stage as? AppUpdateStage.NeedsInstallPermission
    if (needsInstallPermissionStage != null) {
        InstallUnknownAppsPermissionDialog(
            versionLabel = needsInstallPermissionStage.release.displayVersion,
            onOpenSettings = {
                installPermissionSettingsLauncher.launch(
                    ApkInstaller.buildUnknownSourcesSettingsIntent(localizedContext),
                )
            },
            onDismiss = updaterViewModel::dismissInstallPermissionPrompt,
        )
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .testTag("settings_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                scrollBehavior = scrollBehavior,
                modifier = Modifier.testTag("settings_large_top_app_bar"),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            when (val state = uiState) {
                UiState.Loading, UiState.Empty -> JustUsLoadingState()
                is UiState.Error -> {
                    Box(modifier = Modifier.padding(20.dp)) {
                        JustUsErrorState(
                            message = stringResource(state.messageRes),
                            onRetry = { viewModel.setThemeMode(ThemeMode.SYSTEM) },
                        )
                    }
                }
                is UiState.Success -> {
                    val preferences = state.data
                    val verifyThenRun: (String, String, () -> Unit) -> Unit = { title, subtitle, onVerified ->
                        val activity = view.context.findActivity() as? FragmentActivity
                        if (activity == null) {
                            securityFeedbackMessage = localizedContext.getString(R.string.app_lock_cancelled_message)
                        } else if (BiometricAuthManager.checkDeviceLockStatus(activity) != DeviceLockStatus.AVAILABLE) {
                            showNoDeviceSecurityDialog = true
                        } else {
                            securityFeedbackMessage = null
                            appLockViewModel.setAuthPromptInProgress(true)
                            BiometricAuthManager.authenticate(
                                activity = activity,
                                title = title,
                                subtitle = subtitle,
                                onResult = { result ->
                                    appLockViewModel.setAuthPromptInProgress(false)
                                    when (result) {
                                        BiometricAuthResult.Succeeded -> {
                                            securityFeedbackMessage = null
                                            onVerified()
                                        }
                                        BiometricAuthResult.UserCancelled -> {
                                            securityFeedbackMessage = localizedContext.getString(R.string.app_lock_cancelled_message)
                                        }
                                        is BiometricAuthResult.TemporaryLockout -> {
                                            securityFeedbackMessage = localizedContext.getString(R.string.app_lock_temp_lockout_message, 30)
                                        }
                                        is BiometricAuthResult.PermanentLockout -> {
                                            securityFeedbackMessage = localizedContext.getString(R.string.app_lock_perm_lockout_message)
                                        }
                                        is BiometricAuthResult.NoDeviceSecurity -> {
                                            showNoDeviceSecurityDialog = true
                                        }
                                        is BiometricAuthResult.BiometricChanged -> {
                                            securityFeedbackMessage = localizedContext.getString(R.string.app_lock_biometric_changed_message)
                                        }
                                        is BiometricAuthResult.Error -> {
                                            securityFeedbackMessage = result.rawMessage.ifBlank {
                                                localizedContext.getString(R.string.app_lock_cancelled_message)
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }

                    val toggleSection: (SettingsSectionId) -> Unit = { id ->
                        expandedSections[id] = !(expandedSections[id] ?: false)
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 680.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "section_account") {
                            AccountSettingsSection(
                                sessionData = sessionData,
                                expanded = expandedSections[SettingsSectionId.ACCOUNT] == true,
                                onToggleExpanded = { toggleSection(SettingsSectionId.ACCOUNT) },
                                onOpenModeSheet = { showSwitchModeSheet = true },
                                onOpenInviteSheet = onOpenInviteSheet,
                                onRequestSignOut = { showSignOutDialog = true },
                            )
                        }

                        item(key = "section_appearance") {
                            AppearanceSettingsSection(
                                preferences = preferences,
                                sessionData = sessionData,
                                isUpdatingColor = isUpdatingColor,
                                activeRefreshRateHz = activeRefreshRateHz,
                                expanded = expandedSections[SettingsSectionId.APPEARANCE] == true,
                                onToggleExpanded = { toggleSection(SettingsSectionId.APPEARANCE) },
                                onThemeModeChange = viewModel::setThemeMode,
                                onDynamicColorChange = viewModel::setDynamicColor,
                                onDefaultHomeViewChange = viewModel::setDefaultHomeView,
                                onRememberLastViewChange = viewModel::setRememberLastView,
                                onTextSizeChange = viewModel::setTextSize,
                                onLanguageChange = viewModel::setLanguage,
                                onUserColorSelected = onUserColorSelected,
                                onReduceAnimationsChange = viewModel::setReduceAnimations,
                            )
                        }

                        item(key = "section_notifications") {
                            NotificationsSettingsSection(
                                notificationPrefs = notificationPrefs,
                                hideNotificationContent = preferences.hideNotificationContent,
                                expanded = expandedSections[SettingsSectionId.NOTIFICATIONS] == true,
                                onToggleExpanded = { toggleSection(SettingsSectionId.NOTIFICATIONS) },
                                onUpdateNotificationPrefs = onUpdateNotificationPrefs,
                                onHideNotificationContentChange = { hide ->
                                    viewModel.setHideNotificationContent(hide)
                                    onHideNotificationContentSynced(hide)
                                },
                                onSendTestNotification = triggerTestNotification,
                            )
                        }

                        item(key = "section_security") {
                            SecuritySettingsSection(
                                preferences = preferences,
                                securityFeedbackMessage = securityFeedbackMessage,
                                expanded = expandedSections[SettingsSectionId.SECURITY] == true,
                                onToggleExpanded = { toggleSection(SettingsSectionId.SECURITY) },
                                onToggleAppLock = { enable ->
                                    if (enable) {
                                        verifyThenRun(
                                            localizedContext.getString(R.string.biometric_prompt_enable_lock_title),
                                            localizedContext.getString(R.string.biometric_prompt_enable_lock_subtitle),
                                        ) {
                                            viewModel.setAppLockEnabled(true)
                                            appLockViewModel.onAppLockEnabledFromSettings()
                                        }
                                    } else {
                                        if (BiometricAuthManager.checkDeviceLockStatus(localizedContext) != DeviceLockStatus.AVAILABLE) {
                                            viewModel.setAppLockEnabled(false)
                                            appLockViewModel.syncAppLockPreference(false)
                                        } else {
                                            verifyThenRun(
                                                localizedContext.getString(R.string.biometric_prompt_disable_lock_title),
                                                localizedContext.getString(R.string.biometric_prompt_disable_lock_subtitle),
                                            ) {
                                                viewModel.setAppLockEnabled(false)
                                                appLockViewModel.syncAppLockPreference(false)
                                            }
                                        }
                                    }
                                },
                                onAppLockTimeoutChange = viewModel::setAppLockTimeout,
                                onTogglePrivateListLock = { enable ->
                                    if (enable) {
                                        verifyThenRun(
                                            localizedContext.getString(R.string.biometric_prompt_private_lock_setting_title),
                                            localizedContext.getString(R.string.biometric_prompt_private_lock_setting_subtitle),
                                        ) {
                                            viewModel.setRequireAuthForPrivateLists(true)
                                        }
                                    } else {
                                        if (BiometricAuthManager.checkDeviceLockStatus(localizedContext) != DeviceLockStatus.AVAILABLE) {
                                            viewModel.setRequireAuthForPrivateLists(false)
                                        } else {
                                            verifyThenRun(
                                                localizedContext.getString(R.string.biometric_prompt_private_lock_setting_title),
                                                localizedContext.getString(R.string.biometric_prompt_private_lock_setting_subtitle),
                                            ) {
                                                viewModel.setRequireAuthForPrivateLists(false)
                                            }
                                        }
                                    }
                                },
                                onBlockScreenshotsChange = viewModel::setBlockScreenshots,
                            )
                        }

                        item(key = "section_categories") {
                            CategoriesSettingsSection(
                                categories = categories,
                                expanded = expandedSections[SettingsSectionId.CATEGORIES] == true,
                                onToggleExpanded = { toggleSection(SettingsSectionId.CATEGORIES) },
                                onOpenCategoryManager = onOpenCategoryManager,
                            )
                        }

                        item(key = "section_data") {
                            DataSettingsSection(
                                cacheSizeLabel = AppCacheManager.formatBytes(cacheSizeBytes),
                                isWorking = isDataWorking,
                                expanded = expandedSections[SettingsSectionId.DATA] == true,
                                onToggleExpanded = { toggleSection(SettingsSectionId.DATA) },
                                onOpenImportList = onOpenImportList,
                                onExportJson = {
                                    if (visibleLists.isEmpty()) {
                                        showMessage(localizedContext.getString(R.string.settings_export_empty_snackbar))
                                    } else {
                                        exportJsonLauncher.launch(ListsExportFormatter.suggestedFileName("json"))
                                    }
                                },
                                onExportCsv = {
                                    if (visibleLists.isEmpty()) {
                                        showMessage(localizedContext.getString(R.string.settings_export_empty_snackbar))
                                    } else {
                                        exportCsvLauncher.launch(ListsExportFormatter.suggestedFileName("csv"))
                                    }
                                },
                                onRequestClearCache = { showClearCacheDialog = true },
                            )
                        }

                        item(key = "section_updates") {
                            UpdatesSettingsSection(
                                preferences = preferences,
                                updateState = updateUiState,
                                expanded = expandedSections[SettingsSectionId.UPDATES] == true,
                                onToggleExpanded = { toggleSection(SettingsSectionId.UPDATES) },
                                onCheckForUpdates = { updaterViewModel.checkForUpdates(manual = true) },
                                onAutoCheckOnOpenChange = viewModel::setAutoCheckUpdatesOnOpen,
                                onDailyBackgroundCheckChange = { enabled ->
                                    viewModel.setDailyBackgroundUpdateCheck(enabled)
                                    UpdateWorkScheduler.syncSchedule(localizedContext, enabled)
                                    if (enabled &&
                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !JustUsNotificationHelper.hasNotificationPermission(localizedContext)
                                    ) {
                                        dailyUpdateNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                onStartOrResumeDownload = updaterViewModel::startOrResumeDownload,
                                onCancelDownload = updaterViewModel::cancelDownload,
                                onDiscardPartialDownload = updaterViewModel::discardPartialDownload,
                                onInstallReadyUpdate = updaterViewModel::installReadyUpdate,
                                onOpenUnknownSourcesSettings = {
                                    installPermissionSettingsLauncher.launch(
                                        ApkInstaller.buildUnknownSourcesSettingsIntent(localizedContext),
                                    )
                                },
                            )
                        }

                        item(key = "section_about") {
                            AboutSettingsSection(
                                releaseNotesCount = releaseNotes.size,
                                expanded = expandedSections[SettingsSectionId.ABOUT] == true,
                                onToggleExpanded = { toggleSection(SettingsSectionId.ABOUT) },
                                onOpenReleaseNotes = { showReleaseNotesSheet = true },
                            )
                        }

                        item(key = "settings_bottom_spacer") {
                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }
                }
            }
        }
    }
}
