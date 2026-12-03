package com.example.core.motion

import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Provides whether the user enabled the Android "Remove animations" accessibility setting.
 */
val LocalReduceMotion = compositionLocalOf { false }

/**
 * Reads Android's system animator duration scale and returns true when animations are disabled.
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
            scale == 0f
        } catch (_: Throwable) {
            false
        }
    }
}

/**
 * Centralized Material 3 motion curves and transitions.
 * Fast, non-blocking, RTL-aware, and strictly honors [LocalReduceMotion].
 */
object JustUsMotion {

    // Material 3 emphasized decelerate & standard easing curves
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val StandardEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    const val DURATION_SHORT_MS = 180
    const val DURATION_MEDIUM_MS = 260

    fun <T> responsiveSpring(reduceMotion: Boolean): FiniteAnimationSpec<T> {
        return if (reduceMotion) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            )
        }
    }

    fun <T> fastTween(reduceMotion: Boolean, durationMillis: Int = DURATION_SHORT_MS): FiniteAnimationSpec<T> {
        return if (reduceMotion) {
            snap()
        } else {
            tween(durationMillis = durationMillis, easing = StandardEasing)
        }
    }

    /**
     * Material 3 Shared Axis X enter transition, automatically mirrored for RTL layouts.
     */
    fun sharedAxisXEnter(
        forward: Boolean,
        isRtl: Boolean,
        reduceMotion: Boolean,
    ): EnterTransition {
        if (reduceMotion) return EnterTransition.None
        val direction = if (forward) 1 else -1
        val rtlSign = if (isRtl) -1 else 1
        val offsetFraction = 0.08f * direction * rtlSign
        return slideInHorizontally(
            animationSpec = tween(DURATION_MEDIUM_MS, easing = EmphasizedDecelerate),
            initialOffsetX = { fullWidth -> (fullWidth * offsetFraction).toInt() },
        ) + fadeIn(
            animationSpec = tween(DURATION_SHORT_MS, easing = StandardEasing),
        )
    }

    /**
     * Material 3 Shared Axis X exit transition, automatically mirrored for RTL layouts.
     */
    fun sharedAxisXExit(
        forward: Boolean,
        isRtl: Boolean,
        reduceMotion: Boolean,
    ): ExitTransition {
        if (reduceMotion) return ExitTransition.None
        val direction = if (forward) -1 else 1
        val rtlSign = if (isRtl) -1 else 1
        val offsetFraction = 0.06f * direction * rtlSign
        return slideOutHorizontally(
            animationSpec = tween(DURATION_SHORT_MS, easing = StandardEasing),
            targetOffsetX = { fullWidth -> (fullWidth * offsetFraction).toInt() },
        ) + fadeOut(
            animationSpec = tween(DURATION_SHORT_MS / 2, easing = StandardEasing),
        )
    }

    /**
     * Material 3 Fade-Through enter transition for top-level destinations or content reveals.
     */
    fun fadeThroughEnter(reduceMotion: Boolean): EnterTransition {
        if (reduceMotion) return EnterTransition.None
        return fadeIn(
            animationSpec = tween(DURATION_MEDIUM_MS, easing = EmphasizedDecelerate),
        ) + scaleIn(
            initialScale = 0.96f,
            animationSpec = tween(DURATION_MEDIUM_MS, easing = EmphasizedDecelerate),
        )
    }

    /**
     * Material 3 Fade-Through exit transition.
     */
    fun fadeThroughExit(reduceMotion: Boolean): ExitTransition {
        if (reduceMotion) return ExitTransition.None
        return fadeOut(
            animationSpec = tween(DURATION_SHORT_MS / 2, easing = StandardEasing),
        )
    }

    /**
     * Material 3 Container-Transform style enter transition for opening a shared list or deep link.
     */
    fun containerTransformEnter(reduceMotion: Boolean): EnterTransition {
        if (reduceMotion) return EnterTransition.None
        return scaleIn(
            initialScale = 0.88f,
            animationSpec = tween(DURATION_CONTAINER_MS, easing = EmphasizedDecelerate),
        ) + fadeIn(
            animationSpec = tween(DURATION_SHORT_MS, easing = StandardEasing),
        )
    }

    /**
     * Material 3 Container-Transform style exit transition when collapsing back from a list.
     */
    fun containerTransformExit(reduceMotion: Boolean): ExitTransition {
        if (reduceMotion) return ExitTransition.None
        return scaleOut(
            targetScale = 0.90f,
            animationSpec = tween(DURATION_MEDIUM_MS, easing = StandardEasing),
        ) + fadeOut(
            animationSpec = tween(DURATION_SHORT_MS, easing = StandardEasing),
        )
    }

    const val DURATION_CONTAINER_MS = 300
}
