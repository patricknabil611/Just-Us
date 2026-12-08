package com.example.ui.screens.lists

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.ui.JustUsHaptics
import com.example.ui.theme.LocalTonalNotesColors

/**
 * Sticky bottom toolbar anchored above the keyboard whenever an item is focused for editing.
 * Contains five accessible icon buttons:
 * 1. Reminder
 * 2. Date
 * 3. Assign to person (You / Partner / Both / None)
 * 4. Indent / Outdent (1-level sub-item toggle)
 * 5. Undo
 */
@Composable
fun TonalNotesKeyboardToolbar(
    hasReminder: Boolean,
    hasDate: Boolean,
    assigneeKind: TonalAssigneeKind,
    canAssignPartner: Boolean,
    partnerName: String?,
    isSubItem: Boolean,
    canToggleIndent: Boolean,
    canUndo: Boolean,
    onReminderClick: () -> Unit,
    onDateClick: () -> Unit,
    onSelectAssignee: (TonalAssigneeKind) -> Unit,
    onToggleIndentClick: () -> Unit,
    onUndoClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tonalColors = LocalTonalNotesColors.current
    val hostView = LocalView.current
    var showAssignMenu by remember { mutableStateOf(false) }

    Surface(
        color = tonalColors.toolbarContainer,
        shadowElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .testTag("tonal_keyboard_toolbar"),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = tonalColors.toolbarBorder, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                // 1. Reminder
                IconButton(
                    onClick = {
                        JustUsHaptics.lightTap(hostView)
                        onReminderClick()
                    },
                    modifier = Modifier.testTag("tonal_toolbar_reminder"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = stringResource(R.string.tonal_toolbar_cd_reminder),
                        tint = if (hasReminder) tonalColors.progressIndicator else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // 2. Date
                IconButton(
                    onClick = {
                        JustUsHaptics.lightTap(hostView)
                        onDateClick()
                    },
                    modifier = Modifier.testTag("tonal_toolbar_date"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarToday,
                        contentDescription = stringResource(R.string.tonal_toolbar_cd_date),
                        tint = if (hasDate) tonalColors.progressIndicator else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // 3. Assign to person (with live tonal color dot indicator)
                Box {
                    IconButton(
                        onClick = {
                            JustUsHaptics.lightTap(hostView)
                            showAssignMenu = true
                        },
                        modifier = Modifier.testTag("tonal_toolbar_assign"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.PersonOutline,
                                contentDescription = stringResource(R.string.tonal_toolbar_cd_assign),
                                tint = when (assigneeKind) {
                                    TonalAssigneeKind.YOU -> tonalColors.youDot
                                    TonalAssigneeKind.PARTNER -> tonalColors.partnerDot
                                    TonalAssigneeKind.BOTH -> tonalColors.progressIndicator
                                    TonalAssigneeKind.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            if (assigneeKind != TonalAssigneeKind.NONE) {
                                val badgeColor = when (assigneeKind) {
                                    TonalAssigneeKind.YOU -> tonalColors.youDot
                                    TonalAssigneeKind.PARTNER -> tonalColors.partnerDot
                                    TonalAssigneeKind.BOTH -> tonalColors.partnerDot
                                    TonalAssigneeKind.NONE -> MaterialTheme.colorScheme.outline
                                }
                                Canvas(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .align(Alignment.TopEnd)
                                        .offset(x = 2.dp, y = (-1).dp),
                                ) {
                                    drawCircle(color = badgeColor)
                                }
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = showAssignMenu,
                        onDismissRequest = { showAssignMenu = false },
                        modifier = Modifier.testTag("tonal_assign_menu"),
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.tonal_filter_you)) },
                            leadingIcon = {
                                Canvas(modifier = Modifier.size(10.dp)) {
                                    drawCircle(color = tonalColors.youDot)
                                }
                            },
                            trailingIcon = if (assigneeKind == TonalAssigneeKind.YOU) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else {
                                null
                            },
                            onClick = {
                                showAssignMenu = false
                                onSelectAssignee(TonalAssigneeKind.YOU)
                            },
                            modifier = Modifier.testTag("tonal_assign_option_you"),
                        )
                        if (canAssignPartner) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        partnerName?.takeIf { it.isNotBlank() }
                                            ?: stringResource(R.string.tonal_filter_partner),
                                    )
                                },
                                leadingIcon = {
                                    Canvas(modifier = Modifier.size(10.dp)) {
                                        drawCircle(color = tonalColors.partnerDot)
                                    }
                                },
                                trailingIcon = if (assigneeKind == TonalAssigneeKind.PARTNER) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                } else {
                                    null
                                },
                                onClick = {
                                    showAssignMenu = false
                                    onSelectAssignee(TonalAssigneeKind.PARTNER)
                                },
                                modifier = Modifier.testTag("tonal_assign_option_partner"),
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.item_assignee_both)) },
                                leadingIcon = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Canvas(modifier = Modifier.size(8.dp)) {
                                            drawCircle(color = tonalColors.youDot)
                                        }
                                        Canvas(modifier = Modifier.size(8.dp)) {
                                            drawCircle(color = tonalColors.partnerDot)
                                        }
                                    }
                                },
                                trailingIcon = if (assigneeKind == TonalAssigneeKind.BOTH) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                } else {
                                    null
                                },
                                onClick = {
                                    showAssignMenu = false
                                    onSelectAssignee(TonalAssigneeKind.BOTH)
                                },
                                modifier = Modifier.testTag("tonal_assign_option_both"),
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.tonal_assign_none)) },
                            trailingIcon = if (assigneeKind == TonalAssigneeKind.NONE) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else {
                                null
                            },
                            onClick = {
                                showAssignMenu = false
                                onSelectAssignee(TonalAssigneeKind.NONE)
                            },
                            modifier = Modifier.testTag("tonal_assign_option_none"),
                        )
                    }
                }

                // 4. Indent / Outdent
                IconButton(
                    onClick = {
                        JustUsHaptics.lightTap(hostView)
                        onToggleIndentClick()
                    },
                    enabled = canToggleIndent,
                    modifier = Modifier.testTag("tonal_toolbar_indent"),
                ) {
                    Icon(
                        imageVector = if (isSubItem) {
                            Icons.AutoMirrored.Rounded.FormatIndentDecrease
                        } else {
                            Icons.AutoMirrored.Rounded.FormatIndentIncrease
                        },
                        contentDescription = stringResource(
                            if (isSubItem) R.string.tonal_toolbar_cd_outdent else R.string.tonal_toolbar_cd_indent,
                        ),
                        tint = if (canToggleIndent) {
                            if (isSubItem) tonalColors.progressIndicator else MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        },
                    )
                }

                // 5. Undo
                IconButton(
                    onClick = {
                        JustUsHaptics.lightTap(hostView)
                        onUndoClick()
                    },
                    enabled = canUndo,
                    modifier = Modifier.testTag("tonal_toolbar_undo"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = stringResource(R.string.tonal_toolbar_cd_undo),
                        tint = if (canUndo) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        },
                    )
                }
            }
        }
    }
}

/**
 * Material 3 DatePickerDialog for assigning or clearing a focused item's date.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TonalDatePickerDialog(
    initialMillis: Long?,
    onConfirm: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { onConfirm(datePickerState.selectedDateMillis) },
                modifier = Modifier.testTag("tonal_date_picker_confirm"),
            ) {
                Text(stringResource(R.string.tonal_date_apply))
            }
        },
        dismissButton = {
            Row {
                if (initialMillis != null) {
                    TextButton(
                        onClick = { onConfirm(null) },
                        modifier = Modifier.testTag("tonal_date_picker_clear"),
                    ) {
                        Text(stringResource(R.string.tonal_date_clear))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.settings_cancel))
                }
            }
        },
    ) {
        DatePicker(state = datePickerState)
    }
}

/**
 * Sort options dialog opened from the Tonal Notes overflow menu.
 */
@Composable
fun TonalSortDialog(
    selectedSort: TonalNotesSort,
    onSelect: (TonalNotesSort) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(stringResource(R.string.tonal_sort_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TonalNotesSort.entries.forEach { option ->
                    val selected = option == selectedSort
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.RadioButton) {
                                onSelect(option)
                                onDismiss()
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("tonal_sort_option_${option.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = null,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(option.labelRes),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}
