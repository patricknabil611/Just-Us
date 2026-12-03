package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R

/**
 * Vector canvas rendering of the Just Us "B · APART" emblem:
 * left half-circle and right half rounded-square separated by a crisp gap.
 * Always drawn left-to-right to preserve brand geometry across LTR and RTL locales.
 */
@Composable
fun JustUsEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    leftColor: Color = MaterialTheme.colorScheme.primary,
    rightColor: Color = MaterialTheme.colorScheme.tertiary,
) {
    val description = stringResource(R.string.cd_app_emblem)
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description },
    ) {
        val canvasWidth = this.size.width
        val canvasHeight = this.size.height
        val emblemHeight = canvasHeight * 0.72f
        val halfWidth = emblemHeight * 0.5f
        val gap = emblemHeight * 0.15f
        val totalWidth = (halfWidth * 2f) + gap

        val startX = (canvasWidth - totalWidth) / 2f
        val topY = (canvasHeight - emblemHeight) / 2f
        val bottomY = topY + emblemHeight

        // Left half-circle (curved on the left, flat vertical inner edge)
        val leftCenterX = startX + halfWidth
        val circleRect = Rect(
            left = leftCenterX - halfWidth,
            top = topY,
            right = leftCenterX + halfWidth,
            bottom = bottomY,
        )
        val leftPath = Path().apply {
            moveTo(leftCenterX, topY)
            arcTo(
                rect = circleRect,
                startAngleDegrees = -90f,
                sweepAngleDegrees = -180f,
                forceMoveTo = false,
            )
            close()
        }
        drawPath(path = leftPath, color = leftColor)

        // Right half rounded-square (flat vertical inner edge, generously rounded outer corners)
        val rightStartX = leftCenterX + gap
        val cornerRadius = emblemHeight * 0.23f
        val rightPath = Path().apply {
            addRoundRect(
                RoundRect(
                    left = rightStartX,
                    top = topY,
                    right = rightStartX + halfWidth,
                    bottom = bottomY,
                    topLeftCornerRadius = CornerRadius.Zero,
                    bottomLeftCornerRadius = CornerRadius.Zero,
                    topRightCornerRadius = CornerRadius(cornerRadius, cornerRadius),
                    bottomRightCornerRadius = CornerRadius(cornerRadius, cornerRadius),
                ),
            )
        }
        drawPath(path = rightPath, color = rightColor)
    }
}
