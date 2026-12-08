package com.example.ui.screens.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Seamless continuation of the Android 12+ system splash screen showing the
 * "Letters in Shapes" Just Us brand icon on the matching lavender/dark backdrop.
 */
@Composable
fun SplashRevealScreen(
    onRevealComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val logoScale = remember { Animatable(if (reduceMotion) 1f else 0.92f) }
    val logoAlpha = remember { Animatable(if (reduceMotion) 1f else 0.85f) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            delay(140L)
            onRevealComplete()
        } else {
            launch {
                logoAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 200,
                        easing = JustUsMotion.StandardEasing,
                    ),
                )
            }
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 260,
                    easing = JustUsMotion.EmphasizedDecelerate,
                ),
            )
            delay(180L)
            onRevealComplete()
        }
    }

    val splashBackground = colorResource(
        if (isDarkSurface) R.color.splash_bg_dark else R.color.splash_bg_light,
    )
    val logoRes = if (isDarkSurface) R.drawable.ic_just_us_logo_dark else R.drawable.ic_just_us_logo
    val emblemDescription = stringResource(R.string.cd_app_emblem)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(splashBackground)
            .testTag("splash_reveal_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = logoRes),
            contentDescription = emblemDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .width(168.dp)
                .height(140.dp)
                .graphicsLayer {
                    scaleX = logoScale.value
                    scaleY = logoScale.value
                    alpha = logoAlpha.value
                },
        )
    }
}
