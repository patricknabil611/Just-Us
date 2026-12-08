package com.example.ui.screens.importing

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Deselect
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.core.motion.LocalReduceMotion
import com.example.core.ui.JustUsHaptics
import com.example.data.importing.ImportTextUtils
import com.example.data.model.ListItem
import com.example.data.model.SharedList
import com.example.ui.session.SessionData
import com.example.ui.theme.LocalPartnerColors
import com.example.ui.theme.PartnerColorId
import java.text.DateFormat
import java.util.Locale

private sealed interface DatePickerTarget {
    data class SingleItem(val itemId: String, val currentMillis: Long?) : DatePickerTarget
    data object BulkSelected : DatePickerTarget
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ImportReviewContent(
    state: ImportUiState.Review,
    sessionData: SessionData,
    editableExistingLists: List<SharedList>,
    existingItemsByListId: Map<String, List<ListItem>>,
    onSelectListTab: (Int) -> Unit,
    onListNameChange: (String) -> Unit,
    onDestinationModeChange: (ImportDestinationMode) -> Unit,
    onSelectTargetExistingList: (String) -> Unit,
    onTogglePrivate: (Boolean) -> Unit,
    onDefaultUserTagChange: (ImportUserTag) -> Unit,
    onToggleItemIncluded: (String) -> Unit,
    onItemTitleChange: (String, String) -> Unit,
    onItemDateChange: (String, Long?) -> Unit,
    onItemTagChange: (String, ImportUserTag) -> Unit,
    onToggleItemDone: (String) -> Unit,
    onDeleteItem: (String) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    onMergeSelected: () -> Unit,
    onSplitSelectedByLineImmediate: () -> Boolean,
    onSplitItemWithText: (String, String) -> Unit,
    onAddItem: (String) -> Unit,
    onBulkSetDate: (Long?) -> Unit,
    onBulkSetTag: (ImportUserTag) -> Unit,
) {
    val activeDraft = state.activeDraft ?: return
    val hostView = LocalView.current
    val reduceMotion = LocalReduceMotion.current
    val dateFormatter = remember(Locale.getDefault()) {
        DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault())
    }

    val isSoloMode = sessionData.profile.isSoloMode()
    val partner = if (isSoloMode) null else sessionData.couple?.otherPartner(sessionData.profile.uid)
    val myName = sessionData.profile.firstName
        .ifBlank { sessionData.profile.displayName.substringBefore(" ") }
        .ifBlank { stringResource(R.string.greeting_fallback_name) }
    val myColorId = sessionData.profile.resolvedColorId()
    val partnerName = partner?.firstName?.ifBlank { partner.displayName.substringBefore(" ") }
    val partnerColorId = partner?.colorId

    val selectedTargetList = remember(activeDraft.targetExistingListId, editableExistingLists) {
        editableExistingLists.firstOrNull { it.id == activeDraft.targetExistingListId }
    }
    val effectiveIsPrivate = when (activeDraft.destinationMode) {
        ImportDestinationMode.NEW_LIST -> activeDraft.isPrivate
        ImportDestinationMode.EXISTING_LIST -> selectedTargetList?.isPrivate ?: false
    }
    val allowPartnerOptions = !isSoloMode && partner != null && !effectiveIsPrivate

    // Dialog states
    var datePickerTarget by remember { mutableStateOf<DatePickerTarget?>(null) }
    var showAddItemDialog by remember { mutableStateOf(false) }
    var splitDialogItem by remember { mutableStateOf<ImportReviewItem?>(null) }
    var showBulkTagDialog by remember { mutableStateOf(false) }
    var showTargetListPicker by remember { mutableStateOf(false) }

    // Drag-to-reorder state for active draft's item list
    var draggingItemId by remember(activeDraft.id) { mutableStateOf<String?>(null) }
    var dragOffsetY by remember(activeDraft.id) { mutableFloatStateOf(0f) }
    var avgItemHeightPx by remember(activeDraft.id) { mutableIntStateOf(160) }
    val currentItemsState = rememberUpdatedState(activeDraft.items)

