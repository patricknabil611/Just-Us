package com.example.ui.screens.importing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.SharedList
import com.example.ui.theme.LocalPartnerColors
import com.example.ui.theme.PartnerColorId
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportDatePickerModal(
    initialMillis: Long?,
    onConfirm: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialUtcMillis = remember(initialMillis) {
        val localCal = Calendar.getInstance().apply {
            if (initialMillis != null) timeInMillis = initialMillis
        }
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                localCal.get(Calendar.YEAR),
                localCal.get(Calendar.MONTH),
                localCal.get(Calendar.DAY_OF_MONTH),
            )
        }.timeInMillis
    }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val selectedUtc = datePickerState.selectedDateMillis
                    if (selectedUtc != null) {
                        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                            timeInMillis = selectedUtc
                        }
                        val localCal = Calendar.getInstance().apply {
                            set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                            set(Calendar.HOUR_OF_DAY, 9)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        onConfirm(localCal.timeInMillis)
                    } else {
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("import_date_picker_confirm"),
            ) {
                Text(text = stringResource(R.string.dialog_ok))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (initialMillis != null) {
                    TextButton(
                        onClick = { onConfirm(null) },
                        modifier = Modifier.testTag("import_date_picker_clear"),
                    ) {
                        Text(text = stringResource(R.string.import_review_clear_date))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        },
    ) {
        DatePicker(state = datePickerState)
    }
}

@Composable
internal fun ImportAddItemDialog(
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(text = stringResource(R.string.import_review_add_item_dialog_title)) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(200) },
                label = { Text(text = stringResource(R.string.import_review_add_item_field_label)) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_add_item_input"),
            )
        },
        confirmButton = {
            Button(
                onClick = { onAdd(title.trim()) },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("import_add_item_confirm"),
            ) {
                Text(text = stringResource(R.string.import_review_action_add_item))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
internal fun ImportSplitItemDialog(
    initialText: String,
    onSplit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(initialText) { mutableStateOf(initialText) }
    val nonEmptyLineCount = remember(text) {
        text.replace("\r\n", "\n")
            .split('\n')
            .count { it.trim().isNotEmpty() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(text = stringResource(R.string.import_review_split_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.import_review_split_dialog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(800) },
                    minLines = 3,
                    maxLines = 8,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_split_item_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSplit(text) },
                enabled = nonEmptyLineCount >= 2,
                modifier = Modifier.testTag("import_split_item_confirm"),
            ) {
                Text(text = stringResource(R.string.import_review_split_confirm, nonEmptyLineCount.coerceAtLeast(2)))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
internal fun ImportBulkTagDialog(
    selectedCount: Int,
    myName: String,
    myColorId: PartnerColorId,
    partnerName: String?,
    partnerColorId: PartnerColorId?,
    allowPartnerOptions: Boolean,
    onSelectTag: (ImportUserTag) -> Unit,
    onDismiss: () -> Unit,
) {
    val partnerColors = LocalPartnerColors.current
    val mySwatch = partnerColors[myColorId]
    val partnerSwatch = partnerColorId?.let { partnerColors[it] }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(text = stringResource(R.string.import_review_bulk_tag_dialog_title, selectedCount)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TagOptionRow(
                    label = stringResource(R.string.import_review_tag_me, myName),
                    dotColor = mySwatch.accent,
                    onClick = { onSelectTag(ImportUserTag.ME) },
                    modifier = Modifier.testTag("import_bulk_tag_me"),
                )
                if (allowPartnerOptions && !partnerName.isNullOrBlank()) {
                    TagOptionRow(
                        label = partnerName,
                        dotColor = partnerSwatch?.accent ?: MaterialTheme.colorScheme.secondary,
                        onClick = { onSelectTag(ImportUserTag.PARTNER) },
                        modifier = Modifier.testTag("import_bulk_tag_partner"),
                    )
                    TagOptionRow(
                        label = stringResource(R.string.import_review_tag_both),
                        dotColor = MaterialTheme.colorScheme.tertiary,
                        onClick = { onSelectTag(ImportUserTag.BOTH) },
                        modifier = Modifier.testTag("import_bulk_tag_both"),
                    )
                }
                TagOptionRow(
                    label = stringResource(R.string.import_review_tag_none),
                    dotColor = MaterialTheme.colorScheme.outline,
                    onClick = { onSelectTag(ImportUserTag.NONE) },
                    modifier = Modifier.testTag("import_bulk_tag_none"),
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun TagOptionRow(
    label: String,
    dotColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = dotColor,
                modifier = Modifier.size(14.dp),
            ) {}
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
internal fun ImportTargetListPickerDialog(
    lists: List<SharedList>,
    selectedListId: String?,
    itemCountsByListId: Map<String, Int>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(text = stringResource(R.string.import_review_pick_existing_list_title)) },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items = lists, key = { it.id }) { list ->
                    val isSelected = list.id == selectedListId
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .clickable { onSelect(list.id) }
                            .testTag("import_target_list_option_${list.id}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = list.icon.ifBlank { "📝" },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = list.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (list.isPrivate) {
                                        Icon(
                                            imageVector = Icons.Outlined.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(
                                        R.string.import_preview_item_count,
                                        itemCountsByListId[list.id] ?: 0,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
internal fun ImportDiscardChangesDialog(
    onDiscard: () -> Unit,
    onKeepEditing: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(text = stringResource(R.string.import_review_discard_title)) },
        text = { Text(text = stringResource(R.string.import_review_discard_body)) },
        confirmButton = {
            Button(
                onClick = onDiscard,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier.testTag("import_discard_confirm_button"),
            ) {
                Text(text = stringResource(R.string.import_review_discard_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onKeepEditing,
                modifier = Modifier.testTag("import_discard_keep_button"),
            ) {
                Text(text = stringResource(R.string.import_review_discard_keep))
            }
        },
    )
}
