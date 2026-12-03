package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ListMemberOption
import com.example.ui.theme.LocalPartnerColors

/**
 * Reusable Material 3 card for "Notify on activity" on both lists (ListEditorSheet)
 * and individual items (ItemEditorSheet). Lets the user select which list members get
 * notified when items are added, edited, completed, or reassigned.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActivityNotifySection(
    isListLevel: Boolean,
    isPrivateList: Boolean,
    enabled: Boolean,
    selectedUids: List<String>,
    memberOptions: List<ListMemberOption>,
    onEnabledChange: (Boolean) -> Unit,
    onSelectedUidsChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val partnerPalette = LocalPartnerColors.current
    val otherMembers = memberOptions.filterNot { it.isMe }
    val canEnable = !isPrivateList && memberOptions.size > 1

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = if (enabled && canEnable) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = modifier
            .fillMaxWidth()
            .testTag(if (isListLevel) "list_notify_activity_section" else "item_notify_activity_section"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (enabled && canEnable) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = if (enabled && canEnable) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.notify_activity_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(
                            when {
                                isPrivateList -> R.string.notify_activity_private_hint
                                isListLevel -> R.string.notify_activity_list_subtitle
                                else -> R.string.notify_activity_item_subtitle
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = enabled && canEnable,
                    enabled = canEnable,
                    onCheckedChange = { wantEnabled ->
                        onEnabledChange(wantEnabled)
                        if (wantEnabled && selectedUids.isEmpty()) {
                            val defaults = otherMembers.map { it.uid }.ifEmpty { memberOptions.map { it.uid } }
                            onSelectedUidsChange(defaults)
                        }
                    },
                    modifier = Modifier.testTag(
                        if (isListLevel) "list_notify_activity_switch" else "item_notify_activity_switch",
                    ),
                )
            }

            AnimatedVisibility(
                visible = enabled && canEnable,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.notify_activity_who_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        memberOptions.forEach { member ->
                            val isSelected = member.uid in selectedUids
                            val swatch = partnerPalette[member.colorId]
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    val next = if (isSelected) {
                                        selectedUids - member.uid
                                    } else {
                                        (selectedUids + member.uid).distinct()
                                    }
                                    onSelectedUidsChange(next)
                                },
                                label = {
                                    Text(
                                        text = if (member.isMe) {
                                            stringResource(R.string.item_assignee_me)
                                        } else {
                                            member.firstName.ifBlank { member.displayName }
                                        },
                                    )
                                },
                                leadingIcon = {
                                    PartnerAvatar(
                                        name = member.firstName.ifBlank { member.displayName },
                                        photoUrl = member.photoUrl,
                                        colorId = member.colorId,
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
                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }
    }
}
