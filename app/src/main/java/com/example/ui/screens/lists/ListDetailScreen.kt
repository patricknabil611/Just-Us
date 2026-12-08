package com.example.ui.screens.lists

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.core.ui.JustUsErrorState
import com.example.core.ui.JustUsHaptics
import com.example.core.ui.UiState
import com.example.data.auth.findActivity
import com.example.data.model.ExtraMemberSummary
import com.example.data.model.ItemReminder
import com.example.data.model.ListCategory
import com.example.data.model.ListInvite
import com.example.data.model.ListItem
import com.example.data.model.MemberRole
import com.example.data.model.ReminderStatus
import com.example.data.model.SharedList
import com.example.data.model.UserNotificationPrefs
import com.example.data.model.buildListMemberOptions
import com.example.security.AppLockUiState
import com.example.security.AppLockViewModel
import com.example.security.BiometricAuthManager
import com.example.security.BiometricAuthResult
import com.example.share.JustUsShareLinks
import com.example.ui.components.ItemEditorSheet
import com.example.ui.components.ListEditorSheet
import com.example.ui.components.ReminderEditorSheet
import com.example.ui.components.SoloShareListSheet
import com.example.ui.screens.lock.NoDeviceSecurityDialog
import com.example.ui.screens.lock.PrivateListLockedGate
import com.example.ui.screens.reminders.RemindersViewModel
import com.example.ui.screens.requests.AddPersonValidationError
import com.example.ui.screens.requests.ApprovalsUiState
import com.example.ui.session.SessionData
import com.example.ui.theme.ListColorPresets
import com.example.ui.theme.LocalTonalNotesColors
import com.example.ui.theme.rememberHarmonizedListColors
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Date

