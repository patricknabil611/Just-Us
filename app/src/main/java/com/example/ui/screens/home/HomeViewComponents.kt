package com.example.ui.screens.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.ViewStream
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ListCategory
import com.example.data.model.PartnerSummary
import com.example.data.preferences.HomeViewMode
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.localizedCategoryLabel
import com.example.ui.screens.lists.AssigneeFilter
import com.example.ui.screens.lists.ListScopeFilter
import com.example.ui.screens.lists.ListSortOption
import com.example.ui.screens.lists.ListsActionState
import com.example.ui.theme.LocalPartnerColors
import com.example.ui.theme.PartnerColorId
import com.example.ui.theme.rememberHarmonizedListColors

/**
 * Icon-only Material 3 segmented button for switching between Home's 4 view modes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeViewModeSegmentedButton(
    selectedMode: HomeViewMode,
    onSelectMode: (HomeViewMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = remember {
        listOf(
            Triple(HomeViewMode.LIST, Icons.Outlined.ViewStream, R.string.cd_view_mode_list),
            Triple(HomeViewMode.GRID, Icons.Rounded.GridView, R.string.cd_view_mode_grid),
            Triple(HomeViewMode.KEEP, Icons.Rounded.Dashboard, R.string.cd_view_mode_keep),
            Triple(HomeViewMode.TIMELINE, Icons.Rounded.CalendarMonth, R.string.cd_view_mode_timeline),
        )
    }

    SingleChoiceSegmentedButtonRow(
        modifier = modifier.testTag("home_view_mode_segmented_button"),
    ) {
        options.forEachIndexed { index, (mode, icon, cdRes) ->
            val selected = selectedMode == mode
            val cd = stringResource(cdRes)
            SegmentedButton(
                selected = selected,
                onClick = { onSelectMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = options.size,
                ),
                icon = {},
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier
                    .width(44.dp)
                    .height(40.dp)
                    .semantics { contentDescription = cd }
                    .testTag("home_view_mode_${mode.name.lowercase()}"),
                label = {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                    )
                },
            )
        }
    }
}

/**
 * Material 3 contextual top app bar displayed during long-press multi-select mode.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeContextualTopBar(
    selectedCount: Int,
    isArchiveView: Boolean,
    isWorking: Boolean,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onChangeCategory: () -> Unit,
    onArchiveSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        modifier = modifier.testTag("home_contextual_top_bar"),
        navigationIcon = {
            IconButton(
                onClick = onClearSelection,
                enabled = !isWorking,
                modifier = Modifier.testTag("selection_close_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_close_selection),
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.selection_count, selectedCount),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("selection_count_text"),
            )
        },
        actions = {
            IconButton(
                onClick = onSelectAll,
                enabled = !isWorking,
                modifier = Modifier.testTag("selection_select_all_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.SelectAll,
                    contentDescription = stringResource(R.string.selection_select_all),
                )
            }
            IconButton(
                onClick = onChangeCategory,
                enabled = !isWorking,
                modifier = Modifier.testTag("selection_category_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Category,
                    contentDescription = stringResource(R.string.selection_action_category),
                )
            }
            IconButton(
                onClick = onArchiveSelected,
                enabled = !isWorking,
                modifier = Modifier.testTag("selection_archive_button"),
            ) {
                Icon(
                    imageVector = if (isArchiveView) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                    contentDescription = stringResource(
                        if (isArchiveView) R.string.list_action_unarchive else R.string.selection_action_archive,
                    ),
                )
            }
            IconButton(
                onClick = onDeleteSelected,
                enabled = !isWorking,
                modifier = Modifier.testTag("selection_delete_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.selection_action_delete),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            titleContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            navigationIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            actionIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    )
}

/**
 * Compact Material 3 search bar trigger pill paired with the Sort menu button.
 */
