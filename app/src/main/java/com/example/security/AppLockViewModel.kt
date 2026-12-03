package com.example.security

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.AppLockTimeout
import com.example.data.preferences.UserPreferences
import com.example.notifications.LocalReminderStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Lightweight process-wide mirror of whether the app lock screen is currently active,
 * read by notification services so locked sessions never display sensitive foreground banners.
 */
object AppLockStatusMirror {
    @Volatile
    var isAppLocked: Boolean = false
}

/**
 * Typed feedback banner shown on the lock screen or private-list gate for edge cases.
 */
enum class LockFeedbackKind {
    NONE,
    CANCELLED,
    FAILED_ATTEMPT,
    TEMPORARY_LOCKOUT,
    PERMANENT_LOCKOUT,
    BIOMETRIC_CHANGED,
    NO_DEVICE_SECURITY,
    GENERIC_ERROR,
}

@Immutable
data class AppLockUiState(
    val isAppLocked: Boolean = false,
    val isPrivacyCurtainVisible: Boolean = false,
    val unlockedPrivateListIds: Set<String> = emptySet(),
    val isAuthPromptInProgress: Boolean = false,
    val autoPromptSuppressed: Boolean = false,
    val feedbackKind: LockFeedbackKind = LockFeedbackKind.NONE,
    val feedbackDetail: String? = null,
    val lockoutRemainingSeconds: Int = 0,
    val failedAttemptCount: Int = 0,
    val biometricChangedDetected: Boolean = false,
    val deviceHasNoScreenLock: Boolean = false,
)

/**
 * Process-scoped ViewModel (surviving configuration changes / rotation) that enforces:
 * - Cold-launch app lock (initialized synchronously from [LocalReminderStore] with zero flash)
 * - Background auto-lock timeout using monotonic [SystemClock.elapsedRealtime]
 * - Recents privacy curtain when focus leaves the window
 * - Per-visit private-list authentication lock state
 * - Lockout countdowns, user-cancellation handling, and biometric-change detection
 */
class AppLockViewModel(application: Application) : AndroidViewModel(application) {

    private val initialLocked = LocalReminderStore.isAppLockEnabledSync(application)

    private val _uiState = MutableStateFlow(
        AppLockUiState(
            isAppLocked = initialLocked,
        ),
    )
    val uiState: StateFlow<AppLockUiState> = _uiState.asStateFlow()

    private var backgroundedAtElapsedMs: Long = 0L
    private var lockoutTimerJob: Job? = null

    init {
        AppLockStatusMirror.isAppLocked = initialLocked
        if (initialLocked) {
            refreshDeviceSecurityChecks()
        }
    }

    /**
     * Reconciles initial DataStore preference load in case synchronous cache differed.
     */
    fun syncAppLockPreference(appLockEnabled: Boolean) {
        if (!appLockEnabled) {
            lockoutTimerJob?.cancel()
            backgroundedAtElapsedMs = 0L
            AppLockStatusMirror.isAppLocked = false
            _uiState.update {
                it.copy(
                    isAppLocked = false,
                    isPrivacyCurtainVisible = false,
                    feedbackKind = LockFeedbackKind.NONE,
                    feedbackDetail = null,
                    lockoutRemainingSeconds = 0,
                    biometricChangedDetected = false,
                    deviceHasNoScreenLock = false,
                )
            }
        }
    }

    /**
     * Called when the user explicitly turns App Lock ON from Settings after verifying biometrics.
     * Keeps the current active session unlocked while initializing the biometric sentinel key.
     */
    fun onAppLockEnabledFromSettings() {
        BiometricAuthManager.ensureBiometricSentinelKey(getApplication())
        backgroundedAtElapsedMs = 0L
        AppLockStatusMirror.isAppLocked = false
        _uiState.update {
            it.copy(
                isAppLocked = false,
                feedbackKind = LockFeedbackKind.NONE,
                feedbackDetail = null,
                biometricChangedDetected = false,
                deviceHasNoScreenLock = false,
            )
        }
    }

