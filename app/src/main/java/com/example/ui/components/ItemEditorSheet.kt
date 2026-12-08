package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ItemPriority
import com.example.data.model.ItemReminder
import com.example.data.model.ListItem
import com.example.data.model.ListMemberOption
import com.example.data.model.PartnerSummary
import com.example.data.model.ReminderChannel
import com.example.data.model.ReminderRepeat
import com.example.data.model.ReminderStatus
import com.example.data.model.UserProfile
import com.example.ui.screens.lists.TonalNotesHelpers
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Material 3 modal bottom sheet for editing an item's title, notes, due date/time,
 * user tag assignment (me / partner / both), priority (none / low / med / high),
 * multiple reminders, and per-item activity notifications.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ItemEditorSheet(
    item: ListItem,
    isPrivateList: Boolean,
    myProfile: UserProfile,
    partner: PartnerSummary?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onDelete: (ListItem) -> Unit,
    onSave: (
        title: String,
        notes: String,
        dueDate: Timestamp?,
        hasDueTime: Boolean,
        assignedToUids: List<String>,
        priority: ItemPriority,
        notifyOnActivity: Boolean,
        activityNotifyUids: List<String>,
    ) -> Unit,
    memberOptions: List<ListMemberOption> = emptyList(),
    itemReminders: List<ItemReminder> = emptyList(),
    onAddReminderClick: (currentDueDateMillis: Long?) -> Unit = {},
    onEditReminderClick: (ItemReminder) -> Unit = {},
    onDeleteReminderClick: (ItemReminder) -> Unit = {},
    onShareItem: (() -> Unit)? = null,
    isReadOnly: Boolean = false,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val preservedParentId = remember(item.id, item.notes) { TonalNotesHelpers.extractParentId(item.notes) }
    var title by remember(item.id) { mutableStateOf(item.title) }
    var notes by remember(item.id) { mutableStateOf(TonalNotesHelpers.stripParentMarker(item.notes)) }
    var dueDateMillis by remember(item.id) { mutableStateOf(item.dueDate?.toDate()?.time) }
    var hasDueTime by remember(item.id) { mutableStateOf(item.dueDate != null && item.hasDueTime) }
    var assignedToUids by remember(item.id) {
        mutableStateOf(
            if (item.assignedToUids.isEmpty()) listOf(myProfile.uid) else item.assignedToUids,
        )
    }
    var priority by remember(item.id) { mutableStateOf(item.resolvedPriority()) }
    var notifyOnActivity by remember(item.id) { mutableStateOf(item.notifyOnActivity) }
    var activityNotifyUids by remember(item.id) { mutableStateOf(item.activityNotifyUids) }
    var showTitleError by remember { mutableStateOf(false) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val showPartnerOptions = !isPrivateList && partner != null
    val activeReminders = remember(itemReminders) {
        itemReminders.filter { it.resolvedStatus() != ReminderStatus.DONE }
    }
    val memberByUid = remember(memberOptions) { memberOptions.associateBy { it.uid } }

    if (showDatePicker) {
        val initialUtcMillis = remember(dueDateMillis) {
            val cal = Calendar.getInstance().apply {
                if (dueDateMillis != null) timeInMillis = dueDateMillis!!
            }
            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
            }
            utcCal.timeInMillis
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedUtc = datePickerState.selectedDateMillis
                        if (selectedUtc != null) {
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = selectedUtc
                            }
                            val existingCal = Calendar.getInstance().apply {
                                if (dueDateMillis != null) timeInMillis = dueDateMillis!!
                            }
                            val localCal = Calendar.getInstance().apply {
                                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                                if (hasDueTime) {
                                    set(Calendar.HOUR_OF_DAY, existingCal.get(Calendar.HOUR_OF_DAY))
                                    set(Calendar.MINUTE, existingCal.get(Calendar.MINUTE))
                                } else {
                                    set(Calendar.HOUR_OF_DAY, 9)
                                    set(Calendar.MINUTE, 0)
                                }
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            dueDateMillis = localCal.timeInMillis
                        }
                        showDatePicker = false
                    },
                ) {
                    Text(stringResource(R.string.dialog_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val currentCal = remember(dueDateMillis) {
            Calendar.getInstance().apply {
                if (dueDateMillis != null) timeInMillis = dueDateMillis!!
            }
        }
        val timePickerState = rememberTimePickerState(
            initialHour = if (hasDueTime) currentCal.get(Calendar.HOUR_OF_DAY) else 18,
            initialMinute = if (hasDueTime) currentCal.get(Calendar.MINUTE) else 0,
        )

        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            shape = MaterialTheme.shapes.extraLarge,
            confirmButton = {
                TextButton(
                    onClick = {
                        val localCal = Calendar.getInstance().apply {
                            if (dueDateMillis != null) timeInMillis = dueDateMillis!!
                            set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                            set(Calendar.MINUTE, timePickerState.minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        dueDateMillis = localCal.timeInMillis
                        hasDueTime = true
                        showTimePicker = false
                    },
                ) {
                    Text(stringResource(R.string.dialog_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
            text = {
                TimePicker(state = timePickerState)
            },
        )
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag("item_editor_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.item_editor_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (!isPrivateList && onShareItem != null) {
                    IconButton(
                        onClick = onShareItem,
                        modifier = Modifier.testTag("item_editor_share_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = stringResource(R.string.cd_share_item),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (isReadOnly) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("item_editor_view_only_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Visibility,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.item_editor_view_only_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            val creatorMember = remember(item.createdByUid, memberByUid) {
                item.createdByUid.takeIf { it.isNotBlank() }?.let { memberByUid[it] }
            }
            if (creatorMember != null && memberOptions.size > 1) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("item_editor_creator_row"),
                ) {
                    PartnerAvatar(
                        name = creatorMember.firstName.ifBlank { creatorMember.displayName },
                        photoUrl = creatorMember.photoUrl,
                        colorId = creatorMember.colorId,
                        size = 18.dp,
                        borderWidth = 1.dp,
                    )
                    Text(
                        text = stringResource(
                            R.string.item_created_by_label,
                            if (creatorMember.isMe) {
                                stringResource(R.string.item_assignee_me)
                            } else {
                                creatorMember.firstName.ifBlank { creatorMember.displayName }
                            },
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (isPrivateList) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("item_editor_private_share_notice"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.share_private_disabled_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Title
            OutlinedTextField(
                value = title,
                onValueChange = {
                    if (!isReadOnly) {
                        title = it.take(200)
                        showTitleError = false
                    }
                },
                enabled = !isReadOnly,
                readOnly = isReadOnly,
                label = { Text(stringResource(R.string.item_title_label)) },
                placeholder = { Text(stringResource(R.string.item_title_placeholder)) },
                isError = showTitleError,
                supportingText = if (showTitleError) {
                    { Text(stringResource(R.string.item_title_error_empty)) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("item_editor_title_input"),
            )

            // Notes
            OutlinedTextField(
                value = notes,
                onValueChange = { if (!isReadOnly) notes = it.take(2000) },
                enabled = !isReadOnly,
                readOnly = isReadOnly,
                label = { Text(stringResource(R.string.item_notes_label)) },
                placeholder = { Text(stringResource(R.string.item_notes_placeholder)) },
                minLines = 2,
                maxLines = 5,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("item_editor_notes_input"),
            )

            // Due date & optional time
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.item_due_date_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                val formattedDue = remember(dueDateMillis, hasDueTime) {
                    dueDateMillis?.let { formatDueTimestamp(Date(it), hasDueTime) }
                }
                if (formattedDue != null) {
                    Text(
                        text = formattedDue,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                if (!isReadOnly) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = dueDateMillis != null && isDayOffset(dueDateMillis!!, 0),
                            onClick = {
                                dueDateMillis = dayAtHourMillis(0, dueDateMillis, hasDueTime)
                            },
                            label = { Text(stringResource(R.string.item_due_today)) },
                            shape = MaterialTheme.shapes.medium,
                        )
                        FilterChip(
                            selected = dueDateMillis != null && isDayOffset(dueDateMillis!!, 1),
                            onClick = {
                                dueDateMillis = dayAtHourMillis(1, dueDateMillis, hasDueTime)
                            },
                            label = { Text(stringResource(R.string.item_due_tomorrow)) },
                            shape = MaterialTheme.shapes.medium,
                        )
                        FilterChip(
                            selected = dueDateMillis != null,
                            onClick = { showDatePicker = true },
                            label = { Text(stringResource(R.string.item_due_pick_date)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarToday,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.testTag("item_editor_pick_date_chip"),
                        )
                        FilterChip(
                            selected = hasDueTime,
                            onClick = { showTimePicker = true },
                            label = {
                                Text(
                                    stringResource(
                                        if (hasDueTime) R.string.item_due_change_time else R.string.item_due_add_time,
                                    ),
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.AccessTime,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.testTag("item_editor_pick_time_chip"),
                        )
                        if (hasDueTime) {
                            FilterChip(
                                selected = false,
                                onClick = { hasDueTime = false },
                                label = { Text(stringResource(R.string.item_due_clear_time)) },
                                shape = MaterialTheme.shapes.medium,
                            )
                        }
                        if (dueDateMillis != null) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    dueDateMillis = null
                                    hasDueTime = false
                                },
                                label = { Text(stringResource(R.string.item_due_clear)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                shape = MaterialTheme.shapes.medium,
                            )
                        }
                    }
                }
            }

            // Phase 5: Multiple Reminders section
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("item_editor_reminders_section"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.item_reminders_section),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (activeReminders.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = stringResource(R.string.item_reminders_count_badge, activeReminders.size),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }

                        if (!isReadOnly) {
                            FilledTonalButton(
                                onClick = { onAddReminderClick(dueDateMillis) },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("item_editor_add_reminder_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(text = stringResource(R.string.item_reminders_add))
                            }
                        }
                    }

                    if (activeReminders.isEmpty()) {
                        Text(
                            text = stringResource(R.string.item_reminders_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            activeReminders.forEach { reminder ->
                                val isUrgent = reminder.resolvedChannel() == ReminderChannel.URGENT
                                val repeatMode = reminder.resolvedRepeat()
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = if (isUrgent) {
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                                    } else {
                                        null
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.large)
                                        .clickable(enabled = !isReadOnly) { onEditReminderClick(reminder) }
                                        .testTag("item_reminder_row_${reminder.id}"),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = formatReminderDateTime(reminder.remindAtMillis()),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                if (isUrgent) {
                                                    Surface(
                                                        shape = MaterialTheme.shapes.extraSmall,
                                                        color = MaterialTheme.colorScheme.errorContainer,
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Outlined.PriorityHigh,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                                                modifier = Modifier.size(11.dp),
                                                            )
                                                            Text(
                                                                text = stringResource(R.string.reminders_urgent_badge),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            if (repeatMode != ReminderRepeat.NONE) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Repeat,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = if (repeatMode == ReminderRepeat.CUSTOM && reminder.customIntervalDays != null) {
                                                            stringResource(
                                                                R.string.reminder_repeat_custom_every_n_days,
                                                                reminder.customIntervalDays,
                                                            )
                                                        } else {
                                                            stringResource(repeatMode.labelRes)
                                                        },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                    )
                                                }
                                            }

                                            if (reminder.message.isNotBlank()) {
                                                Text(
                                                    text = reminder.message,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }

                                            val recipients = reminder.notifyUids.mapNotNull { memberByUid[it] }
                                            if (recipients.isNotEmpty()) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    recipients.forEach { member ->
                                                        PartnerAvatar(
                                                            name = member.firstName.ifBlank { member.displayName },
                                                            photoUrl = member.photoUrl,
                                                            colorId = member.colorId,
                                                            size = 18.dp,
                                                            borderWidth = 1.5.dp,
                                                        )
                                                    }
                                                }
                                            }
                                            val receipt = com.example.data.model.resolveReminderDeliveryReceipt(
                                                reminder = reminder,
                                                currentUserId = myProfile.uid,
                                                personByUid = memberByUid,
                                            )
                                            if (receipt != null) {
                                                ReminderReceiptBadge(receipt = receipt)
                                            }
                                        }

                                        if (!isReadOnly) {
                                            IconButton(
                                                onClick = { onDeleteReminderClick(reminder) },
                                                modifier = Modifier.testTag("item_reminder_delete_${reminder.id}"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.DeleteOutline,
                                                    contentDescription = stringResource(R.string.cd_delete_reminder),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // User tag selector (Me / Partner / Both / Any list member)
            val extraAssigneeMembers = remember(memberOptions) {
                memberOptions.filter { !it.isMe && !it.isPartner }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.item_assignee_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val isMeSelected = if (extraAssigneeMembers.isEmpty()) {
                        assignedToUids == listOf(myProfile.uid)
                    } else {
                        myProfile.uid in assignedToUids
                    }
                    FilterChip(
                        selected = isMeSelected,
                        enabled = !isReadOnly,
                        onClick = {
                            if (extraAssigneeMembers.isEmpty()) {
                                assignedToUids = listOf(myProfile.uid)
                            } else {
                                assignedToUids = if (isMeSelected && assignedToUids.size > 1) {
                                    assignedToUids - myProfile.uid
                                } else {
                                    (assignedToUids + myProfile.uid).distinct()
                                }
                            }
                        },
                        label = { Text(stringResource(R.string.item_assignee_me)) },
                        leadingIcon = {
                            PartnerAvatar(
                                name = myProfile.firstName,
                                photoUrl = myProfile.photoUrl,
                                colorId = myProfile.resolvedColorId(),
                                size = 20.dp,
                                borderWidth = 1.5.dp,
                            )
                        },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.testTag("item_assign_me"),
                    )

                    if (showPartnerOptions && partner != null) {
                        val isPartnerOnly = if (extraAssigneeMembers.isEmpty()) {
                            assignedToUids == listOf(partner.uid)
                        } else {
                            partner.uid in assignedToUids
                        }
                        val isBoth = myProfile.uid in assignedToUids && partner.uid in assignedToUids

                        FilterChip(
                            selected = isPartnerOnly,
                            enabled = !isReadOnly,
                            onClick = {
                                if (extraAssigneeMembers.isEmpty()) {
                                    assignedToUids = listOf(partner.uid)
                                } else {
                                    assignedToUids = if (isPartnerOnly && assignedToUids.size > 1) {
                                        assignedToUids - partner.uid
                                    } else {
                                        (assignedToUids + partner.uid).distinct()
                                    }
                                }
                            },
                            label = {
                                Text(stringResource(R.string.item_assignee_partner, partner.firstName))
                            },
                            leadingIcon = {
                                PartnerAvatar(
                                    name = partner.firstName,
                                    photoUrl = partner.photoUrl,
                                    colorId = partner.colorId,
                                    size = 20.dp,
                                    borderWidth = 1.5.dp,
                                )
                            },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.testTag("item_assign_partner"),
                        )

                        if (extraAssigneeMembers.isEmpty()) {
                            FilterChip(
                                selected = isBoth,
                                enabled = !isReadOnly,
                                onClick = { assignedToUids = listOf(myProfile.uid, partner.uid) },
                                label = { Text(stringResource(R.string.item_assignee_both)) },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.testTag("item_assign_both"),
                            )
                        }
                    }

                    if (!isPrivateList) {
                        extraAssigneeMembers.forEach { member ->
                            val isMemberSelected = member.uid in assignedToUids
                            val labelName = member.firstName.ifBlank { member.displayName }
                            FilterChip(
                                selected = isMemberSelected,
                                enabled = !isReadOnly,
                                onClick = {
                                    assignedToUids = if (isMemberSelected && assignedToUids.size > 1) {
                                        assignedToUids - member.uid
                                    } else {
                                        (assignedToUids + member.uid).distinct()
                                    }
                                },
                                label = { Text(labelName) },
                                leadingIcon = {
                                    PartnerAvatar(
                                        name = labelName,
                                        photoUrl = member.photoUrl,
                                        colorId = member.colorId,
                                        size = 20.dp,
                                        borderWidth = 1.5.dp,
                                    )
                                },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.testTag("item_assign_member_${member.uid}"),
                            )
                        }
                    }
                }
            }

            // Priority selector (None / Low / Med / High)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.item_priority_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ItemPriority.entries.forEachIndexed { index, level ->
                        SegmentedButton(
                            selected = priority == level,
                            enabled = !isReadOnly,
                            onClick = { priority = level },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ItemPriority.entries.size,
                            ),
                            modifier = Modifier.testTag("item_priority_${level.wireValue}"),
                        ) {
                            Text(
                                text = stringResource(level.labelRes),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Phase 5: Per-item "Notify on activity" toggle
            if (!isReadOnly && memberOptions.isNotEmpty()) {
                ActivityNotifySection(
                    isListLevel = false,
                    isPrivateList = isPrivateList,
                    enabled = notifyOnActivity,
                    selectedUids = activityNotifyUids,
                    memberOptions = memberOptions,
                    onEnabledChange = { notifyOnActivity = it },
                    onSelectedUidsChange = { activityNotifyUids = it },
                )
            }

            // Action buttons (hidden for read-only viewers)
            if (!isReadOnly) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { onDelete(item) },
                        enabled = !isSaving,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("item_editor_delete_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.list_delete_confirm),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    Button(
                        onClick = {
                            if (title.trim().isEmpty()) {
                                showTitleError = true
                            } else {
                                val ts = dueDateMillis?.let { Timestamp(Date(it)) }
                                onSave(
                                    title.trim(),
                                    TonalNotesHelpers.withParentId(notes.trim(), preservedParentId),
                                    ts,
                                    ts != null && hasDueTime,
                                    assignedToUids,
                                    priority,
                                    !isPrivateList && notifyOnActivity,
                                    if (!isPrivateList && notifyOnActivity) activityNotifyUids else emptyList(),
                                )
                            }
                        },
                        enabled = !isSaving,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("item_editor_save_button"),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text(text = stringResource(R.string.item_save_button))
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

fun formatDueTimestamp(date: Date, hasDueTime: Boolean): String {
    val locale = Locale.getDefault()
    val pattern = if (hasDueTime) "MMM d · h:mm a" else "MMM d"
    return SimpleDateFormat(pattern, locale).format(date)
}

private fun isDayOffset(millis: Long, offsetDays: Int): Boolean {
    val target = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offsetDays) }
    val given = Calendar.getInstance().apply { timeInMillis = millis }
    return target.get(Calendar.YEAR) == given.get(Calendar.YEAR) &&
        target.get(Calendar.DAY_OF_YEAR) == given.get(Calendar.DAY_OF_YEAR)
}

private fun dayAtHourMillis(offsetDays: Int, existingMillis: Long?, preserveTime: Boolean): Long {
    val existing = existingMillis?.let { Calendar.getInstance().apply { timeInMillis = it } }
    return Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, offsetDays)
        if (preserveTime && existing != null) {
            set(Calendar.HOUR_OF_DAY, existing.get(Calendar.HOUR_OF_DAY))
            set(Calendar.MINUTE, existing.get(Calendar.MINUTE))
        } else {
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
        }
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
