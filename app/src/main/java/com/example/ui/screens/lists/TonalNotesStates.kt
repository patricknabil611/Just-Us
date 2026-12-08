package com.example.ui.screens.lists

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.motion.LocalReduceMotion
import com.example.ui.theme.LocalTonalNotesColors

/**
 * Shimmer loading skeleton tailored for the Tonal Notes list screen.
 * Honors [LocalReduceMotion] by rendering clean static placeholders when motion is reduced.
 */
@Composable
fun TonalNotesLoadingSkeleton(
    modifier: Modifier = Modifier,
) {
    val tonalColors = LocalTonalNotesColors.current
    val reduceMotion = LocalReduceMotion.current

    val brush = if (reduceMotion) {
        Brush.linearGradient(listOf(tonalColors.shimmerBase, tonalColors.shimmerBase))
    } else {
        val transition = rememberInfiniteTransition(label = "tonal_shimmer")
        val offset by transition.animateFloat(
            initialValue = 0f,
            targetValue = 900f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200),
                repeatMode = RepeatMode.Restart,
            ),
            label = "tonal_shimmer_offset",
        )
        Brush.linearGradient(
            colors = listOf(
                tonalColors.shimmerBase,
                tonalColors.shimmerHighlight,
                tonalColors.shimmerBase,
            ),
            start = Offset(offset - 300f, 0f),
            end = Offset(offset, 120f),
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .testTag("tonal_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Title placeholder
        Box(
            modifier = Modifier
                .fillMaxWidth(0.58f)
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(brush),
        )
        // Summary + ring placeholder
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(124.dp)
                    .height(16.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(brush),
            )
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(brush),
            )
        }
        // Filter chips placeholder
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(52.dp, 64.dp, 78.dp, 60.dp).forEach { w ->
                Box(
                    modifier = Modifier
                        .width(w)
                        .height(32.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(brush),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        // Tonal note rows placeholder
        listOf(0.86f, 0.72f, 0.92f, 0.64f, 0.80f).forEachIndexed { idx, fraction ->
            val indent = if (idx == 2) 30.dp else 0.dp
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = indent)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(brush)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(tonalColors.paperBackground.copy(alpha = 0.55f)),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction * 0.7f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(tonalColors.paperBackground.copy(alpha = 0.55f)),
                )
            }
        }
    }
}

/**
 * Calm Tonal Notes empty state with a soft icon and "Add your first item" cue pointing
 * cleanly down toward the inline "+ Add item" row.
 */
@Composable
fun TonalNotesEmptyState(
    canEditItems: Boolean,
    onStartAdding: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tonalColors = LocalTonalNotesColors.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = canEditItems, role = Role.Button, onClick = onStartAdding)
            .padding(horizontal = 24.dp, vertical = 28.dp)
            .testTag("list_detail_empty_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = tonalColors.paperSurfaceElevated,
            modifier = Modifier.size(56.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.EditNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
            }
        }

        Text(
            text = stringResource(R.string.tonal_empty_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )

        if (canEditItems) {
            Icon(
                imageVector = Icons.Rounded.ArrowDownward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Compact empty state shown when a specific filter chip (You / Partner / Done) has no matching items.
 */
@Composable
fun TonalNotesFilteredEmptyState(
    filter: TonalNotesFilter,
    modifier: Modifier = Modifier,
) {
    val messageRes = when (filter) {
        TonalNotesFilter.YOU -> R.string.tonal_filter_empty_you
        TonalNotesFilter.PARTNER -> R.string.tonal_filter_empty_partner
        TonalNotesFilter.DONE -> R.string.tonal_filter_empty_done
        TonalNotesFilter.ALL -> R.string.tonal_empty_title
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 28.dp)
            .testTag("tonal_filtered_empty_state"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(messageRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Subtle inline suggestion displayed beneath an active parent when all of its sub-items are done.
 */
@Composable
fun TonalAllSubItemsDoneBanner(
    onMarkParentDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tonalColors = LocalTonalNotesColors.current

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tonalColors.paperSurfaceElevated,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 30.dp, top = 2.dp, bottom = 2.dp)
            .testTag("tonal_all_subitems_done_banner"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircleOutline,
                    contentDescription = null,
                    tint = tonalColors.progressIndicator,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.tonal_all_subitems_done_prompt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = onMarkParentDone,
                modifier = Modifier.testTag("tonal_mark_parent_done_button"),
            ) {
                Text(
                    text = stringResource(R.string.tonal_mark_parent_done_action),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