    /**
     * Called from `MainActivity.onStop()` when the app moves to the background.
     */
    fun onAppBackgrounded(
        prefs: UserPreferences,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
    ) {
        // Ignore transient stops caused by launching the system BiometricPrompt / PIN screen
        if (_uiState.value.isAuthPromptInProgress) return

        // Always re-lock any open private lists when leaving the app
        if (prefs.requireAuthForPrivateLists && _uiState.value.unlockedPrivateListIds.isNotEmpty()) {
            _uiState.update { it.copy(unlockedPrivateListIds = emptySet()) }
        }

        if (!prefs.appLockEnabled) return
        if (backgroundedAtElapsedMs == 0L) {
            backgroundedAtElapsedMs = nowElapsedMs
        }
        // Immediately arm the lock if timeout is IMMEDIATELY so there is zero frame flash on resume
        if (prefs.appLockTimeout == AppLockTimeout.IMMEDIATELY) {
            lockNow(suppressAutoPrompt = false)
        }
    }

    /**
     * Called from `MainActivity.onStart()` when the app returns to the foreground.
     */
    fun onAppForegrounded(
        prefs: UserPreferences,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
    ) {
        _uiState.update { it.copy(isPrivacyCurtainVisible = false) }
        if (_uiState.value.isAuthPromptInProgress) return

        if (!prefs.appLockEnabled) {
            backgroundedAtElapsedMs = 0L
            return
        }

        val shouldLock = shouldLockAfterBackground(
            appLockEnabled = prefs.appLockEnabled,
            timeout = prefs.appLockTimeout,
            backgroundedAtElapsedMs = backgroundedAtElapsedMs,
            nowElapsedMs = nowElapsedMs,
        )
        backgroundedAtElapsedMs = 0L

        if (shouldLock || _uiState.value.isAppLocked) {
            lockNow(suppressAutoPrompt = false)
        }
    }

    /**
     * Called from `MainActivity.onWindowFocusChanged(hasFocus)` to veil sensitive content in
     * the recent-apps switcher on all Android versions when App Lock is enabled.
     */
    fun onWindowFocusChanged(hasFocus: Boolean, appLockEnabled: Boolean) {
        if (!appLockEnabled) {
            if (_uiState.value.isPrivacyCurtainVisible) {
                _uiState.update { it.copy(isPrivacyCurtainVisible = false) }
            }
            return
        }
        if (_uiState.value.isAuthPromptInProgress) {
            // Do not cover the system BiometricPrompt overlay with a privacy curtain
            return
        }
        _uiState.update { it.copy(isPrivacyCurtainVisible = !hasFocus && !it.isAppLocked) }
    }

    fun lockNow(suppressAutoPrompt: Boolean = false) {
        AppLockStatusMirror.isAppLocked = true
        _uiState.update {
            it.copy(
                isAppLocked = true,
                isPrivacyCurtainVisible = false,
                unlockedPrivateListIds = emptySet(),
                autoPromptSuppressed = suppressAutoPrompt,
            )
        }
        refreshDeviceSecurityChecks()
    }

    fun refreshDeviceSecurityChecks() {
        val context = getApplication<Application>()
        val status = BiometricAuthManager.checkDeviceLockStatus(context)
        val noSecurity = status != DeviceLockStatus.AVAILABLE
        val changed = !noSecurity && BiometricAuthManager.hasBiometricEnrollmentChanged(context)

        _uiState.update { current ->
            current.copy(
                deviceHasNoScreenLock = noSecurity,
                biometricChangedDetected = changed,
                feedbackKind = when {
                    noSecurity -> LockFeedbackKind.NO_DEVICE_SECURITY
                    changed -> LockFeedbackKind.BIOMETRIC_CHANGED
                    current.feedbackKind == LockFeedbackKind.NO_DEVICE_SECURITY ||
                        current.feedbackKind == LockFeedbackKind.BIOMETRIC_CHANGED -> LockFeedbackKind.NONE
                    else -> current.feedbackKind
                },
            )
        }
    }

    fun setAuthPromptInProgress(inProgress: Boolean) {
        _uiState.update { it.copy(isAuthPromptInProgress = inProgress) }
    }

    fun onAppUnlockFailedAttempt() {
        _uiState.update {
            it.copy(
                failedAttemptCount = it.failedAttemptCount + 1,
                feedbackKind = LockFeedbackKind.FAILED_ATTEMPT,
                feedbackDetail = null,
            )
        }
    }

