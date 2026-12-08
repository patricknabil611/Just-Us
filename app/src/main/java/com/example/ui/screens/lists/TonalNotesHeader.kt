package com.example.ui.screens.lists

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.core.ui.JustUsHaptics
import com.example.data.model.SharedList
import com.example.ui.theme.LocalTonalNotesColors

/**
 * Minimal Tonal Notes top app bar containing ONLY the back button and overflow menu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TonalNotesTopBar(
    currentList: SharedList?,
    hasCompletedItems: Boolean,
    canEditItems: Boolean,
    canManageList: Boolean,
    onBack: () -> Unit,
    onUncheckAll: () -> Unit,
    onRequestDeleteCompleted: () -> Unit,
    onOpenSortDialog: () -> Unit,
    onShareList: () -> Unit,
    onOpenListSettings: () -> Unit,
) {
    val tonalColors = LocalTonalNotesColors.current
    var showOverflowMenu by remember { mutableStateOf(false) }

    TopAppBar(
        title = {},
        navigationIcon = {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("list_detail_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                )
            }
        },
        actions = {
            if (currentList != null) {
                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.testTag("list_detail_more_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_options),
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        modifier = Modifier.testTag("tonal_overflow_menu"),
                    ) {
                        if (canEditItems) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tonal_menu_uncheck_all)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                    )
                                },
                                enabled = hasCompletedItems,
                                onClick = {
                                    showOverflowMenu = false
                                    onUncheckAll()
                                },
                                modifier = Modifier.testTag("tonal_menu_uncheck_all"),
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.tonal_menu_delete_completed),
                                        color = if (hasCompletedItems) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                        },
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteSweep,
                                        contentDescription = null,
                                        tint = if (hasCompletedItems) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                        },
                                    )
                                },
                                enabled = hasCompletedItems,
                                onClick = {
                                    showOverflowMenu = false
                                    onRequestDeleteCompleted()
                                },
                                modifier = Modifier.testTag("tonal_menu_delete_completed"),
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.tonal_menu_sort)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onOpenSortDialog()
                            },
                            modifier = Modifier.testTag("tonal_menu_sort"),
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (currentList.isPrivate) {
                                        stringResource(R.string.share_private_disabled_notice)
                                    } else {
                                        stringResource(R.string.tonal_menu_share_list)
                                    },
                                    color = if (currentList.isPrivate) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (currentList.isPrivate) Icons.Outlined.Lock else Icons.Outlined.Share,
                                    contentDescription = null,
                                )
                            },
                            enabled = !currentList.isPrivate,
                            onClick = {
                                showOverflowMenu = false
                                onShareList()
                            },
                            modifier = Modifier.testTag("tonal_menu_share_list"),
                        )
                        if (canManageList) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.cd_list_settings)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenListSettings()
                                },
                                modifier = Modifier.testTag("tonal_menu_list_settings"),
                            )
                        }
                    }
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = tonalColors.paperBackground,
            scrolledContainerColor = tonalColors.paperBackground,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = Modifier.testTag("list_detail_top_app_bar"),
    )
}

/**
 * Editorial Tonal Notes header:
 * - Large editable list title (30sp, Medium weight) edited in place
 * - Summary line ("7 items · 2 done") with animated progress ring (2/7)
 * - Instant filter chips row: All, You, Partner, Done
 */