    // Modals
    when (val target = datePickerTarget) {
        is DatePickerTarget.SingleItem -> {
            ImportDatePickerModal(
                initialMillis = target.currentMillis,
                onConfirm = { pickedMillis ->
                    onItemDateChange(target.itemId, pickedMillis)
                    datePickerTarget = null
                },
                onDismiss = { datePickerTarget = null },
            )
        }
        DatePickerTarget.BulkSelected -> {
            val firstSelectedDate = activeDraft.items.firstOrNull { it.isIncluded }?.dueDateMillis
            ImportDatePickerModal(
                initialMillis = firstSelectedDate,
                onConfirm = { pickedMillis ->
                    onBulkSetDate(pickedMillis)
                    datePickerTarget = null
                },
                onDismiss = { datePickerTarget = null },
            )
        }
        null -> Unit
    }

    if (showAddItemDialog) {
        ImportAddItemDialog(
            onAdd = { title ->
                onAddItem(title)
                showAddItemDialog = false
            },
            onDismiss = { showAddItemDialog = false },
        )
    }

    val itemToSplit = splitDialogItem
    if (itemToSplit != null) {
        ImportSplitItemDialog(
            initialText = itemToSplit.title,
            onSplit = { multilineText ->
                onSplitItemWithText(itemToSplit.id, multilineText)
                splitDialogItem = null
            },
            onDismiss = { splitDialogItem = null },
        )
    }

    if (showBulkTagDialog) {
        ImportBulkTagDialog(
            selectedCount = activeDraft.selectedCount,
            myName = myName,
            myColorId = myColorId,
            partnerName = partnerName,
            partnerColorId = partnerColorId,
            allowPartnerOptions = allowPartnerOptions,
            onSelectTag = { tag ->
                onBulkSetTag(tag)
                showBulkTagDialog = false
            },
            onDismiss = { showBulkTagDialog = false },
        )
    }

    if (showTargetListPicker) {
        val counts = remember(existingItemsByListId) {
            existingItemsByListId.mapValues { it.value.size }
        }
        ImportTargetListPickerDialog(
            lists = editableExistingLists,
            selectedListId = activeDraft.targetExistingListId,
            itemCountsByListId = counts,
            onSelect = { listId ->
                onSelectTargetExistingList(listId)
                showTargetListPicker = false
            },
            onDismiss = { showTargetListPicker = false },
        )
    }

