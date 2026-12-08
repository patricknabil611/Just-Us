package com.example.ui.screens.lists

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.core.ui.JustUsHaptics
import com.example.data.model.ListItem
import com.example.ui.components.formatDueTimestamp
import com.example.ui.theme.LocalTonalNotesColors

private const val EMPTY_SENTINEL = "\u200B"

/**
 * Swipeable Tonal Notes item row:
 * - Soft rounded 14dp tonal tint for You (blue), Partner (pink), Both (lavender), or transparent (none)
 * - Square rounded checkbox (44dp touch target), smaller for 1-level indented sub-items
 * - Inline BasicTextField editing: Enter adds new item below, Backspace on empty deletes, Tab indents
 * - Small colored dot on the end for assigned partner
 * - Secondary metadata line ONLY when date or reminder exists
 * - Swipe right = toggle done, Swipe left = delete
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TonalNotesItemRow(
    item: ListItem,
    assigneeKind: TonalAssigneeKind,
    isSubItem: Boolean,
    isFocused: Boolean,
    isDragging: Boolean,
    shadowElevation: Dp,
    canEditItems: Boolean,
    requestFocusNonce: Int,
    onFocusGained: () -> Unit,
    onFocusLostCommit: (String) -> Unit,
    onToggleDone: () -> Unit,
    onSwipeDone: () -> Unit,
    onSwipeDelete: () -> Unit,
    onEnterAddBelow: (currentTitle: String) -> Unit,
    onBackspaceEmpty: () -> Unit,
    onTabToggleIndent: () -> Unit,
    onPasteMultipleLines: (List<String>) -> Unit,
    onMetadataDateClick: () -> Unit,
    onMetadataReminderClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tonalColors = LocalTonalNotesColors.current
    val reduceMotion = LocalReduceMotion.current
    val hostView = LocalView.current

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (!canEditItems) return@rememberSwipeToDismissBoxState false
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    JustUsHaptics.confirm(hostView)
                    onSwipeDone()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    JustUsHaptics.confirm(hostView)
                    onSwipeDelete()
                    true
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
    )

    val startIndent = if (isSubItem) 30.dp else 0.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startIndent),
    ) {
        SwipeToDismissBox(
            state = dismissState,
            enableDismissFromStartToEnd = canEditItems && !isDragging,
            enableDismissFromEndToStart = canEditItems && !isDragging,
            backgroundContent = {
                val direction = dismissState.dismissDirection
                val bgColor by animateColorAsState(
                    targetValue = when (direction) {
                        SwipeToDismissBoxValue.StartToEnd -> tonalColors.swipeDoneBackground
                        SwipeToDismissBoxValue.EndToStart -> tonalColors.swipeDeleteBackground
                        SwipeToDismissBoxValue.Settled -> Color.Transparent
                    },
                    animationSpec = JustUsMotion.fastTween(reduceMotion),
                    label = "tonal_swipe_bg",
                )
                val contentAlignment = when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                    SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                    SwipeToDismissBoxValue.Settled -> Alignment.Center
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(bgColor)
                        .padding(horizontal = 18.dp),
                    contentAlignment = contentAlignment,
                ) {
                    when (direction) {
                        SwipeToDismissBoxValue.StartToEnd -> Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = stringResource(R.string.cd_item_checkbox),
                            tint = tonalColors.swipeDoneContent,
                            modifier = Modifier.size(22.dp),
                        )
                        SwipeToDismissBoxValue.EndToStart -> Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.import_review_delete_item_cd),
                            tint = tonalColors.swipeDeleteContent,
                            modifier = Modifier.size(22.dp),
                        )
                        SwipeToDismissBoxValue.Settled -> Unit
                    }
                }
            },
        ) {
            TonalNotesItemRowContent(
                item = item,
                assigneeKind = assigneeKind,
                isSubItem = isSubItem,
                isFocused = isFocused,
                isDragging = isDragging,
                shadowElevation = shadowElevation,
                canEditItems = canEditItems,
                requestFocusNonce = requestFocusNonce,
                onFocusGained = onFocusGained,
                onFocusLostCommit = onFocusLostCommit,
                onToggleDone = onToggleDone,
                onEnterAddBelow = onEnterAddBelow,
                onBackspaceEmpty = onBackspaceEmpty,
                onTabToggleIndent = onTabToggleIndent,
                onPasteMultipleLines = onPasteMultipleLines,
                onMetadataDateClick = onMetadataDateClick,
                onMetadataReminderClick = onMetadataReminderClick,
            )
        }
    }
}

@Composable
private fun TonalNotesItemRowContent(
    item: ListItem,
    assigneeKind: TonalAssigneeKind,
    isSubItem: Boolean,
    isFocused: Boolean,
    isDragging: Boolean,
    shadowElevation: Dp,
    canEditItems: Boolean,
    requestFocusNonce: Int,
    onFocusGained: () -> Unit,
    onFocusLostCommit: (String) -> Unit,
    onToggleDone: () -> Unit,
    onEnterAddBelow: (String) -> Unit,
    onBackspaceEmpty: () -> Unit,
    onTabToggleIndent: () -> Unit,
    onPasteMultipleLines: (List<String>) -> Unit,
    onMetadataDateClick: () -> Unit,
    onMetadataReminderClick: () -> Unit,
) {
    val tonalColors = LocalTonalNotesColors.current
    val reduceMotion = LocalReduceMotion.current
    val focusRequester = remember { FocusRequester() }

    val rowTargetBg = when {
        isDragging -> tonalColors.paperSurfaceElevated
        item.isDone -> Color.Transparent
        assigneeKind == TonalAssigneeKind.YOU -> tonalColors.youRowTint
        assigneeKind == TonalAssigneeKind.PARTNER -> tonalColors.partnerRowTint
        assigneeKind == TonalAssigneeKind.BOTH -> tonalColors.bothRowTint
        else -> Color.Transparent
    }
    val animatedRowBg by animateColorAsState(
        targetValue = rowTargetBg,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "tonal_row_bg",
    )

    var fieldValue by remember(item.id) {
        mutableStateOf(
            TextFieldValue(
                text = item.title,
                selection = TextRange(item.title.length),
            ),
        )
    }
    var localHasFocus by remember(item.id) { mutableStateOf(false) }

    // Keep synced with remote Firestore edits when not actively typing
    LaunchedEffect(item.title, localHasFocus) {
        val visible = fieldValue.text.removePrefix(EMPTY_SENTINEL)
        if (!localHasFocus && visible != item.title) {
            fieldValue = TextFieldValue(item.title, TextRange(item.title.length))
        }
    }

    LaunchedEffect(requestFocusNonce) {
        if (requestFocusNonce > 0 && canEditItems) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val hasDate = item.dueDate != null
    val hasReminder = item.reminderCount > 0
    val hasMetadata = hasDate || hasReminder

    val textColor = when {
        item.isDone -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
        isSubItem -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.84f)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val textStyle = (if (isSubItem) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge).copy(
        color = textColor,
        textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = animatedRowBg,
        shadowElevation = shadowElevation,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tonal_item_row_${item.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Square rounded checkbox (44dp touch target)
            TonalSquareCheckbox(
                checked = item.isDone,
                isSubItem = isSubItem,
                enabled = canEditItems,
                onToggle = onToggleDone,
                modifier = Modifier.testTag("item_checkbox_${item.id}"),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 7.dp),
            ) {
                if (canEditItems) {
                    BasicTextField(
                        value = fieldValue,
                        onValueChange = { incoming ->
                            val raw = incoming.text
                            // Check for multi-line paste
                            val pastedLines = TonalNotesHelpers.splitPastedLines(raw.replace(EMPTY_SENTINEL, ""))
                            if (pastedLines.size > 1) {
                                val firstLine = pastedLines.first()
                                fieldValue = TextFieldValue(firstLine, TextRange(firstLine.length))
                                onFocusLostCommit(firstLine)
                                onPasteMultipleLines(pastedLines.drop(1))
                                return@BasicTextField
                            }

                            // Detect soft-keyboard Backspace when sentinel was deleted
                            if (fieldValue.text == EMPTY_SENTINEL && raw.isEmpty()) {
                                onBackspaceEmpty()
                                return@BasicTextField
                            }

                            // Handle inline Enter newline if IME inserts \n
                            if (raw.contains('\n')) {
                                val cleanLine = raw.replace(EMPTY_SENTINEL, "").replace("\n", "").trim()
                                fieldValue = TextFieldValue(cleanLine, TextRange(cleanLine.length))
                                onEnterAddBelow(cleanLine)
                                return@BasicTextField
                            }

                            val cleaned = raw.replace(EMPTY_SENTINEL, "").take(200)
                            if (cleaned.isEmpty()) {
                                // Place invisible sentinel so the NEXT soft-keyboard Backspace deletes the row
                                fieldValue = TextFieldValue(EMPTY_SENTINEL, TextRange(1))
                            } else {
                                val adjustedSel = incoming.selection.end.coerceIn(0, cleaned.length)
                                fieldValue = TextFieldValue(cleaned, TextRange(adjustedSel))
                            }
                        },
                        textStyle = textStyle,
                        cursorBrush = SolidColor(tonalColors.checkboxCheckedFill),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = {
                                val visible = fieldValue.text.replace(EMPTY_SENTINEL, "").trim()
                                onEnterAddBelow(visible)
                            },
                            onDone = {
                                val visible = fieldValue.text.replace(EMPTY_SENTINEL, "").trim()
                                onEnterAddBelow(visible)
                            },
                        ),
                        decorationBox = { inner ->
                            Box(modifier = Modifier.fillMaxWidth()) {
                                val visible = fieldValue.text.replace(EMPTY_SENTINEL, "")
                                if (visible.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.tonal_item_placeholder),
                                        style = textStyle.copy(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                inner()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (keyEvent.key) {
                                    Key.Tab -> {
                                        onTabToggleIndent()
                                        true
                                    }
                                    Key.Backspace -> {
                                        val visible = fieldValue.text.replace(EMPTY_SENTINEL, "")
                                        if (visible.isEmpty()) {
                                            onBackspaceEmpty()
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                    Key.Enter -> {
                                        val visible = fieldValue.text.replace(EMPTY_SENTINEL, "").trim()
                                        onEnterAddBelow(visible)
                                        true
                                    }
                                    else -> false
                                }
                            }
                            .onFocusChanged { state ->
                                val wasFocused = localHasFocus
                                localHasFocus = state.isFocused
                                if (state.isFocused && !wasFocused) {
                                    onFocusGained()
                                } else if (!state.isFocused && wasFocused) {
                                    val visible = fieldValue.text.replace(EMPTY_SENTINEL, "").trim()
                                    if (visible.isNotEmpty()) {
                                        if (visible != item.title.trim()) {
                                            onFocusLostCommit(visible)
                                        }
                                    } else {
                                        // Restore saved title if unfocused while empty
                                        fieldValue = TextFieldValue(item.title, TextRange(item.title.length))
                                    }
                                }
                            }
                            .testTag("tonal_item_text_${item.id}"),
                    )
                } else {
                    Text(
                        text = item.title,
                        style = textStyle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("tonal_item_text_${item.id}"),
                    )
                }

                // Secondary metadata line ONLY when due date or reminder exists
                if (hasMetadata) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.alpha(if (item.isDone) 0.65f else 1f),
                    ) {
                        if (hasDate) {
                            val dateLabel = remember(item.dueDate, item.hasDueTime) {
                                formatDueTimestamp(
                                    date = item.dueDate!!.toDate(),
                                    hasDueTime = item.hasDueTime,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(enabled = canEditItems, onClick = onMetadataDateClick)
                                    .testTag("tonal_item_date_${item.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarToday,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = dateLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        if (hasReminder) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(enabled = canEditItems, onClick = onMetadataReminderClick)
                                    .testTag("tonal_item_reminder_${item.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.NotificationsActive,
                                    contentDescription = stringResource(R.string.tonal_cd_has_reminder),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp),
                                )
                                if (item.reminderCount > 1) {
                                    Text(
                                        text = item.reminderCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // End slot: small colored dot(s) for assigned person + drag handle when lifted
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(end = 10.dp, start = 6.dp),
            ) {
                when (assigneeKind) {
                    TonalAssigneeKind.YOU -> TonalAssigneeDot(
                        color = tonalColors.youDot,
                        contentDesc = stringResource(R.string.tonal_cd_assigned_you),
                    )
                    TonalAssigneeKind.PARTNER -> TonalAssigneeDot(
                        color = tonalColors.partnerDot,
                        contentDesc = stringResource(R.string.tonal_cd_assigned_partner),
                    )
                    TonalAssigneeKind.BOTH -> {
                        TonalAssigneeDot(
                            color = tonalColors.youDot,
                            contentDesc = stringResource(R.string.tonal_cd_assigned_both),
                        )
                        TonalAssigneeDot(
                            color = tonalColors.partnerDot,
                            contentDesc = null,
                        )
                    }
                    TonalAssigneeKind.NONE -> Unit
                }

                if (isDragging) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = stringResource(R.string.cd_drag_to_reorder),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(18.dp)
                            .testTag("tonal_drag_handle_${item.id}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun TonalAssigneeDot(
    color: Color,
    contentDesc: String?,
) {
    Canvas(
        modifier = Modifier
            .size(8.dp)
            .then(
                if (contentDesc != null) {
                    Modifier.semantics { contentDescription = contentDesc }
                } else {
                    Modifier
                },
            ),
    ) {
        drawCircle(color = color)
    }
}

/**
 * Square rounded checkbox with 44dp touch target, animated fill, check scale, and light haptic tick.
 */
