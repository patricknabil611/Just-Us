package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ItemReminder
import com.example.data.model.ListMemberOption
import com.example.data.model.ReminderChannel
import com.example.data.model.ReminderRepeat
import com.example.data.model.UserNotificationPrefs
import com.example.ui.theme.LocalPartnerColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Material 3 modal bottom sheet for creating or editing a reminder on a list item.
 * Features quick-time chips, Material date & time pickers, repeat cadence + repeat-until date,
 * colored avatar chips for "Who gets notified" (Me, Partner, Both, Extra members),
 * Normal vs Urgent channel selection, custom message, and snooze length.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReminderEditorSheet(
    existingReminder: ItemReminder?,
    itemTitle: String,
    itemDueDateMillis: Long?,
    memberOptions: List<ListMemberOption>,
    userNotificationPrefs: UserNotificationPrefs,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onDelete: ((ItemReminder) -> Unit)? = null,
    onSave: (
        remindAtMillis: Long,
        repeat: ReminderRepeat,
        customIntervalDays: Int?,
        repeatUntilMillis: Long?,
        notifyUids: List<String>,
        message: String,
        channel: ReminderChannel,
        snoozeMinutes: Int,
    ) -> Unit,
    isSoloMode: Boolean = false,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val partnerPalette = LocalPartnerColors.current
    val isEditMode = existingReminder != null

    val initialRemindAtMillis = remember(existingReminder?.id, itemDueDateMillis) {
        if (existingReminder != null && existingReminder.remindAtMillis() > 0L) {
            existingReminder.remindAtMillis()
        } else if (itemDueDateMillis != null && itemDueDateMillis > System.currentTimeMillis()) {
            val offsetMs = userNotificationPrefs.defaultReminderOffsetMinutes.coerceAtLeast(0) * 60_000L
            (itemDueDateMillis - offsetMs).coerceAtLeast(System.currentTimeMillis() + 5 * 60_000L)
        } else {
            Calendar.getInstance().apply {
                add(Calendar.HOUR_OF_DAY, 1)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
    }

    var remindAtMillis by remember(existingReminder?.id) { mutableLongStateOf(initialRemindAtMillis) }
    var repeat by remember(existingReminder?.id) {
        mutableStateOf(existingReminder?.resolvedRepeat() ?: ReminderRepeat.NONE)
    }
    var customDaysInput by remember(existingReminder?.id) {
        mutableStateOf((existingReminder?.customIntervalDays ?: 3).toString())
    }
    var repeatUntilMillis by remember(existingReminder?.id) {
        mutableStateOf(existingReminder?.repeatUntil?.toDate()?.time)
    }
    var notifyUids by remember(existingReminder?.id, isSoloMode) {
        mutableStateOf(
            existingReminder?.notifyUids?.takeIf { it.isNotEmpty() }
                ?: if (isSoloMode) {
                    memberOptions.filter { it.isMe }.map { it.uid }
                        .ifEmpty { memberOptions.take(1).map { it.uid } }
                } else {
                    memberOptions.filter { it.isMe || it.isPartner }.map { it.uid }
                        .ifEmpty { memberOptions.take(1).map { it.uid } }
                },
        )
    }
    var channel by remember(existingReminder?.id) {
        mutableStateOf(existingReminder?.resolvedChannel() ?: ReminderChannel.NORMAL)
    }
    var message by remember(existingReminder?.id) {
        mutableStateOf(existingReminder?.message.orEmpty())
    }
    var snoozeMinutes by remember(existingReminder?.id) {
        mutableIntStateOf(existingReminder?.snoozeMinutes ?: userNotificationPrefs.defaultSnoozeMinutes)
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showRepeatUntilPicker by remember { mutableStateOf(false) }

    val myOption = memberOptions.firstOrNull { it.isMe }
    val partnerOption = memberOptions.firstOrNull { it.isPartner }
    val extraOptions = memberOptions.filter { !it.isMe && !it.isPartner }

    if (showDatePicker) {
        val initialUtcMillis = remember(remindAtMillis) { localMillisToUtcDayStart(remindAtMillis) }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utc ->
                            remindAtMillis = mergeUtcDateWithLocalTime(utc, remindAtMillis)
                        }
                        showDatePicker = false
                    },
                ) { Text(stringResource(R.string.dialog_ok)) }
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
        val cal = remember(remindAtMillis) { Calendar.getInstance().apply { timeInMillis = remindAtMillis } }
        val timePickerState = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            shape = MaterialTheme.shapes.extraLarge,
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = Calendar.getInstance().apply {
                            timeInMillis = remindAtMillis
                            set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                            set(Calendar.MINUTE, timePickerState.minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        remindAtMillis = updated.timeInMillis
                        showTimePicker = false
                    },
                ) { Text(stringResource(R.string.dialog_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
            text = { TimePicker(state = timePickerState) },
        )
    }

    if (showRepeatUntilPicker) {
        val baseMillis = repeatUntilMillis ?: (remindAtMillis + 30L * 24L * 60L * 60L * 1000L)
        val initialUtc = remember(baseMillis) { localMillisToUtcDayStart(baseMillis) }
        val untilPickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtc)
        DatePickerDialog(
            onDismissRequest = { showRepeatUntilPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        untilPickerState.selectedDateMillis?.let { utc ->
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = utc
                            }
                            val endOfDay = Calendar.getInstance().apply {
                                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                                set(Calendar.HOUR_OF_DAY, 23)
                                set(Calendar.MINUTE, 59)
                                set(Calendar.SECOND, 59)
                                set(Calendar.MILLISECOND, 0)
                            }
                            repeatUntilMillis = endOfDay.timeInMillis
                        }
                        showRepeatUntilPicker = false
                    },
                ) { Text(stringResource(R.string.dialog_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showRepeatUntilPicker = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        ) {
            DatePicker(state = untilPickerState)
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag("reminder_editor_sheet"),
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
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(
                        if (isEditMode) R.string.reminder_editor_title_edit else R.string.reminder_editor_title_new,
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (itemTitle.isNotBlank()) {
                    Text(
                        text = itemTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
            }

            // Quick chips ("At due time", "10 min before", "1 hour before", "1 day before", "Tomorrow morning")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.reminder_editor_quick_picks),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val baseDue = itemDueDateMillis
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (baseDue != null) {
                        FilterChip(
                            selected = kotlin.math.abs(remindAtMillis - baseDue) < 60_000L,
                            onClick = { remindAtMillis = baseDue },
                            label = { Text(stringResource(R.string.reminder_quick_at_due)) },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.testTag("reminder_quick_at_due"),
                        )
                        FilterChip(
                            selected = kotlin.math.abs(remindAtMillis - (baseDue - 10 * 60_000L)) < 60_000L,
                            onClick = { remindAtMillis = baseDue - 10 * 60_000L },
                            label = { Text(stringResource(R.string.reminder_quick_10m_before)) },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.testTag("reminder_quick_10m_before"),
                        )
                        FilterChip(
                            selected = kotlin.math.abs(remindAtMillis - (baseDue - 60 * 60_000L)) < 60_000L,
                            onClick = { remindAtMillis = baseDue - 60 * 60_000L },
                            label = { Text(stringResource(R.string.reminder_quick_1h_before)) },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.testTag("reminder_quick_1h_before"),
                        )
                        FilterChip(
                            selected = kotlin.math.abs(remindAtMillis - (baseDue - 24 * 60 * 60_000L)) < 60_000L,
                            onClick = { remindAtMillis = baseDue - 24 * 60 * 60_000L },
                            label = { Text(stringResource(R.string.reminder_quick_1d_before)) },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.testTag("reminder_quick_1d_before"),
                        )
                    } else {
                        FilterChip(
                            selected = false,
                            onClick = { remindAtMillis = System.currentTimeMillis() + 10 * 60_000L },
                            label = { Text(stringResource(R.string.reminder_quick_10m_before)) },
                            shape = MaterialTheme.shapes.medium,
                        )
                        FilterChip(
                            selected = false,
                            onClick = { remindAtMillis = System.currentTimeMillis() + 60 * 60_000L },
                            label = { Text(stringResource(R.string.reminder_quick_1h_before)) },
                            shape = MaterialTheme.shapes.medium,
                        )
                    }

                    val tomorrowMorningMillis = remember {
                        Calendar.getInstance().apply {
                            add(Calendar.DAY_OF_YEAR, 1)
                            set(Calendar.HOUR_OF_DAY, 9)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis
                    }
                    FilterChip(
                        selected = kotlin.math.abs(remindAtMillis - tomorrowMorningMillis) < 60_000L,
                        onClick = { remindAtMillis = tomorrowMorningMillis },
                        label = { Text(stringResource(R.string.reminder_quick_tomorrow_morning)) },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.testTag("reminder_quick_tomorrow_morning"),
                    )
                }
            }

            // Date & time picker row
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.reminder_editor_date_time),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = formatReminderDateTime(remindAtMillis),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("reminder_pick_date_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarToday,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.reminder_editor_pick_date))
                    }
                    OutlinedButton(
                        onClick = { showTimePicker = true },
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("reminder_pick_time_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.reminder_editor_pick_time))
                    }
                }
            }

            // Repeat selector + custom interval + repeat until
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Repeat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.reminder_editor_repeat),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReminderRepeat.entries.forEach { option ->
                        FilterChip(
                            selected = repeat == option,
                            onClick = { repeat = option },
                            label = { Text(stringResource(option.labelRes)) },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.testTag("reminder_repeat_${option.wireValue}"),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = repeat == ReminderRepeat.CUSTOM,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    OutlinedTextField(
                        value = customDaysInput,
                        onValueChange = { raw ->
                            customDaysInput = raw.filter { it.isDigit() }.take(3)
                        },
                        label = { Text(stringResource(R.string.reminder_editor_custom_days_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reminder_custom_days_input"),
                    )
                }

                AnimatedVisibility(
                    visible = repeat != ReminderRepeat.NONE,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = repeatUntilMillis != null,
                            onClick = { showRepeatUntilPicker = true },
                            label = {
                                Text(
                                    text = repeatUntilMillis?.let {
                                        "${stringResource(R.string.reminder_editor_repeat_until)}: ${formatDateOnly(it)}"
                                    } ?: stringResource(R.string.reminder_editor_repeat_until_forever),
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarToday,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            shape = MaterialTheme.shapes.medium,
                        )
                        if (repeatUntilMillis != null) {
                            TextButton(onClick = { repeatUntilMillis = null }) {
                                Text(stringResource(R.string.reminder_editor_clear_repeat_until))
                            }
                        }
                    }
                }
            }

            // "Who gets notified" colored avatar chips (Me, Partner, Both, Extra members)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.reminder_editor_who),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (myOption != null) {
                        val isMeSelected = myOption.uid in notifyUids
                        val swatch = partnerPalette[myOption.colorId]
                        FilterChip(
                            selected = isMeSelected,
                            onClick = {
                                val next = if (isMeSelected && notifyUids.size > 1) {
                                    notifyUids - myOption.uid
                                } else {
                                    (notifyUids + myOption.uid).distinct()
                                }
                                notifyUids = next
                            },
                            label = { Text(stringResource(R.string.item_assignee_me)) },
                            leadingIcon = {
                                PartnerAvatar(
                                    name = myOption.firstName,
                                    photoUrl = myOption.photoUrl,
                                    colorId = myOption.colorId,
                                    size = 20.dp,
                                    borderWidth = 1.5.dp,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = swatch.container,
                                selectedLabelColor = swatch.onContainer,
                            ),
                            border = if (isMeSelected) {
                                BorderStroke(1.dp, swatch.accent.copy(alpha = 0.6f))
                            } else {
                                FilterChipDefaults.filterChipBorder(enabled = true, selected = false)
                            },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.testTag("reminder_notify_me"),
                        )
                    }

                    if (partnerOption != null) {
                        val isPartnerSelected = partnerOption.uid in notifyUids
                        val swatch = partnerPalette[partnerOption.colorId]
                        FilterChip(
                            selected = isPartnerSelected,
                            onClick = {
                                val next = if (isPartnerSelected && notifyUids.size > 1) {
                                    notifyUids - partnerOption.uid
                                } else {
                                    (notifyUids + partnerOption.uid).distinct()
                                }
                                notifyUids = next
                            },
                            label = { Text(partnerOption.firstName) },
                            leadingIcon = {
                                PartnerAvatar(
                                    name = partnerOption.firstName,
                                    photoUrl = partnerOption.photoUrl,
                                    colorId = partnerOption.colorId,
                                    size = 20.dp,
                                    borderWidth = 1.5.dp,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = swatch.container,
                                selectedLabelColor = swatch.onContainer,
                            ),
                            border = if (isPartnerSelected) {
                                BorderStroke(1.dp, swatch.accent.copy(alpha = 0.6f))
                            } else {
                                FilterChipDefaults.filterChipBorder(enabled = true, selected = false)
                            },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.testTag("reminder_notify_partner"),
                        )

                        if (myOption != null) {
                            val isBothSelected = myOption.uid in notifyUids && partnerOption.uid in notifyUids
                            FilterChip(
                                selected = isBothSelected,
                                onClick = {
                                    notifyUids = (notifyUids + listOf(myOption.uid, partnerOption.uid)).distinct()
                                },
                                label = { Text(stringResource(R.string.reminder_editor_who_both)) },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.testTag("reminder_notify_both"),
                            )
                        }
                    }

                    extraOptions.forEach { extra ->
                        val isSelected = extra.uid in notifyUids
                        val swatch = partnerPalette[extra.colorId]
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                val next = if (isSelected && notifyUids.size > 1) {
                                    notifyUids - extra.uid
                                } else {
                                    (notifyUids + extra.uid).distinct()
                                }
                                notifyUids = next
                            },
                            label = { Text(extra.firstName.ifBlank { extra.displayName }) },
                            leadingIcon = {
                                PartnerAvatar(
                                    name = extra.firstName.ifBlank { extra.displayName },
                                    photoUrl = extra.photoUrl,
                                    colorId = extra.colorId,
                                    size = 20.dp,
                                    borderWidth = 1.5.dp,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = swatch.container,
                                selectedLabelColor = swatch.onContainer,
                            ),
                            border = if (isSelected) {
                                BorderStroke(1.dp, swatch.accent.copy(alpha = 0.6f))
                            } else {
                                FilterChipDefaults.filterChipBorder(enabled = true, selected = false)
                            },
                            shape = MaterialTheme.shapes.medium,
                        )
                    }
                }
            }

            // Channel: Normal vs Urgent
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.reminder_editor_priority),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ReminderChannel.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = channel == option,
                            onClick = { channel = option },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ReminderChannel.entries.size,
                            ),
                            icon = {
                                if (option == ReminderChannel.URGENT) {
                                    Icon(
                                        imageVector = Icons.Outlined.PriorityHigh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            },
                            modifier = Modifier.testTag("reminder_channel_${option.wireValue}"),
                        ) {
                            Text(text = stringResource(option.labelRes))
                        }
                    }
                }
                Text(
                    text = stringResource(
                        if (channel == ReminderChannel.URGENT) {
                            R.string.reminder_channel_urgent_hint
                        } else {
                            R.string.reminder_channel_normal_hint
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Optional custom message
            OutlinedTextField(
                value = message,
                onValueChange = { message = it.take(300) },
                label = { Text(stringResource(R.string.reminder_editor_message_label)) },
                placeholder = { Text(stringResource(R.string.reminder_editor_message_placeholder)) },
                minLines = 1,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reminder_message_input"),
            )

            // Default snooze options
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.reminder_editor_snooze_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val snoozeChoices = listOf(5, 10, 15, 30, 60)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    snoozeChoices.forEach { mins ->
                        FilterChip(
                            selected = snoozeMinutes == mins,
                            onClick = { snoozeMinutes = mins },
                            label = {
                                Text(
                                    text = if (mins == 60) {
                                        stringResource(R.string.reminder_snooze_hours_option, 1)
                                    } else {
                                        stringResource(R.string.reminder_snooze_minutes_option, mins)
                                    },
                                )
                            },
                            shape = MaterialTheme.shapes.medium,
                        )
                    }
                }
            }

            // Action row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (existingReminder != null && onDelete != null) {
                    OutlinedButton(
                        onClick = { onDelete(existingReminder) },
                        enabled = !isSaving,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("reminder_editor_delete_button"),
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
                }

                Button(
                    onClick = {
                        val customDays = if (repeat == ReminderRepeat.CUSTOM) {
                            (customDaysInput.toIntOrNull() ?: 2).coerceIn(1, 365)
                        } else {
                            null
                        }
                        onSave(
                            remindAtMillis,
                            repeat,
                            customDays,
                            if (repeat == ReminderRepeat.NONE) null else repeatUntilMillis,
                            notifyUids,
                            message.trim(),
                            channel,
                            snoozeMinutes,
                        )
                    },
                    enabled = !isSaving && notifyUids.isNotEmpty(),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("reminder_editor_save_button"),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.reminder_editor_save),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

fun formatReminderDateTime(millis: Long): String {
    if (millis <= 0L) return ""
    return SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()).format(Date(millis))
}

fun formatReminderTimeOnly(millis: Long): String {
    if (millis <= 0L) return ""
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
}

private fun formatDateOnly(millis: Long): String {
    return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(millis))
}

private fun localMillisToUtcDayStart(localMillis: Long): Long {
    val local = Calendar.getInstance().apply { timeInMillis = localMillis }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

private fun mergeUtcDateWithLocalTime(utcDateMillis: Long, existingLocalMillis: Long): Long {
    val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = utcDateMillis
    }
    val existing = Calendar.getInstance().apply { timeInMillis = existingLocalMillis }
    return Calendar.getInstance().apply {
        set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
        set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
        set(Calendar.HOUR_OF_DAY, existing.get(Calendar.HOUR_OF_DAY))
        set(Calendar.MINUTE, existing.get(Calendar.MINUTE))
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