/**
 * Tonal Notes List Detail Screen:
 * - Warm paper-like light background & matching deep neutral dark background
 * - Minimal top bar (back + overflow menu only), large inline-editable 30sp list title,
 *   summary + progress ring, and instant filter chips (All / You / Partner / Done)
 * - Soft blue ("You") and pink ("Partner") tonal item rows with inline editing, 1-level sub-items,
 *   long-press drag reordering (sub-items move with parent), swipe right=done / swipe left=delete
 *   with 5-second Undo snackbar, fast inline "+ Add item" with multi-line paste splitting,
 *   collapsible "N completed items" section (collapsed by default), and a 5-button keyboard toolbar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListDetailScreen(
    viewModel: ListDetailViewModel,
    sessionData: SessionData,
    categories: List<ListCategory>,
    onBack: () -> Unit,
    onOpenCategoryManager: () -> Unit,
    approvalsUiState: ApprovalsUiState = ApprovalsUiState(),
    onOpenRequests: () -> Unit = {},
    validateAddPersonEmail: (SharedList, String) -> AddPersonValidationError? = { _, _ -> null },
    onRequestAddPerson: (SharedList, String, () -> Unit) -> Unit = { _, _, _ -> },
    onRemoveExtraMember: (SharedList, ExtraMemberSummary) -> Unit = { _, _ -> },
    onCancelPendingRequest: (String) -> Unit = {},
    validateSoloAddEmail: (SharedList, String, List<ListInvite>) -> AddPersonValidationError? = { list, email, _ ->
        validateAddPersonEmail(list, email)
    },
    onAddSoloPerson: (SharedList, String, MemberRole, () -> Unit) -> Unit = { _, _, _, _ -> },
    onChangeSoloMemberRole: (SharedList, ExtraMemberSummary, MemberRole) -> Unit = { _, _, _ -> },
    onUpdateSoloInviteRole: (String, ListInvite, MemberRole) -> Unit = { _, _, _ -> },
    onRevokeSoloInvite: (String, ListInvite) -> Unit = { _, _ -> },
    remindersViewModel: RemindersViewModel? = null,
    initialItemId: String? = null,
    appLockViewModel: AppLockViewModel? = null,
    requireAuthForPrivateLists: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val detailUiState by viewModel.detailState.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    val appLockState by (appLockViewModel?.uiState ?: remember { flowOf(AppLockUiState()) })
        .collectAsStateWithLifecycle(initialValue = AppLockUiState())

    val snackbarHostState = remember { SnackbarHostState() }
    val reduceMotion = LocalReduceMotion.current
    val tonalColors = LocalTonalNotesColors.current
    val localizedContext = LocalContext.current
    val hostView = LocalView.current

    val myProfile = sessionData.profile
    val isSoloMode = myProfile.isSoloMode()
    val partner = remember(sessionData.couple, myProfile.uid, isSoloMode) {
        if (isSoloMode) null else sessionData.couple?.otherPartner(myProfile.uid)
    }

    LaunchedEffect(actionState.listDeletedOrClosed) {
        if (actionState.listDeletedOrClosed) onBack()
    }

    // Snackbars: 5-second Delete -> Undo, plus "Mark parent done" when all sub-items finish
    val snackbarEvent = actionState.snackbarEvent
    LaunchedEffect(snackbarEvent?.id) {
        if (snackbarEvent != null) {
            val message = if (snackbarEvent.formatArg != null) {
                localizedContext.getString(snackbarEvent.messageRes, snackbarEvent.formatArg)
            } else {
                localizedContext.getString(snackbarEvent.messageRes)
            }
            val undoItem = snackbarEvent.deletedItemToUndo
            val parentToMark = snackbarEvent.parentItemToMarkDone
            val actionLabel = when {
                undoItem != null -> localizedContext.getString(R.string.item_undo_action)
                parentToMark != null -> localizedContext.getString(R.string.tonal_mark_parent_done_action)
                else -> null
            }
            val result = if (undoItem != null) {
                val timed = withTimeoutOrNull(DELETE_UNDO_SNACKBAR_MS) {
                    snackbarHostState.showSnackbar(
                        message = message,
                        actionLabel = actionLabel,
                        duration = SnackbarDuration.Indefinite,
                    )
                }
                if (timed == null) {
                    snackbarHostState.currentSnackbarData?.dismiss()
                }
                timed
            } else {
                snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = actionLabel,
                    duration = if (actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
                )
            }
            if (result == SnackbarResult.ActionPerformed) {
                if (undoItem != null) {
                    viewModel.undoDeleteItem(undoItem)
                } else if (parentToMark != null) {
                    viewModel.toggleItemDone(parentToMark)
                }
            }
            viewModel.consumeSnackbar()
        }
    }

    val loadedData = (detailUiState as? UiState.Success)?.data
    val currentList = loadedData?.list
    val canManageList = currentList?.isPartnerForUser(myProfile.uid, sessionData.couple) ?: false
    val canEditItems = currentList?.canEditItemsForUser(myProfile.uid, sessionData.couple) ?: false
    val isViewer = currentList?.isViewerForUser(myProfile.uid, sessionData.couple) ?: false
    val canInstantShareSolo = currentList != null &&
        isSoloMode &&
        currentList.isSoloList() &&
        currentList.ownerUid == myProfile.uid &&
        !currentList.isPrivate
    val canAssignPartner = !isSoloMode && currentList?.isPrivate == false && partner != null
    val listColorHex = currentList?.colorHex ?: ListColorPresets.DEFAULT_HEX
    val listTokens = rememberHarmonizedListColors(listColorHex)

    // Re-lock private list upon leaving ListDetailScreen
    val currentListId = currentList?.id
    DisposableEffect(currentListId, appLockViewModel) {
        onDispose {
            if (!currentListId.isNullOrBlank()) {
                appLockViewModel?.lockPrivateList(currentListId)
            }
        }
    }

    // Private list biometric lock gate (unchanged security behavior)
    val isPrivateGateLocked = currentList?.isPrivate == true &&
        requireAuthForPrivateLists &&
        currentList.id !in appLockState.unlockedPrivateListIds

    if (isPrivateGateLocked && currentList != null) {
        var gateFeedback by remember(currentList.id) { mutableStateOf<String?>(null) }
        var gateIsError by remember(currentList.id) { mutableStateOf(false) }
        var gateUsePinFallback by remember(currentList.id) { mutableStateOf(false) }
        var gateAutoPrompted by remember(currentList.id) { mutableStateOf(false) }
        var showNoSecurityDialog by remember(currentList.id) { mutableStateOf(false) }

        if (showNoSecurityDialog) {
            NoDeviceSecurityDialog(
                onDismiss = { showNoSecurityDialog = false },
                onOpenSettings = { BiometricAuthManager.openSystemSecuritySettings(localizedContext) },
            )
        }

        val triggerPrivateUnlock: (Boolean) -> Unit = { forcePinOnly ->
            val fragmentActivity = hostView.context.findActivity() as? FragmentActivity
            if (fragmentActivity != null) {
                gateFeedback = null
                gateIsError = false
                appLockViewModel?.setAuthPromptInProgress(true)
                BiometricAuthManager.authenticate(
                    activity = fragmentActivity,
                    title = localizedContext.getString(R.string.biometric_prompt_private_list_title),
                    subtitle = localizedContext.getString(R.string.biometric_prompt_private_list_subtitle, currentList.title),
                    forceDeviceCredentialOnly = forcePinOnly,
                    onFailedAttempt = {
                        gateIsError = true
                        gateFeedback = localizedContext.getString(R.string.app_lock_failed_attempt_message)
                    },
                    onResult = { result ->
                        appLockViewModel?.setAuthPromptInProgress(false)
                        when (result) {
                            BiometricAuthResult.Succeeded -> {
                                gateFeedback = null
                                gateIsError = false
                                gateUsePinFallback = false
                                appLockViewModel?.markPrivateListUnlocked(currentList.id)
                            }
                            BiometricAuthResult.UserCancelled -> {
                                gateIsError = false
                                gateFeedback = localizedContext.getString(R.string.app_lock_cancelled_message)
                            }
                            is BiometricAuthResult.TemporaryLockout -> {
                                gateIsError = true
                                gateUsePinFallback = true
                                gateFeedback = localizedContext.getString(R.string.app_lock_temp_lockout_message, 30)
                            }
                            is BiometricAuthResult.PermanentLockout -> {
                                gateIsError = true
                                gateUsePinFallback = true
                                gateFeedback = localizedContext.getString(R.string.app_lock_perm_lockout_message)
                            }
                            is BiometricAuthResult.BiometricChanged -> {
                                gateIsError = true
                                gateUsePinFallback = true
                                gateFeedback = localizedContext.getString(R.string.app_lock_biometric_changed_message)
                            }
                            is BiometricAuthResult.NoDeviceSecurity -> {
                                gateIsError = true
                                gateFeedback = localizedContext.getString(R.string.app_lock_no_security_message)
                                showNoSecurityDialog = true
                            }
                            is BiometricAuthResult.Error -> {
                                gateIsError = true
                                gateFeedback = result.rawMessage.ifBlank {
                                    localizedContext.getString(R.string.app_lock_cancelled_message)
                                }
                            }
                        }
                    },
                )
            }
        }

        LaunchedEffect(currentList.id, appLockState.isAppLocked) {
            if (!appLockState.isAppLocked && !gateAutoPrompted && !appLockState.isAuthPromptInProgress) {
                gateAutoPrompted = true
                triggerPrivateUnlock(false)
            }
        }

        PrivateListLockedGate(
            listTitle = currentList.title,
            listIcon = currentList.icon,
            accentColor = listTokens.accent,
            containerColor = listTokens.container,
            onContainerColor = listTokens.onContainer,
            feedbackMessage = gateFeedback,
            isError = gateIsError,
            usePinFallback = gateUsePinFallback,
            isAuthInProgress = appLockState.isAuthPromptInProgress,
            onBack = onBack,
            onRequestUnlock = triggerPrivateUnlock,
            modifier = modifier,
        )
        return
    }

    // Deep-link item opening
    var handledDeepLinkItemId by remember(initialItemId) { mutableStateOf<String?>(null) }
    LaunchedEffect(initialItemId, loadedData, isPrivateGateLocked) {
        if (isPrivateGateLocked) return@LaunchedEffect
        val targetId = initialItemId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        if (handledDeepLinkItemId == targetId || loadedData == null) return@LaunchedEffect
        val allItems = loadedData.activeItems + loadedData.completedItems
        val targetItem = allItems.firstOrNull { it.id == targetId }
        if (targetItem != null) {
            handledDeepLinkItemId = targetId
            viewModel.openItemEditor(targetItem)
        }
    }

    // Dialog & sheet states
    var showSortDialog by remember { mutableStateOf(false) }
    var showDeleteCompletedConfirm by remember { mutableStateOf(false) }
    var showSoloShareSheet by remember { mutableStateOf(false) }
    var datePickerItem by remember { mutableStateOf<ListItem?>(null) }
    var datePickerForDraft by remember { mutableStateOf(false) }
    var directReminderTarget by remember { mutableStateOf<Pair<ListItem, ItemReminder?>?>(null) }
    var reminderEditorContext by remember { mutableStateOf<Pair<ItemReminder?, Long?>?>(null) }

    val memberOptions = remember(currentList, myProfile, sessionData.couple) {
        buildListMemberOptions(currentList, myProfile, sessionData.couple)
    }
    val userNotificationPrefs by (remindersViewModel?.notificationPrefsState ?: remember { flowOf(UserNotificationPrefs()) })
        .collectAsStateWithLifecycle(initialValue = UserNotificationPrefs())
    val remindersActionState by (remindersViewModel?.actionState ?: remember { flowOf(null) })
        .collectAsStateWithLifecycle(initialValue = null)

    // Optimistic ordering during long-press drag-to-reorder
    val serverActiveItems = loadedData?.activeItems.orEmpty()
    val completedItems = loadedData?.completedItems.orEmpty()
    val allItems = remember(serverActiveItems, completedItems) { serverActiveItems + completedItems }
    var localActiveItems by remember(serverActiveItems) { mutableStateOf(serverActiveItems) }
    var draggingItemId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var avgItemHeightPx by remember { mutableIntStateOf(136) }

    // Inline editing & fast-add draft state
    var focusedItemId by remember { mutableStateOf<String?>(null) }
    var focusRequestTargetId by remember { mutableStateOf<String?>(null) }
    var focusRequestNonce by remember { mutableIntStateOf(0) }

    var isComposingDraft by remember { mutableStateOf(false) }
    var draftInsertAfterId by remember { mutableStateOf<String?>(null) }
    var draftText by remember { mutableStateOf("") }
    var draftParentId by remember { mutableStateOf<String?>(null) }
    var draftAssigneeUids by remember { mutableStateOf<List<String>>(emptyList()) }
    var draftDueDateMillis by remember { mutableStateOf<Long?>(null) }
    var draftFocusNonce by remember { mutableIntStateOf(0) }
    var isDraftFocused by remember { mutableStateOf(false) }

    val hierarchyRows = remember(localActiveItems, allItems, actionState.activeSort, myProfile.uid, partner?.uid) {
        TonalNotesHelpers.buildHierarchy(
            activeItems = localActiveItems,
            allItems = allItems,
            sort = actionState.activeSort,
            currentUserId = myProfile.uid,
            partnerUid = partner?.uid,
        )
    }

    val visibleActiveRows = remember(hierarchyRows, actionState.activeFilter, myProfile.uid, partner?.uid) {
        TonalNotesHelpers.filterActiveRows(
            rows = hierarchyRows,
            filter = actionState.activeFilter,
            currentUserId = myProfile.uid,
            partnerUid = partner?.uid,
        )
    }

    val visibleCompletedItems = remember(completedItems, actionState.activeFilter, myProfile.uid, partner?.uid) {
        TonalNotesHelpers.filterCompletedItems(
            completedItems = completedItems,
            filter = actionState.activeFilter,
            currentUserId = myProfile.uid,
            partnerUid = partner?.uid,
        )
    }

    val focusedItem = remember(focusedItemId, allItems) {
        focusedItemId?.let { id -> allItems.firstOrNull { it.id == id } }
    }
    val focusedDisplayRow = remember(focusedItemId, hierarchyRows) {
        focusedItemId?.let { id -> hierarchyRows.firstOrNull { it.item.id == id } }
    }

    fun resolveUidsForAssignee(kind: TonalAssigneeKind): List<String> = when (kind) {
        TonalAssigneeKind.YOU -> listOf(myProfile.uid)
        TonalAssigneeKind.PARTNER -> listOfNotNull(partner?.uid)
        TonalAssigneeKind.BOTH -> listOfNotNull(myProfile.uid, partner?.uid)
        TonalAssigneeKind.NONE -> emptyList()
    }

    fun triggerShareList() {
        val list = currentList ?: return
        if (list.isPrivate) return
        if (canInstantShareSolo) {
            showSoloShareSheet = true
        } else {
            viewModel.ensureShareLinkMetadata(list, sessionData.couple)
            JustUsShareLinks.shareListViaSystemSheet(
                context = localizedContext,
                list = list,
            )
        }
    }

    fun startDraft(
        insertAfterId: String?,
        parentId: String?,
        defaultAssignees: List<String>,
    ) {
        focusedItemId = null
        draftInsertAfterId = insertAfterId
        draftParentId = parentId
        draftAssigneeUids = defaultAssignees
        draftDueDateMillis = null
        draftText = ""
        isComposingDraft = true
        isDraftFocused = true
        draftFocusNonce += 1
    }

    // Dialogs & sheets
    if (showSortDialog) {
        TonalSortDialog(
            selectedSort = actionState.activeSort,
            onSelect = { viewModel.setSort(it) },
            onDismiss = { showSortDialog = false },
        )
    }

    if (showDeleteCompletedConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteCompletedConfirm = false },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(stringResource(R.string.tonal_delete_completed_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.tonal_delete_completed_message,
                        completedItems.size,
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteCompletedConfirm = false
                        viewModel.deleteAllCompleted()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("tonal_confirm_delete_completed_button"),
                ) {
                    Text(stringResource(R.string.tonal_delete_completed_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteCompletedConfirm = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    val activeDateTarget = datePickerItem
    if (activeDateTarget != null || datePickerForDraft) {
        val initialMillis = if (datePickerForDraft) {
            draftDueDateMillis
        } else {
            activeDateTarget?.dueDate?.toDate()?.time
        }
        TonalDatePickerDialog(
            initialMillis = initialMillis,
            onConfirm = { pickedMillis ->
                if (datePickerForDraft) {
                    draftDueDateMillis = pickedMillis
                } else if (activeDateTarget != null) {
                    viewModel.updateItemDueDate(
                        item = activeDateTarget,
                        dueDate = pickedMillis?.let { Timestamp(Date(it)) },
                    )
                }
                datePickerItem = null
                datePickerForDraft = false
            },
            onDismiss = {
                datePickerItem = null
                datePickerForDraft = false
            },
        )
    }

    val directRem = directReminderTarget
    if (directRem != null && currentList != null && remindersViewModel != null && canEditItems) {
        val (targetItem, existingRem) = directRem
        ReminderEditorSheet(
            existingReminder = existingRem,
            itemTitle = targetItem.title,
            itemDueDateMillis = targetItem.dueDate?.toDate()?.time,
            memberOptions = memberOptions,
            userNotificationPrefs = userNotificationPrefs,
            isSaving = remindersActionState?.isSaving == true,
            onDismiss = { directReminderTarget = null },
            onDelete = existingRem?.let { rem ->
                {
                    remindersViewModel.deleteReminder(rem) { ok ->
                        if (ok) directReminderTarget = null
                    }
                }
            },
            onSave = { remindAtMillis, repeat, customDays, repeatUntilMillis, notifyUids, msg, channel, snoozeMins ->
                remindersViewModel.saveReminder(
                    list = currentList,
                    item = targetItem,
                    existingReminderId = existingRem?.id,
                    remindAtMillis = remindAtMillis,
                    repeat = repeat,
                    customIntervalDays = customDays,
                    repeatUntilMillis = repeatUntilMillis,
                    notifyUids = notifyUids,
                    message = msg,
                    channel = channel,
                    snoozeMinutes = snoozeMins,
                    onComplete = { ok ->
                        if (ok) directReminderTarget = null
                    },
                )
            },
            isSoloMode = isSoloMode,
        )
    }

    if (showSoloShareSheet && currentList != null && canInstantShareSolo) {
        val soloInvites = loadedData?.soloInvites.orEmpty()
        SoloShareListSheet(
            list = currentList,
            soloInvites = soloInvites,
            isMutating = approvalsUiState.isMutating,
            validateEmail = { email -> validateSoloAddEmail(currentList, email, soloInvites) },
            onAddPerson = { email, role, onDone -> onAddSoloPerson(currentList, email, role, onDone) },
            onChangeMemberRole = { member, newRole -> onChangeSoloMemberRole(currentList, member, newRole) },
            onRemoveMember = { member -> onRemoveExtraMember(currentList, member) },
            onUpdateInviteRole = { invite, newRole -> onUpdateSoloInviteRole(currentList.id, invite, newRole) },
            onRevokeInvite = { invite -> onRevokeSoloInvite(currentList.id, invite) },
            onShareLink = {
                viewModel.ensureShareLinkMetadata(currentList, null)
                JustUsShareLinks.shareListViaSystemSheet(
                    context = localizedContext,
                    list = currentList,
                )
            },
            onDismiss = { showSoloShareSheet = false },
        )
    }

    if (actionState.isListSettingsOpen && currentList != null && canManageList) {
        ListEditorSheet(
            existingList = currentList,
            currentUserId = myProfile.uid,
            isPaired = !isSoloMode && sessionData.couple != null,
            categories = categories,
            isSaving = actionState.isSaving,
            onDismiss = viewModel::dismissListSettings,
            onOpenCategoryManager = onOpenCategoryManager,
            onSave = { title, icon, colorHex, category, isPrivate, notifyOnActivity, activityNotifyUids ->
                viewModel.updateListSettings(
                    existing = currentList,
                    title = title,
                    icon = icon,
                    colorHex = colorHex,
                    category = category,
                    isPrivate = isPrivate,
                    couple = if (isSoloMode && currentList.isSoloList()) null else sessionData.couple,
                    notifyOnActivity = notifyOnActivity,
                    activityNotifyUids = activityNotifyUids,
                )
            },
            currentUserProfile = myProfile,
            couple = sessionData.couple,
            pendingApprovals = approvalsUiState.pendingApprovalsForList(currentList.id),
            isMutatingPeople = approvalsUiState.isMutating,
            validateAddPersonEmail = { email ->
                if (currentList.isSoloList()) {
                    validateSoloAddEmail(currentList, email, loadedData?.soloInvites.orEmpty())
                } else {
                    validateAddPersonEmail(currentList, email)
                }
            },
            onRequestAddPerson = { email, onSent -> onRequestAddPerson(currentList, email, onSent) },
            onRemoveExtraMember = { member -> onRemoveExtraMember(currentList, member) },
            onCancelPendingRequest = onCancelPendingRequest,
            isSoloMode = isSoloMode,
            soloInvites = loadedData?.soloInvites.orEmpty(),
            onAddSoloPerson = { email, role, onDone -> onAddSoloPerson(currentList, email, role, onDone) },
            onChangeSoloMemberRole = { member, role -> onChangeSoloMemberRole(currentList, member, role) },
            onUpdateSoloInviteRole = { invite, role -> onUpdateSoloInviteRole(currentList.id, invite, role) },
            onRevokeSoloInvite = { invite -> onRevokeSoloInvite(currentList.id, invite) },
        )
    }

    val editingItem = actionState.editingItem
    if (editingItem != null && currentList != null) {
        val itemRemindersFlow = remember(currentList.id, editingItem.id, remindersViewModel) {
            remindersViewModel?.observeRemindersForItem(currentList.id, editingItem.id)
                ?: flowOf(emptyList())
        }
        val itemReminders by itemRemindersFlow.collectAsStateWithLifecycle(initialValue = emptyList())

        LaunchedEffect(editingItem.id, itemReminders) {
            val nowMillis = System.currentTimeMillis()
            itemReminders.forEach { rem ->
                val targetsMe = myProfile.uid in rem.notifyUids
                val isFiredOrDue = rem.resolvedStatus() == ReminderStatus.FIRED ||
                    (rem.resolvedStatus() == ReminderStatus.ACTIVE && rem.remindAtMillis() <= nowMillis)
                if (targetsMe && isFiredOrDue && myProfile.uid !in rem.seenByUids && rem.id.isNotBlank()) {
                    remindersViewModel?.markReminderSeen(
                        listId = currentList.id,
                        itemId = editingItem.id,
                        reminderId = rem.id,
                    )
                }
            }
        }

        ItemEditorSheet(
            item = editingItem,
            isPrivateList = currentList.isPrivate,
            myProfile = myProfile,
            partner = partner,
            isSaving = actionState.isSaving,
            onDismiss = {
                reminderEditorContext = null
                viewModel.dismissItemEditor()
            },
            onDelete = {
                reminderEditorContext = null
                viewModel.deleteItemWithUndo(it)
            },
            onSave = { title, notes, dueDate, hasDueTime, assignedUids, priority, notifyOnActivity, activityNotifyUids ->
                viewModel.saveItemEdits(
                    item = editingItem,
                    title = title,
                    notes = notes,
                    dueDate = dueDate,
                    hasDueTime = hasDueTime,
                    assignedToUids = assignedUids,
                    priority = priority,
                    notifyOnActivity = notifyOnActivity,
                    activityNotifyUids = activityNotifyUids,
                )
            },
            memberOptions = memberOptions,
            itemReminders = itemReminders,
            onAddReminderClick = { currentDueMillis -> reminderEditorContext = null to currentDueMillis },
            onEditReminderClick = { existingReminder ->
                reminderEditorContext = existingReminder to editingItem.dueDate?.toDate()?.time
            },
            onDeleteReminderClick = { rem -> remindersViewModel?.deleteReminder(rem) },
            onShareItem = if (!currentList.isPrivate) {
                {
                    viewModel.ensureShareLinkMetadata(currentList, sessionData.couple)
                    JustUsShareLinks.shareListViaSystemSheet(
                        context = localizedContext,
                        list = currentList,
                        itemId = editingItem.id,
                    )
                }
            } else {
                null
            },
            isReadOnly = isViewer,
        )

        val activeReminderCtx = reminderEditorContext
        if (activeReminderCtx != null && remindersViewModel != null && canEditItems) {
            val (existingRem, currentDueMillis) = activeReminderCtx
            ReminderEditorSheet(
                existingReminder = existingRem,
                itemTitle = editingItem.title,
                itemDueDateMillis = currentDueMillis ?: editingItem.dueDate?.toDate()?.time,
                memberOptions = memberOptions,
                userNotificationPrefs = userNotificationPrefs,
                isSaving = remindersActionState?.isSaving == true,
                onDismiss = { reminderEditorContext = null },
                onDelete = existingRem?.let { rem ->
                    {
                        remindersViewModel.deleteReminder(rem) { ok ->
                            if (ok) reminderEditorContext = null
                        }
                    }
                },
                onSave = { remindAtMillis, repeat, customDays, repeatUntilMillis, notifyUids, msg, channel, snoozeMins ->
                    remindersViewModel.saveReminder(
                        list = currentList,
                        item = editingItem,
                        existingReminderId = existingRem?.id,
                        remindAtMillis = remindAtMillis,
                        repeat = repeat,
                        customIntervalDays = customDays,
                        repeatUntilMillis = repeatUntilMillis,
                        notifyUids = notifyUids,
                        message = msg,
                        channel = channel,
                        snoozeMinutes = snoozeMins,
                        onComplete = { ok ->
                            if (ok) reminderEditorContext = null
                        },
                    )
                },
                isSoloMode = isSoloMode,
            )
        }
    }

    val showKeyboardToolbar = canEditItems && currentList != null && (focusedItem != null || isComposingDraft)

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("list_detail_screen"),
        containerColor = tonalColors.paperBackground,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TonalNotesTopBar(
                currentList = currentList,
                hasCompletedItems = completedItems.isNotEmpty(),
                canEditItems = canEditItems,
                canManageList = canManageList,
                onBack = onBack,
                onUncheckAll = viewModel::uncheckAllCompleted,
                onRequestDeleteCompleted = { showDeleteCompletedConfirm = true },
                onOpenSortDialog = { showSortDialog = true },
                onShareList = ::triggerShareList,
                onOpenListSettings = viewModel::openListSettings,
            )
        },
        bottomBar = {
            AnimatedVisibility(
                visible = showKeyboardToolbar,
                enter = if (reduceMotion) fadeIn(JustUsMotion.fastTween(true)) else slideInVertically { it } + fadeIn(),
                exit = if (reduceMotion) fadeOut(JustUsMotion.fastTween(true)) else slideOutVertically { it } + fadeOut(),
            ) {
                val targetItem = focusedItem
                val targetRow = focusedDisplayRow
                val currentAssigneeKind = if (targetItem != null) {
                    TonalNotesHelpers.resolveAssigneeKind(targetItem, myProfile.uid, partner?.uid)
                } else {
                    TonalNotesHelpers.resolveAssigneeKind(
                        ListItem(assignedToUids = draftAssigneeUids),
                        myProfile.uid,
                        partner?.uid,
                    )
                }
                val isTargetSubItem = if (targetRow != null) targetRow.isSubItem else draftParentId != null
                val indentCandidateParentId = when {
                    targetItem != null && !isTargetSubItem ->
                        TonalNotesHelpers.findIndentParentId(hierarchyRows, targetItem.id)
                    targetItem == null && !isTargetSubItem -> {
                        val afterId = draftInsertAfterId
                        val anchorRow = if (afterId != null) {
                            hierarchyRows.firstOrNull { it.item.id == afterId }
                        } else {
                            hierarchyRows.lastOrNull()
                        }
                        if (anchorRow != null) {
                            anchorRow.parentId ?: anchorRow.item.id
                        } else {
                            null
                        }
                    }
                    else -> null
                }
                val canToggleIndent = isTargetSubItem || indentCandidateParentId != null

                TonalNotesKeyboardToolbar(
                    hasReminder = (targetItem?.reminderCount ?: 0) > 0,
                    hasDate = if (targetItem != null) targetItem.dueDate != null else draftDueDateMillis != null,
                    assigneeKind = currentAssigneeKind,
                    canAssignPartner = canAssignPartner,
                    partnerName = partner?.firstName,
                    isSubItem = isTargetSubItem,
                    canToggleIndent = canToggleIndent,
                    canUndo = actionState.canUndoToolbarEdit,
                    onReminderClick = {
                        if (targetItem != null) {
                            directReminderTarget = targetItem to null
                        } else if (draftText.trim().isNotEmpty()) {
                            val titleToSave = draftText.trim()
                            viewModel.addItemInline(
                                title = titleToSave,
                                assignedToUids = draftAssigneeUids,
                                parentId = draftParentId,
                                insertAfterItemId = draftInsertAfterId,
                                dueDate = draftDueDateMillis?.let { Timestamp(Date(it)) },
                                onCreated = { newId ->
                                    isComposingDraft = false
                                    draftText = ""
                                    directReminderTarget = ListItem(
                                        id = newId,
                                        title = titleToSave,
                                        assignedToUids = draftAssigneeUids,
                                        dueDate = draftDueDateMillis?.let { Timestamp(Date(it)) },
                                    ) to null
                                },
                            )
                        }
                    },
                    onDateClick = {
                        if (targetItem != null) {
                            datePickerForDraft = false
                            datePickerItem = targetItem
                        } else {
                            datePickerItem = null
                            datePickerForDraft = true
                        }
                    },
                    onSelectAssignee = { kind ->
                        val nextUids = resolveUidsForAssignee(kind)
                        if (targetItem != null) {
                            viewModel.updateItemAssignee(targetItem, nextUids)
                        } else {
                            draftAssigneeUids = nextUids
                        }
                    },
                    onToggleIndentClick = {
                        if (targetItem != null) {
                            val nextParent = if (isTargetSubItem) null else indentCandidateParentId
                            viewModel.setItemParent(targetItem, nextParent)
                        } else {
                            draftParentId = if (isTargetSubItem) null else indentCandidateParentId
                        }
                    },
                    onUndoClick = viewModel::undoLastToolbarEdit,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            when (val state = detailUiState) {
                UiState.Loading, UiState.Empty -> {
                    TonalNotesLoadingSkeleton(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp),
                    )
                }

                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        JustUsErrorState(
                            message = state.detail?.takeIf { it.isNotBlank() }
                                ?: stringResource(state.messageRes),
                            onRetry = onBack,
                        )
                    }
                }

                is UiState.Success -> {
                    val list = state.data.list
                    if (state.data.accessDenied || list == null) {
                        ListNoAccessScreen(
                            shareMeta = state.data.shareLinkMetadata,
                            existingRequest = state.data.existingAccessRequest,
                            isRequestingAccess = actionState.isRequestingAccess,
                            isJoiningList = actionState.isJoiningList,
                            onRequestAccess = { meta -> viewModel.requestAccess(meta, myProfile) },
                            onJoinApprovedList = { approval -> viewModel.joinApprovedList(approval, myProfile) },
                            onCancelRequest = viewModel::cancelAccessRequest,
                            onBackHome = onBack,
                        )
                    } else {
                        val totalCount = serverActiveItems.size + completedItems.size
                        val doneCount = completedItems.size
                        val isListCompletelyEmpty = totalCount == 0 && !isComposingDraft
                        val showPartnerFilter = !isSoloMode || partner != null
                        val isDoneOnlyFilter = actionState.activeFilter == TonalNotesFilter.DONE
                        val showCompletedExpanded = isDoneOnlyFilter || actionState.isDoneSectionExpanded

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 680.dp),
                            contentPadding = PaddingValues(bottom = 84.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            // 1. Editorial Tonal Notes header: 30sp editable title + summary/progress ring + filter chips
                            item(key = "tonal_header", contentType = "header") {
                                TonalNotesHeaderBlock(
                                    list = list,
                                    totalCount = totalCount,
                                    doneCount = doneCount,
                                    activeFilter = actionState.activeFilter,
                                    showPartnerFilter = showPartnerFilter,
                                    canEditTitle = canManageList,
                                    isViewer = isViewer,
                                    onCommitTitle = { newTitle ->
                                        viewModel.renameListInline(list, newTitle, sessionData.couple)
                                    },
                                    onSelectFilter = viewModel::setFilter,
                                )
                            }

                            // 2. Empty state when list has zero items
                            if (isListCompletelyEmpty) {
                                item(key = "tonal_empty_state", contentType = "empty_state") {
                                    TonalNotesEmptyState(
                                        canEditItems = canEditItems,
                                        onStartAdding = {
                                            startDraft(
                                                insertAfterId = null,
                                                parentId = null,
                                                defaultAssignees = emptyList(),
                                            )
                                        },
                                    )
                                }
                            } else if (!isDoneOnlyFilter && visibleActiveRows.isEmpty() && visibleCompletedItems.isEmpty() && !isComposingDraft) {
                                item(key = "tonal_filtered_empty", contentType = "empty_state") {
                                    TonalNotesFilteredEmptyState(filter = actionState.activeFilter)
                                }
                            } else if (isDoneOnlyFilter && visibleCompletedItems.isEmpty()) {
                                item(key = "tonal_done_empty", contentType = "empty_state") {
                                    TonalNotesFilteredEmptyState(filter = TonalNotesFilter.DONE)
                                }
                            }

                            // 3. Active items (with tonal row tints, 1-level sub-items, long-press drag reorder)
                            if (!isDoneOnlyFilter) {
                                itemsIndexed(
                                    items = visibleActiveRows,
                                    key = { _, row -> row.item.id },
                                    contentType = { _, _ -> "tonal_item" },
                                ) { index, row ->
                                    val item = row.item
                                    val isDragging = draggingItemId == item.id
                                    val dragScale by animateFloatAsState(
                                        targetValue = if (isDragging) 1.025f else 1f,
                                        animationSpec = JustUsMotion.responsiveSpring(reduceMotion),
                                        label = "tonal_drag_scale",
                                    )
                                    val dragElevation by animateDpAsState(
                                        targetValue = if (isDragging) 8.dp else 0.dp,
                                        animationSpec = JustUsMotion.responsiveSpring(reduceMotion),
                                        label = "tonal_drag_elevation",
                                    )
                                    val assigneeKind = TonalNotesHelpers.resolveAssigneeKind(
                                        item = item,
                                        currentUserId = myProfile.uid,
                                        partnerUid = partner?.uid,
                                    )

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp)
                                            .zIndex(if (isDragging) 10f else 0f)
                                            .graphicsLayer {
                                                translationY = if (isDragging) dragOffsetY else 0f
                                                scaleX = dragScale
                                                scaleY = dragScale
                                            }
                                            .onSizeChanged { size ->
                                                if (size.height > 0) avgItemHeightPx = size.height
                                            }
                                            .then(
                                                if (canEditItems && actionState.activeFilter == TonalNotesFilter.ALL) {
                                                    Modifier.pointerInput(item.id) {
                                                        detectDragGesturesAfterLongPress(
                                                            onDragStart = {
                                                                JustUsHaptics.dragStart(hostView)
                                                                draggingItemId = item.id
                                                                dragOffsetY = 0f
                                                            },
                                                            onDrag = { change, dragAmount ->
                                                                change.consume()
                                                                dragOffsetY += dragAmount.y
                                                                if (avgItemHeightPx > 0) {
                                                                    val threshold = avgItemHeightPx * 0.65f
                                                                    val direction = when {
                                                                        dragOffsetY > threshold -> 1
                                                                        dragOffsetY < -threshold -> -1
                                                                        else -> 0
                                                                    }
                                                                    if (direction != 0) {
                                                                        val reordered = TonalNotesHelpers.moveUnitInOrder(
                                                                            orderedItems = localActiveItems,
                                                                            draggedItemId = item.id,
                                                                            direction = direction,
                                                                        )
                                                                        if (reordered != null) {
                                                                            localActiveItems = reordered
                                                                            dragOffsetY -= direction * avgItemHeightPx
                                                                            JustUsHaptics.lightTap(hostView)
                                                                        }
                                                                    }
                                                                }
                                                            },
                                                            onDragEnd = {
                                                                draggingItemId = null
                                                                dragOffsetY = 0f
                                                                if (actionState.activeSort != TonalNotesSort.MANUAL) {
                                                                    viewModel.setSort(TonalNotesSort.MANUAL)
                                                                }
                                                                viewModel.commitReorder(localActiveItems)
                                                            },
                                                            onDragCancel = {
                                                                draggingItemId = null
                                                                dragOffsetY = 0f
                                                                localActiveItems = serverActiveItems
                                                            },
                                                        )
                                                    }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .then(
                                                if (isDragging || reduceMotion) Modifier else Modifier.animateItem(),
                                            ),
                                    ) {
                                        TonalNotesItemRow(
                                            item = item,
                                            assigneeKind = assigneeKind,
                                            isSubItem = row.isSubItem,
                                            isFocused = focusedItemId == item.id,
                                            isDragging = isDragging,
                                            shadowElevation = dragElevation,
                                            canEditItems = canEditItems,
                                            requestFocusNonce = if (focusRequestTargetId == item.id) focusRequestNonce else 0,
                                            onFocusGained = {
                                                focusedItemId = item.id
                                                if (isComposingDraft && draftText.trim().isEmpty()) {
                                                    isComposingDraft = false
                                                }
                                            },
                                            onFocusLostCommit = { updatedTitle ->
                                                viewModel.updateItemInlineTitle(item, updatedTitle)
                                            },
                                            onToggleDone = {
                                                if (canEditItems) viewModel.toggleItemDone(item)
                                            },
                                            onSwipeDone = {
                                                if (canEditItems) viewModel.toggleItemDone(item, showSnackbar = false)
                                            },
                                            onSwipeDelete = {
                                                if (canEditItems) {
                                                    if (focusedItemId == item.id) focusedItemId = null
                                                    viewModel.deleteItemWithUndo(item)
                                                }
                                            },
                                            onEnterAddBelow = { currentTitle ->
                                                if (currentTitle.isNotBlank() && currentTitle != item.title.trim()) {
                                                    viewModel.updateItemInlineTitle(item, currentTitle)
                                                }
                                                startDraft(
                                                    insertAfterId = item.id,
                                                    parentId = row.parentId,
                                                    defaultAssignees = item.assignedToUids,
                                                )
                                            },
                                            onBackspaceEmpty = {
                                                val prevItem = visibleActiveRows.getOrNull(index - 1)?.item
                                                focusedItemId = prevItem?.id
                                                if (prevItem != null) {
                                                    focusRequestTargetId = prevItem.id
                                                    focusRequestNonce += 1
                                                }
                                                viewModel.deleteItemWithUndo(item)
                                            },
                                            onTabToggleIndent = {
                                                val nextParent = if (row.isSubItem) {
                                                    null
                                                } else {
                                                    TonalNotesHelpers.findIndentParentId(hierarchyRows, item.id)
                                                }
                                                if (row.isSubItem || nextParent != null) {
                                                    viewModel.setItemParent(item, nextParent)
                                                }
                                            },
                                            onPasteMultipleLines = { extraLines ->
                                                viewModel.addPastedItems(
                                                    titles = extraLines,
                                                    assignedToUids = item.assignedToUids,
                                                    parentId = row.parentId,
                                                )
                                            },
                                            onMetadataDateClick = {
                                                datePickerForDraft = false
                                                datePickerItem = item
                                            },
                                            onMetadataReminderClick = {
                                                directReminderTarget = item to null
                                            },
                                        )
                                    }

                                    // Inline prompt when all sub-items of this parent are done
                                    if (row.allChildrenDone && canEditItems) {
                                        Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                            TonalAllSubItemsDoneBanner(
                                                onMarkParentDone = { viewModel.toggleItemDone(item) },
                                            )
                                        }
                                    }

                                    // Inline mid-list draft slot right beneath this item when Enter was pressed
                                    if (isComposingDraft && draftInsertAfterId == item.id && canEditItems) {
                                        val draftKind = TonalNotesHelpers.resolveAssigneeKind(
                                            ListItem(assignedToUids = draftAssigneeUids),
                                            myProfile.uid,
                                            partner?.uid,
                                        )
                                        Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                            TonalInlineAddRow(
                                                isComposing = true,
                                                draftText = draftText,
                                                draftParentId = draftParentId,
                                                draftAssigneeKind = draftKind,
                                                focusNonce = draftFocusNonce,
                                                onStartComposing = {},
                                                onDraftTextChange = { draftText = it },
                                                onSubmitSingle = { clean ->
                                                    viewModel.addItemInline(
                                                        title = clean,
                                                        assignedToUids = draftAssigneeUids,
                                                        parentId = draftParentId,
                                                        insertAfterItemId = draftInsertAfterId,
                                                        dueDate = draftDueDateMillis?.let { Timestamp(Date(it)) },
                                                        onCreated = { createdId ->
                                                            draftInsertAfterId = createdId
                                                        },
                                                    )
                                                    draftText = ""
                                                    draftDueDateMillis = null
                                                    draftFocusNonce += 1
                                                },
                                                onPasteMultiple = { lines ->
                                                    viewModel.addPastedItems(
                                                        titles = lines,
                                                        assignedToUids = draftAssigneeUids,
                                                        parentId = draftParentId,
                                                    )
                                                    draftText = ""
                                                    isComposingDraft = false
                                                },
                                                onCancelEmpty = {
                                                    isComposingDraft = false
                                                    draftText = ""
                                                    focusRequestTargetId = item.id
                                                    focusRequestNonce += 1
                                                },
                                                onTabToggleIndent = {
                                                    draftParentId = if (draftParentId != null) {
                                                        null
                                                    } else {
                                                        row.parentId ?: item.id
                                                    }
                                                },
                                                onFocusChanged = { focused ->
                                                    isDraftFocused = focused
                                                    if (!focused && draftText.trim().isNotEmpty()) {
                                                        val commitText = draftText.trim()
                                                        viewModel.addItemInline(
                                                            title = commitText,
                                                            assignedToUids = draftAssigneeUids,
                                                            parentId = draftParentId,
                                                            insertAfterItemId = draftInsertAfterId,
                                                            dueDate = draftDueDateMillis?.let { Timestamp(Date(it)) },
                                                        )
                                                        draftText = ""
                                                        draftDueDateMillis = null
                                                        isComposingDraft = false
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }

                                // 4. Inline "+ Add item" row at the end of the active list
                                if (canEditItems) {
                                    item(key = "tonal_add_item_footer", contentType = "add_row") {
                                        val isBottomDraft = isComposingDraft && draftInsertAfterId == null
                                        val draftKind = TonalNotesHelpers.resolveAssigneeKind(
                                            ListItem(assignedToUids = draftAssigneeUids),
                                            myProfile.uid,
                                            partner?.uid,
                                        )
                                        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)) {
                                            TonalInlineAddRow(
                                                isComposing = isBottomDraft,
                                                draftText = if (isBottomDraft) draftText else "",
                                                draftParentId = if (isBottomDraft) draftParentId else null,
                                                draftAssigneeKind = if (isBottomDraft) draftKind else TonalAssigneeKind.NONE,
                                                focusNonce = draftFocusNonce,
                                                onStartComposing = {
                                                    val defaultAssign = when (actionState.activeFilter) {
                                                        TonalNotesFilter.YOU -> listOf(myProfile.uid)
                                                        TonalNotesFilter.PARTNER -> listOfNotNull(partner?.uid)
                                                        else -> emptyList()
                                                    }
                                                    startDraft(
                                                        insertAfterId = null,
                                                        parentId = null,
                                                        defaultAssignees = defaultAssign,
                                                    )
                                                },
                                                onDraftTextChange = { draftText = it },
                                                onSubmitSingle = { clean ->
                                                    viewModel.addItemInline(
                                                        title = clean,
                                                        assignedToUids = draftAssigneeUids,
                                                        parentId = draftParentId,
                                                        insertAfterItemId = null,
                                                        dueDate = draftDueDateMillis?.let { Timestamp(Date(it)) },
                                                    )
                                                    draftText = ""
                                                    draftDueDateMillis = null
                                                    draftFocusNonce += 1
                                                },
                                                onPasteMultiple = { lines ->
                                                    viewModel.addPastedItems(
                                                        titles = lines,
                                                        assignedToUids = draftAssigneeUids,
                                                        parentId = draftParentId,
                                                    )
                                                    draftText = ""
                                                    isComposingDraft = false
                                                },
                                                onCancelEmpty = {
                                                    isComposingDraft = false
                                                    draftText = ""
                                                },
                                                onTabToggleIndent = {
                                                    val lastRow = hierarchyRows.lastOrNull()
                                                    draftParentId = if (draftParentId != null) {
                                                        null
                                                    } else {
                                                        lastRow?.parentId ?: lastRow?.item?.id
                                                    }
                                                },
                                                onFocusChanged = { focused ->
                                                    isDraftFocused = focused
                                                    if (!focused && isBottomDraft && draftText.trim().isNotEmpty()) {
                                                        val commitText = draftText.trim()
                                                        viewModel.addItemInline(
                                                            title = commitText,
                                                            assignedToUids = draftAssigneeUids,
                                                            parentId = draftParentId,
                                                            insertAfterItemId = null,
                                                            dueDate = draftDueDateMillis?.let { Timestamp(Date(it)) },
                                                        )
                                                        draftText = ""
                                                        draftDueDateMillis = null
                                                        isComposingDraft = false
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            // 5. Collapsible "N completed items" section at the bottom (collapsed by default)
                            if (visibleCompletedItems.isNotEmpty()) {
                                if (!isDoneOnlyFilter) {
                                    item(key = "done_section_header", contentType = "done_header") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp)
                                                .padding(top = 12.dp),
                                        ) {
                                            TonalCompletedSectionHeader(
                                                completedCount = visibleCompletedItems.size,
                                                expanded = actionState.isDoneSectionExpanded,
                                                onToggle = viewModel::toggleDoneSectionExpanded,
                                            )
                                        }
                                    }
                                }

                                if (showCompletedExpanded) {
                                    itemsIndexed(
                                        items = visibleCompletedItems,
                                        key = { _, doneItem -> "done_${doneItem.id}" },
                                        contentType = { _, _ -> "tonal_done_item" },
                                    ) { _, doneItem ->
                                        val isSub = TonalNotesHelpers.extractParentId(doneItem.notes) != null
                                        val assigneeKind = TonalNotesHelpers.resolveAssigneeKind(
                                            item = doneItem,
                                            currentUserId = myProfile.uid,
                                            partnerUid = partner?.uid,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp)
                                                .then(if (reduceMotion) Modifier else Modifier.animateItem()),
                                        ) {
                                            TonalNotesItemRow(
                                                item = doneItem,
                                                assigneeKind = assigneeKind,
                                                isSubItem = isSub,
                                                isFocused = focusedItemId == doneItem.id,
                                                isDragging = false,
                                                shadowElevation = 0.dp,
                                                canEditItems = canEditItems,
                                                requestFocusNonce = 0,
                                                onFocusGained = { focusedItemId = doneItem.id },
                                                onFocusLostCommit = { updatedTitle ->
                                                    viewModel.updateItemInlineTitle(doneItem, updatedTitle)
                                                },
                                                onToggleDone = {
                                                    if (canEditItems) viewModel.toggleItemDone(doneItem)
                                                },
                                                onSwipeDone = {
                                                    if (canEditItems) viewModel.toggleItemDone(doneItem)
                                                },
                                                onSwipeDelete = {
                                                    if (canEditItems) {
                                                        if (focusedItemId == doneItem.id) focusedItemId = null
                                                        viewModel.deleteItemWithUndo(doneItem)
                                                    }
                                                },
                                                onEnterAddBelow = { currentTitle ->
                                                    if (currentTitle.isNotBlank() && currentTitle != doneItem.title.trim()) {
                                                        viewModel.updateItemInlineTitle(doneItem, currentTitle)
                                                    }
                                                },
                                                onBackspaceEmpty = {
                                                    if (canEditItems) viewModel.deleteItemWithUndo(doneItem)
                                                },
                                                onTabToggleIndent = {},
                                                onPasteMultipleLines = {},
                                                onMetadataDateClick = {
                                                    datePickerForDraft = false
                                                    datePickerItem = doneItem
                                                },
                                                onMetadataReminderClick = {
                                                    directReminderTarget = doneItem to null
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            item(key = "tonal_bottom_spacer", contentType = "spacer") {
                                Spacer(modifier = Modifier.height(24.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val DELETE_UNDO_SNACKBAR_MS = 5_000L
