package com.example.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ScheduleSend
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ReminderDeliveryReceipt
import com.example.data.model.ReminderReceiptKind

/**
 * Compact Material 3 status pill shown on reminders targeting another partner/collaborator:
 * - "Seen by {name}" (double check, primary container)
 * - "Delivered to {name}" (single check, secondary container)
 * - "Scheduled for {name}" (schedule send, surfaceContainerHighest)
 */
@Composable
fun ReminderReceiptBadge(
    receipt: ReminderDeliveryReceipt,
    modifier: Modifier = Modifier,
) {
    val (containerColor, contentColor, icon, label) = when (receipt.kind) {
        ReminderReceiptKind.SEEN -> Quadruple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Rounded.DoneAll,
            stringResource(R.string.reminder_status_seen_by, receipt.namesLabel),
        )
        ReminderReceiptKind.DELIVERED -> Quadruple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Rounded.Done,
            stringResource(R.string.reminder_status_delivered_to, receipt.namesLabel),
        )
        ReminderReceiptKind.SCHEDULED_FOR_OTHERS -> Quadruple(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Rounded.ScheduleSend,
            stringResource(R.string.reminder_status_scheduled_for, receipt.namesLabel),
        )
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        modifier = modifier.testTag("reminder_receipt_badge_${receipt.kind.name.lowercase()}"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)
