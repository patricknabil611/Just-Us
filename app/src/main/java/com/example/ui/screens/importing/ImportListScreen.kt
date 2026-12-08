package com.example.ui.screens.importing

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.data.importing.ImportErrorReason
import com.example.data.importing.ImportFileWarning
import com.example.data.importing.ImportSourceFormat
import com.example.data.model.ListItem
import com.example.data.model.SharedList
import com.example.data.repository.AppliedImportReceipt
import com.example.data.repository.ListsRepository
import com.example.ui.session.SessionData

private enum class PendingDiscardAction {
    CLOSE_SCREEN,
    CHOOSE_OTHER_SOURCE,
}

/**
 * Full Import list flow:
 * 1. Choose files (multi-file SAF picker) or Paste text (also entered directly via Android Share).
 * 2. Background on-device parsing with a Material 3 progress indicator.
 * 3. Full interactive Review screen (destination, list name, privacy, tags, inline editing,
 *    duplicate badges, bulk actions, drag-to-reorder, multi-list tabs, summary bar).
 *    NOTHING is saved to Firestore until the user taps "Apply import".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportListScreen(
    viewModel: ImportListViewModel,
    sessionData: SessionData,
    visibleLists: List<SharedList>,
    listItemsMap: Map<String, List<ListItem>>,
    listsRepository: ListsRepository,
    onClose: () -> Unit,
    onImportApplied: (AppliedImportReceipt) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    val defaultUntitledTitle = stringResource(R.string.import_default_list_title)

    val editableExistingLists = remember(visibleLists, sessionData.profile.uid, sessionData.couple) {
        visibleLists.filter { list ->
            !list.archived && list.canEditItemsForUser(sessionData.profile.uid, sessionData.couple)
        }
    }

    LaunchedEffect(editableExistingLists, listItemsMap, uiState is ImportUiState.Review) {
        if (uiState is ImportUiState.Review) {
            viewModel.syncExistingListsForDuplicateDetection(
                editableExistingLists = editableExistingLists,
                existingItemsByListId = listItemsMap,
            )
        }
    }

    var pendingDiscardAction by remember { mutableStateOf<PendingDiscardAction?>(null) }

    val closeImmediately: () -> Unit = {
        viewModel.cancelAndReset()
        onClose()
    }

    val requestCloseOrConfirm: () -> Unit = {
        val review = uiState as? ImportUiState.Review
        when {
            review?.isApplying == true -> Unit
            review?.hasEdits == true -> pendingDiscardAction = PendingDiscardAction.CLOSE_SCREEN
            else -> closeImmediately()
        }
    }

    val requestChooseOtherOrConfirm: () -> Unit = {
        val review = uiState as? ImportUiState.Review
        when {
            review?.isApplying == true -> Unit
            review?.hasEdits == true -> pendingDiscardAction = PendingDiscardAction.CHOOSE_OTHER_SOURCE
            else -> viewModel.returnToSourcePicker()
        }
    }

    BackHandler {
        requestCloseOrConfirm()
    }

    if (pendingDiscardAction != null) {
        ImportDiscardChangesDialog(
            onDiscard = {
                val action = pendingDiscardAction
                pendingDiscardAction = null
                when (action) {
                    PendingDiscardAction.CLOSE_SCREEN -> closeImmediately()
                    PendingDiscardAction.CHOOSE_OTHER_SOURCE -> viewModel.returnToSourcePicker()
                    null -> Unit
                }
            },
            onKeepEditing = { pendingDiscardAction = null },
        )
    }

    // Zero-permission SAF multi-file picker supporting .json, .html, .txt, .md, .csv, .docx, .pdf
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.parseFiles(
                context = context,
                uris = uris,
                defaultUntitledTitle = defaultUntitledTitle,
                existingLists = editableExistingLists,
                existingItemsByListId = listItemsMap,
            )
        }
    }

    val reviewState = uiState as? ImportUiState.Review
    val topBarTitle = when (uiState) {
        is ImportUiState.Review -> stringResource(R.string.import_review_title)
        else -> stringResource(R.string.import_screen_title)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = topBarTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = requestCloseOrConfirm,
                        enabled = reviewState?.isApplying != true,
                        modifier = Modifier.testTag("import_back_button"),
                    ) {
                        Icon(
                            imageVector = if (reviewState != null) {
                                Icons.Rounded.Close
                            } else {
                                Icons.AutoMirrored.Rounded.ArrowBack
                            },
                            contentDescription = stringResource(R.string.action_cancel),
                        )
                    }
                },
                actions = {
                    if (reviewState != null) {
                        TextButton(
                            onClick = requestChooseOtherOrConfirm,
                            enabled = !reviewState.isApplying,
                            modifier = Modifier.testTag("import_review_choose_other_button"),
                        ) {
                            Text(text = stringResource(R.string.import_choose_other_button))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        bottomBar = {
            if (reviewState != null) {
                ImportReviewBottomBar(
                    state = reviewState,
                    onCancel = requestCloseOrConfirm,
                    onApplyImport = {
                        viewModel.applyImport(
                            listsRepository = listsRepository,
                            sessionData = sessionData,
                            existingLists = editableExistingLists,
                            existingItemsByListId = listItemsMap,
                            defaultUntitledTitle = defaultUntitledTitle,
                            onSuccess = onImportApplied,
                        )
                    },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            AnimatedContent(
                targetState = uiState::class,
                transitionSpec = {
                    JustUsMotion.fadeThroughEnter(reduceMotion) togetherWith
                        JustUsMotion.fadeThroughExit(reduceMotion)
                },
                label = "import_state_transition",
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp),
            ) { _ ->
                when (val state = uiState) {
                    is ImportUiState.SourcePicker -> {
                        ImportSourcePickerContent(
                            state = state,
                            onChooseFiles = { filePickerLauncher.launch(arrayOf("*/*")) },
                            onPasteTitleChange = viewModel::updatePasteTitle,
                            onPasteTextChange = viewModel::updatePasteText,
                            onParsePastedText = {
                                viewModel.parsePastedText(
                                    rawText = state.pasteText,
                                    optionalTitle = state.pasteTitle,
                                    defaultUntitledTitle = defaultUntitledTitle,
                                    existingLists = editableExistingLists,
                                    existingItemsByListId = listItemsMap,
                                )
                            },
                        )
                    }
                    is ImportUiState.Parsing -> {
                        ImportParsingProgressContent(
                            state = state,
                            onCancel = { viewModel.returnToSourcePicker() },
                        )
                    }
                    is ImportUiState.Review -> {
                        ImportReviewContent(
                            state = state,
                            sessionData = sessionData,
                            editableExistingLists = editableExistingLists,
                            existingItemsByListId = listItemsMap,
                            onSelectListTab = viewModel::selectListTab,
                            onListNameChange = viewModel::updateListName,
                            onDestinationModeChange = { mode ->
                                viewModel.setDestinationMode(mode, editableExistingLists, listItemsMap)
                            },
                            onSelectTargetExistingList = { listId ->
                                viewModel.selectTargetExistingList(listId, listItemsMap)
                            },
                            onTogglePrivate = viewModel::togglePrivate,
                            onDefaultUserTagChange = viewModel::setDefaultUserTag,
                            onToggleItemIncluded = viewModel::toggleItemIncluded,
                            onItemTitleChange = { itemId, newTitle ->
                                viewModel.updateItemTitle(itemId, newTitle, listItemsMap)
                            },
                            onItemDateChange = viewModel::setItemDate,
                            onItemTagChange = viewModel::setItemUserTag,
                            onToggleItemDone = viewModel::toggleItemDone,
                            onDeleteItem = viewModel::deleteItem,
                            onMoveItem = viewModel::moveItem,
                            onSelectAll = viewModel::selectAllItems,
                            onSelectNone = viewModel::selectNoneItems,
                            onMergeSelected = { viewModel.mergeSelectedItems(listItemsMap) },
                            onSplitSelectedByLineImmediate = { viewModel.splitSelectedItemsByLine(listItemsMap) },
                            onSplitItemWithText = { itemId, multilineText ->
                                viewModel.splitItemWithMultilineText(itemId, multilineText, listItemsMap)
                            },
                            onAddItem = { title -> viewModel.addNewItem(title, listItemsMap) },
                            onBulkSetDate = viewModel::setDateOnSelectedItems,
                            onBulkSetTag = viewModel::setTagOnSelectedItems,
                        )
                    }
                    is ImportUiState.Error -> {
                        ImportErrorContent(
                            state = state,
                            onTryAgain = { viewModel.returnToSourcePicker() },
                            onCancel = closeImmediately,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportSourcePickerContent(
    state: ImportUiState.SourcePicker,
    onChooseFiles: () -> Unit,
    onPasteTitleChange: (String) -> Unit,
    onPasteTextChange: (String) -> Unit,
    onParsePastedText: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Card 1: Multi-file picker (Keep, Samsung Notes, Word, Docs, PDF, MD, CSV, TXT)
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("import_files_card"),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.UploadFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.import_pick_files_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.import_pick_files_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FormatChip(text = stringResource(R.string.import_chip_keep))
                    FormatChip(text = stringResource(R.string.import_chip_samsung))
                    FormatChip(text = stringResource(R.string.import_chip_word_docs))
                    FormatChip(text = stringResource(R.string.import_chip_plain_csv))
                }

                Button(
                    onClick = onChooseFiles,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("import_choose_files_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.import_choose_files_button))
                }
            }
        }

        // Card 2: Paste text fallback
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("import_paste_card"),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentPaste,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.import_paste_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.import_paste_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    TextButton(
                        onClick = {
                            val clipText = clipboard.getText()?.text.orEmpty()
                            if (clipText.isNotBlank()) {
                                onPasteTextChange(clipText)
                            }
                        },
                        modifier = Modifier.testTag("import_paste_from_clipboard_button"),
                    ) {
                        Text(text = stringResource(R.string.import_paste_clipboard_button))
                    }
                }

                OutlinedTextField(
                    value = state.pasteTitle,
                    onValueChange = onPasteTitleChange,
                    label = { Text(text = stringResource(R.string.import_paste_list_title_label)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_paste_title_field"),
                )

                OutlinedTextField(
                    value = state.pasteText,
                    onValueChange = onPasteTextChange,
                    label = { Text(text = stringResource(R.string.import_paste_text_label)) },
                    placeholder = { Text(text = stringResource(R.string.import_paste_text_placeholder)) },
                    minLines = 5,
                    maxLines = 12,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_paste_text_field"),
                )

                FilledTonalButton(
                    onClick = onParsePastedText,
                    enabled = state.pasteText.isNotBlank(),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("import_parse_pasted_button"),
                ) {
                    Text(text = stringResource(R.string.import_review_parse_button))
                }
            }
        }

        // Tip card: Android Share directly from Google Keep, Samsung Notes, Google Docs
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp),
                )
                Text(
                    text = stringResource(R.string.import_share_tip),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun FormatChip(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun ImportParsingProgressContent(
    state: ImportUiState.Parsing,
    onCancel: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .testTag("import_parsing_card"),
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(44.dp),
                    strokeWidth = 3.5.dp,
                )
                Text(
                    text = if (state.isFileBatch && state.totalCount > 1) {
                        stringResource(
                            R.string.import_parsing_files_progress,
                            state.processedCount.coerceAtLeast(1).coerceAtMost(state.totalCount),
                            state.totalCount,
                        )
                    } else {
                        stringResource(R.string.import_parsing_single)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (state.isFileBatch && state.totalCount > 1) {
                    LinearProgressIndicator(
                        progress = {
                            (state.processedCount.toFloat() / state.totalCount.coerceAtLeast(1).toFloat())
                                .coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("import_parsing_cancel_button"),
                ) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            }
        }
    }
}

@Composable
internal fun ImportWarningsBanner(warnings: List<ImportFileWarning>) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("import_warnings_banner"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.import_skipped_files_header, warnings.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            warnings.forEach { warning ->
                Text(
                    text = "• ${warning.fileName}: ${errorReasonLabel(warning.reason)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
    }
}

@Composable
private fun ImportErrorContent(
    state: ImportUiState.Error,
    onTryAgain: () -> Unit,
    onCancel: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.errorContainer),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .testTag("import_error_card"),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.size(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.import_error_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = errorReasonLabel(state.primaryReason),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.warnings.size > 1) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        state.warnings.forEach { warning ->
                            Text(
                                text = "• ${warning.fileName}: ${errorReasonLabel(warning.reason)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("import_error_cancel_button"),
                    ) {
                        Text(text = stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = onTryAgain,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("import_error_retry_button"),
                    ) {
                        Text(text = stringResource(R.string.import_try_again_button))
                    }
                }
            }
        }
    }
}

