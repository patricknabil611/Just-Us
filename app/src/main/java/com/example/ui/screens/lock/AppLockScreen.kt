package com.example.ui.screens.lock

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.security.AppLockUiState
import com.example.security.LockFeedbackKind
import com.example.ui.components.JustUsBrandEmblem
import kotlin.math.roundToInt

/**
 * Polished Material You Pro full-screen app lock overlay styled with the active dynamic
 * color scheme. Features the Just Us emblem, an animated pulsing fingerprint badge,
 * an Unlock primary CTA, and comprehensive handling for cancellation, temporary/permanent
 * lockout (with PIN/password fallback), biometric enrollment changes, and removed screen locks.
 */
@Composable
fun AppLockScreen(
    state: AppLockUiState,
    onRequestUnlock: (forceDeviceCredentialOnly: Boolean) -> Unit,
    onOpenSystemSecuritySettings: () -> Unit,
    onDisableAppLockRecovery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Prevent hardware/gesture back from bypassing the lock screen
    BackHandler(enabled = true) { /* Stay securely locked */ }

    val reduceMotion = LocalReduceMotion.current
    val haptics = LocalHapticFeedback.current
    val shakeOffset = remember { Animatable(0f) }

    // Trigger subtle horizontal shake & haptic feedback on failed attempts
    LaunchedEffect(state.failedAttemptCount) {
        if (state.failedAttemptCount > 0) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            if (!reduceMotion) {
                for (target in listOf(-14f, 14f, -10f, 10f, -4f, 0f)) {
                    shakeOffset.animateTo(target, animationSpec = tween(42))
                }
            }
        }
    }

    // Auto-launch BiometricPrompt once when lock screen appears (unless cancelled/locked out)
    LaunchedEffect(
        state.isAppLocked,
        state.autoPromptSuppressed,
        state.deviceHasNoScreenLock,
        state.lockoutRemainingSeconds,
        state.feedbackKind,
    ) {
        val blockedByEdgeCase = state.autoPromptSuppressed ||
            state.deviceHasNoScreenLock ||
            state.lockoutRemainingSeconds > 0 ||
            state.feedbackKind == LockFeedbackKind.PERMANENT_LOCKOUT
        if (state.isAppLocked && !blockedByEdgeCase && !state.isAuthPromptInProgress) {
            onRequestUnlock(false)
        }
    }

    val isErrorState = state.feedbackKind == LockFeedbackKind.FAILED_ATTEMPT ||
        state.feedbackKind == LockFeedbackKind.TEMPORARY_LOCKOUT ||
        state.feedbackKind == LockFeedbackKind.PERMANENT_LOCKOUT ||
        state.feedbackKind == LockFeedbackKind.NO_DEVICE_SECURITY
    val isWarningState = state.feedbackKind == LockFeedbackKind.BIOMETRIC_CHANGED

    val backdropGradient = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.surfaceContainerLow,
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f),
        ),
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backdropGradient)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .testTag("app_lock_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Signature Just Us icon + Locked pill
            JustUsBrandEmblem(
                modifier = Modifier.size(96.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.app_lock_badge),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = stringResource(R.string.app_lock_headline),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.app_lock_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(36.dp))

            // Animated Fingerprint Emblem
            Box(
                modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
                contentAlignment = Alignment.Center,
            ) {
                AnimatedFingerprintBadge(
                    isError = isErrorState,
                    isWarning = isWarningState,
                    enabled = !state.deviceHasNoScreenLock && !state.isAuthPromptInProgress,
                    onClick = {
                        val usePin = state.lockoutRemainingSeconds > 0 ||
                            state.feedbackKind == LockFeedbackKind.PERMANENT_LOCKOUT
                        onRequestUnlock(usePin)
                    },
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Status / Edge-Case Feedback Banner
            val feedbackText = resolveFeedbackMessage(state)
            AnimatedVisibility(
                visible = feedbackText != null,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                if (feedbackText != null) {
                    val bannerContainer = when {
                        isErrorState -> MaterialTheme.colorScheme.errorContainer
                        isWarningState -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    val bannerContent = when {
                        isErrorState -> MaterialTheme.colorScheme.onErrorContainer
                        isWarningState -> MaterialTheme.colorScheme.onTertiaryContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = bannerContainer,
                        contentColor = bannerContent,
                        border = BorderStroke(1.dp, bannerContent.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 20.dp)
                            .testTag("app_lock_feedback_banner"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (isErrorState || isWarningState) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Text(
                                text = feedbackText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = bannerContent,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Primary & Fallback Action Buttons
            if (state.deviceHasNoScreenLock) {
                Button(
                    onClick = onOpenSystemSecuritySettings,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("app_lock_open_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.security_open_system_settings),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onDisableAppLockRecovery,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("app_lock_disable_recovery_button"),
                ) {
                    Text(text = stringResource(R.string.app_lock_turn_off_recovery))
                }
            } else {
                val biometricLockedOut = state.lockoutRemainingSeconds > 0 ||
                    state.feedbackKind == LockFeedbackKind.PERMANENT_LOCKOUT

                Button(
                    onClick = { onRequestUnlock(biometricLockedOut) },
                    enabled = !state.isAuthPromptInProgress,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("app_lock_unlock_button"),
                ) {
                    Icon(
                        imageVector = if (biometricLockedOut) Icons.Outlined.Key else Icons.Outlined.Fingerprint,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (biometricLockedOut) {
                                R.string.app_lock_use_pin_button
                            } else {
                                R.string.app_lock_unlock_button
                            },
                        ),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                if (!biometricLockedOut && state.feedbackKind == LockFeedbackKind.BIOMETRIC_CHANGED) {
                    Spacer(modifier = Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = { onRequestUnlock(true) },
                        enabled = !state.isAuthPromptInProgress,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("app_lock_pin_fallback_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Key,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.app_lock_use_pin_button))
                    }
                }
            }
        }
    }
}

/**
 * Animated concentric pulsing fingerprint icon styled with the active dynamic color scheme.
 */
@Composable
fun AnimatedFingerprintBadge(
    isError: Boolean,
    isWarning: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    onContainerColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current

    val targetContainer = when {
        isError -> MaterialTheme.colorScheme.errorContainer
        isWarning -> MaterialTheme.colorScheme.tertiaryContainer
        else -> containerColor
    }
    val targetContent = when {
        isError -> MaterialTheme.colorScheme.onErrorContainer
        isWarning -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> onContainerColor
    }
    val targetRing = when {
        isError -> MaterialTheme.colorScheme.error
        isWarning -> MaterialTheme.colorScheme.tertiary
        else -> accentColor
    }

    val animatedContainer by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "fp_container",
    )
    val animatedContent by animateColorAsState(
        targetValue = targetContent,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "fp_content",
    )
    val animatedRing by animateColorAsState(
        targetValue = targetRing,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "fp_ring",
    )

    val outerScale: Float
    val outerAlpha: Float
    val innerPulseScale: Float
    if (reduceMotion) {
        outerScale = 1.0f
        outerAlpha = 0.14f
        innerPulseScale = 1.0f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "fingerprint_pulse")
        outerScale = infiniteTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.24f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "fp_outer_scale",
        ).value
        outerAlpha = infiniteTransition.animateFloat(
            initialValue = 0.34f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "fp_outer_alpha",
        ).value
        innerPulseScale = infiniteTransition.animateFloat(
            initialValue = 0.98f,
            targetValue = 1.05f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "fp_inner_scale",
        ).value
    }

    Box(
        modifier = modifier.size(136.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Expanding outer ripple halo
        Box(
            modifier = Modifier
                .size(116.dp)
                .scale(outerScale)
                .alpha(outerAlpha)
                .background(color = animatedRing, shape = CircleShape),
        )
        // Soft mid tonal ring
        Box(
            modifier = Modifier
                .size(106.dp)
                .scale(innerPulseScale)
                .background(color = animatedContainer.copy(alpha = 0.55f), shape = CircleShape),
        )
        // Core clickable fingerprint circle
        Surface(
            shape = CircleShape,
            color = animatedContainer,
            contentColor = animatedContent,
            tonalElevation = 4.dp,
            shadowElevation = 2.dp,
            border = BorderStroke(1.5.dp, animatedRing.copy(alpha = 0.35f)),
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.app_lock_unlock_button),
                    onClick = onClick,
                )
                .testTag("animated_fingerprint_button"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Fingerprint,
                    contentDescription = stringResource(R.string.cd_fingerprint_unlock),
                    tint = animatedContent,
                    modifier = Modifier.size(44.dp),
                )
            }
        }
    }
}

/**
 * Opaque tonal privacy veil displayed when window focus leaves the app while App Lock is enabled,
 * preventing private list previews from leaking into Android's recent-apps switcher.
 */
@Composable
fun PrivacyRecentsCurtain(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .testTag("privacy_recents_curtain"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            JustUsBrandEmblem(modifier = Modifier.size(104.dp))
            Text(
                text = stringResource(R.string.app_lock_privacy_curtain_label),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Full-pane lock gate shown when opening a Private list while "Require authentication to open
 * private lists" is enabled — even when the app itself is already unlocked.
 */
@Composable
fun PrivateListLockedGate(
    listTitle: String,
    listIcon: String,
    accentColor: Color,
    containerColor: Color,
    onContainerColor: Color,
    feedbackMessage: String?,
    isError: Boolean,
    usePinFallback: Boolean,
    isAuthInProgress: Boolean,
    onBack: () -> Unit,
    onRequestUnlock: (forceDeviceCredentialOnly: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("private_list_lock_gate"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("private_list_lock_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = CircleShape,
                    color = containerColor,
                    modifier = Modifier.size(64.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = listIcon.ifBlank { "🔒" }, fontSize = 28.sp)
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.private_list_locked_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.private_list_locked_subtitle, listTitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(30.dp))

                AnimatedFingerprintBadge(
                    isError = isError,
                    isWarning = false,
                    enabled = !isAuthInProgress,
                    accentColor = accentColor,
                    containerColor = containerColor,
                    onContainerColor = onContainerColor,
                    onClick = { onRequestUnlock(usePinFallback) },
                )

                Spacer(modifier = Modifier.height(24.dp))

                if (!feedbackMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isError) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp),
                    ) {
                        Text(
                            text = feedbackMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isError) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }

                Button(
                    onClick = { onRequestUnlock(usePinFallback) },
                    enabled = !isAuthInProgress,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("private_list_unlock_button"),
                ) {
                    Icon(
                        imageVector = if (usePinFallback) Icons.Outlined.Key else Icons.Outlined.Fingerprint,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (usePinFallback) {
                                R.string.app_lock_use_pin_button
                            } else {
                                R.string.private_list_unlock_button
                            },
                        ),
                    )
                }
            }
        }
    }
}

/**
 * Informative Material 3 dialog shown when the user tries to enable App Lock or Private List Lock
 * on a device that has no fingerprint, face, PIN, pattern, or password configured.
 */
@Composable
fun NoDeviceSecurityDialog(
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(text = stringResource(R.string.security_no_lock_dialog_title))
        },
        text = {
            Text(text = stringResource(R.string.security_no_lock_dialog_body))
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onOpenSettings()
                },
                modifier = Modifier.testTag("no_security_open_settings_button"),
            ) {
                Text(text = stringResource(R.string.security_open_system_settings))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("no_security_dismiss_button"),
            ) {
                Text(text = stringResource(R.string.settings_cancel))
            }
        },
    )
}

@Composable
private fun resolveFeedbackMessage(state: AppLockUiState): String? {
    return when (state.feedbackKind) {
        LockFeedbackKind.NONE -> null
        LockFeedbackKind.CANCELLED -> stringResource(R.string.app_lock_cancelled_message)
        LockFeedbackKind.FAILED_ATTEMPT -> stringResource(R.string.app_lock_failed_attempt_message)
        LockFeedbackKind.TEMPORARY_LOCKOUT -> stringResource(
            R.string.app_lock_temp_lockout_message,
            state.lockoutRemainingSeconds.coerceAtLeast(1),
        )
        LockFeedbackKind.PERMANENT_LOCKOUT -> stringResource(R.string.app_lock_perm_lockout_message)
        LockFeedbackKind.BIOMETRIC_CHANGED -> stringResource(R.string.app_lock_biometric_changed_message)
        LockFeedbackKind.NO_DEVICE_SECURITY -> stringResource(R.string.app_lock_no_security_message)
        LockFeedbackKind.GENERIC_ERROR -> state.feedbackDetail?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.app_lock_cancelled_message)
    }
}
