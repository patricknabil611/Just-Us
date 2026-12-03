package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.motion.LocalReduceMotion

/**
 * Smooth Material 3 shimmer brush that respects the system "remove animations" setting.
 */
@Composable
fun rememberShimmerBrush(): Brush {
    val reduceMotion = LocalReduceMotion.current
    val baseColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlightColor = MaterialTheme.colorScheme.surfaceContainerLowest

    if (reduceMotion) {
        return Brush.linearGradient(listOf(baseColor, baseColor))
    }

    val transition = rememberInfiniteTransition(label = "just_us_shimmer")
    val translateX by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer_translate_x",
    )

    return Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(translateX, 0f),
        end = Offset(translateX + 340f, 180f),
    )
}

/**
 * Shimmer skeleton cards displayed on Home while lists load (no flashing spinners).
 */
@Composable
fun ListsShimmerSkeleton(
    modifier: Modifier = Modifier,
    count: Int = 3,
) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("lists_shimmer_skeleton"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        repeat(count) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(brush),
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.62f)
                                .height(18.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(brush),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(74.dp)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(brush),
                            )
                            Box(
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(brush),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shimmer skeleton rows displayed on List Detail while items load (no flashing spinners).
 */
@Composable
fun ListItemsShimmerSkeleton(
    modifier: Modifier = Modifier,
    count: Int = 5,
) {
    val brush = rememberShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("items_shimmer_skeleton"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(count) { index ->
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(brush),
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (index % 2 == 0) 0.72f else 0.54f)
                                .height(16.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(brush),
                        )
                        Box(
                            modifier = Modifier
                                .width(88.dp)
                                .height(18.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(brush),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(brush),
                    )
                }
            }
        }
    }
}