    fun onAppUnlockResult(result: BiometricAuthResult) {
        _uiState.update { it.copy(isAuthPromptInProgress = false) }
        when (result) {
            BiometricAuthResult.Succeeded -> {
                lockoutTimerJob?.cancel()
                backgroundedAtElapsedMs = 0L
                AppLockStatusMirror.isAppLocked = false
                _uiState.update {
                    it.copy(
                        isAppLocked = false,
                        isPrivacyCurtainVisible = false,
                        autoPromptSuppressed = false,
                        feedbackKind = LockFeedbackKind.NONE,
                        feedbackDetail = null,
                        lockoutRemainingSeconds = 0,
                        failedAttemptCount = 0,
                        biometricChangedDetected = false,
                        deviceHasNoScreenLock = false,
                    )
                }
            }
            BiometricAuthResult.UserCancelled -> {
                _uiState.update {
                    it.copy(
                        autoPromptSuppressed = true,
                        feedbackKind = LockFeedbackKind.CANCELLED,
                        feedbackDetail = null,
                    )
                }
            }
            is BiometricAuthResult.TemporaryLockout -> {
                startLockoutCountdown(30)
                _uiState.update {
                    it.copy(
                        autoPromptSuppressed = true,
                        feedbackKind = LockFeedbackKind.TEMPORARY_LOCKOUT,
                        feedbackDetail = result.rawMessage.takeIf { m -> m.isNotBlank() },
                    )
                }
            }
            is BiometricAuthResult.PermanentLockout -> {
                lockoutTimerJob?.cancel()
                _uiState.update {
                    it.copy(
                        autoPromptSuppressed = true,
                        lockoutRemainingSeconds = 0,
                        feedbackKind = LockFeedbackKind.PERMANENT_LOCKOUT,
                        feedbackDetail = result.rawMessage.takeIf { m -> m.isNotBlank() },
                    )
                }
            }
            is BiometricAuthResult.BiometricChanged -> {
                _uiState.update {
                    it.copy(
                        autoPromptSuppressed = true,
                        biometricChangedDetected = true,
                        feedbackKind = LockFeedbackKind.BIOMETRIC_CHANGED,
                        feedbackDetail = result.rawMessage.takeIf { m -> m.isNotBlank() },
                    )
                }
            }
            is BiometricAuthResult.NoDeviceSecurity -> {
                _uiState.update {
                    it.copy(
                        autoPromptSuppressed = true,
                        deviceHasNoScreenLock = true,
                        feedbackKind = LockFeedbackKind.NO_DEVICE_SECURITY,
                        feedbackDetail = result.rawMessage.takeIf { m -> m.isNotBlank() },
                    )
                }
            }
            is BiometricAuthResult.Error -> {
                _uiState.update {
                    it.copy(
                        autoPromptSuppressed = true,
                        feedbackKind = LockFeedbackKind.GENERIC_ERROR,
                        feedbackDetail = result.rawMessage.takeIf { m -> m.isNotBlank() },
                    )
                }
            }
        }
    }

    private fun startLockoutCountdown(seconds: Int) {
        lockoutTimerJob?.cancel()
        lockoutTimerJob = viewModelScope.launch {
            for (remaining in seconds downTo 1) {
                _uiState.update { it.copy(lockoutRemainingSeconds = remaining) }
                delay(1_000L)
            }
            _uiState.update { current ->
                current.copy(
                    lockoutRemainingSeconds = 0,
                    feedbackKind = if (current.feedbackKind == LockFeedbackKind.TEMPORARY_LOCKOUT) {
                        LockFeedbackKind.NONE
                    } else {
                        current.feedbackKind
                    },
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // Per-List Private Lock State
    // -------------------------------------------------------------------------

    fun markPrivateListUnlocked(listId: String) {
        if (listId.isBlank()) return
        _uiState.update { it.copy(unlockedPrivateListIds = it.unlockedPrivateListIds + listId) }
    }

    fun lockPrivateList(listId: String) {
        if (listId.isBlank()) return
        _uiState.update { it.copy(unlockedPrivateListIds = it.unlockedPrivateListIds - listId) }
    }

    fun onSignOut() {
        lockoutTimerJob?.cancel()
        backgroundedAtElapsedMs = 0L
        AppLockStatusMirror.isAppLocked = false
        _uiState.value = AppLockUiState(isAppLocked = false)
    }

    companion object {
        /**
         * Pure testable decision function determining whether returning to the foreground
         * should engage App Lock based on elapsed monotonic time in the background.
         */
        fun shouldLockAfterBackground(
            appLockEnabled: Boolean,
            timeout: AppLockTimeout,
            backgroundedAtElapsedMs: Long,
            nowElapsedMs: Long,
        ): Boolean {
            if (!appLockEnabled) return false
            if (backgroundedAtElapsedMs <= 0L) return false
            val elapsedMs = (nowElapsedMs - backgroundedAtElapsedMs).coerceAtLeast(0L)
            return elapsedMs >= timeout.durationMillis
        }
    }
}
