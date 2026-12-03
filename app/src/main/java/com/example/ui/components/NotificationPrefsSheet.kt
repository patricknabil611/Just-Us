package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.UserNotificationPrefs
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Material 3 modal bottom sheet for per-user notification preferences synced to
 * /users/{uid}/prefs/notifications and cached offline for AlarmManager receivers.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NotificationPrefsSheet(
    currentPrefs: UserNotificationPrefs,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (UserNotificationPrefs) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var soundEnabled by remember(currentPrefs) { mutableStateOf(currentPrefs.soundEnabled) }
    var vibrationEnabled by remember(currentPrefs) { mutableStateOf(currentPrefs.vibrationEnabled) }
    var quietHoursEnabled by remember(currentPrefs) { mutableStateOf(currentPrefs.quietHoursEnabled) }
    var quietStartMinutes by remember(currentPrefs) { mutableIntStateOf(currentPrefs.quietHoursStartMinutes) }
    var quietEndMinutes by remember(currentPrefs) { mutableIntStateOf(currentPrefs.quietHoursEndMinutes) }
    var allowUrgentInQuiet by remember(currentPrefs) { mutableStateOf(currentPrefs.allowUrgentInQuietHours) }
    var defaultSnoozeMinutes by remember(currentPrefs) { mutableIntStateOf(currentPrefs.defaultSnoozeMinutes) }
    var defaultOffsetMinutes by remember(currentPrefs) { mutableIntStateOf(currentPrefs.defaultReminderOffsetMinutes) }

    var editingQuietTimeMode by remember { mutableStateOf<QuietTimePickerMode?>(null) }

    val activePickerMode = editingQuietTimeMode
    if (activePickerMode != null) {
        val currentMinutes = if (activePickerMode == QuietTimePickerMode.START) quietStartMinutes else quietEndMinutes
        val pickerState = rememberTimePickerState(
            initialHour = (currentMinutes / 60).coerceIn(0, 23),
            initialMinute = (currentMinutes % 60).coerceIn(0, 59),
        )
        AlertDialog(
            onDismissRequest = { editingQuietTimeMode = null },
            shape = MaterialTheme.shapes.extraLarge,
            confirmButton = {
                TextButton(
                    onClick = {
                        val totalMinutes = pickerState.hour * 60 + pickerState.minute
                        if (activePickerMode == QuietTimePickerMode.START) {
                            quietStartMinutes = totalMinutes
                        } else {
                            quietEndMinutes = totalMinutes
                        }
                        editingQuietTimeMode = null
                    },
                ) { Text(stringResource(R.string.dialog_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { editingQuietTimeMode = null }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
            text = { TimePicker(state = pickerState) },
        )
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag("notification_prefs_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.notif_prefs_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.notif_prefs_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Sound & Vibration card
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VolumeUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.notif_prefs_sound_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.notif_prefs_sound_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = soundEnabled,
                            onCheckedChange = { soundEnabled = it },
                            modifier = Modifier.testTag("prefs_sound_switch"),
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Vibration,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.notif_prefs_vibration_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.notif_prefs_vibration_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = vibrationEnabled,
                            onCheckedChange = { vibrationEnabled = it },
                            modifier = Modifier.testTag("prefs_vibration_switch"),
                        )
                    }
                }
            }

            // Quiet hours card
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Bedtime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.notif_prefs_quiet_hours_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.notif_prefs_quiet_hours_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = quietHoursEnabled,
                            onCheckedChange = { quietHoursEnabled = it },
                            modifier = Modifier.testTag("prefs_quiet_hours_switch"),
                        )
                    }

                    AnimatedVisibility(
                        visible = quietHoursEnabled,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { editingQuietTimeMode = QuietTimePickerMode.START },
                                    shape = MaterialTheme.shapes.large,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("prefs_quiet_from_button"),
                                ) {
                                    Text(
                                        text = "${stringResource(R.string.notif_prefs_quiet_from)}: ${formatMinutesOfDay(quietStartMinutes)}",
                                    )
                                }
                                OutlinedButton(
                                    onClick = { editingQuietTimeMode = QuietTimePickerMode.END },
                                    shape = MaterialTheme.shapes.large,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("prefs_quiet_to_button"),
                                ) {
                                    Text(
                                        text = "${stringResource(R.string.notif_prefs_quiet_to)}: ${formatMinutesOfDay(quietEndMinutes)}",
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.notif_prefs_urgent_bypass_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.notif_prefs_urgent_bypass_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = allowUrgentInQuiet,
                                    onCheckedChange = { allowUrgentInQuiet = it },
                                    modifier = Modifier.testTag("prefs_urgent_bypass_switch"),
                                )
                            }
                        }
                    }
                }
            }

            // Default snooze length
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.notif_prefs_default_snooze),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(5, 10, 15, 30, 60).forEach { mins ->
                        FilterChip(
                            selected = defaultSnoozeMinutes == mins,
                            onClick = { defaultSnoozeMinutes = mins },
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

            // Default reminder offset
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.notif_prefs_default_offset),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0, 10, 30, 60).forEach { offsetMins ->
                        FilterChip(
                            selected = defaultOffsetMinutes == offsetMins,
                            onClick = { defaultOffsetMinutes = offsetMins },
                            label = {
                                Text(
                                    text = when (offsetMins) {
                                        0 -> stringResource(R.string.notif_prefs_offset_at_due)
                                        60 -> stringResource(R.string.notif_prefs_offset_hours, 1)
                                        else -> stringResource(R.string.notif_prefs_offset_minutes, offsetMins)
                                    },
                                )
                            },
                            shape = MaterialTheme.shapes.medium,
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onSave(
                        currentPrefs.copy(
                            soundEnabled = soundEnabled,
                            vibrationEnabled = vibrationEnabled,
                            quietHoursEnabled = quietHoursEnabled,
                            quietHoursStartMinutes = quietStartMinutes,
                            quietHoursEndMinutes = quietEndMinutes,
                            allowUrgentInQuietHours = allowUrgentInQuiet,
                            defaultSnoozeMinutes = defaultSnoozeMinutes,
                            defaultReminderOffsetMinutes = defaultOffsetMinutes,
                        ),
                    )
                },
                enabled = !isSaving,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 14.dp)
                    .height(52.dp)
                    .testTag("notif_prefs_save_button"),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.item_save_button),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

private enum class QuietTimePickerMode { START, END }

private fun formatMinutesOfDay(totalMinutes: Int): String {
    val safe = totalMinutes.coerceIn(0, 1439)
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, safe / 60)
        set(Calendar.MINUTE, safe % 60)
    }
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(cal.time)
}
