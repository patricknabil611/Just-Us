package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.R
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueDark
import com.example.ui.theme.BrandPink
import com.example.ui.theme.BrandPinkDark

/**
 * Reusable Just Us brand emblem: the signature blue half-circle and pink half rounded-square
 * separated by a subtle balanced gap. Used on the splash reveal, app lock screen, and recents curtain.
 */
@Composable
fun JustUsBrandEmblem(
    modifier: Modifier = Modifier,
    gapFactor: Float = 1f,
) {
    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val leftShapeColor = if (isDarkSurface) BrandBlueDark else BrandBlue
    val rightShapeColor = if (isDarkSurface) BrandPinkDark else BrandPink
    val emblemDescription = stringResource(R.string.cd_app_emblem)

    Canvas(
        modifier = modifier.semantics { contentDescription = emblemDescription },
    ) {
        val emblemHeight = size.height * 0.58f
        val halfWidth = emblemHeight * 0.5f
        val restingGap = emblemHeight * 0.16f
        val currentGap = restingGap * gapFactor

        val centerX = size.width / 2f
        val topY = (size.height - emblemHeight) / 2f
        val bottomY = topY + emblemHeight

        // Left half-circle
        val leftInnerX = centerX - (currentGap / 2f)
        val circleRect = Rect(
            left = leftInnerX - halfWidth,
            top = topY,
            right = leftInnerX + halfWidth,
            bottom = bottomY,
        )
        val leftPath = Path().apply {
            moveTo(leftInnerX, topY)
            arcTo(
                rect = circleRect,
                startAngleDegrees = -90f,
                sweepAngleDegrees = -180f,
                forceMoveTo = false,
            )
            close()
        }
        drawPath(path = leftPath, color = leftShapeColor)

        // Right half rounded-square
        val rightInnerX = centerX + (currentGap / 2f)
        val cornerRadius = emblemHeight * 0.23f
        val rightPath = Path().apply {
            addRoundRect(
                RoundRect(
                    left = rightInnerX,
                    top = topY,
                    right = rightInnerX + halfWidth,
                    bottom = bottomY,
                    topLeftCornerRadius = CornerRadius.Zero,
                    bottomLeftCornerRadius = CornerRadius.Zero,
                    topRightCornerRadius = CornerRadius(cornerRadius, cornerRadius),
                    bottomRightCornerRadius = CornerRadius(cornerRadius, cornerRadius),
                ),
            )
        }
        drawPath(path = rightPath, color = rightShapeColor)
    }
}
