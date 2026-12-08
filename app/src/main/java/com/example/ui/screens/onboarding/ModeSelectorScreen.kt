package com.example.ui.screens.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.core.ui.JustUsHaptics
import com.example.data.model.AppMode
import com.example.ui.components.JustUsEmblem

/**
 * Full-screen first-open mode selector shown right after first Google sign-in (before onboarding)
 * and once on first open after updating for existing users who have no saved mode yet.
 */
@Composable
fun ModeSelectorScreen(
    initialMode: AppMode = AppMode.PARTNER,
    isSaving: Boolean,
    errorMessage: String?,
    onContinue: (AppMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedMode by remember(initialMode) { mutableStateOf(initialMode) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("mode_selector_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 2.dp,
                    modifier = Modifier.size(84.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        JustUsEmblem(size = 54.dp)
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = stringResource(R.string.mode_selector_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("mode_selector_title"),
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.mode_selector_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(28.dp))

                ModeSelectionCards(
                    selectedMode = selectedMode,
                    onSelectMode = { selectedMode = it },
                    enabled = !isSaving,
                )

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
            }

            Button(
                onClick = { onContinue(selectedMode) },
                enabled = !isSaving,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("mode_selector_continue_button"),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(text = stringResource(R.string.mode_selector_saving))
                } else {
                    Text(
                        text = stringResource(R.string.mode_selector_continue),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

/**
 * Reusable pair of animated Material 3 selectable mode cards (Partner mode / Solo mode)
 * used on both [ModeSelectorScreen] and [SwitchModeBottomSheet].
 */
@Composable
fun ModeSelectionCards(
    selectedMode: AppMode,
    onSelectMode: (AppMode) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ModeOptionCard(
            title = stringResource(R.string.mode_partner_title),
            description = stringResource(R.string.mode_partner_description),
            selectedIcon = Icons.Rounded.Favorite,
            unselectedIcon = Icons.Outlined.FavoriteBorder,
            isSelected = selectedMode == AppMode.PARTNER,
            enabled = enabled,
            onClick = { onSelectMode(AppMode.PARTNER) },
            testTag = "mode_card_partner",
        )
        ModeOptionCard(
            title = stringResource(R.string.mode_solo_title),
            description = stringResource(R.string.mode_solo_description),
            selectedIcon = Icons.Rounded.Person,
            unselectedIcon = Icons.Outlined.PersonOutline,
            isSelected = selectedMode == AppMode.SOLO,
            enabled = enabled,
            onClick = { onSelectMode(AppMode.SOLO) },
            testTag = "mode_card_solo",
        )
    }
}

@Composable
private fun ModeOptionCard(
    title: String,
    description: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val reduceMotion = LocalReduceMotion.current
    val view = LocalView.current

    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.015f else 1f,
        animationSpec = JustUsMotion.responsiveSpring(reduceMotion),
        label = "${testTag}_scale",
    )
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "${testTag}_container",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "${testTag}_border",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isSelected) 2.dp else 1.dp,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "${testTag}_border_width",
    )
    val iconContainerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "${testTag}_icon_bg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        },
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "${testTag}_icon_tint",
    )

    val titleColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val bodyColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
        tonalElevation = if (isSelected) 4.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(MaterialTheme.shapes.extraLarge)
            .clickable(enabled = enabled, role = Role.RadioButton) {
                JustUsHaptics.lightTap(view)
                onClick()
            }
            .semantics { selected = isSelected }
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = iconContainerColor,
                modifier = Modifier.size(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isSelected) selectedIcon else unselectedIcon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = bodyColor,
                )
            }

            if (isSelected) {
                Spacer(modifier = Modifier.width(10.dp))
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/**
 * Bottom sheet opened from Settings > Account > "App mode" showing the same two selectable cards
 * and a "Switch mode" button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwitchModeBottomSheet(
    currentMode: AppMode,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onRequestSwitchTo: (AppMode) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pickedMode by remember(currentMode) { mutableStateOf(currentMode) }
    val hasChanged = pickedMode != currentMode

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag("switch_mode_bottom_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.mode_switch_sheet_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.mode_switch_sheet_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            ModeSelectionCards(
                selectedMode = pickedMode,
                onSelectMode = { pickedMode = it },
                enabled = !isSaving,
            )

            Button(
                onClick = { onRequestSwitchTo(pickedMode) },
                enabled = hasChanged && !isSaving,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("switch_mode_confirm_button"),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(text = stringResource(R.string.mode_selector_saving))
                } else {
                    Text(
                        text = stringResource(R.string.mode_switch_action_button),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

/**
 * Confirmation dialog explaining exactly what changes when switching modes, reassuring the user
 * that no lists or items are ever deleted.
 */
@Composable
fun ModeSwitchConfirmDialog(
    targetMode: AppMode,
    isPaired: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val titleRes = if (targetMode == AppMode.SOLO) {
        R.string.mode_switch_to_solo_dialog_title
    } else {
        R.string.mode_switch_to_partner_dialog_title
    }
    val bodyRes = when {
        targetMode == AppMode.SOLO -> R.string.mode_switch_to_solo_dialog_body
        isPaired -> R.string.mode_switch_to_partner_already_paired_body
        else -> R.string.mode_switch_to_partner_dialog_body
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(text = stringResource(titleRes)) },
        text = { Text(text = stringResource(bodyRes)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("mode_switch_dialog_confirm_button"),
            ) {
                Text(text = stringResource(R.string.mode_switch_action_button))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("mode_switch_dialog_cancel_button"),
            ) {
                Text(text = stringResource(R.string.settings_cancel))
            }
        },
    )
}