@Composable
fun TonalSquareCheckbox(
    checked: Boolean,
    isSubItem: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tonalColors = LocalTonalNotesColors.current
    val reduceMotion = LocalReduceMotion.current
    val hostView = LocalView.current

    val fillColor by animateColorAsState(
        targetValue = if (checked) tonalColors.checkboxCheckedFill else Color.Transparent,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "tonal_cb_fill",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) tonalColors.checkboxCheckedFill else tonalColors.checkboxUncheckedBorder,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "tonal_cb_border",
    )
    val checkScale by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = JustUsMotion.responsiveSpring(reduceMotion),
        label = "tonal_cb_scale",
    )

    val boxSize = if (isSubItem) 17.dp else 20.dp
    val cornerRadius = if (isSubItem) 5.dp else 6.dp
    val iconSize = if (isSubItem) 12.dp else 14.dp
    val cd = stringResource(R.string.cd_item_checkbox)

    Box(
        modifier = modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Checkbox) {
                JustUsHaptics.lightTap(hostView)
                onToggle()
            }
            .semantics { contentDescription = cd },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(boxSize)
                .clip(RoundedCornerShape(cornerRadius))
                .background(fillColor)
                .border(
                    width = 1.75.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(cornerRadius),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checkScale > 0.01f) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = tonalColors.checkboxCheckedIcon,
                    modifier = Modifier
                        .size(iconSize)
                        .scale(checkScale),
                )
            }
        }
    }
}

