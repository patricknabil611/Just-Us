package com.example.ui.screens.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material.icons.Icons
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.core.time.rememberCurrentGreetingPeriod
import com.example.core.ui.JustUsEmptyState
import com.example.core.ui.JustUsErrorState
import com.example.core.ui.UiState
import com.example.data.model.ListCategory
import com.example.data.model.ListItem
import com.example.data.model.PartnerInvite
import com.example.data.model.SharedList
import com.example.data.preferences.HomeViewMode
import com.example.ui.components.ListsShimmerSkeleton
import com.example.ui.screens.lists.AssigneeFilter
import com.example.ui.screens.lists.ListScopeFilter
import com.example.ui.screens.lists.ListSortOption
import com.example.ui.screens.lists.ListsActionState
import com.example.ui.session.SessionActionState
import com.example.ui.session.SessionData

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    sessionData: SessionData,
    actionState: SessionActionState,
    listsUiState: UiState<List<SharedList>>,
    listItemsMap: Map<String, List<ListItem>>,
    categories: List<ListCategory>,
    listsActionState: ListsActionState,
    activeViewMode: HomeViewMode,
    onSelectViewMode: (HomeViewMode) -> Unit,
    onOpenInviteSheet: () -> Unit,
    onAcceptInvite: (PartnerInvite) -> Unit,
    onDeclineInvite: (PartnerInvite) -> Unit,
    onCancelOutgoingInvite: (PartnerInvite) -> Unit,
    onSelectScopeFilter: (ListScopeFilter) -> Unit,
    onToggleCategoryFilter: (String) -> Unit,
    onClearCategoryFilters: () -> Unit,
    onSelectAssigneeFilter: (AssigneeFilter) -> Unit,
    onSelectSortOption: (ListSortOption) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchActiveChange: (Boolean) -> Unit,
    onClearAllFilters: () -> Unit,
    onToggleListSelection: (String) -> Unit,
    onSelectAllVisible: (Collection<String>) -> Unit,
    onClearSelection: () -> Unit,
    onBulkArchiveSelected: () -> Unit,
    onBulkChangeCategorySelected: (String) -> Unit,
    onBulkDeleteSelected: () -> Unit,
    onToggleItemDone: (String, ListItem) -> Unit,
    onOpenCreateList: () -> Unit,
    onOpenListDetail: (String) -> Unit,
    onEditList: (SharedList) -> Unit,
    onTogglePinList: (SharedList) -> Unit,
    onDuplicateList: (SharedList, String) -> Unit,
    onToggleArchiveList: (SharedList) -> Unit,
    onDeleteList: (String) -> Unit,
    onOpenCategoryManager: () -> Unit,
    pendingRequestsBadgeCount: Int = 0,
    pendingRequestsByListId: Map<String, Int> = emptyMap(),
    onOpenRequests: () -> Unit = {},
    hidePrivatePreviews: Boolean = false,
    onShareList: (SharedList) -> Unit = {},
    onOpenImportList: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val staggeredState = rememberLazyStaggeredGridState()
    val timelineState = rememberLazyListState()

    val reduceMotion = LocalReduceMotion.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val greetingPeriod = rememberCurrentGreetingPeriod()

    val firstName = sessionData.profile.firstName
        .ifBlank { stringResource(R.string.greeting_fallback_name) }
    val expandedGreeting = stringResource(greetingPeriod.greetingRes, firstName)
    val isSoloMode = sessionData.profile.isSoloMode()
    val partner = if (isSoloMode) null else sessionData.couple?.otherPartner(sessionData.profile.uid)

    var greetingEntered by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(Unit) { greetingEntered = true }

    val isCollapsed = scrollBehavior.state.collapsedFraction > 0.65f
    val isFabExpanded by remember(activeViewMode) {
        derivedStateOf {
            when (activeViewMode) {
                HomeViewMode.LIST -> listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 60
                HomeViewMode.GRID -> gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset < 60
                HomeViewMode.KEEP -> staggeredState.firstVisibleItemIndex == 0 && staggeredState.firstVisibleItemScrollOffset < 60
                HomeViewMode.TIMELINE -> timelineState.firstVisibleItemIndex == 0 && timelineState.firstVisibleItemScrollOffset < 60
            }
        }
    }

    var pendingDeleteList by remember { mutableStateOf<SharedList?>(null) }
    var showBulkCategoryDialog by remember { mutableStateOf(false) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }
    var isFabMenuExpanded by remember { mutableStateOf(false) }
    val duplicateSuffix = stringResource(R.string.list_duplicate_suffix)

    LaunchedEffect(listsActionState.isSelectionMode, listsActionState.isSearchActive) {
        if (listsActionState.isSelectionMode || listsActionState.isSearchActive) {
            isFabMenuExpanded = false
        }
    }

    BackHandler(enabled = isFabMenuExpanded) {
        isFabMenuExpanded = false
    }

    BackHandler(enabled = listsActionState.isSelectionMode && !isFabMenuExpanded) {
        onClearSelection()
    }

    // Build immutable summaries, filtered/sorted lists, and timeline sections
    val allLists = (listsUiState as? UiState.Success)?.data.orEmpty()
    val allSummaries = remember(allLists, listItemsMap) {
        buildHomeListSummaries(allLists, listItemsMap)
    }
    val archivedCount = remember(allLists) { allLists.count { it.archived } }

    val filteredSummaries = remember(
        allSummaries,
        listsActionState.scopeFilter,
        listsActionState.selectedCategories,
        listsActionState.assigneeFilter,
        listsActionState.sortOption,
        listsActionState.searchQuery,
        sessionData.profile.uid,
        partner?.uid,
    ) {
        filterAndSortSummaries(
            summaries = allSummaries,
            scopeFilter = listsActionState.scopeFilter,
            selectedCategories = listsActionState.selectedCategories,
            assigneeFilter = listsActionState.assigneeFilter,
            sortOption = listsActionState.sortOption,
            searchQuery = listsActionState.searchQuery,
            currentUserId = sessionData.profile.uid,
            partnerUid = partner?.uid,
        )
    }

    val pinnedSummaries = remember(filteredSummaries) {
        filteredSummaries.filter { it.list.pinned && !it.list.archived }
    }
    val regularSummaries = remember(filteredSummaries) {
        filteredSummaries.filter { !it.list.pinned || it.list.archived }
    }

    val timelineSections = remember(
        allSummaries,
        hidePrivatePreviews,
        listsActionState.scopeFilter,
        listsActionState.selectedCategories,
        listsActionState.assigneeFilter,
        listsActionState.searchQuery,
        sessionData.profile.uid,
        partner?.uid,
    ) {
        val timelineSource = if (hidePrivatePreviews) {
            allSummaries.filterNot { it.list.isPrivate }
        } else {
            allSummaries
        }
        buildTimelineSections(
            summaries = timelineSource,
            scopeFilter = listsActionState.scopeFilter,
            selectedCategories = listsActionState.selectedCategories,
            assigneeFilter = listsActionState.assigneeFilter,
            searchQuery = listsActionState.searchQuery,
            currentUserId = sessionData.profile.uid,
            partnerUid = partner?.uid,
        )
    }

    // Dialogs
    val listToDelete = pendingDeleteList
    if (listToDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteList = null },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(text = stringResource(R.string.list_delete_dialog_title, listToDelete.title)) },
            text = { Text(text = stringResource(R.string.list_delete_dialog_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteList(listToDelete.id)
                        pendingDeleteList = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(text = stringResource(R.string.list_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteList = null }) {
                    Text(text = stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    if (showBulkCategoryDialog && listsActionState.isSelectionMode) {
        BulkChangeCategoryDialog(
            selectedCount = listsActionState.selectedListIds.size,
            categories = categories,
            onSelectCategory = { categoryName ->
                showBulkCategoryDialog = false
                onBulkChangeCategorySelected(categoryName)
            },
            onDismiss = { showBulkCategoryDialog = false },
        )
    }

    if (showBulkDeleteDialog && listsActionState.isSelectionMode) {
        BulkDeleteListsDialog(
            selectedCount = listsActionState.selectedListIds.size,
            onConfirm = {
                showBulkDeleteDialog = false
                onBulkDeleteSelected()
            },
            onDismiss = { showBulkDeleteDialog = false },
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .testTag("home_screen"),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                AnimatedContent(
                    targetState = listsActionState.isSelectionMode,
                    transitionSpec = {
                        JustUsMotion.fadeThroughEnter(reduceMotion) togetherWith
                            JustUsMotion.fadeThroughExit(reduceMotion)
                    },
                    label = "home_top_bar_mode",
                ) { selectionMode ->
                    if (selectionMode) {
                        HomeContextualTopBar(
                            selectedCount = listsActionState.selectedListIds.size,
                            isArchiveView = listsActionState.scopeFilter == ListScopeFilter.ARCHIVED,
                            isWorking = listsActionState.isBulkWorking,
                            onClearSelection = onClearSelection,
                            onSelectAll = {
                                onSelectAllVisible(
                                    filteredSummaries
                                        .filter { it.list.isPartnerForUser(sessionData.profile.uid, sessionData.couple) }
                                        .map { it.list.id },
                                )
                            },
                            onChangeCategory = { showBulkCategoryDialog = true },
                            onArchiveSelected = onBulkArchiveSelected,
                            onDeleteSelected = { showBulkDeleteDialog = true },
                        )
                    } else {
                        LargeTopAppBar(
                            title = {
                                AnimatedVisibility(
                                    visible = greetingEntered,
                                    enter = if (reduceMotion) {
                                        fadeIn(JustUsMotion.fastTween(true))
                                    } else {
                                        fadeIn(JustUsMotion.fastTween(false, JustUsMotion.DURATION_MEDIUM_MS)) +
                                            slideInVertically(
                                                animationSpec = JustUsMotion.fastTween(false, JustUsMotion.DURATION_MEDIUM_MS),
                                                initialOffsetY = { it / 3 },
                                            )
                                    },
                                ) {
                                    AnimatedContent(
                                        targetState = expandedGreeting,
                                        transitionSpec = {
                                            if (reduceMotion) {
                                                fadeIn(JustUsMotion.fastTween(true)) togetherWith
                                                    fadeOut(JustUsMotion.fastTween(true))
                                            } else {
                                                (fadeIn(JustUsMotion.fastTween(false)) +
                                                    slideInVertically(JustUsMotion.fastTween(false)) { it / 4 }) togetherWith
                                                    (fadeOut(JustUsMotion.fastTween(false, 150)) +
                                                        slideOutVertically(JustUsMotion.fastTween(false, 150)) { -it / 4 })
                                            }
                                        },
                                        label = "home_greeting_transition",
                                    ) { greetingText ->
                                        Text(
                                            text = greetingText,
                                            maxLines = if (isCollapsed) 1 else 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("home_greeting_title"),
                                        )
                                    }
                                }
                            },
                            actions = {
                                if (!isSoloMode || pendingRequestsBadgeCount > 0) {
                                    IconButton(
                                        onClick = onOpenRequests,
                                        modifier = Modifier.testTag("home_requests_button"),
                                    ) {
                                        BadgedBox(
                                            badge = {
                                                if (pendingRequestsBadgeCount > 0) {
                                                    Badge(
                                                        modifier = Modifier.testTag("home_requests_badge"),
                                                    ) {
                                                        Text(
                                                            text = if (pendingRequestsBadgeCount > 99) {
                                                                "99+"
                                                            } else {
                                                                "$pendingRequestsBadgeCount"
                                                            },
                                                        )
                                                    }
                                                }
                                            },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.GroupAdd,
                                                contentDescription = if (pendingRequestsBadgeCount > 0) {
                                                    stringResource(
                                                        R.string.cd_pending_requests_badge,
                                                        pendingRequestsBadgeCount,
                                                    )
                                                } else {
                                                    stringResource(R.string.cd_open_requests)
                                                },
                                            )
                                        }
                                    }
                                }
                                HomeViewModeSegmentedButton(
                                    selectedMode = activeViewMode,
                                    onSelectMode = { mode ->
                                        if (listsActionState.isSelectionMode) onClearSelection()
                                        onSelectViewMode(mode)
                                    },
                                    modifier = Modifier.padding(end = 12.dp),
                                )
                            },
                            colors = TopAppBarDefaults.largeTopAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                titleContentColor = MaterialTheme.colorScheme.onBackground,
                            ),
                            scrollBehavior = scrollBehavior,
                            modifier = Modifier.testTag("home_large_top_app_bar"),
                        )
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // SearchBar trigger + Sort menu button
                HomeSearchAndSortRow(
                    searchQuery = listsActionState.searchQuery,
                    sortOption = listsActionState.sortOption,
                    firstName = firstName,
                    userPhotoUrl = sessionData.profile.photoUrl,
                    userColorId = sessionData.profile.resolvedColorId(),
                    onOpenSearch = { onSearchActiveChange(true) },
                    onClearSearch = { onSearchQueryChange("") },
                    onSelectSortOption = onSelectSortOption,
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                )

                // Category multi-select chips + Extra filter chips
                HomeFilterRows(
                    categories = categories,
                    actionState = listsActionState,
                    archivedCount = archivedCount,
                    myColorId = sessionData.profile.resolvedColorId(),
                    partner = partner,
                    isSoloMode = isSoloMode,
                    onClearCategories = onClearCategoryFilters,
                    onToggleCategory = onToggleCategoryFilter,
                    onSelectScopeFilter = onSelectScopeFilter,
                    onSelectAssigneeFilter = onSelectAssigneeFilter,
                    onOpenCategoryManager = onOpenCategoryManager,
                    onClearAllFilters = onClearAllFilters,
                    modifier = Modifier.widthIn(max = 720.dp),
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Main content area with animated cross-fade / shared-axis transition across the 4 view modes
                val showPartnerSection = !isSoloMode &&
                    listsActionState.scopeFilter != ListScopeFilter.ARCHIVED &&
                    listsActionState.searchQuery.isBlank()

                when (listsUiState) {
                    UiState.Loading, UiState.Empty -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 720.dp)
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                        ) {
                            ListsShimmerSkeleton(count = 4)
                        }
                    }
                    is UiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 720.dp)
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                        ) {
                            JustUsErrorState(
                                message = listsUiState.detail?.takeIf { it.isNotBlank() }
                                    ?: stringResource(listsUiState.messageRes),
                                onRetry = onClearAllFilters,
                            )
                        }
                    }
                    is UiState.Success -> {
                        val handleCardClick: (SharedList) -> Unit = { list ->
                            if (listsActionState.isSelectionMode) {
                                if (list.isPartnerForUser(sessionData.profile.uid, sessionData.couple)) {
                                    onToggleListSelection(list.id)
                                }
                            } else {
                                onOpenListDetail(list.id)
                            }
                        }

                        AnimatedContent(
                            targetState = activeViewMode,
                            transitionSpec = {
                                val forward = targetState.ordinal >= initialState.ordinal
                                JustUsMotion.sharedAxisXEnter(
                                    forward = forward,
                                    isRtl = isRtl,
                                    reduceMotion = reduceMotion,
                                ) togetherWith JustUsMotion.sharedAxisXExit(
                                    forward = forward,
                                    isRtl = isRtl,
                                    reduceMotion = reduceMotion,
                                )
                            },
                            label = "home_view_mode_transition",
                            modifier = Modifier.weight(1f),
                        ) { mode ->
                            when (mode) {
                                HomeViewMode.TIMELINE -> {
                                    HomeTimelineView(
                                        sections = timelineSections,
                                        listState = timelineState,
                                        sessionData = sessionData,
                                        actionState = actionState,
                                        firstName = firstName,
                                        showPartnerSection = showPartnerSection,
                                        onOpenInviteSheet = onOpenInviteSheet,
                                        onAcceptInvite = onAcceptInvite,
                                        onDeclineInvite = onDeclineInvite,
                                        onCancelOutgoingInvite = onCancelOutgoingInvite,
                                        onToggleItemDone = onToggleItemDone,
                                        onOpenListDetail = onOpenListDetail,
                                    )
                                }

                                HomeViewMode.LIST -> {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .widthIn(max = 720.dp)
                                            .testTag("home_list_view"),
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        if (showPartnerSection) {
                                            item(key = "list_partner_section", contentType = "partner_section") {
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

                                        if (allLists.isEmpty()) {
                                            item(key = "list_empty_all", contentType = "empty_state") {
                                                HomeFirstListEmptyBlock(
                                                    isPaired = sessionData.couple != null,
                                                    isSoloMode = isSoloMode,
                                                    onOpenCreateList = onOpenCreateList,
                                                )
                                            }
                                        } else if (filteredSummaries.isEmpty()) {
                                            item(key = "list_empty_filtered", contentType = "empty_state") {
                                                HomeFilteredEmptyBlock(onClearFilters = onClearAllFilters)
                                            }
                                        } else {
                                            if (pinnedSummaries.isNotEmpty()) {
                                                item(key = "list_header_pinned", contentType = "section_header") {
                                                    HomeSectionHeader(text = stringResource(R.string.home_section_pinned))
                                                }
                                                items(
                                                    items = pinnedSummaries,
                                                    key = { "row_pinned_${it.list.id}" },
                                                    contentType = { "list_row_card" },
                                                ) { summary ->
                                                    val canManage = summary.list.isPartnerForUser(
                                                        sessionData.profile.uid,
                                                        sessionData.couple,
                                                    )
                                                    val isViewer = summary.list.isViewerForUser(
                                                        sessionData.profile.uid,
                                                        sessionData.couple,
                                                    )
                                                    HomeListRowCard(
                                                        summary = summary,
                                                        isSelected = summary.list.id in listsActionState.selectedListIds,
                                                        isSelectionMode = listsActionState.isSelectionMode,
                                                        canManageList = canManage,
                                                        isViewer = isViewer,
                                                        pendingRequestCount = pendingRequestsByListId[summary.list.id] ?: 0,
                                                        onPendingChipClick = onOpenRequests,
                                                        onClick = { handleCardClick(summary.list) },
                                                        onLongClick = { onToggleListSelection(summary.list.id) },
                                                        onEdit = { onEditList(summary.list) },
                                                        onTogglePin = { onTogglePinList(summary.list) },
                                                        onDuplicate = { onDuplicateList(summary.list, duplicateSuffix) },
                                                        onToggleArchive = { onToggleArchiveList(summary.list) },
                                                        onDelete = { pendingDeleteList = summary.list },
                                                        onShare = { onShareList(summary.list) },
                                                        modifier = if (reduceMotion) Modifier else Modifier.animateItem(),
                                                    )
                                                }
                                            }

                                            if (regularSummaries.isNotEmpty()) {
                                                item(key = "list_header_regular", contentType = "section_header") {
                                                    HomeSectionHeader(
                                                        text = stringResource(
                                                            if (listsActionState.scopeFilter == ListScopeFilter.ARCHIVED) {
                                                                R.string.home_section_archived
                                                            } else {
                                                                R.string.home_section_lists
                                                            },
                                                        ),
                                                    )
                                                }
                                                items(
                                                    items = regularSummaries,
                                                    key = { "row_${it.list.id}" },
                                                    contentType = { "list_row_card" },
                                                ) { summary ->
                                                    val canManage = summary.list.isPartnerForUser(
                                                        sessionData.profile.uid,
                                                        sessionData.couple,
                                                    )
                                                    val isViewer = summary.list.isViewerForUser(
                                                        sessionData.profile.uid,
                                                        sessionData.couple,
                                                    )
                                                    HomeListRowCard(
                                                        summary = summary,
                                                        isSelected = summary.list.id in listsActionState.selectedListIds,
                                                        isSelectionMode = listsActionState.isSelectionMode,
                                                        canManageList = canManage,
                                                        isViewer = isViewer,
                                                        pendingRequestCount = pendingRequestsByListId[summary.list.id] ?: 0,
                                                        onPendingChipClick = onOpenRequests,
                                                        onClick = { handleCardClick(summary.list) },
                                                        onLongClick = { onToggleListSelection(summary.list.id) },
                                                        onEdit = { onEditList(summary.list) },
                                                        onTogglePin = { onTogglePinList(summary.list) },
                                                        onDuplicate = { onDuplicateList(summary.list, duplicateSuffix) },
                                                        onToggleArchive = { onToggleArchiveList(summary.list) },
                                                        onDelete = { pendingDeleteList = summary.list },
                                                        onShare = { onShareList(summary.list) },
                                                        modifier = if (reduceMotion) Modifier else Modifier.animateItem(),
                                                    )
                                                }
                                            }
                                        }

                                        item(key = "list_bottom_spacer", contentType = "bottom_spacer") {
                                            Spacer(modifier = Modifier.height(88.dp))
                                        }
                                    }
                                }

                                HomeViewMode.GRID -> {
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(2),
                                        state = gridState,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .widthIn(max = 720.dp)
                                            .testTag("home_grid_view"),
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        if (showPartnerSection) {
                                            item(
                                                key = "grid_partner_section",
                                                span = { GridItemSpan(maxLineSpan) },
                                            ) {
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

                                        if (allLists.isEmpty()) {
                                            item(
                                                key = "grid_empty_all",
                                                span = { GridItemSpan(maxLineSpan) },
                                            ) {
                                                HomeFirstListEmptyBlock(
                                                    isPaired = sessionData.couple != null,
                                                    isSoloMode = isSoloMode,
                                                    onOpenCreateList = onOpenCreateList,
                                                )
                                            }
                                        } else if (filteredSummaries.isEmpty()) {
                                            item(
                                                key = "grid_empty_filtered",
                                                span = { GridItemSpan(maxLineSpan) },
                                            ) {
                                                HomeFilteredEmptyBlock(onClearFilters = onClearAllFilters)
                                            }
                                        } else {
                                            if (pinnedSummaries.isNotEmpty()) {
                                                item(
                                                    key = "grid_header_pinned",
                                                    span = { GridItemSpan(maxLineSpan) },
                                                ) {
                                                    HomeSectionHeader(text = stringResource(R.string.home_section_pinned))
                                                }
                                                gridItems(
                                                    items = pinnedSummaries,
                                                    key = { "grid_pinned_${it.list.id}" },
                                                    contentType = { "grid_card" },
                                                ) { summary ->
                                                    val canManage = summary.list.isPartnerForUser(
                                                        sessionData.profile.uid,
                                                        sessionData.couple,
                                                    )
                                                    val isViewer = summary.list.isViewerForUser(
                                                        sessionData.profile.uid,
                                                        sessionData.couple,
                                                    )
                                                    HomeGridCard(
                                                        summary = summary,
                                                        isSelected = summary.list.id in listsActionState.selectedListIds,
                                                        isSelectionMode = listsActionState.isSelectionMode,
                                                        canManageList = canManage,
                                                        isViewer = isViewer,
                                                        pendingRequestCount = pendingRequestsByListId[summary.list.id] ?: 0,
                                                        onPendingChipClick = onOpenRequests,
                                                        onClick = { handleCardClick(summary.list) },
                                                        onLongClick = { onToggleListSelection(summary.list.id) },
                                                        onEdit = { onEditList(summary.list) },
                                                        onTogglePin = { onTogglePinList(summary.list) },
                                                        onDuplicate = { onDuplicateList(summary.list, duplicateSuffix) },
                                                        onToggleArchive = { onToggleArchiveList(summary.list) },
                                                        onDelete = { pendingDeleteList = summary.list },
                                                        onShare = { onShareList(summary.list) },
                                                        modifier = if (reduceMotion) Modifier else Modifier.animateItem(),
                                                    )
                                                }
                                            }

                                            if (regularSummaries.isNotEmpty()) {
                                                item(
                                                    key = "grid_header_regular",
                                                    span = { GridItemSpan(maxLineSpan) },
                                                    contentType = "section_header",
                                                ) {
                                                    HomeSectionHeader(
                                                        text = stringResource(
                                                            if (listsActionState.scopeFilter == ListScopeFilter.ARCHIVED) {
                                                                R.string.home_section_archived
                                                            } else {
                                                                R.string.home_section_lists
                                                            },
                                                        ),
                                                    )
                                                }
                                                gridItems(
                                                    items = regularSummaries,
                                                    key = { "grid_${it.list.id}" },
                                                    contentType = { "grid_card" },
                                                ) { summary ->
                                                    val canManage = summary.list.isPartnerForUser(
                                                        sessionData.profile.uid,
                                                        sessionData.couple,
                                                    )
                                                    val isViewer = summary.list.isViewerForUser(
                                                        sessionData.profile.uid,
                                                        sessionData.couple,
                                                    )
                                                    HomeGridCard(
                                                        summary = summary,
                                                        isSelected = summary.list.id in listsActionState.selectedListIds,
                                                        isSelectionMode = listsActionState.isSelectionMode,
                                                        canManageList = canManage,
                                                        isViewer = isViewer,
                                                        pendingRequestCount = pendingRequestsByListId[summary.list.id] ?: 0,
                                                        onPendingChipClick = onOpenRequests,
                                                        onClick = { handleCardClick(summary.list) },
                                                        onLongClick = { onToggleListSelection(summary.list.id) },
                                                        onEdit = { onEditList(summary.list) },
                                                        onTogglePin = { onTogglePinList(summary.list) },
                                                        onDuplicate = { onDuplicateList(summary.list, duplicateSuffix) },
                                                        onToggleArchive = { onToggleArchiveList(summary.list) },
                                                        onDelete = { pendingDeleteList = summary.list },
                                                        onShare = { onShareList(summary.list) },
                                                        modifier = if (reduceMotion) Modifier else Modifier.animateItem(),
                                                    )
                                                }
                                            }
                                        }

                                        item(
                                            key = "grid_bottom_spacer",
                                            span = { GridItemSpan(maxLineSpan) },
                                            contentType = "bottom_spacer",
                                        ) {
                                            Spacer(modifier = Modifier.height(88.dp))
                                        }
                                    }
                                }

                                HomeViewMode.KEEP -> {
                                    LazyVerticalStaggeredGrid(
                                        columns = StaggeredGridCells.Fixed(2),
                                        state = staggeredState,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .widthIn(max = 720.dp)
                                            .testTag("home_keep_view"),
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalItemSpacing = 12.dp,
                                    ) {
                                        if (showPartnerSection) {
                                            item(
                                                key = "keep_partner_section",
                                                span = StaggeredGridItemSpan.FullLine,
                                            ) {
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

                                        if (allLists.isEmpty()) {
                                            item(
                                                key = "keep_empty_all",
                                                span = StaggeredGridItemSpan.FullLine,
                                            ) {
                                                HomeFirstListEmptyBlock(
                                                    isPaired = sessionData.couple != null,
                                                    isSoloMode = isSoloMode,
                                                    onOpenCreateList = onOpenCreateList,
                                                )
                                            }
                                        } else if (filteredSummaries.isEmpty()) {
                                            item(
                                                key = "keep_empty_filtered",
                                                span = StaggeredGridItemSpan.FullLine,
                                            ) {
                                                HomeFilteredEmptyBlock(onClearFilters = onClearAllFilters)
                                            }
                                        } else {
                                            if (pinnedSummaries.isNotEmpty()) {
                                                item(
                                                    key = "keep_header_pinned",
                                                    span = StaggeredGridItemSpan.FullLine,
                                                ) {
                                                    HomeSectionHeader(text = stringResource(R.string.home_section_pinned))
                                                }
                                                staggeredItems(
                                                    items = pinnedSummaries,
                                                    key = { "keep_pinned_${it.list.id}" },
                                                    contentType = { "keep_card" },
                                                ) { summary ->
                                                    val canManage = summary.list.isPartnerForUser(
                                                        sessionData.profile.uid,
                                                        sessionData.couple,
                                                    )
                                                    val isViewer = summary.list.isViewerForUser(
                                                        sessionData.profile.uid,
                                                        sessionData.couple,
                                                    )
                                                    HomeKeepMasonryCard(
                                                        summary = summary,
                                                        isSelected = summary.list.id in listsActionState.selectedListIds,
                                                        isSelectionMode = listsActionState.isSelectionMode,
                                                        canManageList = canManage,
                                                        isViewer = isViewer,
                                                        hidePrivatePreview = hidePrivatePreviews && summary.list.isPrivate,
                                                        pendingRequestCount = pendingRequestsByListId[summary.list.id] ?: 0,
                                                        onPendingChipClick = onOpenRequests,
                                                        onClick = { handleCardClick(summary.list) },
                                                        onLongClick = { onToggleListSelection(summary.list.id) },
                                                        onToggleItemDone = { item -> onToggleItemDone(summary.list.id, item) },
                                                        onEdit = { onEditList(summary.list) },
                                                        onTogglePin = { onTogglePinList(summary.list) },
                                                        onDuplicate = { onDuplicateList(summary.list, duplicateSuffix) },
                                                        onToggleArchive = { onToggleArchiveList(summary.list) },
                                                        onDelete = { pendingDeleteList = summary.list },
                                                        onShare = { onShareList(summary.list) },
                                                        modifier = if (reduceMotion) Modifier else Modifier.animateItem(),
                                                    )
                                                }
                                            }

                                            if (regularSummaries.isNotEmpty()) {
                                                item(
                                                    key = "keep_header_regular",
                                                    span = StaggeredGridItemSpan.FullLine,
                                                    contentType = "section_header",
                                                ) {
                                                    HomeSectionHeader(
                                                        text = stringResource(
                                                            if (listsActionState.scopeFilter == ListScopeFilter.ARCHIVED) {
                                                                R.string.home_section_archived
                                                            } else {
                                                                R.string.home_section_lists
                                                            },
                                                        ),
                                                    )
                                                }
                                                staggeredItems(
                                                    items = regularSummaries,
                                                    key = { "keep_${it.list.id}" },
                                                    contentType = { "keep_card" },
                                                ) { summary ->
                                                    val canManage = summary.list.isPartnerForUser(
                                                        sessionData.profile.uid,
                                                        sessionData.couple,
                                                    )
                                                    val isViewer = summary.list.isViewerForUser(
                                                        sessionData.profile.uid,
                                                        sessionData.couple,
                                                    )
                                                    HomeKeepMasonryCard(
                                                        summary = summary,
                                                        isSelected = summary.list.id in listsActionState.selectedListIds,
                                                        isSelectionMode = listsActionState.isSelectionMode,
                                                        canManageList = canManage,
                                                        isViewer = isViewer,
                                                        hidePrivatePreview = hidePrivatePreviews && summary.list.isPrivate,
                                                        pendingRequestCount = pendingRequestsByListId[summary.list.id] ?: 0,
                                                        onPendingChipClick = onOpenRequests,
                                                        onClick = { handleCardClick(summary.list) },
                                                        onLongClick = { onToggleListSelection(summary.list.id) },
                                                        onToggleItemDone = { item -> onToggleItemDone(summary.list.id, item) },
                                                        onEdit = { onEditList(summary.list) },
                                                        onTogglePin = { onTogglePinList(summary.list) },
                                                        onDuplicate = { onDuplicateList(summary.list, duplicateSuffix) },
                                                        onToggleArchive = { onToggleArchiveList(summary.list) },
                                                        onDelete = { pendingDeleteList = summary.list },
                                                        onShare = { onShareList(summary.list) },
                                                        modifier = if (reduceMotion) Modifier else Modifier.animateItem(),
                                                    )
                                                }
                                            }
                                        }

                                        item(
                                            key = "keep_bottom_spacer",
                                            span = StaggeredGridItemSpan.FullLine,
                                            contentType = "bottom_spacer",
                                        ) {
                                            Spacer(modifier = Modifier.height(88.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Expandable "+" FAB quick-add menu scrim + options ("New list" & "Import list")
        AnimatedVisibility(
            visible = isFabMenuExpanded && !listsActionState.isSelectionMode && !listsActionState.isSearchActive,
            enter = fadeIn(JustUsMotion.fastTween(reduceMotion)),
            exit = fadeOut(JustUsMotion.fastTween(reduceMotion)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.36f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { isFabMenuExpanded = false },
                    ),
            )
        }

        AnimatedVisibility(
            visible = !listsActionState.isSelectionMode && !listsActionState.isSearchActive,
            enter = fadeIn(JustUsMotion.fastTween(reduceMotion)) + scaleIn(initialScale = 0.86f),
            exit = fadeOut(JustUsMotion.fastTween(reduceMotion)) + scaleOut(targetScale = 0.86f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnimatedVisibility(
                    visible = isFabMenuExpanded,
                    enter = if (reduceMotion) {
                        fadeIn(JustUsMotion.fastTween(true))
                    } else {
                        fadeIn(JustUsMotion.fastTween(false)) +
                            slideInVertically(JustUsMotion.fastTween(false)) { it / 2 }
                    },
                    exit = if (reduceMotion) {
                        fadeOut(JustUsMotion.fastTween(true))
                    } else {
                        fadeOut(JustUsMotion.fastTween(false, 140)) +
                            slideOutVertically(JustUsMotion.fastTween(false, 140)) { it / 2 }
                    },
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HomeFabMenuOptionPill(
                            label = stringResource(R.string.home_fab_import_list),
                            icon = Icons.Outlined.UploadFile,
                            onClick = {
                                isFabMenuExpanded = false
                                onOpenImportList()
                            },
                            modifier = Modifier.testTag("home_import_list_fab_option"),
                        )
                        HomeFabMenuOptionPill(
                            label = stringResource(R.string.home_fab_new_list),
                            icon = Icons.Rounded.Add,
                            onClick = {
                                isFabMenuExpanded = false
                                onOpenCreateList()
                            },
                            modifier = Modifier.testTag("home_create_list_fab_option"),
                        )
                    }
                }

                ExtendedFloatingActionButton(
                    onClick = { isFabMenuExpanded = !isFabMenuExpanded },
                    expanded = isFabExpanded && !isFabMenuExpanded,
                    icon = {
                        Icon(
                            imageVector = if (isFabMenuExpanded) Icons.Rounded.Close else Icons.Rounded.Add,
                            contentDescription = if (isFabMenuExpanded) {
                                stringResource(R.string.cd_close_fab_menu)
                            } else {
                                stringResource(R.string.home_fab_new_list)
                            },
                        )
                    },
                    text = { Text(text = stringResource(R.string.home_fab_new_list)) },
                    containerColor = if (isFabMenuExpanded) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (isFabMenuExpanded) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    modifier = Modifier.testTag("home_new_list_fab"),
                )
            }
        }

        // Full-screen Material 3 SearchBar overlay searching list titles, items, and notes
        if (listsActionState.isSearchActive) {
            val searchSummaries = remember(allSummaries, hidePrivatePreviews) {
                if (!hidePrivatePreviews) {
                    allSummaries
                } else {
                    allSummaries.map { summary ->
                        if (summary.list.isPrivate) {
                            summary.copy(
                                items = emptyList(),
                                previewItems = emptyList(),
                                remainingPreviewCount = 0,
                            )
                        } else {
                            summary
                        }
                    }
                }
            }
            HomeSearchOverlay(
                query = listsActionState.searchQuery,
                summaries = searchSummaries,
                onQueryChange = onSearchQueryChange,
                onClose = { onSearchActiveChange(false) },
                onOpenList = onOpenListDetail,
            )
        }
    }
}

@Composable
private fun HomeFabMenuOptionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 4.dp,
        tonalElevation = 3.dp,
        modifier = modifier.minimumInteractiveComponentSize(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 13.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun HomeSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, start = 4.dp),
    )
}

@Composable
private fun HomeFirstListEmptyBlock(
    isPaired: Boolean,
    isSoloMode: Boolean = false,
    onOpenCreateList: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        JustUsEmptyState(
            title = stringResource(R.string.home_empty_title),
            subtitle = stringResource(R.string.home_empty_subtitle),
            badgeText = if (!isPaired && !isSoloMode) stringResource(R.string.home_personal_mode_badge) else null,
            customVisual = {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_lists),
                    contentDescription = stringResource(R.string.cd_empty_lists_art),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth(0.74f)
                        .height(160.dp)
                        .clip(MaterialTheme.shapes.extraLarge),
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_empty_state"),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = onOpenCreateList,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .height(50.dp)
                .testTag("home_empty_create_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = stringResource(R.string.home_empty_cta))
        }
    }
}

@Composable
private fun HomeFilteredEmptyBlock(
    onClearFilters: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        JustUsEmptyState(
            title = stringResource(R.string.home_empty_filter_title),
            subtitle = stringResource(R.string.home_empty_filter_subtitle),
            customVisual = {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_lists),
                    contentDescription = stringResource(R.string.cd_empty_lists_art),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth(0.66f)
                        .height(138.dp)
                        .clip(MaterialTheme.shapes.extraLarge),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(10.dp))
        TextButton(onClick = onClearFilters) {
            Text(text = stringResource(R.string.home_clear_filters))
        }
    }
}
