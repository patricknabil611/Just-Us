package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.data.model.CollaboratorApproval
import com.example.data.model.Couple
import com.example.data.model.DefaultCategories
import com.example.data.model.ExtraMemberSummary
import com.example.data.model.ListCategory
import com.example.data.model.ListInvite
import com.example.data.model.ListMemberOption
import com.example.data.model.MemberRole
import com.example.data.model.SharedList
import com.example.data.model.UserProfile
import com.example.data.model.buildListMemberOptions
import com.example.ui.screens.requests.AddPersonValidationError
import com.example.ui.theme.ListColorPresets
import com.example.ui.theme.colorToHex
import com.example.ui.theme.colorToHsl
import com.example.ui.theme.hslToColor
import com.example.ui.theme.isValidHexColor
import com.example.ui.theme.normalizeHexColor
import com.example.ui.theme.parseHexColor
import com.example.ui.theme.rememberHarmonizedListColors

/**
 * Full-height Material 3 modal bottom sheet for creating a new list or editing list settings.
 * Includes emoji picker, 16 harmonized preset colors + custom HSL/Hex picker, category picker,
 * and Private switch with lock badge + owner-only toggle confirmations.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ListEditorSheet(
    existingList: SharedList?,
    currentUserId: String,
    isPaired: Boolean,
    categories: List<ListCategory>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onOpenCategoryManager: () -> Unit,
    onSave: (
        title: String,
        icon: String,
        colorHex: String,
        category: String,
        isPrivate: Boolean,
        notifyOnActivity: Boolean,
        activityNotifyUids: List<String>,
    ) -> Unit,
    currentUserProfile: UserProfile? = null,
    couple: Couple? = null,
    pendingApprovals: List<CollaboratorApproval> = emptyList(),
    isMutatingPeople: Boolean = false,
    validateAddPersonEmail: ((String) -> AddPersonValidationError?)? = null,
    onRequestAddPerson: ((email: String, onSuccess: () -> Unit) -> Unit)? = null,
    onRemoveExtraMember: ((ExtraMemberSummary) -> Unit)? = null,
    onCancelPendingRequest: ((String) -> Unit)? = null,
    isSoloMode: Boolean = false,
    soloInvites: List<ListInvite> = emptyList(),
    onAddSoloPerson: ((email: String, role: MemberRole, onSuccess: () -> Unit) -> Unit)? = null,
    onChangeSoloMemberRole: ((member: ExtraMemberSummary, newRole: MemberRole) -> Unit)? = null,
    onUpdateSoloInviteRole: ((invite: ListInvite, newRole: MemberRole) -> Unit)? = null,
    onRevokeSoloInvite: ((invite: ListInvite) -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val reduceMotion = LocalReduceMotion.current

    val isEditMode = existingList != null
    val isOwner = existingList == null || existingList.ownerUid == currentUserId
    val isSoloListInSoloMode = isSoloMode && (existingList == null || existingList.isSoloList())

    var title by remember(existingList?.id) { mutableStateOf(existingList?.title.orEmpty()) }
    var icon by remember(existingList?.id) { mutableStateOf(existingList?.icon?.ifBlank { "📝" } ?: "🛒") }
    var customEmojiText by remember(existingList?.id) { mutableStateOf("") }
    var colorHex by remember(existingList?.id) {
        mutableStateOf(normalizeHexColor(existingList?.colorHex ?: ListColorPresets.DEFAULT_HEX))
    }
    var selectedCategory by remember(existingList?.id) {
        mutableStateOf(
            existingList?.category?.ifBlank { categories.firstOrNull()?.name ?: "Other" }
                ?: (categories.firstOrNull()?.name ?: "Home"),
        )
    }
    var isPrivate by remember(existingList?.id, isSoloListInSoloMode) {
        mutableStateOf(if (isSoloListInSoloMode) false else (existingList?.isPrivate ?: false))
    }
    var notifyOnActivity by remember(existingList?.id) { mutableStateOf(existingList?.notifyOnActivity ?: false) }
    var activityNotifyUids by remember(existingList?.id) { mutableStateOf(existingList?.activityNotifyUids ?: emptyList()) }
    var showTitleError by remember { mutableStateOf(false) }

    val listMemberOptions = remember(existingList, isPrivate, currentUserProfile, couple) {
        if (currentUserProfile == null) {
            emptyList()
        } else if (existingList != null) {
            buildListMemberOptions(
                list = existingList.copy(isPrivate = isPrivate),
                myProfile = currentUserProfile,
                couple = couple,
            )
        } else {
            buildList {
                add(
                    ListMemberOption(
                        uid = currentUserProfile.uid,
                        firstName = currentUserProfile.firstName.ifBlank {
                            currentUserProfile.displayName.substringBefore(" ")
                        },
                        displayName = currentUserProfile.displayName,
                        photoUrl = currentUserProfile.photoUrl,
                        colorId = currentUserProfile.resolvedColorId(),
                        isMe = true,
                        isPartner = false,
                    ),
                )
                if (!isPrivate) {
                    val p = couple?.otherPartner(currentUserProfile.uid)
                    if (p != null) {
                        add(
                            ListMemberOption(
                                uid = p.uid,
                                firstName = p.firstName,
                                displayName = p.displayName,
                                photoUrl = p.photoUrl,
                                colorId = p.colorId,
                                isMe = false,
                                isPartner = true,
                            ),
                        )
                    }
                }
            }
        }
    }

    // Custom HSL + Hex color picker state
    val isPreset = remember(colorHex) {
        ListColorPresets.entries.any { it.hex.equals(colorHex, ignoreCase = true) }
    }
    var showCustomColorPicker by remember(existingList?.id) { mutableStateOf(!isPreset) }
    val initialHsl = remember(existingList?.id) { colorToHsl(parseHexColor(colorHex)) }
    var customHue by remember(existingList?.id) { mutableFloatStateOf(initialHsl[0]) }
    var customSat by remember(existingList?.id) { mutableFloatStateOf(initialHsl[1].coerceIn(0.25f, 1f)) }
    var customLight by remember(existingList?.id) { mutableFloatStateOf(initialHsl[2].coerceIn(0.25f, 0.72f)) }
    var hexInput by remember(existingList?.id) { mutableStateOf(colorHex) }

    // Confirmation dialogs for toggling Private OFF or back ON on an existing list
    var showConfirmShareDialog by remember { mutableStateOf(false) }
    var showConfirmPrivateDialog by remember { mutableStateOf(false) }

    val previewTokens = rememberHarmonizedListColors(colorHex)
    val animatedBannerBg by animateColorAsState(
        targetValue = previewTokens.appBarSurface,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "editor_banner_bg",
    )

    if (showConfirmShareDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmShareDialog = false },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(text = stringResource(R.string.list_make_shared_dialog_title)) },
            text = { Text(text = stringResource(R.string.list_make_shared_dialog_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        isPrivate = false
                        showConfirmShareDialog = false
                    },
                    modifier = Modifier.testTag("confirm_make_list_shared_button"),
                ) {
                    Text(text = stringResource(R.string.list_make_shared_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmShareDialog = false }) {
                    Text(text = stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    if (showConfirmPrivateDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmPrivateDialog = false },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(text = stringResource(R.string.list_make_private_dialog_title)) },
            text = { Text(text = stringResource(R.string.list_make_private_dialog_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        isPrivate = true
                        showConfirmPrivateDialog = false
                    },
                    modifier = Modifier.testTag("confirm_make_list_private_button"),
                ) {
                    Text(text = stringResource(R.string.list_make_private_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmPrivateDialog = false }) {
                    Text(text = stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = null,
        modifier = Modifier
            .fillMaxHeight(0.95f)
            .testTag("list_editor_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // Tinted header bar with live emoji + title + lock preview
            Surface(
                color = animatedBannerBg,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { if (!isSaving) onDismiss() },
                            modifier = Modifier.testTag("list_editor_close_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.settings_cancel),
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (isEditMode) R.string.list_edit_title else R.string.list_create_title,
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        AnimatedVisibility(visible = isPrivate && !isSoloListInSoloMode) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = previewTokens.accent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, previewTokens.accent.copy(alpha = 0.35f)),
                                modifier = Modifier.testTag("list_editor_private_badge"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = previewTokens.onContainer,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.list_private_badge),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = previewTokens.onContainer,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Live preview pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = previewTokens.container,
                            border = BorderStroke(1.5.dp, previewTokens.accent.copy(alpha = 0.4f)),
                            modifier = Modifier.size(54.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = icon, fontSize = 26.sp)
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title.ifBlank { stringResource(R.string.list_title_placeholder) },
                                style = MaterialTheme.typography.headlineSmall,
                                color = if (title.isBlank()) {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = localizedCategoryLabel(selectedCategory),
                                style = MaterialTheme.typography.labelLarge,
                                color = previewTokens.onContainer,
                            )
                        }
                    }
                }
            }

            // Scrollable editor form
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // 1. Title
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it.take(100)
                        showTitleError = false
                    },
                    label = { Text(stringResource(R.string.list_title_label)) },
                    placeholder = { Text(stringResource(R.string.list_title_placeholder)) },
                    singleLine = true,
                    isError = showTitleError,
                    supportingText = if (showTitleError) {
                        { Text(stringResource(R.string.list_title_error_empty)) }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("list_editor_title_input"),
                )

                // 2. Emoji / Icon picker
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.list_emoji_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DefaultCategories.listEmojis.forEach { emoji ->
                            val isSelected = icon == emoji
                            val scale by animateFloatAsState(
                                targetValue = if (isSelected) 1.08f else 1f,
                                animationSpec = JustUsMotion.responsiveSpring(reduceMotion),
                                label = "emoji_scale",
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (isSelected) previewTokens.container else MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = if (isSelected) {
                                    BorderStroke(2.dp, previewTokens.accent)
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .scale(scale)
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.RadioButton) {
                                        icon = emoji
                                        customEmojiText = ""
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(text = emoji, fontSize = 22.sp)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = customEmojiText,
                        onValueChange = { input ->
                            val trimmed = input.trim().take(4)
                            customEmojiText = trimmed
                            if (trimmed.isNotEmpty()) {
                                icon = trimmed
                            }
                        },
                        label = { Text(stringResource(R.string.list_emoji_custom_label)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                // 3. List Color Picker (16 preset colors + custom color picker)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.list_color_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = colorHex,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.testTag("list_color_picker"),
                    ) {
                        ListColorPresets.entries.forEach { preset ->
                            val swatchTokens = rememberHarmonizedListColors(preset.hex)
                            val isSelected = colorHex.equals(preset.hex, ignoreCase = true)
                            val scale by animateFloatAsState(
                                targetValue = if (isSelected) 1.12f else 1f,
                                animationSpec = JustUsMotion.responsiveSpring(reduceMotion),
                                label = "list_color_${preset.name}",
                            )
                            val cd = stringResource(R.string.cd_list_color_swatch, preset.name)

                            Box(
                                modifier = Modifier
                                    .scale(scale)
                                    .minimumInteractiveComponentSize()
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(swatchTokens.accent)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        shape = CircleShape,
                                    )
                                    .clickable(role = Role.RadioButton) {
                                        colorHex = preset.hex
                                        hexInput = preset.hex
                                        val hsl = colorToHsl(parseHexColor(preset.hex))
                                        customHue = hsl[0]
                                        customSat = hsl[1].coerceIn(0.25f, 1f)
                                        customLight = hsl[2].coerceIn(0.25f, 0.72f)
                                        showCustomColorPicker = false
                                    }
                                    .semantics {
                                        selected = isSelected
                                        contentDescription = cd
                                    }
                                    .testTag("list_color_preset_${preset.name.lowercase()}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = swatchTokens.onAccent,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        // Custom color button
                        FilterChip(
                            selected = showCustomColorPicker,
                            onClick = { showCustomColorPicker = !showCustomColorPicker },
                            label = { Text(stringResource(R.string.list_color_custom)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Palette,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .height(44.dp)
                                .testTag("list_color_custom_toggle"),
                        )
                    }

                    // Expandable custom HSL + Hex color picker
                    AnimatedVisibility(
                        visible = showCustomColorPicker,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                fun applyCustomHsl(h: Float, s: Float, l: Float) {
                                    val newHex = colorToHex(hslToColor(h, s, l))
                                    colorHex = newHex
                                    hexInput = newHex
                                }

                                Text(
                                    text = stringResource(R.string.list_color_hue),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Slider(
                                    value = customHue,
                                    onValueChange = {
                                        customHue = it
                                        applyCustomHsl(it, customSat, customLight)
                                    },
                                    valueRange = 0f..360f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = previewTokens.accent,
                                        activeTrackColor = previewTokens.accent,
                                    ),
                                )

                                Text(
                                    text = stringResource(R.string.list_color_saturation),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Slider(
                                    value = customSat,
                                    onValueChange = {
                                        customSat = it
                                        applyCustomHsl(customHue, it, customLight)
                                    },
                                    valueRange = 0.2f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = previewTokens.accent,
                                        activeTrackColor = previewTokens.accent,
                                    ),
                                )

                                Text(
                                    text = stringResource(R.string.list_color_lightness),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Slider(
                                    value = customLight,
                                    onValueChange = {
                                        customLight = it
                                        applyCustomHsl(customHue, customSat, it)
                                    },
                                    valueRange = 0.25f..0.72f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = previewTokens.accent,
                                        activeTrackColor = previewTokens.accent,
                                    ),
                                )

                                OutlinedTextField(
                                    value = hexInput,
                                    onValueChange = { raw ->
                                        val cleaned = raw.trim().take(7)
                                        hexInput = cleaned
                                        val withHash = if (cleaned.startsWith("#")) cleaned else "#$cleaned"
                                        if (isValidHexColor(withHash)) {
                                            val normalized = normalizeHexColor(withHash)
                                            colorHex = normalized
                                            val hsl = colorToHsl(parseHexColor(normalized))
                                            customHue = hsl[0]
                                            customSat = hsl[1].coerceIn(0.2f, 1f)
                                            customLight = hsl[2].coerceIn(0.25f, 0.72f)
                                        }
                                    },
                                    label = { Text(stringResource(R.string.list_color_hex_label)) },
                                    singleLine = true,
                                    shape = MaterialTheme.shapes.medium,
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(previewTokens.accent),
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                // 4. Category selector
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.list_category_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        TextButton(
                            onClick = onOpenCategoryManager,
                            modifier = Modifier.testTag("list_editor_manage_categories_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.home_manage_categories))
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        categories.forEach { cat ->
                            val isSelected = selectedCategory.equals(cat.name, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedCategory = cat.name },
                                label = {
                                    Text(text = "${cat.emoji} ${localizedCategoryLabel(cat.name)}")
                                },
                                shape = MaterialTheme.shapes.medium,
                            )
                        }
                    }
                }

                // 5. Private switch with lock badge & owner-only protection (Partner mode / partner-shared lists only)
                if (!isSoloListInSoloMode) {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = if (isPrivate) {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isPrivate) {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    },
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isPrivate) Icons.Outlined.Lock else Icons.Outlined.PeopleOutline,
                                            contentDescription = null,
                                            tint = if (isPrivate) {
                                                MaterialTheme.colorScheme.onTertiaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            },
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.list_private_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(
                                            when {
                                                !isOwner -> R.string.list_private_owner_only_note
                                                isPrivate -> R.string.list_private_helper
                                                else -> R.string.list_shared_helper
                                            },
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Switch(
                                    checked = isPrivate,
                                    enabled = isOwner && !isSaving,
                                    onCheckedChange = { wantPrivate ->
                                        if (!isEditMode) {
                                            isPrivate = wantPrivate
                                        } else if (!wantPrivate && isPrivate && isPaired) {
                                            // Private -> Shared requires explicit confirmation dialog
                                            showConfirmShareDialog = true
                                        } else if (wantPrivate && !isPrivate && isPaired) {
                                            // Shared -> Private confirmation
                                            showConfirmPrivateDialog = true
                                        } else {
                                            isPrivate = wantPrivate
                                        }
                                    },
                                    modifier = Modifier.testTag("list_editor_private_switch"),
                                )
                            }
                        }
                    }
                }

                // 6. Phase 5: Notify on activity toggle for shared lists
                if (listMemberOptions.size > 1 || (!isSoloListInSoloMode && listMemberOptions.isNotEmpty())) {
                    ActivityNotifySection(
                        isListLevel = true,
                        isPrivateList = isPrivate,
                        enabled = notifyOnActivity,
                        selectedUids = activityNotifyUids,
                        memberOptions = listMemberOptions,
                        onEnabledChange = { notifyOnActivity = it },
                        onSelectedUidsChange = { activityNotifyUids = it },
                    )
                }

                // 7. People section (partners, extra collaborators, Solo instant sharing or two-sided approval)
                if (existingList != null &&
                    currentUserProfile != null &&
                    validateAddPersonEmail != null &&
                    onRequestAddPerson != null &&
                    onRemoveExtraMember != null &&
                    onCancelPendingRequest != null
                ) {
                    ListPeopleSection(
                        list = existingList,
                        isPrivateEffective = isPrivate,
                        currentUser = currentUserProfile,
                        couple = couple,
                        pendingApprovals = pendingApprovals,
                        isMutatingPeople = isMutatingPeople,
                        validateEmail = validateAddPersonEmail,
                        onRequestAddPerson = onRequestAddPerson,
                        onRemoveExtraMember = onRemoveExtraMember,
                        onCancelPendingRequest = onCancelPendingRequest,
                        soloInvites = soloInvites,
                        onAddSoloPerson = onAddSoloPerson,
                        onChangeSoloMemberRole = onChangeSoloMemberRole,
                        onUpdateSoloInviteRole = onUpdateSoloInviteRole,
                        onRevokeSoloInvite = onRevokeSoloInvite,
                    )
                }
            }

            // Bottom primary action bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    onClick = {
                        if (title.trim().isEmpty()) {
                            showTitleError = true
                        } else {
                            val effectiveNotify = !isPrivate && notifyOnActivity
                            onSave(
                                title.trim(),
                                icon,
                                colorHex,
                                selectedCategory,
                                isPrivate,
                                effectiveNotify,
                                if (effectiveNotify) activityNotifyUids else emptyList(),
                            )
                        }
                    },
                    enabled = !isSaving,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                        .height(54.dp)
                        .testTag("list_editor_save_button"),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(text = stringResource(R.string.list_saving))
                    } else {
                        Text(
                            text = stringResource(
                                if (isEditMode) R.string.list_save_button else R.string.list_create_button,
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun localizedCategoryLabel(rawName: String): String {
    val resId = DefaultCategories.localizedResForName(rawName)
    return if (resId != null) stringResource(resId) else rawName
}
