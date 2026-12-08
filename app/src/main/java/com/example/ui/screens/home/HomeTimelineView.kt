package com.example.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.motion.LocalReduceMotion
import com.example.core.ui.JustUsEmptyState
import com.example.core.ui.JustUsHaptics
import com.example.data.model.ListItem
import com.example.data.model.PartnerInvite
import com.example.data.model.PartnerSummary
import com.example.data.model.UserProfile
import com.example.ui.components.PartnerAvatar
import com.example.ui.session.SessionActionState
import com.example.ui.session.SessionData
import com.example.ui.theme.LocalPartnerColors
import com.example.ui.theme.rememberHarmonizedListColors
import java.text.DateFormat
import java.util.Date

/**
 * View Mode D: Timeline / Agenda view — items from all visible lists grouped by date:
 * Overdue, Today, Tomorrow, This week, Later, No date.
 * Each row displays the list color dot, interactive checkbox, item title, time/date, and user tag.
 */
@Composable
internal fun HomeTimelineView(
    sections: List<TimelineSection>,
    listState: LazyListState,
    sessionData: SessionData,
    actionState: SessionActionState,
    firstName: String,
    showPartnerSection: Boolean,
    onOpenInviteSheet: () -> Unit,
    onAcceptInvite: (PartnerInvite) -> Unit,
    onDeclineInvite: (PartnerInvite) -> Unit,
    onCancelOutgoingInvite: (PartnerInvite) -> Unit,
    onToggleItemDone: (String, ListItem) -> Unit,
    onOpenListDetail: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentUser = sessionData.profile
    val partner = sessionData.couple?.otherPartner(currentUser.uid)
    val reduceMotion = LocalReduceMotion.current

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
            .testTag("home_timeline_view"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showPartnerSection) {
            item(key = "timeline_partner_section", contentType = "partner_section") {
                HomePartnerStatusSection(
                    sessionData = sessionData,
                    actionState = actionState,
                    firstName = firstName,
                    onOpenInviteSheet = onOpenInviteSheet,
                    onAcceptInvite = onAcceptInvite,
                    onDeclineInvite = onDeclineInvite,
                    onCancelOutgoingInvite = onCancelOutgoingInvite,
                )
            }
        }

        if (sections.isEmpty()) {
            item(key = "timeline_empty_state", contentType = "empty_state") {
                JustUsEmptyState(
                    title = stringResource(R.string.timeline_empty_title),
                    subtitle = stringResource(R.string.timeline_empty_subtitle),
                    customVisual = {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_items),
                            contentDescription = stringResource(R.string.cd_empty_items_art),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth(0.70f)
                                .height(152.dp)
                                .clip(MaterialTheme.shapes.extraLarge),
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_timeline_empty"),
                )
            }
        } else {
            sections.forEach { section ->
                item(key = "timeline_header_${section.bucket.name}", contentType = "bucket_header") {
                    TimelineBucketHeader(
                        bucket = section.bucket,
                        count = section.entries.size,
                    )
                }
                items(
                    items = section.entries,
                    key = { "timeline_${it.list.id}_${it.item.id}" },
                    contentType = { "timeline_item" },
                ) { entry ->
                    val canEdit = entry.list.canEditItemsForUser(currentUser.uid, sessionData.couple)
                    TimelineItemRow(
                        entry = entry,
                        currentUser = currentUser,
                        partner = partner,
                        canEdit = canEdit,
                        onToggleDone = { if (canEdit) onToggleItemDone(entry.list.id, entry.item) },
                        onClick = { onOpenListDetail(entry.list.id) },
                        modifier = if (reduceMotion) Modifier else Modifier.animateItem(),
                    )
                }
            }
        }

        item(key = "timeline_bottom_spacer", contentType = "bottom_spacer") {
            Spacer(modifier = Modifier.height(88.dp))
        }
    }
}