@Composable
internal fun sourceFormatLabel(format: ImportSourceFormat): String {
    return when (format) {
        ImportSourceFormat.GOOGLE_KEEP_JSON -> stringResource(R.string.import_format_keep_json)
        ImportSourceFormat.GOOGLE_KEEP_HTML -> stringResource(R.string.import_format_keep_html)
        ImportSourceFormat.DOCX -> stringResource(R.string.import_format_docx)
        ImportSourceFormat.PDF -> stringResource(R.string.import_format_pdf)
        ImportSourceFormat.MARKDOWN -> stringResource(R.string.import_format_markdown)
        ImportSourceFormat.CSV -> stringResource(R.string.import_format_csv)
        ImportSourceFormat.HTML -> stringResource(R.string.import_format_html)
        ImportSourceFormat.PLAIN_TEXT -> stringResource(R.string.import_format_text)
        ImportSourceFormat.SHARED_TEXT -> stringResource(R.string.import_format_shared)
        ImportSourceFormat.PASTED_TEXT -> stringResource(R.string.import_format_pasted)
        ImportSourceFormat.UNSUPPORTED -> stringResource(R.string.import_format_unsupported)
    }
}

@Composable
internal fun errorReasonLabel(reason: ImportErrorReason): String {
    return when (reason) {
        ImportErrorReason.UNSUPPORTED_FORMAT -> stringResource(R.string.import_error_unsupported)
        ImportErrorReason.EMPTY_CONTENT -> stringResource(R.string.import_error_empty)
        ImportErrorReason.CORRUPTED_FILE -> stringResource(R.string.import_error_corrupted)
        ImportErrorReason.PDF_IMAGE_ONLY -> stringResource(R.string.import_error_pdf_image_only)
        ImportErrorReason.FILE_TOO_LARGE -> stringResource(R.string.import_error_too_large)
        ImportErrorReason.UNREADABLE_FILE -> stringResource(R.string.import_error_unreadable)
    }
}
