package com.example.ui.screens.lists

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.core.ui.JustUsEmptyState
import com.example.core.ui.JustUsErrorState
import com.example.core.ui.UiState
import com.example.data.model.ExtraMemberSummary
import com.example.data.model.ItemPriority
import com.example.data.model.ItemReminder
import com.example.data.model.ListCategory
import com.example.data.model.ListItem
import com.example.data.model.PartnerSummary
import com.example.data.model.SharedList
import com.example.data.model.UserNotificationPrefs
import com.example.data.model.UserProfile
import com.example.data.model.buildListMemberOptions
import com.example.data.auth.findActivity
import com.example.security.AppLockUiState
import com.example.security.AppLockViewModel
import com.example.security.BiometricAuthManager
import com.example.security.BiometricAuthResult
import com.example.share.JustUsShareLinks
import com.example.ui.components.ItemEditorSheet
import com.example.ui.components.ListEditorSheet
import com.example.ui.components.ListItemsShimmerSkeleton
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.ReminderEditorSheet
import com.example.ui.components.formatDueTimestamp
import com.example.ui.components.localizedCategoryLabel
import com.example.ui.screens.home.CollaboratorRolePill
import com.example.ui.screens.home.PendingRequestsStatusChip
import com.example.ui.screens.lock.NoDeviceSecurityDialog
import com.example.ui.screens.lock.PrivateListLockedGate
import com.example.ui.screens.reminders.RemindersViewModel
import com.example.ui.screens.requests.AddPersonValidationError
import com.example.ui.screens.requests.ApprovalsUiState
import com.example.ui.session.SessionData
import com.example.ui.theme.ListColorPresets
import com.example.ui.theme.LocalPartnerColors
import com.example.ui.theme.rememberHarmonizedListColors
import kotlinx.coroutines.flow.flowOf

