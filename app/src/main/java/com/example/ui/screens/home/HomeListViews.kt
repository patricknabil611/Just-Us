package com.example.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.ui.JustUsHaptics
import com.example.data.model.ListItem
import com.example.data.model.SharedList
import com.example.ui.components.localizedCategoryLabel
import com.example.ui.theme.rememberHarmonizedListColors

/**
 * View Mode A: List view — compact row with a vertical color stripe, title, category chip,
 * progress counter (e.g. 3/8), and lock icon for private lists.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeListRowCard(
    summary: HomeListSummary,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    canManageList: Boolean = true,
    isViewer: Boolean = false,
    pendingRequestCount: Int = 0,
    onPendingChipClick: () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val list = summary.list
    val tokens = rememberHarmonizedListColors(list.colorHex)
    val haptics = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    val borderStroke = if (isSelected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, tokens.accent.copy(alpha = 0.20f))
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f) else tokens.cardSurface,
        border = borderStroke,
        tonalElevation = if (isSelected) 3.dp else 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = if (canManageList) {
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    }
                } else {
                    null
                },
            )
            .testTag("list_row_card_${list.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Vertical harmonized color stripe on start edge
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .background(tokens.accent),
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Surface(
                        shape = CircleShape,
                        color = tokens.container,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = list.icon.ifBlank { "📝" }, fontSize = 19.sp)
                        }
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(22.dp)
                                .align(Alignment.BottomEnd)
                                .background(MaterialTheme.colorScheme.surface, CircleShape),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = list.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (list.isPrivate) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = stringResource(R.string.cd_private_list),
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        if (list.pinned) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = stringResource(R.string.cd_pinned_list),
                                tint = tokens.accent,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = tokens.container,
                        ) {
                            Text(
                                text = localizedCategoryLabel(list.category),
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.onContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        if (isViewer) {
                            ViewOnlyRolePill()
                        } else if (!canManageList) {
                            CollaboratorRolePill()
                        } else if (list.extraMemberUids.isNotEmpty()) {
                            ExtraMembersCountPill(count = list.extraMemberUids.size)
                        }
                    }

                    if (pendingRequestCount > 0 && canManageList) {
                        PendingRequestsStatusChip(
                            count = pendingRequestCount,
                            onClick = onPendingChipClick,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Compact progress pill (e.g., 3/8)
                Surface(
                    shape = CircleShape,
                    color = tokens.container,
                ) {
                    Text(
                        text = stringResource(
                            R.string.home_progress_count,
                            summary.doneCount,
                            summary.totalCount,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.onContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                if (!isSelectionMode && (canManageList || !list.isPrivate)) {
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("list_card_menu_${list.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ListOverflowMenu(
                            list = list,
                            expanded = menuExpanded,
                            canManageList = canManageList,
                            onDismiss = { menuExpanded = false },
                            onShare = onShare,
                            onEdit = onEdit,
                            onTogglePin = onTogglePin,
                            onDuplicate = onDuplicate,
                            onToggleArchive = onToggleArchive,
                            onDelete = onDelete,
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(6.dp))
                }
            }
        }
    }
}

/**
 * View Mode B: Grid view — 2-column cards using the harmonized list color as a tonal container,
 * emoji, title, and circular progress ring.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeGridCard(
    summary: HomeListSummary,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    canManageList: Boolean = true,
    isViewer: Boolean = false,
    pendingRequestCount: Int = 0,
    onPendingChipClick: () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val list = summary.list
    val tokens = rememberHarmonizedListColors(list.colorHex)
    val haptics = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    val borderStroke = if (isSelected) {
        BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, tokens.accent.copy(alpha = 0.28f))
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = tokens.container,
        border = borderStroke,
        tonalElevation = if (isSelected) 4.dp else 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .combinedClickable(
                onClick = onClick,
                onLongClick = if (canManageList) {
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    }
                } else {
                    null
                },
            )
            .testTag("list_grid_card_${list.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = CircleShape,
                    color = tokens.cardSurface,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = list.icon.ifBlank { "📝" }, fontSize = 22.sp)
                    }
                }

                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (list.isPrivate) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = stringResource(R.string.cd_private_list),
                                tint = tokens.onContainer.copy(alpha = 0.8f),
                                modifier = Modifier
                                    .padding(end = 2.dp)
                                    .size(15.dp),
                            )
                        }
                        if (list.pinned) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = stringResource(R.string.cd_pinned_list),
                                tint = tokens.accent,
                                modifier = Modifier
                                    .padding(end = 2.dp)
                                    .size(15.dp),
                            )
                        }
                        if (!isSelectionMode && (canManageList || !list.isPrivate)) {
                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier.testTag("list_grid_menu_${list.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = stringResource(R.string.cd_more_options),
                                        tint = tokens.onContainer,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                ListOverflowMenu(
                                    list = list,
                                    expanded = menuExpanded,
                                    canManageList = canManageList,
                                    onDismiss = { menuExpanded = false },
                                    onShare = onShare,
                                    onEdit = onEdit,
                                    onTogglePin = onTogglePin,
                                    onDuplicate = onDuplicate,
                                    onToggleArchive = onToggleArchive,
                                    onDelete = onDelete,
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = list.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = tokens.onContainer,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (pendingRequestCount > 0 && canManageList) {
                PendingRequestsStatusChip(
                    count = pendingRequestCount,
                    onClick = onPendingChipClick,
                )
            } else if (isViewer) {
                ViewOnlyRolePill()
            } else if (!canManageList) {
                CollaboratorRolePill()
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = tokens.cardSurface.copy(alpha = 0.78f),
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    Text(
                        text = localizedCategoryLabel(list.category),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.onContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                ListProgressRing(
                    progress = summary.progressFraction,
                    label = stringResource(
                        R.string.home_progress_count,
                        summary.doneCount,
                        summary.totalCount,
                    ),
                    accentColor = tokens.accent,
                    trackColor = tokens.onContainer.copy(alpha = 0.16f),
                    textColor = tokens.onContainer,
                )
            }
        }
    }
}

@Composable
private fun ListProgressRing(
    progress: Float,
    label: String,
    accentColor: Color,
    trackColor: Color,
    textColor: Color,
    size: Dp = 44.dp,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(size),
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = 4.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            if (progress > 0f) {
                drawArc(
                    color = accentColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
        )
    }
}

/**
 * View Mode C: Keep-style masonry card — staggered card previewing up to 5 items
 * with interactive checkboxes.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeKeepMasonryCard(
    summary: HomeListSummary,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    canManageList: Boolean = true,
    isViewer: Boolean = false,
    hidePrivatePreview: Boolean = false,
    pendingRequestCount: Int = 0,
    onPendingChipClick: () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleItemDone: (ListItem) -> Unit,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val list = summary.list
    val tokens = rememberHarmonizedListColors(list.colorHex)
    val haptics = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    val borderStroke = if (isSelected) {
        BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, tokens.accent.copy(alpha = 0.25f))
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = tokens.cardSurface,
        border = borderStroke,
        tonalElevation = if (isSelected) 3.dp else 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = if (canManageList) {
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick()
                    }
                } else {
                    null
                },
            )
            .testTag("list_keep_card_${list.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Card header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = list.icon.ifBlank { "📝" }, fontSize = 18.sp)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = list.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    if (list.isPrivate) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = stringResource(R.string.cd_private_list),
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier
                                .padding(start = 2.dp)
                                .size(14.dp),
                        )
                    }
                    if (list.pinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = stringResource(R.string.cd_pinned_list),
                            tint = tokens.accent,
                            modifier = Modifier
                                .padding(start = 2.dp)
                                .size(14.dp),
                        )
                    }
                    if (!isSelectionMode && (canManageList || !list.isPrivate)) {
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.testTag("list_keep_menu_${list.id}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.cd_more_options),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            ListOverflowMenu(
                                list = list,
                                expanded = menuExpanded,
                                canManageList = canManageList,
                                onDismiss = { menuExpanded = false },
                                onShare = onShare,
                                onEdit = onEdit,
                                onTogglePin = onTogglePin,
                                onDuplicate = onDuplicate,
                                onToggleArchive = onToggleArchive,
                                onDelete = onDelete,
                            )
                        }
                    }
                }
            }

            // Up to 5 preview items with interactive checkboxes (or locked badge when private auth is required)
            if (hidePrivatePreview) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("keep_private_hidden_preview_${list.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.home_keep_private_hidden_preview),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                if (summary.previewItems.isEmpty()) {
                    Text(
                        text = stringResource(R.string.home_keep_empty_preview),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        summary.previewItems.forEach { item ->
                            KeepPreviewItemRow(
                                item = item,
                                accentColor = tokens.accent,
                                onAccentColor = tokens.onAccent,
                                enabled = !isSelectionMode && !isViewer,
                                onToggle = { onToggleItemDone(item) },
                            )
                        }
                    }
                }

                if (summary.remainingPreviewCount > 0) {
                    Text(
                        text = stringResource(R.string.home_keep_more_items, summary.remainingPreviewCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accent,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            if (pendingRequestCount > 0 && canManageList) {
                PendingRequestsStatusChip(
                    count = pendingRequestCount,
                    onClick = onPendingChipClick,
                )
            } else if (isViewer) {
                ViewOnlyRolePill()
            } else if (!canManageList) {
                CollaboratorRolePill()
            }

            // Footer: category chip + count
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = tokens.container,
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    Text(
                        text = localizedCategoryLabel(list.category),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.onContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(
                        R.string.home_progress_count,
                        summary.doneCount,
                        summary.totalCount,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun PendingRequestsStatusChip(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = if (count == 1) {
        stringResource(R.string.list_people_pending_single)
    } else {
        stringResource(R.string.list_people_pending_plural, count)
    }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("pending_request_status_chip"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.HourglassTop,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(13.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun CollaboratorRolePill(modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.testTag("collaborator_role_pill"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Group,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.list_collaborator_badge),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun ViewOnlyRolePill(modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier.testTag("view_only_role_pill"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Visibility,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.list_viewer_badge),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ExtraMembersCountPill(count: Int) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Group,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = stringResource(R.string.list_extra_members_count, count),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun KeepPreviewItemRow(
    item: ListItem,
    accentColor: Color,
    onAccentColor: Color,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val toggleCd = stringResource(R.string.cd_item_checkbox)
    val view = LocalView.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Checkbox) {
                JustUsHaptics.lightTap(view)
                onToggle()
            }
            .semantics { contentDescription = toggleCd }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(18.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (item.isDone) accentColor else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    color = if (item.isDone) accentColor else MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(5.dp),
                ),
        ) {
            if (item.isDone) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = onAccentColor,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodySmall,
            color = if (item.isDone) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun ListOverflowMenu(
    list: SharedList,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onTogglePin: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit,
    canManageList: Boolean = true,
    onShare: () -> Unit = {},
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        if (!list.isPrivate) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.list_action_share)) },
                leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onShare()
                },
                modifier = Modifier.testTag("list_menu_share_${list.id}"),
            )
        } else {
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.share_private_disabled_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                enabled = false,
                onClick = {},
                modifier = Modifier.testTag("list_menu_private_share_notice_${list.id}"),
            )
        }

        if (canManageList) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.list_action_edit)) },
                leadingIcon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onEdit()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (list.pinned) R.string.list_action_unpin else R.string.list_action_pin,
                        ),
                    )
                },
                leadingIcon = { Icon(Icons.Outlined.PushPin, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onTogglePin()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.list_action_duplicate)) },
                leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onDuplicate()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (list.archived) R.string.list_action_unarchive else R.string.list_action_archive,
                        ),
                    )
                },
                leadingIcon = {
                    Icon(
                        if (list.archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                        contentDescription = null,
                    )
                },
                onClick = {
                    onDismiss()
                    onToggleArchive()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.list_action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = {
                    onDismiss()
                    onDelete()
                },
            )
        }
    }
}
