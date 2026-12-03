package com.example.ui.screens.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueDark
import com.example.ui.theme.BrandPink
import com.example.ui.theme.BrandPinkDark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Short animated logo reveal played directly after the Android 12+ system splash screen:
 * the blue half-circle and pink half rounded-square slide together from apart, then
 * settle gracefully with the signature small B · APART gap.
 */
@Composable
fun SplashRevealScreen(
    onRevealComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f

    // 1.0f = final resting gap; > 1.0f = further apart; < 1.0f = closer during overshoot
    val gapFactor = remember { Animatable(if (reduceMotion) 1f else 3.4f) }
    val logoAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val titleAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            delay(140L)
            onRevealComplete()
        } else {
            launch {
                logoAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 220, easing = JustUsMotion.StandardEasing),
                )
            }
            // Slide together from apart to almost touching
            gapFactor.animateTo(
                targetValue = 0.55f,
                animationSpec = tween(
                    durationMillis = 360,
                    easing = JustUsMotion.EmphasizedDecelerate,
                ),
            )
            // Settle cleanly with the signature B · APART gap while wordmark fades in
            launch {
                titleAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 260, easing = JustUsMotion.StandardEasing),
                )
            }
            gapFactor.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
            delay(220L)
            onRevealComplete()
        }
    }

    val leftShapeColor = if (isDarkSurface) BrandBlueDark else BrandBlue
    val rightShapeColor = if (isDarkSurface) BrandPinkDark else BrandPink
    val emblemDescription = stringResource(R.string.cd_app_emblem)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .testTag("splash_reveal_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .size(132.dp)
                    .alpha(logoAlpha.value)
                    .semantics { contentDescription = emblemDescription },
            ) {
                val emblemHeight = size.height * 0.58f
                val halfWidth = emblemHeight * 0.5f
                val restingGap = emblemHeight * 0.16f
                val currentGap = restingGap * gapFactor.value

                val centerX = size.width / 2f
                val topY = (size.height - emblemHeight) / 2f
                val bottomY = topY + emblemHeight

                // Left half-circle sliding inward from the left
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

                // Right half rounded-square sliding inward from the right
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

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.alpha(titleAlpha.value),
            )
        }
    }
}
