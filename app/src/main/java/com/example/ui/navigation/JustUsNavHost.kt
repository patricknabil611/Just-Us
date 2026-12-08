package com.example.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AppDeepLinkTarget
import com.example.BuildConfig
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.core.network.NetworkConnectivityMonitor
import com.example.core.network.OfflineStatusPill
import com.example.core.ui.UiState
import com.example.data.firebase.FirestoreProvider
import com.example.data.model.ExtraMemberSummary
import com.example.data.model.ListInvite
import com.example.data.model.ListItem
import com.example.data.model.MemberRole
import com.example.data.model.SharedList
import androidx.compose.ui.platform.LocalView
import androidx.fragment.app.FragmentActivity
import com.example.data.auth.findActivity
import com.example.data.preferences.HomeViewMode
import com.example.data.preferences.UserPreferences
import com.example.data.repository.ApprovalsRepository
import com.example.data.repository.AppliedImportReceipt
import com.example.data.repository.ListsRepository
import com.example.data.repository.NotificationsRepository
import com.example.notifications.InAppNotificationBus
import com.example.notifications.InAppPushBanner
import com.example.security.AppLockViewModel
import com.example.security.BiometricAuthManager
import com.example.security.BiometricAuthResult
import com.example.share.JustUsShareLinks
import com.example.ui.components.CategoryManagerSheet
import com.example.ui.components.InAppNotificationBannerOverlay
import com.example.ui.components.ListEditorSheet
import com.example.ui.components.NotificationPrefsSheet
import com.example.ui.components.PartnerInviteSheet
import com.example.ui.components.SoloShareListSheet
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.importing.ImportListScreen
import com.example.ui.screens.importing.ImportListViewModel
import com.example.ui.screens.lists.ListDetailScreen
import com.example.ui.screens.lists.ListDetailViewModel
import com.example.ui.screens.lists.ListsViewModel
import com.example.ui.screens.reminders.RemindersScreen
import com.example.ui.screens.reminders.RemindersViewModel
import com.example.ui.screens.requests.ApprovalsUiState
import com.example.ui.screens.requests.ApprovalsViewModel
import com.example.ui.screens.requests.RequestsScreen
import com.example.data.releasenotes.ReleaseNotesRepository
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.screens.settings.WhatsNewBottomSheet
import com.example.ui.session.SessionActionState
import com.example.ui.session.SessionData
import com.example.ui.session.SessionViewModel
import com.example.updater.AppUpdaterViewModel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Adaptive top-level navigation shell hosting Home, List Detail, Reminders, and Settings
 * for an authenticated user who has completed onboarding.
 */