@Composable
internal fun HomeSearchAndSortRow(
    searchQuery: String,
    sortOption: ListSortOption,
    firstName: String,
    userPhotoUrl: String?,
    userColorId: PartnerColorId,
    onOpenSearch: () -> Unit,
    onClearSearch: () -> Unit,
    onSelectSortOption: (ListSortOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 1.dp,
            modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onOpenSearch)
                .testTag("home_search_bar_trigger"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = stringResource(R.string.cd_search),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = searchQuery.ifBlank { stringResource(R.string.home_search_placeholder) },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (searchQuery.isBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (searchQuery.isNotBlank()) {
                    IconButton(
                        onClick = onClearSearch,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("home_search_inline_clear"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_clear_search),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    PartnerAvatar(
                        name = firstName,
                        photoUrl = userPhotoUrl,
                        colorId = userColorId,
                        size = 34.dp,
                        borderWidth = 1.5.dp,
                        modifier = Modifier.testTag("home_user_avatar"),
                    )
                }
            }
        }

        Box {
            val isCustomSort = sortOption != ListSortOption.RECENTLY_UPDATED
            FilledTonalIconButton(
                onClick = { sortMenuExpanded = true },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (isCustomSort) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (isCustomSort) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                ),
                modifier = Modifier
                    .size(50.dp)
                    .testTag("home_sort_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                    contentDescription = stringResource(R.string.cd_sort_lists),
                )
            }

            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { sortMenuExpanded = false },
            ) {
                val options = listOf(
                    ListSortOption.RECENTLY_UPDATED to R.string.home_sort_recent,
                    ListSortOption.NAME to R.string.home_sort_name,
                    ListSortOption.DUE_DATE to R.string.home_sort_due_date,
                    ListSortOption.COLOR to R.string.home_sort_color,
                )
                options.forEach { (option, labelRes) ->
                    val selected = sortOption == option
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(labelRes),
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        },
                        trailingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            sortMenuExpanded = false
                            onSelectSortOption(option)
                        },
                        modifier = Modifier.testTag("home_sort_${option.name.lowercase()}"),
                    )
                }
            }
        }
    }
}

/**
 * Full-screen Material 3 SearchBar overlay searching list titles, item titles, and item notes live.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeSearchOverlay(
    query: String,
    summaries: List<HomeListSummary>,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    onOpenList: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)

    val trimmed = query.trim()
    val matchingLists = remember(summaries, trimmed) {
        if (trimmed.isEmpty()) {
            summaries.filter { !it.list.archived }.take(6)
        } else {
            summaries.filter {
                it.list.title.contains(trimmed, ignoreCase = true) ||
                    it.list.category.contains(trimmed, ignoreCase = true)
            }
        }
    }
    val matchingItems = remember(summaries, trimmed) {
        if (trimmed.isEmpty()) {
            emptyList()
        } else {
            buildList {
                for (summary in summaries) {
                    for (item in summary.items) {
                        val titleHit = item.title.contains(trimmed, ignoreCase = true)
                        val notesHit = item.notes.contains(trimmed, ignoreCase = true)
                        if (titleHit || notesHit) {
                            add(
                                SearchItemHit(
                                    list = summary.list,
                                    item = item,
                                    matchedInNotes = notesHit && !titleHit,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    SearchBar(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_material_search_bar"),
        expanded = true,
        onExpandedChange = { expanded -> if (!expanded) onClose() },
        windowInsets = WindowInsets.statusBars,
        colors = SearchBarDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        inputField = {
            SearchBarDefaults.InputField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = { onClose() },
                expanded = true,
                onExpandedChange = { expanded -> if (!expanded) onClose() },
                placeholder = { Text(stringResource(R.string.home_search_placeholder)) },
                leadingIcon = {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("home_search_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.testTag("home_search_clear_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_clear_search),
                            )
                        }
                    }
                },
            )
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (trimmed.isNotEmpty()) {
                item(key = "apply_search_filter_btn") {
                    FilledTonalButton(
                        onClick = onClose,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("home_search_apply_filter_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.home_search_apply_filter, trimmed),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (trimmed.isNotEmpty() && matchingLists.isEmpty() && matchingItems.isEmpty()) {
                item(key = "search_no_results") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.home_search_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.home_search_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                if (matchingLists.isNotEmpty()) {
                    item(key = "search_lists_header") {
                        Text(
                            text = stringResource(R.string.home_search_section_lists),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                        )
                    }
                    items(
                        items = matchingLists,
                        key = { "search_list_${it.list.id}" },
                    ) { summary ->
                        val tokens = rememberHarmonizedListColors(summary.list.colorHex)
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = tokens.cardSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.large)
                                .clickable {
                                    onClose()
                                    onOpenList(summary.list.id)
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(text = summary.list.icon.ifBlank { "📝" }, fontSize = 20.sp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = summary.list.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = localizedCategoryLabel(summary.list.category),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.home_progress_count,
                                        summary.doneCount,
                                        summary.totalCount,
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.onContainer,
                                )
                            }
                        }
                    }
                }

                if (matchingItems.isNotEmpty()) {
                    item(key = "search_items_header") {
                        Text(
                            text = stringResource(R.string.home_search_section_items),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 10.dp, start = 4.dp),
                        )
                    }
                    items(
                        items = matchingItems,
                        key = { "search_item_${it.list.id}_${it.item.id}" },
                    ) { hit ->
                        val tokens = rememberHarmonizedListColors(hit.list.colorHex)
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.large)
                                .clickable {
                                    onClose()
                                    onOpenList(hit.list.id)
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(tokens.accent),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = hit.item.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (hit.item.notes.isNotBlank()) {
                                        Text(
                                            text = hit.item.notes,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = "${hit.list.icon.ifBlank { "📝" }} ${hit.list.title}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Multi-select Category filter chip row ("All" + each category) plus Extra filter chip row
 * ("Private only", "Shared only", "Assigned to me", "Assigned to partner", "Archived").
 */