    val isInteractionEnabled = !state.isApplying

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("import_review_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Multi-list switcher tabs when parsed content contains several lists
        if (state.drafts.size > 1) {
            item(key = "multi_list_switcher") {
                ImportListSwitcherRow(
                    drafts = state.drafts,
                    activeIndex = state.safeActiveIndex,
                    enabled = isInteractionEnabled,
                    onSelectTab = onSelectListTab,
                )
            }
        }

        // Error banner if Apply import failed (preserves all edits)
        val applyError = state.applyErrorMessage
        if (!applyError.isNullOrBlank()) {
            item(key = "apply_error_banner") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_apply_error_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = applyError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Skipped file warnings (if multi-file batch had unsupported or empty files)
        if (state.warnings.isNotEmpty()) {
            item(key = "review_warnings") {
                ImportWarningsBanner(warnings = state.warnings)
            }
        }

        // TOP CONFIGURATION CARD: destination, editable list name, Private toggle, user tag
        item(key = "review_top_config_${activeDraft.id}") {
            ImportTopConfigCard(
                draft = activeDraft,
                editableExistingLists = editableExistingLists,
                selectedTargetList = selectedTargetList,
                existingItemCount = selectedTargetList?.let { existingItemsByListId[it.id]?.size } ?: 0,
                myName = myName,
                myColorId = myColorId,
                partnerName = partnerName,
                partnerColorId = partnerColorId,
                allowPartnerOptions = allowPartnerOptions,
                isSoloMode = isSoloMode,
                isPaired = !isSoloMode && partner != null,
                enabled = isInteractionEnabled,
                onListNameChange = onListNameChange,
                onDestinationModeChange = onDestinationModeChange,
                onOpenTargetListPicker = { showTargetListPicker = true },
                onTogglePrivate = onTogglePrivate,
                onDefaultUserTagChange = onDefaultUserTagChange,
            )
        }

        // BULK ACTIONS TOOLBAR
        item(key = "review_bulk_actions_${activeDraft.id}") {
            ImportBulkActionsBar(
                draft = activeDraft,
                enabled = isInteractionEnabled,
                onSelectAll = onSelectAll,
                onSelectNone = onSelectNone,
                onMergeSelected = onMergeSelected,
                onSplitByLine = {
                    val splitImmediately = onSplitSelectedByLineImmediate()
                    if (!splitImmediately) {
                        val candidate = activeDraft.items.firstOrNull { it.isIncluded }
                            ?: activeDraft.items.firstOrNull()
                        if (candidate != null) {
                            splitDialogItem = candidate
                        }
                    }
                },
                onAddItem = { showAddItemDialog = true },
                onSetDateOnSelected = { datePickerTarget = DatePickerTarget.BulkSelected },
                onSetTagOnSelected = { showBulkTagDialog = true },
            )
        }

        // Empty-items state inside a draft (if user deleted every item)
        if (activeDraft.items.isEmpty()) {
            item(key = "review_empty_items") {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.import_review_no_items_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        OutlinedButton(
                            onClick = { showAddItemDialog = true },
                            enabled = isInteractionEnabled,
                            shape = MaterialTheme.shapes.large,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.import_review_action_add_item))
                        }
                    }
                }
            }
        } else {
            // ITEM ROWS with drag-to-reorder
            itemsIndexed(
                items = activeDraft.items,
                key = { _, item -> item.id },
            ) { _, item ->
                val isDragging = draggingItemId == item.id
                val elevation by animateDpAsState(
                    targetValue = if (isDragging) 10.dp else 0.dp,
                    label = "import_item_drag_elevation",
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
                            if (isDragging || reduceMotion) {
                                Modifier
                            } else {
                                Modifier.animateItem()
                            },
                        ),
                ) {
                    ImportReviewItemCard(
                        item = item,
                        isDragging = isDragging,
                        shadowElevation = elevation,
                        dateFormatter = dateFormatter,
                        myName = myName,
                        myColorId = myColorId,
                        partnerName = partnerName,
                        partnerColorId = partnerColorId,
                        allowPartnerOptions = allowPartnerOptions,
                        enabled = isInteractionEnabled,
                        dragHandleModifier = Modifier.pointerInput(item.id) {
                            detectDragGestures(
                                onDragStart = {
                                    JustUsHaptics.dragStart(hostView)
                                    draggingItemId = item.id
                                    dragOffsetY = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY += dragAmount.y
                                    val liveItems = currentItemsState.value
                                    val currentIndex = liveItems.indexOfFirst { it.id == item.id }
                                    if (currentIndex != -1 && avgItemHeightPx > 0) {
                                        val threshold = avgItemHeightPx * 0.62f
                                        if (dragOffsetY > threshold && currentIndex < liveItems.lastIndex) {
                                            onMoveItem(currentIndex, currentIndex + 1)
                                            dragOffsetY -= avgItemHeightPx
                                            JustUsHaptics.lightTap(hostView)
                                        } else if (dragOffsetY < -threshold && currentIndex > 0) {
                                            onMoveItem(currentIndex, currentIndex - 1)
                                            dragOffsetY += avgItemHeightPx
                                            JustUsHaptics.lightTap(hostView)
                                        }
                                    }
                                },
                                onDragEnd = {
                                    draggingItemId = null
                                    dragOffsetY = 0f
                                },
                                onDragCancel = {
                                    draggingItemId = null
                                    dragOffsetY = 0f
                                },
                            )
                        },
                        onToggleIncluded = { onToggleItemIncluded(item.id) },
                        onTitleChange = { onItemTitleChange(item.id, it) },
                        onOpenDatePicker = {
                            datePickerTarget = DatePickerTarget.SingleItem(item.id, item.dueDateMillis)
                        },
                        onSelectTag = { tag -> onItemTagChange(item.id, tag) },
                        onToggleDone = { onToggleItemDone(item.id) },
                        onDelete = { onDeleteItem(item.id) },
                    )
                }
            }
        }

        item(key = "review_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ImportListSwitcherRow(
    drafts: List<ImportReviewListDraft>,
    activeIndex: Int,
    enabled: Boolean,
    onSelectTab: (Int) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("import_review_list_switcher"),
    ) {
        itemsIndexed(
            items = drafts,
            key = { _, draft -> draft.id },
        ) { index, draft ->
            val selected = index == activeIndex
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                border = if (selected) {
                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                } else {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(enabled = enabled, role = Role.Tab) { onSelectTab(index) }
                    .minimumInteractiveComponentSize()
                    .testTag("import_list_tab_$index"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = draft.listName.ifBlank { stringResource(R.string.import_default_list_title) },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                    ) {
                        Text(
                            text = "${draft.includedCount}/${draft.totalCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ImportTopConfigCard(
    draft: ImportReviewListDraft,
    editableExistingLists: List<SharedList>,
    selectedTargetList: SharedList?,
    existingItemCount: Int,
    myName: String,
    myColorId: PartnerColorId,
    partnerName: String?,
    partnerColorId: PartnerColorId?,
    allowPartnerOptions: Boolean,
    isSoloMode: Boolean,
    isPaired: Boolean,
    enabled: Boolean,
    onListNameChange: (String) -> Unit,
    onDestinationModeChange: (ImportDestinationMode) -> Unit,
    onOpenTargetListPicker: () -> Unit,
    onTogglePrivate: (Boolean) -> Unit,
    onDefaultUserTagChange: (ImportUserTag) -> Unit,
) {
    val partnerColors = LocalPartnerColors.current
    val mySwatch = partnerColors[myColorId]
    val partnerSwatch = partnerColorId?.let { partnerColors[it] }
    val hasEditableExistingLists = editableExistingLists.isNotEmpty()

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("import_review_top_config"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Destination selector: New list vs Add to existing list
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_destination_segmented"),
            ) {
                SegmentedButton(
                    selected = draft.destinationMode == ImportDestinationMode.NEW_LIST,
                    onClick = { onDestinationModeChange(ImportDestinationMode.NEW_LIST) },
                    enabled = enabled,
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.AddCircleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    modifier = Modifier.testTag("import_dest_new_list"),
                ) {
                    Text(
                        text = stringResource(R.string.import_review_dest_new_list),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SegmentedButton(
                    selected = draft.destinationMode == ImportDestinationMode.EXISTING_LIST,
                    onClick = { onDestinationModeChange(ImportDestinationMode.EXISTING_LIST) },
                    enabled = enabled && hasEditableExistingLists,
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.PlaylistAdd,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    modifier = Modifier.testTag("import_dest_existing_list"),
                ) {
                    Text(
                        text = stringResource(R.string.import_review_dest_existing_list),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Either editable List Name (New list) OR Target Existing List picker
            if (draft.destinationMode == ImportDestinationMode.NEW_LIST) {
                val parentDir = LocalLayoutDirection.current
                val fieldDir = when {
                    draft.isRtl -> LayoutDirection.Rtl
                    ImportTextUtils.hasStrongLtrText(draft.listName) -> LayoutDirection.Ltr
                    else -> parentDir
                }
                CompositionLocalProvider(LocalLayoutDirection provides fieldDir) {
                    OutlinedTextField(
                        value = draft.listName,
                        onValueChange = onListNameChange,
                        enabled = enabled,
                        label = { Text(stringResource(R.string.import_review_list_name_label)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_review_list_name_field"),
                    )
                }
            } else {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .clickable(enabled = enabled && hasEditableExistingLists, role = Role.Button) {
                            onOpenTargetListPicker()
                        }
                        .testTag("import_review_target_list_selector"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = selectedTargetList?.icon?.ifBlank { "📝" } ?: "📝",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedTargetList?.title
                                    ?: stringResource(R.string.import_review_pick_existing_list_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.import_preview_item_count, existingItemCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (draft.duplicateCount > 0) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_review_duplicates_notice"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(
                                    R.string.import_review_duplicates_found_notice,
                                    draft.duplicateCount,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }
            }

            // Private toggle (Partner mode only; hidden in Solo mode where all lists are the user's own)
            if (draft.destinationMode == ImportDestinationMode.NEW_LIST && !isSoloMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(enabled = enabled, role = Role.Switch) {
                            onTogglePrivate(!draft.isPrivate)
                        }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = if (draft.isPrivate) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                        contentDescription = null,
                        tint = if (draft.isPrivate) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.import_review_private_toggle_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(
                                when {
                                    draft.isPrivate -> R.string.import_review_private_on_subtitle
                                    isPaired -> R.string.import_review_private_off_partner_subtitle
                                    else -> R.string.import_review_private_off_solo_subtitle
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = draft.isPrivate,
                        onCheckedChange = onTogglePrivate,
                        enabled = enabled,
                        modifier = Modifier.testTag("import_review_private_switch"),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Default user tag to apply
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.import_review_user_tag_header),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = draft.defaultUserTag == ImportUserTag.ME,
                        onClick = { onDefaultUserTagChange(ImportUserTag.ME) },
                        enabled = enabled,
                        label = { Text(stringResource(R.string.import_review_tag_me, myName)) },
                        leadingIcon = {
                            Surface(
                                shape = CircleShape,
                                color = mySwatch.accent,
                                modifier = Modifier.size(10.dp),
                            ) {}
                        },
                        modifier = Modifier.testTag("import_header_tag_me"),
                    )
                    if (allowPartnerOptions && !partnerName.isNullOrBlank()) {
                        FilterChip(
                            selected = draft.defaultUserTag == ImportUserTag.PARTNER,
                            onClick = { onDefaultUserTagChange(ImportUserTag.PARTNER) },
                            enabled = enabled,
                            label = { Text(partnerName) },
                            leadingIcon = {
                                Surface(
                                    shape = CircleShape,
                                    color = partnerSwatch?.accent ?: MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(10.dp),
                                ) {}
                            },
                            modifier = Modifier.testTag("import_header_tag_partner"),
                        )
                        FilterChip(
                            selected = draft.defaultUserTag == ImportUserTag.BOTH,
                            onClick = { onDefaultUserTagChange(ImportUserTag.BOTH) },
                            enabled = enabled,
                            label = { Text(stringResource(R.string.import_review_tag_both)) },
                            leadingIcon = {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(10.dp),
                                ) {}
                            },
                            modifier = Modifier.testTag("import_header_tag_both"),
                        )
                    }
                    FilterChip(
                        selected = draft.defaultUserTag == ImportUserTag.NONE,
                        onClick = { onDefaultUserTagChange(ImportUserTag.NONE) },
                        enabled = enabled,
                        label = { Text(stringResource(R.string.import_review_tag_none)) },
                        modifier = Modifier.testTag("import_header_tag_none"),
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportBulkActionsBar(
    draft: ImportReviewListDraft,
    enabled: Boolean,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    onMergeSelected: () -> Unit,
    onSplitByLine: () -> Unit,
    onAddItem: () -> Unit,
    onSetDateOnSelected: () -> Unit,
    onSetTagOnSelected: () -> Unit,
) {
    val allSelected = draft.items.isNotEmpty() && draft.selectedCount == draft.items.size
    val hasSelected = draft.selectedCount > 0

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("import_bulk_actions_bar"),
    ) {
        item(key = "bulk_select_toggle") {
            BulkActionPill(
                label = stringResource(
                    if (allSelected) R.string.import_review_action_select_none else R.string.import_review_action_select_all,
                ),
                icon = if (allSelected) Icons.Outlined.Deselect else Icons.Rounded.SelectAll,
                enabled = enabled && draft.items.isNotEmpty(),
                highlighted = false,
                onClick = if (allSelected) onSelectNone else onSelectAll,
                modifier = Modifier.testTag("import_bulk_select_all_none"),
            )
        }
        item(key = "bulk_add_item") {
            BulkActionPill(
                label = stringResource(R.string.import_review_action_add_item),
                icon = Icons.Rounded.Add,
                enabled = enabled,
                highlighted = true,
                onClick = onAddItem,
                modifier = Modifier.testTag("import_bulk_add_item"),
            )
        }
        item(key = "bulk_merge") {
            BulkActionPill(
                label = stringResource(R.string.import_review_action_merge),
                icon = Icons.Rounded.MergeType,
                enabled = enabled && draft.selectedCount >= 2,
                highlighted = false,
                onClick = onMergeSelected,
                modifier = Modifier.testTag("import_bulk_merge"),
            )
        }
        item(key = "bulk_split") {
            BulkActionPill(
                label = stringResource(R.string.import_review_action_split),
                icon = Icons.Rounded.CallSplit,
                enabled = enabled && draft.items.isNotEmpty(),
                highlighted = false,
                onClick = onSplitByLine,
                modifier = Modifier.testTag("import_bulk_split"),
            )
        }
        item(key = "bulk_date") {
            BulkActionPill(
                label = stringResource(R.string.import_review_action_set_date),
                icon = Icons.Outlined.CalendarToday,
                enabled = enabled && hasSelected,
                highlighted = false,
                onClick = onSetDateOnSelected,
                modifier = Modifier.testTag("import_bulk_set_date"),
            )
        }
        item(key = "bulk_tag") {
            BulkActionPill(
                label = stringResource(R.string.import_review_action_set_tag),
                icon = Icons.Outlined.PersonOutline,
                enabled = enabled && hasSelected,
                highlighted = false,
                onClick = onSetTagOnSelected,
                modifier = Modifier.testTag("import_bulk_set_tag"),
            )
        }
    }
}

@Composable
private fun BulkActionPill(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = when {
        !enabled -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
        highlighted -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        highlighted -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = container,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (enabled) 0.5f else 0.25f),
        ),
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .minimumInteractiveComponentSize(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = content,
            )
        }
    }
}

@Composable
internal fun ImportReviewBottomBar(
    state: ImportUiState.Review,
    onCancel: () -> Unit,
    onApplyImport: () -> Unit,
) {
    val activeDraft = state.activeDraft
    val canApply = !state.isApplying && state.totalIncludedAcrossAllLists > 0

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("import_review_bottom_bar"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (activeDraft != null) {
                val primarySummary = stringResource(
                    R.string.import_review_summary_bar,
                    activeDraft.includedCount,
                    activeDraft.totalCount,
                )
                val fullSummary = if (state.drafts.size > 1) {
                    "$primarySummary · " + stringResource(
                        R.string.import_review_summary_all_lists,
                        state.totalIncludedAcrossAllLists,
                        state.drafts.size,
                    )
                } else {
                    primarySummary
                }

                Text(
                    text = fullSummary,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("import_review_summary_text"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !state.isApplying,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                        .testTag("import_review_cancel_button"),
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }

                Button(
                    onClick = onApplyImport,
                    enabled = canApply,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("import_review_apply_button"),
                ) {
                    if (state.isApplying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.import_review_applying))
                    } else {
                        Text(text = stringResource(R.string.import_review_apply_button))
                    }
                }
            }
        }
    }
}
