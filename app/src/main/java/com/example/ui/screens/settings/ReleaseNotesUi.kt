package com.example.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.data.releasenotes.ReleaseNoteEntry
import com.example.ui.components.JustUsBrandEmblem
import kotlinx.coroutines.delay

/**
 * Animated "What's new in vX.Y" Material 3 modal bottom sheet shown automatically
 * on first launch after an update, with New / Improved / Fixed sections and a "Got it" button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewBottomSheet(
    entry: ReleaseNoteEntry,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val reduceMotion = LocalReduceMotion.current
    var headerRevealed by remember { mutableStateOf(reduceMotion) }
    var bodyRevealed by remember { mutableStateOf(reduceMotion) }

    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            delay(60L)
            headerRevealed = true
            delay(110L)
            bodyRevealed = true
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag("whats_new_bottom_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AnimatedVisibility(
                visible = headerRevealed,
                enter = if (reduceMotion) {
                    fadeIn(JustUsMotion.fastTween(true))
                } else {
                    fadeIn(JustUsMotion.fastTween(false)) +
                        slideInVertically(JustUsMotion.responsiveSpring(false)) { it / 3 }
                },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(56.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            JustUsBrandEmblem(modifier = Modifier.size(40.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.whats_new_title, entry.versionName),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("whats_new_title"),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.whats_new_subtitle, entry.versionCode, entry.date),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = bodyRevealed,
                enter = if (reduceMotion) {
                    fadeIn(JustUsMotion.fastTween(true))
                } else {
                    fadeIn(JustUsMotion.fastTween(false, JustUsMotion.DURATION_MEDIUM_MS)) +
                        slideInVertically(JustUsMotion.responsiveSpring(false)) { it / 5 }
                },
            ) {
                ReleaseNoteCategoriesBlock(entry = entry)
            }

            Button(
                onClick = onDismiss,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 16.dp)
                    .height(52.dp)
                    .testTag("whats_new_got_it_button"),
            ) {
                Text(
                    text = stringResource(R.string.whats_new_got_it),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Full release notes history modal bottom sheet opened from Settings > About > Release notes.
 * Displays all versions newest first in an animated expandable accordion list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReleaseNotesHistorySheet(
    entries: List<ReleaseNoteEntry>,
    currentVersionCode: Int,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val reduceMotion = LocalReduceMotion.current
    val expandedVersions = remember(entries) {
        mutableStateMapOf<Int, Boolean>().apply {
            entries.firstOrNull()?.let { put(it.versionCode, true) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag("release_notes_history_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.release_notes_history_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.release_notes_history_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (entries.isEmpty()) {
                Text(
                    text = stringResource(R.string.release_notes_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                entries.forEach { entry ->
                    val isExpanded = expandedVersions[entry.versionCode] == true
                    val isCurrent = entry.versionCode == currentVersionCode
                    val chevronRotation by animateFloatAsState(
                        targetValue = if (isExpanded) 180f else 0f,
                        animationSpec = JustUsMotion.responsiveSpring(reduceMotion),
                        label = "release_note_chevron_${entry.versionCode}",
                    )

                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = if (isExpanded) 2.dp else 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("release_note_card_${entry.versionCode}"),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.extraLarge)
                                    .clickable(role = Role.Button) {
                                        expandedVersions[entry.versionCode] = !isExpanded
                                    }
                                    .minimumInteractiveComponentSize()
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                                    .testTag("release_note_header_${entry.versionCode}"),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "v${entry.versionName}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        if (isCurrent) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.release_notes_latest_badge),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.whats_new_subtitle, entry.versionCode, entry.date),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .rotate(chevronRotation),
                                )
                            }

                            AnimatedVisibility(
                                visible = isExpanded,
                                enter = if (reduceMotion) {
                                    fadeIn(JustUsMotion.fastTween(true))
                                } else {
                                    expandVertically(JustUsMotion.responsiveSpring(false)) +
                                        fadeIn(JustUsMotion.fastTween(false))
                                },
                                exit = if (reduceMotion) {
                                    fadeOut(JustUsMotion.fastTween(true))
                                } else {
                                    shrinkVertically(JustUsMotion.responsiveSpring(false)) +
                                        fadeOut(JustUsMotion.fastTween(false, 120))
                                },
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                ) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(bottom = 12.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                    ReleaseNoteCategoriesBlock(entry = entry)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ReleaseNoteCategoriesBlock(entry: ReleaseNoteEntry) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (entry.newItems.isNotEmpty()) {
            ReleaseNoteCategoryGroup(
                label = stringResource(R.string.release_notes_section_new),
                icon = Icons.Outlined.AutoAwesome,
                badgeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                badgeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                items = entry.newItems,
            )
        }
        if (entry.improvedItems.isNotEmpty()) {
            ReleaseNoteCategoryGroup(
                label = stringResource(R.string.release_notes_section_improved),
                icon = Icons.Outlined.TrendingUp,
                badgeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                badgeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                items = entry.improvedItems,
            )
        }
        if (entry.fixedItems.isNotEmpty()) {
            ReleaseNoteCategoryGroup(
                label = stringResource(R.string.release_notes_section_fixed),
                icon = Icons.Outlined.Build,
                badgeContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                badgeContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                items = entry.fixedItems,
            )
        }
    }
}

@Composable
private fun ReleaseNoteCategoryGroup(
    label: String,
    icon: ImageVector,
    badgeContainerColor: Color,
    badgeContentColor: Color,
    items: List<String>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = badgeContainerColor,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeContentColor,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeContentColor,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEach { bullet ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 7.dp, end = 10.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(badgeContentColor.copy(alpha = 0.7f)),
                    )
                    Text(
                        text = bullet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