@Composable
private fun TimelineBucketHeader(
    bucket: TimelineBucket,
    count: Int,
) {
    val (containerColor, contentColor) = when (bucket) {
        TimelineBucket.OVERDUE -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        TimelineBucket.TODAY -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        TimelineBucket.TOMORROW -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        TimelineBucket.THIS_WEEK -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        TimelineBucket.LATER, TimelineBucket.NO_DATE ->
            MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
        ) {
            Text(
                text = stringResource(bucket.labelRes),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimelineItemRow(
    entry: TimelineItemEntry,
    currentUser: UserProfile,
    partner: PartnerSummary?,
    canEdit: Boolean,
    onToggleDone: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val list = entry.list
    val item = entry.item
    val tokens = rememberHarmonizedListColors(list.colorHex)
    val toggleCd = stringResource(R.string.cd_item_checkbox)

    val formattedTime = remember(entry.dueMillis, item.hasDueTime, entry.bucket) {
        formatTimelineDueLabel(
            dueMillis = entry.dueMillis,
            hasDueTime = item.hasDueTime,
            bucket = entry.bucket,
        )
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (entry.bucket == TimelineBucket.OVERDUE && !item.isDone) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            },
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("timeline_item_${item.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // List color dot
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(tokens.accent),
            )

            Spacer(modifier = Modifier.width(10.dp))

            // Interactive checkbox with full 48dp accessible hit target + light haptic
            val view = LocalView.current
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(enabled = canEdit, role = Role.Checkbox) {
                        JustUsHaptics.lightTap(view)
                        onToggleDone()
                    }
                    .semantics { contentDescription = toggleCd },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (item.isDone) tokens.accent else Color.Transparent)
                        .border(
                            width = 1.8.dp,
                            color = if (item.isDone) tokens.accent else MaterialTheme.colorScheme.outline,
                            shape = CircleShape,
                        ),
                ) {
                    if (item.isDone) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = tokens.onAccent,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (item.isDone) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Parent list badge
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${list.icon.ifBlank { "📝" }} ${list.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (list.isPrivate) {
                            Spacer(modifier = Modifier.width(3.dp))
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = stringResource(R.string.cd_private_list),
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }

                    // Time / date badge
                    if (formattedTime != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = if (entry.bucket == TimelineBucket.OVERDUE && !item.isDone) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = formattedTime,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (entry.bucket == TimelineBucket.OVERDUE && !item.isDone) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Compact user tag pill
            TimelineAssigneeChip(
                assignedToUids = item.assignedToUids,
                currentUser = currentUser,
                partner = partner,
                extraMembers = list.resolvedExtraMembers(),
            )
        }
    }
}

@Composable
private fun TimelineAssigneeChip(
    assignedToUids: List<String>,
    currentUser: UserProfile,
    partner: PartnerSummary?,
    extraMembers: List<com.example.data.model.ExtraMemberSummary> = emptyList(),
) {
    val partnerColors = LocalPartnerColors.current
    val hasMe = currentUser.uid in assignedToUids
    val hasPartner = partner != null && partner.uid in assignedToUids
    val assignedExtra = extraMembers.firstOrNull { it.uid in assignedToUids }

    when {
        assignedExtra != null && !hasMe && !hasPartner -> {
            val extraColorId = assignedExtra.resolvedColorId()
            val swatch = partnerColors[extraColorId]
            Surface(
                shape = CircleShape,
                color = swatch.container,
            ) {
                Row(
                    modifier = Modifier.padding(start = 3.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PartnerAvatar(
                        name = assignedExtra.firstName,
                        photoUrl = assignedExtra.photoUrl,
                        colorId = extraColorId,
                        size = 18.dp,
                        borderWidth = 1.dp,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = assignedExtra.firstName,
                        style = MaterialTheme.typography.labelSmall,
                        color = swatch.onContainer,
                        maxLines = 1,
                    )
                }
            }
        }
        hasMe && hasPartner && partner != null -> {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    PartnerAvatar(
                        name = currentUser.firstName,
                        photoUrl = currentUser.photoUrl,
                        colorId = currentUser.resolvedColorId(),
                        size = 18.dp,
                        borderWidth = 1.dp,
                    )
                    PartnerAvatar(
                        name = partner.firstName,
                        photoUrl = partner.photoUrl,
                        colorId = partner.colorId,
                        size = 18.dp,
                        borderWidth = 1.dp,
                    )
                }
            }
        }
        hasPartner && partner != null -> {
            val swatch = partnerColors[partner.colorId]
            Surface(
                shape = CircleShape,
                color = swatch.container,
            ) {
                Row(
                    modifier = Modifier.padding(start = 3.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PartnerAvatar(
                        name = partner.firstName,
                        photoUrl = partner.photoUrl,
                        colorId = partner.colorId,
                        size = 18.dp,
                        borderWidth = 1.dp,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = partner.firstName,
                        style = MaterialTheme.typography.labelSmall,
                        color = swatch.onContainer,
                        maxLines = 1,
                    )
                }
            }
        }
        else -> {
            val myColor = currentUser.resolvedColorId()
            val swatch = partnerColors[myColor]
            val myLabel = stringResource(R.string.item_assignee_me)
            Surface(
                shape = CircleShape,
                color = swatch.container,
            ) {
                Row(
                    modifier = Modifier.padding(start = 3.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PartnerAvatar(
                        name = currentUser.firstName.ifBlank { myLabel },
                        photoUrl = currentUser.photoUrl,
                        colorId = myColor,
                        size = 18.dp,
                        borderWidth = 1.dp,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = myLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = swatch.onContainer,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun formatTimelineDueLabel(
    dueMillis: Long?,
    hasDueTime: Boolean,
    bucket: TimelineBucket,
): String? {
    if (dueMillis == null) return null
    val date = Date(dueMillis)
    val timeFormat = DateFormat.getTimeInstance(DateFormat.SHORT)
    val dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM)
    return when {
        (bucket == TimelineBucket.TODAY || bucket == TimelineBucket.TOMORROW) && hasDueTime ->
            timeFormat.format(date)
        bucket == TimelineBucket.TODAY || bucket == TimelineBucket.TOMORROW -> null
        hasDueTime -> "${dateFormat.format(date)} · ${timeFormat.format(date)}"
        else -> dateFormat.format(date)
    }
}