/**
 * List Detail Screen featuring:
 * - Large collapsing top app bar tinted with the harmonized list color
 * - Shimmer skeleton loading & friendly illustrated empty state
 * - Active items with swipe-to-done, swipe-to-delete + undo snackbar, drag-to-reorder,
 *   animated checkbox, due date chip, and harmonized user tag chip
 * - Collapsible animated "Done" section with strikethrough
 * - Quick-add bar pinned above navigation bar / IME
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

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val reduceMotion = LocalReduceMotion.current
    val localizedContext = LocalContext.current
    val hostView = LocalView.current

    val myProfile = sessionData.profile
    val partner = remember(sessionData.couple, myProfile.uid) {
        sessionData.couple?.otherPartner(myProfile.uid)
    }

    // Pop back cleanly if the list was deleted
    LaunchedEffect(actionState.listDeletedOrClosed) {
        if (actionState.listDeletedOrClosed) {
            onBack()
        }
    }

    // Handle snackbars including Delete -> Undo restoration
    val snackbarEvent = actionState.snackbarEvent
    LaunchedEffect(snackbarEvent?.id) {
        if (snackbarEvent != null) {
            val message = localizedContext.getString(snackbarEvent.messageRes)
            val undoItem = snackbarEvent.deletedItemToUndo
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = if (undoItem != null) {
                    localizedContext.getString(R.string.item_undo_action)
                } else {
                    null
                },
                duration = if (undoItem != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed && undoItem != null) {
                viewModel.undoDeleteItem(undoItem)
            }
            viewModel.consumeSnackbar()
        }
    }

    val loadedData = (detailUiState as? UiState.Success)?.data
    val currentList = loadedData?.list
    val canManageList = currentList?.isPartnerForUser(myProfile.uid, sessionData.couple) ?: false
    val listColorHex = currentList?.colorHex ?: ListColorPresets.DEFAULT_HEX
    val listTokens = rememberHarmonizedListColors(listColorHex)

    // Re-lock this private list whenever the user leaves ListDetailScreen
    val currentListId = currentList?.id
    DisposableEffect(currentListId, appLockViewModel) {
        onDispose {
            if (!currentListId.isNullOrBlank()) {
                appLockViewModel?.lockPrivateList(currentListId)
            }
        }
    }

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

        // Prompt once automatically as soon as the app itself is unlocked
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

    // Deep link handling: open the exact item editor once loaded and unlocked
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

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var reminderEditorContext by remember { mutableStateOf<Pair<ItemReminder?, Long?>?>(null) }
    val memberOptions = remember(currentList, myProfile, sessionData.couple) {
        buildListMemberOptions(currentList, myProfile, sessionData.couple)
    }
    val userNotificationPrefs by (remindersViewModel?.notificationPrefsState ?: remember { flowOf(UserNotificationPrefs()) })
        .collectAsStateWithLifecycle(initialValue = UserNotificationPrefs())
    val remindersActionState by (remindersViewModel?.actionState ?: remember { flowOf(null) })
        .collectAsStateWithLifecycle(initialValue = null)

    // Local optimistic ordering during drag-to-reorder
    val serverActiveItems = loadedData?.activeItems.orEmpty()
    var localActiveItems by remember(serverActiveItems) { mutableStateOf(serverActiveItems) }
    var draggingItemId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var avgItemHeightPx by remember { mutableIntStateOf(160) }

    // Quick-add state
    var quickAddText by remember { mutableStateOf("") }
    // Default quick-add assignment: Both when shared & paired, otherwise Me
    var quickAssignMode by remember(currentList?.id, currentList?.isPrivate, partner?.uid) {
        mutableStateOf(
            if (currentList != null && !currentList.isPrivate && partner != null) {
                QuickAssignMode.BOTH
            } else {
                QuickAssignMode.ME
            },
        )
    }

    if (showDeleteConfirm && currentList != null && canManageList) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(text = stringResource(R.string.list_delete_dialog_title, currentList.title)) },
            text = { Text(text = stringResource(R.string.list_delete_dialog_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteCurrentList()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_delete_list_button"),
                ) {
                    Text(text = stringResource(R.string.list_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(text = stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    if (actionState.isListSettingsOpen && currentList != null && canManageList) {
        ListEditorSheet(
            existingList = currentList,
            currentUserId = myProfile.uid,
            isPaired = sessionData.couple != null,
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
                    couple = sessionData.couple,
                    notifyOnActivity = notifyOnActivity,
                    activityNotifyUids = activityNotifyUids,
                )
            },
            currentUserProfile = myProfile,
            couple = sessionData.couple,
            pendingApprovals = approvalsUiState.pendingApprovalsForList(currentList.id),
            isMutatingPeople = approvalsUiState.isMutating,
            validateAddPersonEmail = { email -> validateAddPersonEmail(currentList, email) },
            onRequestAddPerson = { email, onSent -> onRequestAddPerson(currentList, email, onSent) },
            onRemoveExtraMember = { member -> onRemoveExtraMember(currentList, member) },
            onCancelPendingRequest = onCancelPendingRequest,
        )
    }

    val editingItem = actionState.editingItem
    if (editingItem != null && currentList != null) {
        val itemRemindersFlow = remember(currentList.id, editingItem.id, remindersViewModel) {
            remindersViewModel?.observeRemindersForItem(currentList.id, editingItem.id)
                ?: flowOf(emptyList())
        }
        val itemReminders by itemRemindersFlow.collectAsStateWithLifecycle(initialValue = emptyList())

        // Automatically record "Seen by {name}" when a recipient opens an item with a due/fired reminder
        LaunchedEffect(editingItem.id, itemReminders) {
            val nowMillis = System.currentTimeMillis()
            itemReminders.forEach { rem ->
                val targetsMe = myProfile.uid in rem.notifyUids
                val isFiredOrDue = rem.resolvedStatus() == com.example.data.model.ReminderStatus.FIRED ||
                    (rem.resolvedStatus() == com.example.data.model.ReminderStatus.ACTIVE && rem.remindAtMillis() <= nowMillis)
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
            onAddReminderClick = { currentDueMillis ->
                reminderEditorContext = null to currentDueMillis
            },
            onEditReminderClick = { existingReminder ->
                reminderEditorContext = existingReminder to editingItem.dueDate?.toDate()?.time
            },
            onDeleteReminderClick = { rem ->
                remindersViewModel?.deleteReminder(rem)
            },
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
        )

        val activeReminderCtx = reminderEditorContext
        if (activeReminderCtx != null && remindersViewModel != null) {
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
            )
        }
    }

    val duplicateSuffix = stringResource(R.string.list_duplicate_suffix)

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .testTag("list_detail_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeTopAppBar(
                title = {
                    val titleText = when {
                        currentList != null -> "${currentList.icon} ${currentList.title}"
                        loadedData?.accessDenied == true -> stringResource(R.string.app_name)
                        else -> stringResource(R.string.state_loading)
                    }
                    Text(
                        text = titleText,
                        maxLines = if (scrollBehavior.state.collapsedFraction > 0.65f) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("list_detail_title"),
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("list_detail_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                actions = {
                    if (currentList != null && !currentList.isPrivate) {
                        IconButton(
                            onClick = {
                                viewModel.ensureShareLinkMetadata(currentList, sessionData.couple)
                                JustUsShareLinks.shareListViaSystemSheet(
                                    context = localizedContext,
                                    list = currentList,
                                )
                            },
                            modifier = Modifier.testTag("list_detail_share_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = stringResource(R.string.cd_share_list),
                            )
                        }
                    }
                    if (currentList != null && canManageList) {
                        IconButton(
                            onClick = viewModel::openListSettings,
                            modifier = Modifier.testTag("list_detail_settings_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = stringResource(R.string.cd_list_settings),
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.testTag("list_detail_more_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.cd_more_options),
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                            ) {
                                if (currentList.isPrivate) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.share_private_disabled_notice),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Lock,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        },
                                        enabled = false,
                                        onClick = {},
                                        modifier = Modifier.testTag("list_detail_private_share_notice"),
                                    )
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (currentList.pinned) R.string.list_action_unpin else R.string.list_action_pin,
                                            ),
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Outlined.PushPin, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.togglePin(currentList)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.list_action_duplicate)) },
                                    leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.duplicateList(currentList, duplicateSuffix, sessionData.couple)
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (currentList.archived) R.string.list_action_unarchive else R.string.list_action_archive,
                                            ),
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (currentList.archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.toggleArchive(currentList)
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.list_action_delete),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        showDeleteConfirm = true
                                    },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = listTokens.appBarSurface,
                    scrolledContainerColor = listTokens.appBarScrolledSurface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurface,
                ),
                scrollBehavior = scrollBehavior,
                modifier = Modifier.testTag("list_detail_top_app_bar"),
            )
        },
        bottomBar = {
            if (currentList != null) {
                QuickAddItemBar(
                    text = quickAddText,
                    onTextChange = { quickAddText = it.take(200) },
                    accentColor = listTokens.accent,
                    onAccentColor = listTokens.onAccent,
                    assignMode = quickAssignMode,
                    canAssignPartner = !currentList.isPrivate && partner != null,
                    myProfile = myProfile,
                    partner = partner,
                    onCycleAssignMode = {
                        quickAssignMode = when (quickAssignMode) {
                            QuickAssignMode.ME -> if (partner != null && !currentList.isPrivate) QuickAssignMode.PARTNER else QuickAssignMode.ME
                            QuickAssignMode.PARTNER -> QuickAssignMode.BOTH
                            QuickAssignMode.BOTH -> QuickAssignMode.ME
                        }
                    },
                    onSubmit = {
                        val clean = quickAddText.trim()
                        if (clean.isNotEmpty()) {
                            val assigned = when (quickAssignMode) {
                                QuickAssignMode.ME -> listOf(myProfile.uid)
                                QuickAssignMode.PARTNER -> listOfNotNull(partner?.uid).ifEmpty { listOf(myProfile.uid) }
                                QuickAssignMode.BOTH -> listOfNotNull(myProfile.uid, partner?.uid)
                            }
                            viewModel.quickAddItem(clean, assigned)
                            quickAddText = ""
                        }
                    },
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                    ) {
                        ListItemsShimmerSkeleton(count = 6)
                    }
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
                        val completedItems = state.data.completedItems
                        val isAllEmpty = localActiveItems.isEmpty() && completedItems.isEmpty()

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 680.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // Metadata pills strip (category, private/shared badge, pending requests, collaborator role)
                            item(key = "list_metadata_strip") {
                                ListDetailMetadataStrip(
                                    list = list,
                                    accentColor = listTokens.accent,
                                    containerColor = listTokens.container,
                                    onContainerColor = listTokens.onContainer,
                                    canManageList = canManageList,
                                    pendingRequestCount = approvalsUiState.pendingCountByListId[list.id] ?: 0,
                                    onPendingChipClick = onOpenRequests,
                                )
                            }

                            if (isAllEmpty) {
                                item(key = "list_empty_items_state") {
                                    JustUsEmptyState(
                                        title = stringResource(R.string.list_detail_empty_title),
                                        subtitle = stringResource(R.string.list_detail_empty_subtitle),
                                        customVisual = {
                                            Image(
                                                painter = painterResource(id = R.drawable.img_empty_items),
                                                contentDescription = stringResource(R.string.cd_empty_items_art),
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth(0.74f)
                                                    .height(168.dp)
                                                    .clip(MaterialTheme.shapes.extraLarge),
                                            )
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp)
                                            .testTag("list_detail_empty_state"),
                                    )
                                }
                            } else {
                                // Active items with swipe actions + drag-to-reorder
                                itemsIndexed(
                                    items = localActiveItems,
                                    key = { _, item -> item.id },
                                ) { index, item ->
                                    val isDragging = draggingItemId == item.id
                                    val elevation by animateDpAsState(
                                        targetValue = if (isDragging) 8.dp else 0.dp,
                                        animationSpec = JustUsMotion.responsiveSpring(reduceMotion),
                                        label = "drag_elevation",
                                    )

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .zIndex(if (isDragging) 10f else 0f)
                                            .graphicsLayer {
                                                translationY = if (isDragging) dragOffsetY else 0f
                                                scaleX = if (isDragging) 1.02f else 1f
                                                scaleY = if (isDragging) 1.02f else 1f
                                            }
                                            .onSizeChanged { size ->
                                                if (size.height > 0) avgItemHeightPx = size.height
                                            }
                                            .then(
                                                if (isDragging) Modifier else Modifier.animateItem(),
                                            ),
                                    ) {
                                        SwipeableChecklistItemCard(
                                            item = item,
                                            accentColor = listTokens.accent,
                                            onAccentColor = listTokens.onAccent,
                                            myProfile = myProfile,
                                            partner = partner,
                                            isDragging = isDragging,
                                            shadowElevation = elevation,
                                            onToggleDone = { viewModel.toggleItemDone(item) },
                                            onSwipeDone = { viewModel.toggleItemDone(item, showSnackbar = true) },
                                            onSwipeDelete = { viewModel.deleteItemWithUndo(item) },
                                            onTap = { viewModel.openItemEditor(item) },
                                            dragHandleModifier = Modifier.pointerInput(item.id) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        draggingItemId = item.id
                                                        dragOffsetY = 0f
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        dragOffsetY += dragAmount.y
                                                        val currentIndex = localActiveItems.indexOfFirst { it.id == item.id }
                                                        if (currentIndex != -1 && avgItemHeightPx > 0) {
                                                            val threshold = avgItemHeightPx * 0.65f
                                                            if (dragOffsetY > threshold && currentIndex < localActiveItems.lastIndex) {
                                                                val mutable = localActiveItems.toMutableList()
                                                                val moved = mutable.removeAt(currentIndex)
                                                                mutable.add(currentIndex + 1, moved)
                                                                localActiveItems = mutable
                                                                dragOffsetY -= avgItemHeightPx
                                                            } else if (dragOffsetY < -threshold && currentIndex > 0) {
                                                                val mutable = localActiveItems.toMutableList()
                                                                val moved = mutable.removeAt(currentIndex)
                                                                mutable.add(currentIndex - 1, moved)
                                                                localActiveItems = mutable
                                                                dragOffsetY += avgItemHeightPx
                                                            }
                                                        }
                                                    },
                                                    onDragEnd = {
                                                        draggingItemId = null
                                                        dragOffsetY = 0f
                                                        viewModel.commitReorder(localActiveItems)
                                                    },
                                                    onDragCancel = {
                                                        draggingItemId = null
                                                        dragOffsetY = 0f
                                                        localActiveItems = serverActiveItems
                                                    },
                                                )
                                            },
                                        )
                                    }
                                }

                                // Collapsible animated "Done" section
                                if (completedItems.isNotEmpty()) {
                                    item(key = "done_section_header") {
                                        val chevronRotation by animateFloatAsState(
                                            targetValue = if (actionState.isDoneSectionExpanded) 0f else -90f,
                                            animationSpec = JustUsMotion.responsiveSpring(reduceMotion),
                                            label = "done_chevron",
                                        )
                                        Surface(
                                            shape = MaterialTheme.shapes.large,
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 8.dp)
                                                .clip(MaterialTheme.shapes.large)
                                                .clickable(role = Role.Button) {
                                                    viewModel.toggleDoneSectionExpanded()
                                                }
                                                .testTag("done_section_toggle"),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ExpandMore,
                                                    contentDescription = stringResource(R.string.cd_toggle_done_section),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .rotate(chevronRotation),
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = stringResource(
                                                        R.string.list_detail_done_section,
                                                        completedItems.size,
                                                    ),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }

                                    item(key = "done_section_items") {
                                        AnimatedVisibility(
                                            visible = actionState.isDoneSectionExpanded,
                                            enter = expandVertically(JustUsMotion.responsiveSpring(reduceMotion)) + fadeIn(),
                                            exit = shrinkVertically(JustUsMotion.responsiveSpring(reduceMotion)) + fadeOut(),
                                        ) {
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                completedItems.forEach { doneItem ->
                                                    SwipeableChecklistItemCard(
                                                        item = doneItem,
                                                        accentColor = listTokens.accent,
                                                        onAccentColor = listTokens.onAccent,
                                                        myProfile = myProfile,
                                                        partner = partner,
                                                        isDragging = false,
                                                        shadowElevation = 0.dp,
                                                        showDragHandle = false,
                                                        onToggleDone = { viewModel.toggleItemDone(doneItem) },
                                                        onSwipeDone = { viewModel.toggleItemDone(doneItem, showSnackbar = true) },
                                                        onSwipeDelete = { viewModel.deleteItemWithUndo(doneItem) },
                                                        onTap = { viewModel.openItemEditor(doneItem) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "list_detail_bottom_pad") {
                                Spacer(modifier = Modifier.height(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class QuickAssignMode { ME, PARTNER, BOTH }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListDetailMetadataStrip(
    list: SharedList,
    accentColor: Color,
    containerColor: Color,
    onContainerColor: Color,
    canManageList: Boolean,
    pendingRequestCount: Int,
    onPendingChipClick: () -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = containerColor,
            ) {
                Text(
                    text = localizedCategoryLabel(list.category),
                    style = MaterialTheme.typography.labelLarge,
                    color = onContainerColor,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            if (list.isPrivate) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.list_private_badge),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }

            if (list.extraMemberUids.isNotEmpty() && !list.isPrivate) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Group,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(
                                R.string.list_extra_members_count,
                                list.extraMemberUids.size,
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            if (pendingRequestCount > 0 && canManageList) {
                PendingRequestsStatusChip(
                    count = pendingRequestCount,
                    onClick = onPendingChipClick,
                )
            }

            if (!canManageList) {
                CollaboratorRolePill()
            }

            if (list.archived) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Text(
                        text = stringResource(R.string.home_section_archived),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }

        if (!canManageList) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("list_collaborator_permissions_banner"),
            ) {
                Text(
                    text = stringResource(R.string.list_collaborator_permissions_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SwipeableChecklistItemCard(
    item: ListItem,
    accentColor: Color,
    onAccentColor: Color,
    myProfile: UserProfile,
    partner: PartnerSummary?,
    isDragging: Boolean,
    shadowElevation: androidx.compose.ui.unit.Dp,
    onToggleDone: () -> Unit,
    onSwipeDone: () -> Unit,
    onSwipeDelete: () -> Unit,
    onTap: () -> Unit,
    showDragHandle: Boolean = true,
    dragHandleModifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onSwipeDone()
                    false // Snap cleanly back while Firestore animates item to Done/Active
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    onSwipeDelete()
                    true
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = !isDragging,
        enableDismissFromEndToStart = !isDragging,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val bgColor by animateColorAsState(
                targetValue = when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> accentColor
                    SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.errorContainer
                    SwipeToDismissBoxValue.Settled -> Color.Transparent
                },
                animationSpec = JustUsMotion.fastTween(reduceMotion),
                label = "swipe_bg_color",
            )
            val alignment = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                SwipeToDismissBoxValue.Settled -> Alignment.Center
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(MaterialTheme.shapes.large)
                    .background(bgColor)
                    .padding(horizontal = 22.dp),
                contentAlignment = alignment,
            ) {
                when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = onAccentColor,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    SwipeToDismissBoxValue.EndToStart -> {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    SwipeToDismissBoxValue.Settled -> Unit
                }
            }
        },
        modifier = Modifier.testTag("list_item_row_${item.id}"),
    ) {
        val contentAlpha by animateFloatAsState(
            targetValue = if (item.isDone) 0.62f else 1f,
            animationSpec = JustUsMotion.fastTween(reduceMotion),
            label = "item_done_alpha",
        )

        Surface(
            shape = MaterialTheme.shapes.large,
            color = if (isDragging) {
                MaterialTheme.colorScheme.surfaceContainerHighest
            } else if (item.isDone) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            tonalElevation = if (isDragging) 4.dp else 1.dp,
            shadowElevation = shadowElevation,
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .clickable(onClick = onTap),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Animated custom Material 3 checkbox
                AnimatedChecklistCheckbox(
                    checked = item.isDone,
                    accentColor = accentColor,
                    onAccentColor = onAccentColor,
                    onCheckedChange = onToggleDone,
                    modifier = Modifier.testTag("item_checkbox_${item.id}"),
                )

                Spacer(modifier = Modifier.width(8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .alpha(contentAlpha),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
                            fontWeight = if (item.isDone) FontWeight.Normal else FontWeight.Medium,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (item.notes.isNotBlank()) {
                        Text(
                            text = item.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    val hasDue = item.dueDate != null
                    val priority = item.resolvedPriority()
                    val hasAssignees = item.assignedToUids.isNotEmpty()
                    val hasReminders = item.reminderCount > 0

                    if (hasDue || priority != ItemPriority.NONE || hasAssignees || hasReminders) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 2.dp),
                        ) {
                            // Bell icon with reminder count badge
                            if (hasReminders) {
                                val remCd = stringResource(R.string.cd_item_reminders_count, item.reminderCount)
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .semantics { contentDescription = remCd }
                                        .testTag("item_reminder_badge_${item.id}"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.NotificationsActive,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = stringResource(R.string.item_reminders_count_badge, item.reminderCount),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                }
                            }

                            // Due date chip
                            val due = item.dueDate
                            if (due != null) {
                                val dueDate = due.toDate()
                                val isOverdue = !item.isDone && dueDate.time < System.currentTimeMillis()
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = if (isOverdue) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    },
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.CalendarToday,
                                            contentDescription = null,
                                            tint = if (isOverdue) {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = formatDueTimestamp(dueDate, item.hasDueTime),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isOverdue) {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                }
                            }

                            // Priority chip
                            if (priority != ItemPriority.NONE) {
                                val (pBg, pFg) = when (priority) {
                                    ItemPriority.HIGH -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                                    ItemPriority.MED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                                    ItemPriority.LOW -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                                    ItemPriority.NONE -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = pBg,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Flag,
                                            contentDescription = null,
                                            tint = pFg,
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = stringResource(priority.labelRes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = pFg,
                                        )
                                    }
                                }
                            }

                            // User tag chip (colored avatar of assignee(s))
                            if (hasAssignees) {
                                ItemAssigneeChip(
                                    assignedUids = item.assignedToUids,
                                    myProfile = myProfile,
                                    partner = partner,
                                )
                            }
                        }
                    }
                }

                // Drag handle for active items
                if (showDragHandle) {
                    Box(
                        modifier = dragHandleModifier
                            .minimumInteractiveComponentSize()
                            .padding(4.dp)
                            .testTag("item_drag_handle_${item.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragHandle,
                            contentDescription = stringResource(R.string.cd_drag_to_reorder),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedChecklistCheckbox(
    checked: Boolean,
    accentColor: Color,
    onAccentColor: Color,
    onCheckedChange: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val fillColor by animateColorAsState(
        targetValue = if (checked) accentColor else Color.Transparent,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "checkbox_fill",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) accentColor else MaterialTheme.colorScheme.outline,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "checkbox_border",
    )
    val checkScale by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = JustUsMotion.responsiveSpring(reduceMotion),
        label = "checkbox_scale",
    )
    val cd = stringResource(R.string.cd_item_checkbox)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(role = Role.Checkbox, onClick = onCheckedChange)
            .semantics { contentDescription = cd },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(fillColor)
                .border(width = 2.dp, color = borderColor, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checkScale > 0.01f) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = onAccentColor,
                    modifier = Modifier
                        .size(15.dp)
                        .scale(checkScale),
                )
            }
        }
    }
}

@Composable
private fun ItemAssigneeChip(
    assignedUids: List<String>,
    myProfile: UserProfile,
    partner: PartnerSummary?,
) {
    val isMe = myProfile.uid in assignedUids
    val isPartner = partner != null && partner.uid in assignedUids
    val partnerPalette = LocalPartnerColors.current

    when {
        isMe && isPartner && partner != null -> {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    PartnerAvatar(
                        name = myProfile.firstName,
                        photoUrl = myProfile.photoUrl,
                        colorId = myProfile.resolvedColorId(),
                        size = 18.dp,
                        borderWidth = 1.5.dp,
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    PartnerAvatar(
                        name = partner.firstName,
                        photoUrl = partner.photoUrl,
                        colorId = partner.colorId,
                        size = 18.dp,
                        borderWidth = 1.5.dp,
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.item_assignee_both),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
        isPartner && partner != null -> {
            val swatch = partnerPalette[partner.colorId]
            Surface(
                shape = MaterialTheme.shapes.small,
                color = swatch.container,
                border = BorderStroke(1.dp, swatch.accent.copy(alpha = 0.25f)),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    PartnerAvatar(
                        name = partner.firstName,
                        photoUrl = partner.photoUrl,
                        colorId = partner.colorId,
                        size = 18.dp,
                        borderWidth = 1.5.dp,
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = partner.firstName,
                        style = MaterialTheme.typography.labelSmall,
                        color = swatch.onContainer,
                    )
                }
            }
        }
        isMe -> {
            val swatch = partnerPalette[myProfile.resolvedColorId()]
            Surface(
                shape = MaterialTheme.shapes.small,
                color = swatch.container,
                border = BorderStroke(1.dp, swatch.accent.copy(alpha = 0.25f)),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    PartnerAvatar(
                        name = myProfile.firstName,
                        photoUrl = myProfile.photoUrl,
                        colorId = myProfile.resolvedColorId(),
                        size = 18.dp,
                        borderWidth = 1.5.dp,
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = myProfile.firstName,
                        style = MaterialTheme.typography.labelSmall,
                        color = swatch.onContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickAddItemBar(
    text: String,
    onTextChange: (String) -> Unit,
    accentColor: Color,
    onAccentColor: Color,
    assignMode: QuickAssignMode,
    canAssignPartner: Boolean,
    myProfile: UserProfile,
    partner: PartnerSummary?,
    onCycleAssignMode: () -> Unit,
    onSubmit: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .testTag("quick_add_bar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (canAssignPartner && partner != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .height(44.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onCycleAssignMode)
                        .testTag("quick_add_assign_toggle"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    ) {
                        AnimatedContent(
                            targetState = assignMode,
                            transitionSpec = {
                                JustUsMotion.fadeThroughEnter(reduceMotion) togetherWith
                                    JustUsMotion.fadeThroughExit(reduceMotion)
                            },
                            label = "quick_assign_badge",
                        ) { mode ->
                            when (mode) {
                                QuickAssignMode.ME -> PartnerAvatar(
                                    name = myProfile.firstName,
                                    photoUrl = myProfile.photoUrl,
                                    colorId = myProfile.resolvedColorId(),
                                    size = 24.dp,
                                    borderWidth = 1.5.dp,
                                )
                                QuickAssignMode.PARTNER -> PartnerAvatar(
                                    name = partner.firstName,
                                    photoUrl = partner.photoUrl,
                                    colorId = partner.colorId,
                                    size = 24.dp,
                                    borderWidth = 1.5.dp,
                                )
                                QuickAssignMode.BOTH -> Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    PartnerAvatar(
                                        name = myProfile.firstName,
                                        photoUrl = myProfile.photoUrl,
                                        colorId = myProfile.resolvedColorId(),
                                        size = 20.dp,
                                        borderWidth = 1.5.dp,
                                    )
                                    PartnerAvatar(
                                        name = partner.firstName,
                                        photoUrl = partner.photoUrl,
                                        colorId = partner.colorId,
                                        size = 20.dp,
                                        borderWidth = 1.5.dp,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                placeholder = { Text(stringResource(R.string.list_detail_quick_add_placeholder)) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                modifier = Modifier
                    .weight(1f)
                    .testTag("quick_add_input"),
            )

            FilledIconButton(
                onClick = onSubmit,
                enabled = text.trim().isNotEmpty(),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = accentColor,
                    contentColor = onAccentColor,
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("quick_add_submit_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.cd_quick_add_item),
                )
            }
        }
    }
}