/**
 * Fast inline "+ Add item" row at the end of the active list.
 * Tapping opens an inline text field; Enter saves and keeps adding; multi-line paste splits lines.
 */
@Composable
fun TonalInlineAddRow(
    isComposing: Boolean,
    draftText: String,
    draftParentId: String?,
    draftAssigneeKind: TonalAssigneeKind,
    focusNonce: Int,
    onStartComposing: () -> Unit,
    onDraftTextChange: (String) -> Unit,
    onSubmitSingle: (String) -> Unit,
    onPasteMultiple: (List<String>) -> Unit,
    onCancelEmpty: () -> Unit,
    onTabToggleIndent: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tonalColors = LocalTonalNotesColors.current
    val focusRequester = remember { FocusRequester() }
    val isSubDraft = draftParentId != null

    LaunchedEffect(isComposing, focusNonce) {
        if (isComposing) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    if (!isComposing) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClick = onStartComposing)
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .testTag("tonal_add_item_row"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(44.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = stringResource(R.string.tonal_add_item_row),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        val rowBg = when (draftAssigneeKind) {
            TonalAssigneeKind.YOU -> tonalColors.youRowTint
            TonalAssigneeKind.PARTNER -> tonalColors.partnerRowTint
            TonalAssigneeKind.BOTH -> tonalColors.bothRowTint
            TonalAssigneeKind.NONE -> Color.Transparent
        }
        val textStyle = (if (isSubDraft) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge)
            .copy(color = MaterialTheme.colorScheme.onSurface)

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = rowBg,
            modifier = modifier
                .fillMaxWidth()
                .padding(start = if (isSubDraft) 30.dp else 0.dp)
                .testTag("tonal_inline_draft_row"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Hollow preview checkbox
                Box(
                    modifier = Modifier.size(44.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val boxSize = if (isSubDraft) 17.dp else 20.dp
                    val corner = if (isSubDraft) 5.dp else 6.dp
                    Box(
                        modifier = Modifier
                            .size(boxSize)
                            .border(
                                width = 1.75.dp,
                                color = tonalColors.checkboxUncheckedBorder.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(corner),
                            ),
                    )
                }

                BasicTextField(
                    value = draftText,
                    onValueChange = { incoming ->
                        val pasted = TonalNotesHelpers.splitPastedLines(incoming)
                        if (pasted.size > 1) {
                            onPasteMultiple(pasted)
                            return@BasicTextField
                        }
                        if (incoming.contains('\n')) {
                            val clean = incoming.replace("\n", "").trim()
                            if (clean.isNotEmpty()) {
                                onSubmitSingle(clean)
                            }
                            return@BasicTextField
                        }
                        onDraftTextChange(incoming.take(200))
                    },
                    textStyle = textStyle,
                    cursorBrush = SolidColor(tonalColors.checkboxCheckedFill),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = {
                            val clean = draftText.trim()
                            if (clean.isNotEmpty()) {
                                onSubmitSingle(clean)
                            } else {
                                onCancelEmpty()
                            }
                        },
                        onDone = {
                            val clean = draftText.trim()
                            if (clean.isNotEmpty()) {
                                onSubmitSingle(clean)
                            } else {
                                onCancelEmpty()
                            }
                        },
                    ),
                    decorationBox = { inner ->
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (draftText.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.tonal_add_item_placeholder),
                                    style = textStyle.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                    ),
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 10.dp)
                        .focusRequester(focusRequester)
                        .onFocusChanged { onFocusChanged(it.isFocused) }
                        .onPreviewKeyEvent { keyEvent ->
                            if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (keyEvent.key) {
                                Key.Backspace -> {
                                    if (draftText.isEmpty()) {
                                        onCancelEmpty()
                                        true
                                    } else {
                                        false
                                    }
                                }
                                Key.Tab -> {
                                    onTabToggleIndent()
                                    true
                                }
                                Key.Enter -> {
                                    val clean = draftText.trim()
                                    if (clean.isNotEmpty()) {
                                        onSubmitSingle(clean)
                                    } else {
                                        onCancelEmpty()
                                    }
                                    true
                                }
                                else -> false
                            }
                        }
                        .testTag("tonal_inline_draft_input"),
                )

                // End dot preview if assigned
                if (draftAssigneeKind != TonalAssigneeKind.NONE) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(end = 10.dp, start = 6.dp),
                    ) {
                        when (draftAssigneeKind) {
                            TonalAssigneeKind.YOU -> TonalAssigneeDot(tonalColors.youDot, null)
                            TonalAssigneeKind.PARTNER -> TonalAssigneeDot(tonalColors.partnerDot, null)
                            TonalAssigneeKind.BOTH -> {
                                TonalAssigneeDot(tonalColors.youDot, null)
                                TonalAssigneeDot(tonalColors.partnerDot, null)
                            }
                            TonalAssigneeKind.NONE -> Unit
                        }
                    }
                }
            }
        }
    }
}

/**
 * Collapsible "N completed items" header at the bottom of the list (collapsed by default).
 */
@Composable
fun TonalCompletedSectionHeader(
    completedCount: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val hostView = LocalView.current
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 0f else -90f,
        animationSpec = JustUsMotion.responsiveSpring(reduceMotion),
        label = "tonal_completed_chevron",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button) {
                JustUsHaptics.lightTap(hostView)
                onToggle()
            }
            .padding(horizontal = 8.dp, vertical = 12.dp)
            .testTag("done_section_toggle"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.ExpandMore,
            contentDescription = stringResource(R.string.cd_toggle_done_section),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(20.dp)
                .rotate(rotation),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.tonal_completed_items_header, completedCount),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
