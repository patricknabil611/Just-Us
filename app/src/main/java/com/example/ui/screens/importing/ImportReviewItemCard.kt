package com.example.ui.screens.importing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.importing.ImportTextUtils
import com.example.ui.theme.LocalPartnerColors
import com.example.ui.theme.PartnerColorId
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImportReviewItemCard(
    item: ImportReviewItem,
    isDragging: Boolean,
    shadowElevation: Dp,
    dateFormatter: DateFormat,
    myName: String,
    myColorId: PartnerColorId,
    partnerName: String?,
    partnerColorId: PartnerColorId?,
    allowPartnerOptions: Boolean,
    enabled: Boolean,
    dragHandleModifier: Modifier,
    onToggleIncluded: () -> Unit,
    onTitleChange: (String) -> Unit,
    onOpenDatePicker: () -> Unit,
    onSelectTag: (ImportUserTag) -> Unit,
    onToggleDone: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val partnerColors = LocalPartnerColors.current
    val mySwatch = partnerColors[myColorId]
    val partnerSwatch = partnerColorId?.let { partnerColors[it] }
    var tagMenuExpanded by remember { mutableStateOf(false) }

    val containerColor = when {
        isDragging -> MaterialTheme.colorScheme.surfaceContainerHighest
        !item.isIncluded -> MaterialTheme.colorScheme.surfaceContainerLowest
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = when {
        isDragging -> MaterialTheme.colorScheme.primary
        item.isDuplicate -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
        item.isIncluded -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = containerColor,
        shadowElevation = shadowElevation,
        border = BorderStroke(if (isDragging) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("import_review_item_${item.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 8.dp, top = 8.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Top row: Drag handle + Include checkbox + Inline text editor + Delete button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .then(if (enabled) dragHandleModifier else Modifier)
                        .testTag("import_item_drag_${item.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = stringResource(R.string.cd_drag_to_reorder),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = if (enabled) 0.72f else 0.3f,
                        ),
                        modifier = Modifier.size(20.dp),
                    )
                }

                Checkbox(
                    checked = item.isIncluded,
                    onCheckedChange = { if (enabled) onToggleIncluded() },
                    enabled = enabled,
                    modifier = Modifier.testTag("import_item_include_${item.id}"),
                )

                val parentDir = LocalLayoutDirection.current
                val itemDir = when {
                    item.isRtl -> LayoutDirection.Rtl
                    ImportTextUtils.hasStrongLtrText(item.title) -> LayoutDirection.Ltr
                    else -> parentDir
                }
                CompositionLocalProvider(LocalLayoutDirection provides itemDir) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .alpha(if (item.isIncluded) 1f else 0.56f)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.42f))
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                    ) {
                        if (item.title.isEmpty()) {
                            Text(
                                text = stringResource(R.string.import_review_item_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            )
                        }
                        BasicTextField(
                            value = item.title,
                            onValueChange = { if (enabled) onTitleChange(it) },
                            enabled = enabled,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = if (item.isDone) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                textDecoration = if (item.isDone) {
                                    TextDecoration.LineThrough
                                } else {
                                    TextDecoration.None
                                },
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_item_text_${item.id}"),
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    enabled = enabled,
                    modifier = Modifier.testTag("import_item_delete_${item.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.import_review_delete_item_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Bottom metadata & action chips row (indented cleanly under text field)
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 48.dp, end = 8.dp)
                    .alpha(if (item.isIncluded) 1f else 0.72f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Duplicate badge (if item matches an item already in the target list)
                if (item.isDuplicate) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.testTag("import_item_duplicate_badge_${item.id}"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = stringResource(R.string.import_review_duplicate_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }

                // Date picker pill
                val formattedDate = remember(item.dueDateMillis, dateFormatter) {
                    item.dueDateMillis?.let { dateFormatter.format(Date(it)) }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (formattedDate != null) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(enabled = enabled, role = Role.Button, onClick = onOpenDatePicker)
                        .testTag("import_item_date_${item.id}"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarToday,
                            contentDescription = null,
                            tint = if (formattedDate != null) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = formattedDate ?: stringResource(R.string.import_review_date_chip),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (formattedDate != null) FontWeight.Medium else FontWeight.Normal,
                            color = if (formattedDate != null) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }

                // User tag pill (Me / Partner / Both / None) with inline dropdown
                Box {
                    val (tagLabel, tagContainer, tagOnContainer, tagDot) = resolveTagAppearance(
                        tag = item.userTag,
                        myName = myName,
                        partnerName = partnerName,
                        allowPartnerOptions = allowPartnerOptions,
                        myContainer = mySwatch.container,
                        myOnContainer = mySwatch.onContainer,
                        myAccent = mySwatch.accent,
                        partnerContainer = partnerSwatch?.container,
                        partnerOnContainer = partnerSwatch?.onContainer,
                        partnerAccent = partnerSwatch?.accent,
                    )

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = tagContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(enabled = enabled, role = Role.Button) {
                                tagMenuExpanded = true
                            }
                            .testTag("import_item_tag_${item.id}"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            if (tagDot != null) {
                                Surface(
                                    shape = CircleShape,
                                    color = tagDot,
                                    modifier = Modifier.size(8.dp),
                                ) {}
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.PersonOutline,
                                    contentDescription = null,
                                    tint = tagOnContainer,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                text = tagLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (item.userTag != ImportUserTag.NONE) FontWeight.Medium else FontWeight.Normal,
                                color = tagOnContainer,
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = tagMenuExpanded,
                        onDismissRequest = { tagMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.import_review_tag_me, myName)) },
                            leadingIcon = {
                                Surface(
                                    shape = CircleShape,
                                    color = mySwatch.accent,
                                    modifier = Modifier.size(10.dp),
                                ) {}
                            },
                            onClick = {
                                tagMenuExpanded = false
                                onSelectTag(ImportUserTag.ME)
                            },
                        )
                        if (allowPartnerOptions && !partnerName.isNullOrBlank()) {
                            DropdownMenuItem(
                                text = { Text(partnerName) },
                                leadingIcon = {
                                    Surface(
                                        shape = CircleShape,
                                        color = partnerSwatch?.accent ?: MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(10.dp),
                                    ) {}
                                },
                                onClick = {
                                    tagMenuExpanded = false
                                    onSelectTag(ImportUserTag.PARTNER)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.import_review_tag_both)) },
                                leadingIcon = {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(10.dp),
                                    ) {}
                                },
                                onClick = {
                                    tagMenuExpanded = false
                                    onSelectTag(ImportUserTag.BOTH)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.import_review_tag_none)) },
                            onClick = {
                                tagMenuExpanded = false
                                onSelectTag(ImportUserTag.NONE)
                            },
                        )
                    }
                }

                // Done status toggle pill
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (item.isDone) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(enabled = enabled, role = Role.Checkbox, onClick = onToggleDone)
                        .testTag("import_item_done_${item.id}"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = if (item.isDone) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Outlined.RadioButtonUnchecked
                            },
                            contentDescription = null,
                            tint = if (item.isDone) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(
                                if (item.isDone) R.string.import_review_done_on else R.string.import_review_done_off,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (item.isDone) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (item.isDone) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

private data class TagPillAppearance(
    val label: String,
    val container: Color,
    val onContainer: Color,
    val dot: Color?,
)

@Composable
private fun resolveTagAppearance(
    tag: ImportUserTag,
    myName: String,
    partnerName: String?,
    allowPartnerOptions: Boolean,
    myContainer: Color,
    myOnContainer: Color,
    myAccent: Color,
    partnerContainer: Color?,
    partnerOnContainer: Color?,
    partnerAccent: Color?,
): TagPillAppearance {
    val effectiveTag = if (!allowPartnerOptions && (tag == ImportUserTag.PARTNER || tag == ImportUserTag.BOTH)) {
        ImportUserTag.ME
    } else {
        tag
    }
    return when (effectiveTag) {
        ImportUserTag.ME -> TagPillAppearance(
            label = stringResource(R.string.import_review_tag_me_short),
            container = myContainer,
            onContainer = myOnContainer,
            dot = myAccent,
        )
        ImportUserTag.PARTNER -> TagPillAppearance(
            label = partnerName ?: stringResource(R.string.import_review_tag_partner_short),
            container = partnerContainer ?: MaterialTheme.colorScheme.secondaryContainer,
            onContainer = partnerOnContainer ?: MaterialTheme.colorScheme.onSecondaryContainer,
            dot = partnerAccent ?: MaterialTheme.colorScheme.secondary,
        )
        ImportUserTag.BOTH -> TagPillAppearance(
            label = stringResource(R.string.import_review_tag_both),
            container = MaterialTheme.colorScheme.tertiaryContainer,
            onContainer = MaterialTheme.colorScheme.onTertiaryContainer,
            dot = MaterialTheme.colorScheme.tertiary,
        )
        ImportUserTag.NONE -> TagPillAppearance(
            label = stringResource(R.string.import_review_tag_none_short),
            container = MaterialTheme.colorScheme.surfaceContainerHigh,
            onContainer = MaterialTheme.colorScheme.onSurfaceVariant,
            dot = null,
        )
    }
}