@Composable
internal fun HomeFilterRows(
    categories: List<ListCategory>,
    actionState: ListsActionState,
    archivedCount: Int,
    myColorId: PartnerColorId,
    partner: PartnerSummary?,
    isSoloMode: Boolean = false,
    onClearCategories: () -> Unit,
    onToggleCategory: (String) -> Unit,
    onSelectScopeFilter: (ListScopeFilter) -> Unit,
    onSelectAssigneeFilter: (AssigneeFilter) -> Unit,
    onOpenCategoryManager: () -> Unit,
    onClearAllFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val partnerColors = LocalPartnerColors.current
    val mySwatch = partnerColors[myColorId]
    val partnerSwatch = partner?.let { partnerColors[it.colorId] }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Row 1: Category Filter Chips ("All" + multi-select categories + Manage)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_category_filter_row"),
        ) {
            item(key = "cat_all") {
                val allSelected = actionState.selectedCategories.isEmpty()
                FilterChip(
                    selected = allSelected,
                    onClick = onClearCategories,
                    label = { Text(stringResource(R.string.home_filter_all)) },
                    leadingIcon = if (allSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize),
                            )
                        }
                    } else {
                        null
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.testTag("home_category_chip_all"),
                )
            }

            items(
                items = categories,
                key = { "cat_chip_${it.id.ifBlank { it.name }}" },
            ) { cat ->
                val isSelected = actionState.selectedCategories.any {
                    it.equals(cat.name, ignoreCase = true)
                }
                FilterChip(
                    selected = isSelected,
                    onClick = { onToggleCategory(cat.name) },
                    label = { Text(text = "${cat.emoji} ${localizedCategoryLabel(cat.name)}") },
                    leadingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize),
                            )
                        }
                    } else {
                        null
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.testTag("home_category_chip_${cat.name.lowercase()}"),
                )
            }

            item(key = "manage_categories_chip") {
                FilterChip(
                    selected = false,
                    onClick = onOpenCategoryManager,
                    label = { Text(stringResource(R.string.home_manage_categories)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.testTag("home_manage_categories_chip"),
                )
            }
        }

        // Row 2: Extra filters ("Private only", "Shared only", "Assigned to me", "Assigned to partner", "Archived")
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_extra_filter_row"),
        ) {
            if (!isSoloMode) {
                item(key = "extra_private_only") {
                    FilterChip(
                        selected = actionState.scopeFilter == ListScopeFilter.PRIVATE,
                        onClick = { onSelectScopeFilter(ListScopeFilter.PRIVATE) },
                        label = { Text(stringResource(R.string.home_filter_private_only)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.testTag("home_filter_private_only"),
                    )
                }
            }
            item(key = "extra_shared_only") {
                FilterChip(
                    selected = actionState.scopeFilter == ListScopeFilter.SHARED,
                    onClick = { onSelectScopeFilter(ListScopeFilter.SHARED) },
                    label = { Text(stringResource(R.string.home_filter_shared_only)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Group,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.testTag("home_filter_shared_only"),
                )
            }
            item(key = "extra_assigned_me") {
                FilterChip(
                    selected = actionState.assigneeFilter == AssigneeFilter.ME,
                    onClick = { onSelectAssigneeFilter(AssigneeFilter.ME) },
                    label = { Text(stringResource(R.string.home_filter_assigned_me)) },
                    leadingIcon = {
                        ColorDotIcon(color = mySwatch.accent)
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.testTag("home_filter_assigned_me"),
                )
            }
            if (!isSoloMode) {
                item(key = "extra_assigned_partner") {
                    val label = if (partner != null) {
                        stringResource(R.string.home_filter_assigned_partner_named, partner.firstName)
                    } else {
                        stringResource(R.string.home_filter_assigned_partner)
                    }
                    FilterChip(
                        selected = actionState.assigneeFilter == AssigneeFilter.PARTNER,
                        onClick = { onSelectAssigneeFilter(AssigneeFilter.PARTNER) },
                        label = { Text(label) },
                        leadingIcon = {
                            ColorDotIcon(
                                color = partnerSwatch?.accent ?: MaterialTheme.colorScheme.tertiary,
                            )
                        },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.testTag("home_filter_assigned_partner"),
                    )
                }
            }
            if (archivedCount > 0 || actionState.scopeFilter == ListScopeFilter.ARCHIVED) {
                item(key = "extra_archived") {
                    FilterChip(
                        selected = actionState.scopeFilter == ListScopeFilter.ARCHIVED,
                        onClick = { onSelectScopeFilter(ListScopeFilter.ARCHIVED) },
                        label = { Text(stringResource(R.string.home_filter_archived, archivedCount)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Archive,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.testTag("home_filter_archived"),
                    )
                }
            }
            if (actionState.hasActiveFilters) {
                item(key = "extra_clear_all") {
                    FilterChip(
                        selected = false,
                        onClick = onClearAllFilters,
                        label = { Text(stringResource(R.string.home_clear_filters)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.testTag("home_clear_filters_chip"),
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorDotIcon(color: Color) {
    Box(
        modifier = Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(color),
    )
}

@Composable
internal fun BulkChangeCategoryDialog(
    selectedCount: Int,
    categories: List<ListCategory>,
    onSelectCategory: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = {
            Text(text = stringResource(R.string.bulk_category_dialog_title, selectedCount))
        },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(
                    items = categories,
                    key = { "bulk_cat_${it.id.ifBlank { it.name }}" },
                ) { cat ->
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .clickable { onSelectCategory(cat.name) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(text = cat.emoji, fontSize = 18.sp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = localizedCategoryLabel(cat.name),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.settings_cancel))
            }
        },
    )
}

@Composable
internal fun BulkDeleteListsDialog(
    selectedCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(text = stringResource(R.string.bulk_delete_dialog_title, selectedCount)) },
        text = { Text(text = stringResource(R.string.bulk_delete_dialog_body)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier.testTag("bulk_delete_confirm_button"),
            ) {
                Text(text = stringResource(R.string.list_delete_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.settings_cancel))
            }
        },
    )
}