@Composable
fun TonalNotesHeaderBlock(
    list: SharedList,
    totalCount: Int,
    doneCount: Int,
    activeFilter: TonalNotesFilter,
    showPartnerFilter: Boolean,
    canEditTitle: Boolean,
    isViewer: Boolean,
    onCommitTitle: (String) -> Unit,
    onSelectFilter: (TonalNotesFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tonalColors = LocalTonalNotesColors.current
    val focusManager = LocalFocusManager.current
    val hostView = LocalView.current

    var draftTitle by remember(list.id) { mutableStateOf(list.title) }
    var isTitleFocused by remember(list.id) { mutableStateOf(false) }

    LaunchedEffect(list.title, isTitleFocused) {
        if (!isTitleFocused && draftTitle != list.title) {
            draftTitle = list.title
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
    ) {
        if (list.isPrivate || isViewer) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 6.dp),
            ) {
                if (list.isPrivate) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = tonalColors.paperSurfaceElevated,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.list_private_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (isViewer) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.testTag("list_role_viewer_pill"),
                    ) {
                        Text(
                            text = stringResource(R.string.list_role_viewer_pill),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        // Large 30sp Medium inline-editable list title
        val titleStyle = MaterialTheme.typography.headlineLarge.copy(
            fontSize = 30.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        val titleCd = stringResource(R.string.tonal_cd_edit_list_title)

        if (canEditTitle) {
            BasicTextField(
                value = draftTitle,
                onValueChange = { next ->
                    draftTitle = next.replace("\n", " ").take(100)
                },
                textStyle = titleStyle,
                cursorBrush = SolidColor(tonalColors.progressIndicator),
                singleLine = false,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        val clean = draftTitle.trim()
                        if (clean.isNotEmpty()) {
                            onCommitTitle(clean)
                        } else {
                            draftTitle = list.title
                        }
                        focusManager.clearFocus()
                    },
                ),
                decorationBox = { innerTextField ->
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (draftTitle.isEmpty()) {
                            Text(
                                text = stringResource(R.string.tonal_list_title_placeholder),
                                style = titleStyle.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                ),
                            )
                        }
                        innerTextField()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { state ->
                        val wasFocused = isTitleFocused
                        isTitleFocused = state.isFocused
                        if (wasFocused && !state.isFocused) {
                            val clean = draftTitle.trim()
                            if (clean.isNotEmpty() && clean != list.title.trim()) {
                                onCommitTitle(clean)
                            } else if (clean.isEmpty()) {
                                draftTitle = list.title
                            }
                        }
                    }
                    .semantics { contentDescription = titleCd }
                    .testTag("list_detail_title"),
            )
        } else {
            Text(
                text = list.title,
                style = titleStyle,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("list_detail_title"),
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Summary line ("7 items · 2 done") + small progress ring (2/7) at the end
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.tonal_summary_line, totalCount, doneCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("tonal_summary_line"),
            )

            TonalProgressRing(
                doneCount = doneCount,
                totalCount = totalCount,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Instant filter chips: All, You, Partner, Done
        val chips = remember(showPartnerFilter) {
            if (showPartnerFilter) {
                listOf(
                    TonalNotesFilter.ALL,
                    TonalNotesFilter.YOU,
                    TonalNotesFilter.PARTNER,
                    TonalNotesFilter.DONE,
                )
            } else {
                listOf(
                    TonalNotesFilter.ALL,
                    TonalNotesFilter.YOU,
                    TonalNotesFilter.DONE,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("tonal_filter_chips_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            chips.forEach { filter ->
                val selected = activeFilter == filter
                val chipContainerColor = when {
                    !selected -> Color.Transparent
                    filter == TonalNotesFilter.YOU -> tonalColors.youRowTint
                    filter == TonalNotesFilter.PARTNER -> tonalColors.partnerRowTint
                    else -> tonalColors.paperSurfaceElevated
                }
                val chipLeadingDotColor = when (filter) {
                    TonalNotesFilter.YOU -> tonalColors.youDot
                    TonalNotesFilter.PARTNER -> tonalColors.partnerDot
                    else -> null
                }

                FilterChip(
                    selected = selected,
                    onClick = {
                        JustUsHaptics.lightTap(hostView)
                        onSelectFilter(filter)
                    },
                    label = {
                        Text(
                            text = stringResource(filter.labelRes),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    leadingIcon = if (chipLeadingDotColor != null) {
                        {
                            Canvas(modifier = Modifier.size(8.dp)) {
                                drawCircle(color = chipLeadingDotColor)
                            }
                        }
                    } else {
                        null
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color.Transparent,
                        selectedContainerColor = chipContainerColor,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = tonalColors.paperDivider,
                        selectedBorderColor = when (filter) {
                            TonalNotesFilter.YOU -> tonalColors.youDot.copy(alpha = 0.45f)
                            TonalNotesFilter.PARTNER -> tonalColors.partnerDot.copy(alpha = 0.45f)
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        },
                        borderWidth = 1.dp,
                        selectedBorderWidth = 1.dp,
                    ),
                    modifier = Modifier.testTag("tonal_filter_chip_${filter.name.lowercase()}"),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
    }
}

/**
 * Compact progress ring paired with its fractional label ("2/7") at the end of the summary row.
 */
@Composable
private fun TonalProgressRing(
    doneCount: Int,
    totalCount: Int,
    modifier: Modifier = Modifier,
) {
    val tonalColors = LocalTonalNotesColors.current
    val reduceMotion = LocalReduceMotion.current
    val targetProgress = if (totalCount > 0) (doneCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = JustUsMotion.fastTween(reduceMotion, durationMillis = 280),
        label = "tonal_progress_ring",
    )
    val ringCd = stringResource(R.string.tonal_cd_progress_ring, doneCount, totalCount)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .semantics(mergeDescendants = true) { contentDescription = ringCd }
            .testTag("tonal_progress_ring"),
    ) {
        Text(
            text = "$doneCount/$totalCount",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Canvas(modifier = Modifier.size(20.dp)) {
            val strokeWidth = 2.6.dp.toPx()
            drawArc(
                color = tonalColors.progressTrack,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
            if (animatedProgress > 0.005f) {
                drawArc(
                    color = tonalColors.progressIndicator,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
        }
    }
}