@Composable
fun JustUsNavShell(
    sessionData: SessionData,
    actionState: SessionActionState,
    sessionViewModel: SessionViewModel,
    listsViewModel: ListsViewModel,
    remindersViewModel: RemindersViewModel,
    approvalsViewModel: ApprovalsViewModel,
    settingsViewModel: SettingsViewModel,
    updaterViewModel: AppUpdaterViewModel,
    appLockViewModel: AppLockViewModel,
    preferences: UserPreferences,
    isAppLocked: Boolean,
    activeRefreshRateHz: Int,
    pendingDeepLink: AppDeepLinkTarget? = null,
    onConsumeDeepLink: () -> Unit = {},
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_HOME
    val isTopLevelRoute = TopLevelDestination.entries.any { it.route == currentRoute }

    val listsUiState by listsViewModel.listsState.collectAsStateWithLifecycle()
    val listItemsMap by listsViewModel.listItemsMapState.collectAsStateWithLifecycle()
    val categories by listsViewModel.categoriesState.collectAsStateWithLifecycle()
    val listsActionState by listsViewModel.actionState.collectAsStateWithLifecycle()
    val approvalsUiState by approvalsViewModel.uiState.collectAsStateWithLifecycle()
    val settingsUiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val remindersActionState by remindersViewModel.actionState.collectAsStateWithLifecycle()
    val notificationPrefs by remindersViewModel.notificationPrefsState.collectAsStateWithLifecycle()
    // Keep active reminders collected at shell level so local AlarmManager syncs across all tabs
    val allActiveReminders by remindersViewModel.allRemindersState.collectAsStateWithLifecycle()
    val visibleLists = remember(listsUiState) { (listsUiState as? UiState.Success)?.data.orEmpty() }
    val updateUiState by updaterViewModel.uiState.collectAsStateWithLifecycle()

    var activeHomeViewMode by rememberSaveable { mutableStateOf(HomeViewMode.LIST) }
    var initializedHomeView by rememberSaveable { mutableStateOf(false) }
    var lastSyncedDefaultView by rememberSaveable { mutableStateOf(HomeViewMode.LIST) }
    var autoExpandUpdatesNonce by rememberSaveable { mutableIntStateOf(0) }
    val importListViewModel: ImportListViewModel = viewModel()

    // Respect Settings > Appearance > "Default home view" and "Remember last view"
    LaunchedEffect(settingsUiState) {
        val prefs = (settingsUiState as? UiState.Success)?.data ?: return@LaunchedEffect
        if (!initializedHomeView) {
            activeHomeViewMode = if (prefs.rememberLastView) {
                prefs.lastUsedHomeView
            } else {
                prefs.defaultHomeView
            }
            lastSyncedDefaultView = prefs.defaultHomeView
            initializedHomeView = true
        } else if (prefs.defaultHomeView != lastSyncedDefaultView) {
            lastSyncedDefaultView = prefs.defaultHomeView
            if (!prefs.rememberLastView) {
                activeHomeViewMode = prefs.defaultHomeView
            }
        }
    }

    val onSelectHomeViewMode: (HomeViewMode) -> Unit = { mode ->
        activeHomeViewMode = mode
        val prefs = (settingsUiState as? UiState.Success)?.data
        if (prefs?.rememberLastView == true) {
            settingsViewModel.setLastUsedHomeView(mode)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val localizedContext = LocalContext.current
    val isOnline by remember(localizedContext) {
        NetworkConnectivityMonitor.observeIsOnline(localizedContext)
    }.collectAsStateWithLifecycle(initialValue = NetworkConnectivityMonitor.isCurrentlyOnline(localizedContext))

    val showSnackbar: (String) -> Unit = { message ->
        coroutineScope.launch { snackbarHostState.showSnackbar(message) }
    }

    val importListsRepository = remember(localizedContext) {
        ListsRepository(FirestoreProvider.getDatabase(localizedContext.applicationContext))
    }

    val handleImportApplied: (AppliedImportReceipt) -> Unit = { receipt ->
        if (!receipt.singleTargetListId.isNullOrBlank()) {
            navController.navigate(listDetailRoute(receipt.singleTargetListId)) {
                popUpTo(ROUTE_IMPORT) { inclusive = true }
                launchSingleTop = true
            }
        } else {
            navController.popBackStack()
        }

        coroutineScope.launch {
            val message = if (receipt.totalImportedItems == 1) {
                localizedContext.getString(R.string.import_applied_snackbar_one)
            } else {
                localizedContext.getString(
                    R.string.import_applied_snackbar,
                    receipt.totalImportedItems,
                )
            }
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = localizedContext.getString(R.string.item_undo_action),
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                val undoResult = importListsRepository.undoImport(receipt)
                if (undoResult.isSuccess) {
                    val activeListArg = navController.currentBackStackEntry?.arguments?.getString("listId")
                    if (activeListArg != null && activeListArg in receipt.createdListIds) {
                        navController.navigate(ROUTE_HOME) {
                            popUpTo(ROUTE_HOME) { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                    snackbarHostState.showSnackbar(
                        localizedContext.getString(R.string.import_undone_snackbar),
                    )
                } else {
                    snackbarHostState.showSnackbar(
                        localizedContext.getString(R.string.import_undo_failed_snackbar),
                    )
                }
            }
        }
    }

    // Keep ListsViewModel informed of active AppMode + couple for Solo/Partner lists & categories
    LaunchedEffect(sessionData.profile.resolvedMode(), sessionData.couple) {
        listsViewModel.updateSessionContext(
            mode = sessionData.profile.resolvedMode(),
            couple = sessionData.couple,
        )
    }

    // Automatically activate any pending Solo list invites addressed to this user's Google email
    LaunchedEffect(sessionData.profile.uid, sessionData.profile.email) {
        approvalsViewModel.startAutoClaimingSoloInvites(sessionData.profile) { listTitle ->
            showSnackbar(localizedContext.getString(R.string.solo_list_joined_snackbar, listTitle))
        }
    }

    // Feed live lists & items into RemindersViewModel so offline exact alarms stay in sync
    LaunchedEffect(visibleLists, listItemsMap) {
        remindersViewModel.updateListsSnapshot(visibleLists, listItemsMap)
    }

    // Foreground in-app push notification banner state (hidden while app lock is active)
    var activePushBanner by remember { mutableStateOf<InAppPushBanner?>(null) }
    LaunchedEffect(Unit) {
        InAppNotificationBus.events.collect { banner ->
            activePushBanner = banner
        }
    }
    LaunchedEffect(isAppLocked) {
        if (isAppLocked) {
            activePushBanner = null
        }
    }

    // Handle notification & WhatsApp/App-Link deep links (list, exact item, or requests)
    LaunchedEffect(pendingDeepLink?.eventId) {
        val target = pendingDeepLink ?: return@LaunchedEffect
        when (target) {
            is AppDeepLinkTarget.OpenItem -> {
                if (!target.reminderId.isNullOrBlank() && !target.itemId.isNullOrBlank()) {
                    remindersViewModel.markReminderSeen(
                        listId = target.listId,
                        itemId = target.itemId,
                        reminderId = target.reminderId,
                    )
                }
                navController.navigate(listDetailRoute(target.listId, target.itemId)) {
                    launchSingleTop = true
                }
            }
            is AppDeepLinkTarget.OpenRequests -> {
                navController.navigate(ROUTE_REQUESTS) {
                    launchSingleTop = true
                }
            }
            is AppDeepLinkTarget.OpenUpdates -> {
                autoExpandUpdatesNonce += 1
                navController.navigate(ROUTE_SETTINGS) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
                updaterViewModel.checkForUpdates(manual = true)
            }
            is AppDeepLinkTarget.ImportContent -> {
                importListViewModel.parseSharedContent(
                    context = localizedContext,
                    sharedText = target.sharedText,
                    sharedSubject = target.sharedSubject,
                    sharedUris = target.sharedUris,
                    defaultUntitledTitle = localizedContext.getString(R.string.import_default_list_title),
                )
                navController.navigate(ROUTE_IMPORT) {
                    launchSingleTop = true
                }
            }
        }
        onConsumeDeepLink()
    }

    // Session snackbars (invites, user color)
    val sessionSnackbar = actionState.snackbarEvent
    LaunchedEffect(sessionSnackbar?.id) {
        if (sessionSnackbar != null) {
            val text = if (sessionSnackbar.formatArg != null) {
                localizedContext.getString(sessionSnackbar.messageRes, sessionSnackbar.formatArg)
            } else {
                localizedContext.getString(sessionSnackbar.messageRes)
            }
            snackbarHostState.showSnackbar(text)
            sessionViewModel.consumeSnackbar()
        }
    }

    // Lists snackbars (list created, updated, duplicated, archived, deleted)
    val listsSnackbar = listsActionState.snackbarEvent
    LaunchedEffect(listsSnackbar?.id) {
        if (listsSnackbar != null) {
            snackbarHostState.showSnackbar(localizedContext.getString(listsSnackbar.messageRes))
            listsViewModel.consumeSnackbar()
        }
    }

    // Approvals error snackbar
    val approvalsError = approvalsUiState.errorMessage
    LaunchedEffect(approvalsError) {
        if (!approvalsError.isNullOrBlank()) {
            snackbarHostState.showSnackbar(approvalsError)
            approvalsViewModel.clearError()
        }
    }

    val handleRequestAddPerson: (SharedList, String, () -> Unit) -> Unit = { list, email, onSent ->
        val activeCouple = sessionData.couple
        if (activeCouple != null) {
            approvalsViewModel.requestAddCollaborator(
                list = list,
                couple = activeCouple,
                requester = sessionData.profile,
                targetEmail = email,
                onSuccess = {
                    onSent()
                    showSnackbar(localizedContext.getString(R.string.list_people_request_sent_snackbar))
                },
            )
        }
    }

    val handleRemoveExtraMember: (SharedList, ExtraMemberSummary) -> Unit = { list, member ->
        val actorName = sessionData.profile.firstName
            .ifBlank { sessionData.profile.displayName }
            .ifBlank { localizedContext.getString(R.string.greeting_fallback_name) }
        approvalsViewModel.removeExtraMember(
            list = list,
            targetUid = member.uid,
            actorName = actorName,
            onSuccess = {
                val label = member.displayName.ifBlank { member.email }
                showSnackbar(localizedContext.getString(R.string.list_people_removed_snackbar, label))
            },
        )
    }

    val handleCancelPendingRequest: (String) -> Unit = { approvalId ->
        approvalsViewModel.cancelRequest(
            approvalId = approvalId,
            onSuccess = {
                showSnackbar(localizedContext.getString(R.string.requests_cancelled_snackbar))
            },
        )
    }

    val handleAddSoloPerson: (SharedList, String, MemberRole, () -> Unit) -> Unit = { list, email, role, onDone ->
        approvalsViewModel.addSoloPerson(
            list = list,
            owner = sessionData.profile,
            targetEmail = email,
            role = role,
            onSuccess = {
                onDone()
                showSnackbar(localizedContext.getString(R.string.solo_share_added_snackbar, email))
            },
        )
    }

    val handleChangeSoloMemberRole: (SharedList, ExtraMemberSummary, MemberRole) -> Unit = { list, member, newRole ->
        val actorName = sessionData.profile.firstName
            .ifBlank { sessionData.profile.displayName }
            .ifBlank { localizedContext.getString(R.string.greeting_fallback_name) }
        approvalsViewModel.changeSoloMemberRole(
            list = list,
            targetUid = member.uid,
            newRole = newRole,
            actorName = actorName,
            onSuccess = {
                val label = member.displayName.ifBlank { member.email }
                showSnackbar(localizedContext.getString(R.string.solo_share_role_updated_snackbar, label))
            },
        )
    }

    val handleUpdateSoloInviteRole: (String, ListInvite, MemberRole) -> Unit = { listId, invite, newRole ->
        approvalsViewModel.updateSoloInviteRole(
            listId = listId,
            inviteId = invite.id,
            newRole = newRole,
            onSuccess = {
                showSnackbar(localizedContext.getString(R.string.solo_share_role_updated_snackbar, invite.email))
            },
        )
    }

    val handleRevokeSoloInvite: (String, ListInvite) -> Unit = { listId, invite ->
        approvalsViewModel.revokeSoloInvite(
            listId = listId,
            inviteId = invite.id,
            onSuccess = {
                showSnackbar(localizedContext.getString(R.string.solo_share_invite_revoked_snackbar))
            },
        )
    }

    // Solo share bottom sheet when triggered directly from Home
    var soloShareSheetListId by rememberSaveable { mutableStateOf<String?>(null) }
    val soloShareList = remember(soloShareSheetListId, visibleLists) {
        soloShareSheetListId?.let { id -> visibleLists.firstOrNull { it.id == id } }
    }
    if (soloShareList != null) {
        val soloInvites by remember(soloShareList.id) {
            approvalsViewModel.observeSoloInvitesForList(soloShareList.id)
        }.collectAsStateWithLifecycle(initialValue = emptyList())
        SoloShareListSheet(
            list = soloShareList,
            soloInvites = soloInvites,
            isMutating = approvalsUiState.isMutating,
            validateEmail = { email ->
                approvalsViewModel.validateAddPersonEmail(email, soloShareList, sessionData.couple, soloInvites)
            },
            onAddPerson = { email, role, onDone ->
                handleAddSoloPerson(soloShareList, email, role, onDone)
            },
            onChangeMemberRole = { member, newRole ->
                handleChangeSoloMemberRole(soloShareList, member, newRole)
            },
            onRemoveMember = { member ->
                handleRemoveExtraMember(soloShareList, member)
            },
            onUpdateInviteRole = { invite, newRole ->
                handleUpdateSoloInviteRole(soloShareList.id, invite, newRole)
            },
            onRevokeInvite = { invite ->
                handleRevokeSoloInvite(soloShareList.id, invite)
            },
            onShareLink = {
                listsViewModel.ensureShareLinkMetadata(soloShareList)
                JustUsShareLinks.shareListViaSystemSheet(
                    context = localizedContext,
                    list = soloShareList,
                )
            },
            onDismiss = { soloShareSheetListId = null },
        )
    }

    // Partner Invite modal sheet
    if (actionState.isInviteSheetVisible) {
        PartnerInviteSheet(
            myEmail = sessionData.profile.email,
            isSending = actionState.isSendingInvite,
            serverError = actionState.inviteSheetError,
            onDismiss = sessionViewModel::dismissInviteSheet,
            onSendInvite = sessionViewModel::sendPartnerInvite,
        )
    }

    // Create / Edit List full-height modal sheet
    if (listsActionState.isCreateSheetVisible) {
        val editing = listsActionState.editingList
        val isSoloMode = sessionData.profile.isSoloMode()
        val editingSoloInvites by remember(editing?.id) {
            if (editing != null && editing.isSoloList()) {
                approvalsViewModel.observeSoloInvitesForList(editing.id)
            } else {
                flowOf(emptyList())
            }
        }.collectAsStateWithLifecycle(initialValue = emptyList())
        ListEditorSheet(
            existingList = editing,
            currentUserId = sessionData.profile.uid,
            isPaired = !isSoloMode && sessionData.couple != null,
            categories = categories,
            isSaving = listsActionState.isSaving,
            onDismiss = listsViewModel::dismissListSheet,
            onOpenCategoryManager = listsViewModel::openCategorySheet,
            onSave = { title, icon, colorHex, category, isPrivate, notifyOnActivity, activityNotifyUids ->
                listsViewModel.saveList(
                    existing = editing,
                    title = title,
                    icon = icon,
                    colorHex = colorHex,
                    category = category,
                    isPrivate = isPrivate,
                    notifyOnActivity = notifyOnActivity,
                    activityNotifyUids = activityNotifyUids,
                    onCreated = { newListId ->
                        navController.navigate(listDetailRoute(newListId))
                    },
                )
            },
            currentUserProfile = sessionData.profile,
            couple = sessionData.couple,
            pendingApprovals = if (editing != null) {
                approvalsUiState.pendingApprovalsForList(editing.id)
            } else {
                emptyList()
            },
            isMutatingPeople = approvalsUiState.isMutating,
            validateAddPersonEmail = if (editing != null) {
                { email ->
                    approvalsViewModel.validateAddPersonEmail(
                        rawEmail = email,
                        list = editing,
                        couple = sessionData.couple,
                        pendingSoloInvites = editingSoloInvites,
                    )
                }
            } else {
                null
            },
            onRequestAddPerson = if (editing != null) {
                { email, onSent -> handleRequestAddPerson(editing, email, onSent) }
            } else {
                null
            },
            onRemoveExtraMember = if (editing != null) {
                { member -> handleRemoveExtraMember(editing, member) }
            } else {
                null
            },
            onCancelPendingRequest = handleCancelPendingRequest,
            isSoloMode = isSoloMode,
            soloInvites = editingSoloInvites,
            onAddSoloPerson = if (editing != null) {
                { email, role, onDone -> handleAddSoloPerson(editing, email, role, onDone) }
            } else {
                null
            },
            onChangeSoloMemberRole = if (editing != null) {
                { member, role -> handleChangeSoloMemberRole(editing, member, role) }
            } else {
                null
            },
            onUpdateSoloInviteRole = if (editing != null) {
                { invite, role -> handleUpdateSoloInviteRole(editing.id, invite, role) }
            } else {
                null
            },
            onRevokeSoloInvite = if (editing != null) {
                { invite -> handleRevokeSoloInvite(editing.id, invite) }
            } else {
                null
            },
        )
    }

    // Category Manager modal sheet
    if (listsActionState.isCategorySheetVisible) {
        CategoryManagerSheet(
            categories = categories,
            onDismiss = listsViewModel::dismissCategorySheet,
            onAddCategory = listsViewModel::addCategory,
            onUpdateCategory = listsViewModel::updateCategory,
            onDeleteCategory = listsViewModel::deleteCategory,
        )
    }

    // Per-user Notification Preferences modal sheet (reachable from Reminders & Settings)
    if (remindersActionState.isPrefsSheetVisible) {
        NotificationPrefsSheet(
            currentPrefs = notificationPrefs,
            isSaving = remindersActionState.isSaving,
            onDismiss = remindersViewModel::dismissPrefsSheet,
            onSave = remindersViewModel::saveNotificationPrefs,
        )
    }

    val navigateToDestination: (TopLevelDestination) -> Unit = remember(navController) {
        { destination ->
            navController.navigate(destination.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val openImportListScreen: () -> Unit = remember(navController, importListViewModel) {
        {
            importListViewModel.returnToSourcePicker()
            navController.navigate(ROUTE_IMPORT) {
                launchSingleTop = true
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        if (useNavigationRail) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (isTopLevelRoute) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.testTag("just_us_navigation_rail"),
                        ) {
                            TopLevelDestination.entries.forEach { destination ->
                                val selected = currentRoute == destination.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToDestination(destination) },
                                    icon = {
                                        DestinationIcon(
                                            destination = destination,
                                            selected = selected,
                                            reduceMotion = reduceMotion,
                                            showBadge = destination == TopLevelDestination.SETTINGS && updateUiState.hasUpdateAvailable,
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(destination.labelRes),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    modifier = Modifier.testTag(destination.testTag),
                                )
                            }
                        }
                    }

                    JustUsNavHost(
                        navController = navController,
                        sessionData = sessionData,
                        actionState = actionState,
                        sessionViewModel = sessionViewModel,
                        listsViewModel = listsViewModel,
                        remindersViewModel = remindersViewModel,
                        approvalsViewModel = approvalsViewModel,
                        approvalsUiState = approvalsUiState,
                        listsUiState = listsUiState,
                        visibleLists = visibleLists,
                        listItemsMap = listItemsMap,
                        categories = categories,
                        listsActionState = listsActionState,
                        activeHomeViewMode = activeHomeViewMode,
                        onSelectHomeViewMode = onSelectHomeViewMode,
                        settingsViewModel = settingsViewModel,
                        updaterViewModel = updaterViewModel,
                        autoExpandUpdatesNonce = autoExpandUpdatesNonce,
                        appLockViewModel = appLockViewModel,
                        preferences = preferences,
                        activeRefreshRateHz = activeRefreshRateHz,
                        onSignOut = onSignOut,
                        onRequestAddPerson = handleRequestAddPerson,
                        onRemoveExtraMember = handleRemoveExtraMember,
                        onCancelPendingRequest = handleCancelPendingRequest,
                        onAddSoloPerson = handleAddSoloPerson,
                        onChangeSoloMemberRole = handleChangeSoloMemberRole,
                        onUpdateSoloInviteRole = handleUpdateSoloInviteRole,
                        onRevokeSoloInvite = handleRevokeSoloInvite,
                        onOpenSoloShareSheet = { listId -> soloShareSheetListId = listId },
                        onOpenImportList = openImportListScreen,
                        importListViewModel = importListViewModel,
                        importListsRepository = importListsRepository,
                        onImportApplied = handleImportApplied,
                        onShowSnackbar = showSnackbar,
                        isRtl = isRtl,
                        reduceMotion = reduceMotion,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (isTopLevelRoute) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            windowInsets = WindowInsets.navigationBars,
                            modifier = Modifier.testTag("just_us_bottom_navigation_bar"),
                        ) {
                            TopLevelDestination.entries.forEach { destination ->
                                val selected = currentRoute == destination.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToDestination(destination) },
                                    icon = {
                                        DestinationIcon(
                                            destination = destination,
                                            selected = selected,
                                            reduceMotion = reduceMotion,
                                            showBadge = destination == TopLevelDestination.SETTINGS && updateUiState.hasUpdateAvailable,
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(destination.labelRes),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    modifier = Modifier.testTag(destination.testTag),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                JustUsNavHost(
                    navController = navController,
                    sessionData = sessionData,
                    actionState = actionState,
                    sessionViewModel = sessionViewModel,
                    listsViewModel = listsViewModel,
                    remindersViewModel = remindersViewModel,
                    approvalsViewModel = approvalsViewModel,
                    approvalsUiState = approvalsUiState,
                    listsUiState = listsUiState,
                    visibleLists = visibleLists,
                    listItemsMap = listItemsMap,
                    categories = categories,
                    listsActionState = listsActionState,
                    activeHomeViewMode = activeHomeViewMode,
                    onSelectHomeViewMode = onSelectHomeViewMode,
                    settingsViewModel = settingsViewModel,
                    updaterViewModel = updaterViewModel,
                    autoExpandUpdatesNonce = autoExpandUpdatesNonce,
                    appLockViewModel = appLockViewModel,
                    preferences = preferences,
                    activeRefreshRateHz = activeRefreshRateHz,
                    onSignOut = onSignOut,
                    onRequestAddPerson = handleRequestAddPerson,
                    onRemoveExtraMember = handleRemoveExtraMember,
                    onCancelPendingRequest = handleCancelPendingRequest,
                    onAddSoloPerson = handleAddSoloPerson,
                    onChangeSoloMemberRole = handleChangeSoloMemberRole,
                    onUpdateSoloInviteRole = handleUpdateSoloInviteRole,
                    onRevokeSoloInvite = handleRevokeSoloInvite,
                    onOpenSoloShareSheet = { listId -> soloShareSheetListId = listId },
                    onOpenImportList = openImportListScreen,
                    importListViewModel = importListViewModel,
                    importListsRepository = importListsRepository,
                    onImportApplied = handleImportApplied,
                    onShowSnackbar = showSnackbar,
                    isRtl = isRtl,
                    reduceMotion = reduceMotion,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = if (isTopLevelRoute) innerPadding.calculateBottomPadding() else 0.dp),
                )
            }
        }

        // Subtle offline indicator pill (hidden while locked or while a foreground push banner is visible)
        OfflineStatusPill(
            isOffline = !isOnline && !isAppLocked && activePushBanner == null,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Animated foreground Material 3 notification banner overlay (never shown while locked)
        InAppNotificationBannerOverlay(
            banner = if (isAppLocked) null else activePushBanner,
            onDismiss = { activePushBanner = null },
            onOpen = { banner ->
                activePushBanner = null
                if (!banner.listId.isNullOrBlank() && !banner.itemId.isNullOrBlank()) {
                    if (!banner.reminderId.isNullOrBlank()) {
                        remindersViewModel.markReminderSeen(
                            listId = banner.listId,
                            itemId = banner.itemId,
                            reminderId = banner.reminderId,
                        )
                    }
                    navController.navigate(listDetailRoute(banner.listId, banner.itemId)) {
                        launchSingleTop = true
                    }
                } else if (banner.openRequests) {
                    navController.navigate(ROUTE_REQUESTS) {
                        launchSingleTop = true
                    }
                }
            },
            onDoneReminder = { banner ->
                activePushBanner = null
                val listId = banner.listId
                val itemId = banner.itemId
                val reminderId = banner.reminderId
                if (!listId.isNullOrBlank() && !itemId.isNullOrBlank() && !reminderId.isNullOrBlank()) {
                    remindersViewModel.completeReminderById(listId, itemId, reminderId)
                }
            },
            onSnoozeReminder = { banner ->
                activePushBanner = null
                val listId = banner.listId
                val itemId = banner.itemId
                val reminderId = banner.reminderId
                if (!listId.isNullOrBlank() && !itemId.isNullOrBlank() && !reminderId.isNullOrBlank()) {
                    remindersViewModel.snoozeReminderById(
                        listId = listId,
                        itemId = itemId,
                        reminderId = reminderId,
                        snoozeMinutes = banner.snoozeMinutes.coerceIn(1, 1440),
                    )
                }
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Automatic "What's new in vX.Y" modal bottom sheet on first launch after an update
        val loadedSettingsPrefs = (settingsUiState as? UiState.Success)?.data
        val bundledReleaseNotes = remember(localizedContext) {
            ReleaseNotesRepository.loadFromAssets(localizedContext)
        }
        val whatsNewEntry = remember(loadedSettingsPrefs?.lastSeenVersionCode, bundledReleaseNotes) {
            if (loadedSettingsPrefs == null) {
                null
            } else {
                ReleaseNotesRepository.resolveWhatsNewEntry(
                    lastSeenVersionCode = loadedSettingsPrefs.lastSeenVersionCode,
                    currentVersionCode = BuildConfig.VERSION_CODE,
                    entries = bundledReleaseNotes,
                )
            }
        }
        if (whatsNewEntry != null && !isAppLocked && pendingDeepLink == null) {
            WhatsNewBottomSheet(
                entry = whatsNewEntry,
                onDismiss = {
                    settingsViewModel.markVersionSeen(BuildConfig.VERSION_CODE)
                },
            )
        }
    }
}

@Composable
private fun DestinationIcon(
    destination: TopLevelDestination,
    selected: Boolean,
    reduceMotion: Boolean,
    showBadge: Boolean = false,
) {
    val label = stringResource(destination.labelRes)
    BadgedBox(
        badge = {
            if (showBadge) {
                Badge()
            }
        },
    ) {
        AnimatedContent(
            targetState = selected,
            transitionSpec = {
                JustUsMotion.fadeThroughEnter(reduceMotion) togetherWith
                    JustUsMotion.fadeThroughExit(reduceMotion)
            },
            label = "nav_icon_${destination.route}",
        ) { isSelected ->
            Icon(
                imageVector = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
                contentDescription = label,
            )
        }
    }
}

@Composable
private fun JustUsNavHost(
    navController: NavHostController,
    sessionData: SessionData,
    actionState: SessionActionState,
    sessionViewModel: SessionViewModel,
    listsViewModel: ListsViewModel,
    remindersViewModel: RemindersViewModel,
    approvalsViewModel: ApprovalsViewModel,
    approvalsUiState: ApprovalsUiState,
    listsUiState: com.example.core.ui.UiState<List<SharedList>>,
    visibleLists: List<SharedList>,
    listItemsMap: Map<String, List<ListItem>>,
    categories: List<com.example.data.model.ListCategory>,
    listsActionState: com.example.ui.screens.lists.ListsActionState,
    activeHomeViewMode: HomeViewMode,
    onSelectHomeViewMode: (HomeViewMode) -> Unit,
    settingsViewModel: SettingsViewModel,
    updaterViewModel: AppUpdaterViewModel,
    autoExpandUpdatesNonce: Int,
    appLockViewModel: AppLockViewModel,
    preferences: UserPreferences,
    activeRefreshRateHz: Int,
    onSignOut: () -> Unit,
    onRequestAddPerson: (SharedList, String, () -> Unit) -> Unit,
    onRemoveExtraMember: (SharedList, ExtraMemberSummary) -> Unit,
    onCancelPendingRequest: (String) -> Unit,
    onAddSoloPerson: (SharedList, String, MemberRole, () -> Unit) -> Unit,
    onChangeSoloMemberRole: (SharedList, ExtraMemberSummary, MemberRole) -> Unit,
    onUpdateSoloInviteRole: (String, ListInvite, MemberRole) -> Unit,
    onRevokeSoloInvite: (String, ListInvite) -> Unit,
    onOpenSoloShareSheet: (String) -> Unit,
    onOpenImportList: () -> Unit,
    importListViewModel: ImportListViewModel,
    importListsRepository: ListsRepository,
    onImportApplied: (AppliedImportReceipt) -> Unit,
    onShowSnackbar: (String) -> Unit,
    isRtl: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val localizedContext = LocalContext.current
    val hostView = LocalView.current

    NavHost(
        navController = navController,
        startDestination = ROUTE_HOME,
        modifier = modifier,
        enterTransition = {
            val fromRoute = initialState.destination.route
            val toRoute = targetState.destination.route
            if (toRoute == ROUTE_LIST_DETAIL) {
                JustUsMotion.containerTransformEnter(reduceMotion = reduceMotion)
            } else {
                val forward = if (toRoute == ROUTE_REQUESTS || toRoute == ROUTE_IMPORT) {
                    true
                } else {
                    TopLevelDestination.indexOfRoute(toRoute) >= TopLevelDestination.indexOfRoute(fromRoute)
                }
                JustUsMotion.sharedAxisXEnter(
                    forward = forward,
                    isRtl = isRtl,
                    reduceMotion = reduceMotion,
                )
            }
        },
        exitTransition = {
            val fromRoute = initialState.destination.route
            val toRoute = targetState.destination.route
            if (toRoute == ROUTE_LIST_DETAIL) {
                JustUsMotion.fadeThroughExit(reduceMotion = reduceMotion)
            } else {
                val forward = if (toRoute == ROUTE_REQUESTS || toRoute == ROUTE_IMPORT) {
                    true
                } else {
                    TopLevelDestination.indexOfRoute(toRoute) >= TopLevelDestination.indexOfRoute(fromRoute)
                }
                JustUsMotion.sharedAxisXExit(
                    forward = forward,
                    isRtl = isRtl,
                    reduceMotion = reduceMotion,
                )
            }
        },
        popEnterTransition = {
            val fromRoute = initialState.destination.route
            if (fromRoute == ROUTE_LIST_DETAIL) {
                JustUsMotion.fadeThroughEnter(reduceMotion = reduceMotion)
            } else {
                JustUsMotion.sharedAxisXEnter(
                    forward = false,
                    isRtl = isRtl,
                    reduceMotion = reduceMotion,
                )
            }
        },
        popExitTransition = {
            val fromRoute = initialState.destination.route
            if (fromRoute == ROUTE_LIST_DETAIL) {
                JustUsMotion.containerTransformExit(reduceMotion = reduceMotion)
            } else {
                JustUsMotion.sharedAxisXExit(
                    forward = false,
                    isRtl = isRtl,
                    reduceMotion = reduceMotion,
                )
            }
        },
    ) {
        composable(route = ROUTE_HOME) {
            HomeScreen(
                sessionData = sessionData,
                actionState = actionState,
                listsUiState = listsUiState,
                listItemsMap = listItemsMap,
                categories = categories,
                listsActionState = listsActionState,
                activeViewMode = activeHomeViewMode,
                onSelectViewMode = onSelectHomeViewMode,
                onOpenInviteSheet = sessionViewModel::openInviteSheet,
                onAcceptInvite = sessionViewModel::acceptInvite,
                onDeclineInvite = sessionViewModel::declineInvite,
                onCancelOutgoingInvite = sessionViewModel::cancelOutgoingInvite,
                onSelectScopeFilter = listsViewModel::setScopeFilter,
                onToggleCategoryFilter = listsViewModel::toggleCategoryFilter,
                onClearCategoryFilters = listsViewModel::clearCategoryFilters,
                onSelectAssigneeFilter = listsViewModel::setAssigneeFilter,
                onSelectSortOption = listsViewModel::setSortOption,
                onSearchQueryChange = listsViewModel::setSearchQuery,
                onSearchActiveChange = listsViewModel::setSearchActive,
                onClearAllFilters = listsViewModel::clearAllFilters,
                onToggleListSelection = listsViewModel::toggleListSelection,
                onSelectAllVisible = listsViewModel::selectAllVisible,
                onClearSelection = listsViewModel::clearSelection,
                onBulkArchiveSelected = listsViewModel::bulkArchiveSelected,
                onBulkChangeCategorySelected = listsViewModel::bulkChangeCategorySelected,
                onBulkDeleteSelected = listsViewModel::bulkDeleteSelected,
                onToggleItemDone = listsViewModel::toggleItemDone,
                onOpenCreateList = listsViewModel::openCreateListSheet,
                onOpenListDetail = { listId ->
                    navController.navigate(listDetailRoute(listId))
                },
                onEditList = { list ->
                    if (list.isPrivate && preferences.requireAuthForPrivateLists) {
                        val fragmentActivity = hostView.context.findActivity() as? FragmentActivity
                        if (fragmentActivity != null) {
                            appLockViewModel.setAuthPromptInProgress(true)
                            BiometricAuthManager.authenticate(
                                activity = fragmentActivity,
                                title = localizedContext.getString(R.string.biometric_prompt_private_list_title),
                                subtitle = localizedContext.getString(R.string.biometric_prompt_private_list_subtitle, list.title),
                                onResult = { result ->
                                    appLockViewModel.setAuthPromptInProgress(false)
                                    if (result is BiometricAuthResult.Succeeded) {
                                        listsViewModel.openEditListSheet(list)
                                    }
                                },
                            )
                        }
                    } else {
                        listsViewModel.openEditListSheet(list)
                    }
                },
                onTogglePinList = listsViewModel::togglePin,
                onDuplicateList = listsViewModel::duplicateList,
                onToggleArchiveList = listsViewModel::toggleArchive,
                onDeleteList = listsViewModel::deleteList,
                onShareList = { list ->
                    if (list.isPrivate) {
                        onShowSnackbar(localizedContext.getString(R.string.share_unavailable_snackbar))
                    } else if (sessionData.profile.isSoloMode() &&
                        list.isSoloList() &&
                        list.ownerUid == sessionData.profile.uid
                    ) {
                        onOpenSoloShareSheet(list.id)
                    } else {
                        listsViewModel.ensureShareLinkMetadata(list)
                        JustUsShareLinks.shareListViaSystemSheet(
                            context = localizedContext,
                            list = list,
                        )
                    }
                },
                onOpenCategoryManager = listsViewModel::openCategorySheet,
                pendingRequestsBadgeCount = approvalsUiState.actionableBadgeCount,
                pendingRequestsByListId = approvalsUiState.pendingCountByListId,
                onOpenRequests = { navController.navigate(ROUTE_REQUESTS) },
                hidePrivatePreviews = preferences.requireAuthForPrivateLists,
                onOpenImportList = onOpenImportList,
            )
        }
        composable(route = ROUTE_IMPORT) {
            ImportListScreen(
                viewModel = importListViewModel,
                sessionData = sessionData,
                visibleLists = visibleLists,
                listItemsMap = listItemsMap,
                listsRepository = importListsRepository,
                onClose = { navController.popBackStack() },
                onImportApplied = onImportApplied,
            )
        }
        composable(route = ROUTE_REQUESTS) {
            RequestsScreen(
                uiState = approvalsUiState,
                onBack = { navController.popBackStack() },
                onApprove = { approval, grantedRole ->
                    approvalsViewModel.approveRequest(
                        approval = approval,
                        approver = sessionData.profile,
                        grantedRole = grantedRole,
                        onSuccess = { fullyApproved ->
                            val msg = if (fullyApproved) {
                                localizedContext.getString(
                                    R.string.requests_approved_snackbar,
                                    approval.targetEmail,
                                )
                            } else {
                                localizedContext.getString(R.string.requests_first_approved_snackbar)
                            }
                            onShowSnackbar(msg)
                        },
                    )
                },
                onDecline = { approval ->
                    approvalsViewModel.rejectRequest(
                        approval = approval,
                        rejecter = sessionData.profile,
                        onSuccess = {
                            onShowSnackbar(localizedContext.getString(R.string.requests_rejected_snackbar))
                        },
                    )
                },
                onCancel = onCancelPendingRequest,
                onAcceptInvitation = { approval ->
                    approvalsViewModel.acceptInvitation(
                        approval = approval,
                        joiner = sessionData.profile,
                        onSuccess = {
                            onShowSnackbar(
                                localizedContext.getString(
                                    R.string.requests_joined_snackbar,
                                    approval.listTitle,
                                ),
                            )
                        },
                    )
                },
                onDeclineInvitation = { approvalId ->
                    approvalsViewModel.declineInvitation(
                        approvalId = approvalId,
                        onSuccess = {
                            onShowSnackbar(localizedContext.getString(R.string.requests_invite_declined_snackbar))
                        },
                    )
                },
            )
        }
        composable(
            route = ROUTE_LIST_DETAIL,
            arguments = listOf(
                navArgument(ARG_LIST_ID) { type = NavType.StringType },
                navArgument(ARG_ITEM_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            val listId = backStackEntry.arguments?.getString(ARG_LIST_ID).orEmpty()
            val initialItemId = backStackEntry.arguments?.getString(ARG_ITEM_ID)
            val uid = sessionData.profile.uid
            val actorName = sessionData.profile.firstName
                .ifBlank { sessionData.profile.displayName }
                .ifBlank { localizedContext.getString(R.string.greeting_fallback_name) }
            val detailViewModel: ListDetailViewModel = viewModel(
                key = "${uid}_$listId",
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val db = FirestoreProvider.getDatabase(app)
                        val notifRepo = NotificationsRepository(db)
                        ListDetailViewModel(
                            listId = listId,
                            currentUserId = uid,
                            listsRepository = ListsRepository(db),
                            notificationsRepository = notifRepo,
                            approvalsRepository = ApprovalsRepository(db, notifRepo),
                            currentUserEmail = sessionData.profile.email,
                            actorNameProvider = { actorName },
                        )
                    }
                },
            )
            ListDetailScreen(
                viewModel = detailViewModel,
                sessionData = sessionData,
                categories = categories,
                onBack = { navController.popBackStack() },
                onOpenCategoryManager = listsViewModel::openCategorySheet,
                approvalsUiState = approvalsUiState,
                onOpenRequests = { navController.navigate(ROUTE_REQUESTS) },
                validateAddPersonEmail = { list, email ->
                    approvalsViewModel.validateAddPersonEmail(email, list, sessionData.couple)
                },
                onRequestAddPerson = onRequestAddPerson,
                onRemoveExtraMember = onRemoveExtraMember,
                onCancelPendingRequest = onCancelPendingRequest,
                validateSoloAddEmail = { list, email, pendingInvites ->
                    approvalsViewModel.validateAddPersonEmail(email, list, sessionData.couple, pendingInvites)
                },
                onAddSoloPerson = onAddSoloPerson,
                onChangeSoloMemberRole = onChangeSoloMemberRole,
                onUpdateSoloInviteRole = onUpdateSoloInviteRole,
                onRevokeSoloInvite = onRevokeSoloInvite,
                remindersViewModel = remindersViewModel,
                initialItemId = initialItemId,
                appLockViewModel = appLockViewModel,
                requireAuthForPrivateLists = preferences.requireAuthForPrivateLists,
            )
        }
        composable(route = ROUTE_REMINDERS) {
            RemindersScreen(
                viewModel = remindersViewModel,
                sessionData = sessionData,
                visibleLists = visibleLists,
                onOpenItem = { listId, itemId ->
                    navController.navigate(listDetailRoute(listId, itemId))
                },
            )
        }
        composable(route = ROUTE_SETTINGS) {
            val currentNotificationPrefs by remindersViewModel.notificationPrefsState.collectAsStateWithLifecycle()
            SettingsScreen(
                viewModel = settingsViewModel,
                updaterViewModel = updaterViewModel,
                appLockViewModel = appLockViewModel,
                sessionData = sessionData,
                isUpdatingColor = actionState.isUpdatingColor,
                activeRefreshRateHz = activeRefreshRateHz,
                notificationPrefs = currentNotificationPrefs,
                visibleLists = visibleLists,
                listItemsMap = listItemsMap,
                categories = categories,
                autoExpandUpdatesNonce = autoExpandUpdatesNonce,
                isSavingMode = actionState.isSavingMode,
                onSwitchAppMode = { targetMode ->
                    settingsViewModel.setCachedAppMode(targetMode)
                    sessionViewModel.switchAppMode(
                        targetMode = targetMode,
                        currentLists = visibleLists,
                        onNeedPartnerPairing = sessionViewModel::openInviteSheet,
                    )
                },
                onUserColorSelected = sessionViewModel::updateUserColor,
                onOpenInviteSheet = sessionViewModel::openInviteSheet,
                onUpdateNotificationPrefs = remindersViewModel::updateNotificationPrefsInline,
                onHideNotificationContentSynced = remindersViewModel::syncHideNotificationContent,
                onOpenCategoryManager = listsViewModel::openCategorySheet,
                onOpenImportList = onOpenImportList,
                onSignOut = onSignOut,
            )
        }
    }
}
