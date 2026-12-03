package com.example

import androidx.biometric.BiometricPrompt
import com.example.data.preferences.AppLockTimeout
import com.example.security.AppLockViewModel
import com.example.security.BiometricAuthManager
import com.example.security.BiometricAuthResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for Phase 7 App Lock background timeout logic, timeout serialization,
 * and BiometricPrompt error code edge-case mapping.
 */
class AppLockLogicTest {

    @Test
    fun shouldLockAfterBackground_returnsFalseWhenDisabled() {
        assertFalse(
            AppLockViewModel.shouldLockAfterBackground(
                appLockEnabled = false,
                timeout = AppLockTimeout.IMMEDIATELY,
                backgroundedAtElapsedMs = 1_000L,
                nowElapsedMs = 600_000L,
            ),
        )
    }

    @Test
    fun shouldLockAfterBackground_returnsFalseWhenNeverBackgrounded() {
        assertFalse(
            AppLockViewModel.shouldLockAfterBackground(
                appLockEnabled = true,
                timeout = AppLockTimeout.IMMEDIATELY,
                backgroundedAtElapsedMs = 0L,
                nowElapsedMs = 5_000L,
            ),
        )
    }

    @Test
    fun shouldLockAfterBackground_locksImmediatelyAtZeroElapsed() {
        assertTrue(
            AppLockViewModel.shouldLockAfterBackground(
                appLockEnabled = true,
                timeout = AppLockTimeout.IMMEDIATELY,
                backgroundedAtElapsedMs = 10_000L,
                nowElapsedMs = 10_000L,
            ),
        )
    }

    @Test
    fun shouldLockAfterBackground_respectsThirtySecondBoundary() {
        assertFalse(
            AppLockViewModel.shouldLockAfterBackground(
                appLockEnabled = true,
                timeout = AppLockTimeout.THIRTY_SECONDS,
                backgroundedAtElapsedMs = 10_000L,
                nowElapsedMs = 39_999L,
            ),
        )
        assertTrue(
            AppLockViewModel.shouldLockAfterBackground(
                appLockEnabled = true,
                timeout = AppLockTimeout.THIRTY_SECONDS,
                backgroundedAtElapsedMs = 10_000L,
                nowElapsedMs = 40_000L,
            ),
        )
    }

    @Test
    fun shouldLockAfterBackground_respectsOneMinuteAndFiveMinuteBoundaries() {
        assertFalse(
            AppLockViewModel.shouldLockAfterBackground(
                appLockEnabled = true,
                timeout = AppLockTimeout.ONE_MINUTE,
                backgroundedAtElapsedMs = 5_000L,
                nowElapsedMs = 64_999L,
            ),
        )
        assertTrue(
            AppLockViewModel.shouldLockAfterBackground(
                appLockEnabled = true,
                timeout = AppLockTimeout.ONE_MINUTE,
                backgroundedAtElapsedMs = 5_000L,
                nowElapsedMs = 65_000L,
            ),
        )
        assertFalse(
            AppLockViewModel.shouldLockAfterBackground(
                appLockEnabled = true,
                timeout = AppLockTimeout.FIVE_MINUTES,
                backgroundedAtElapsedMs = 1_000L,
                nowElapsedMs = 300_999L,
            ),
        )
        assertTrue(
            AppLockViewModel.shouldLockAfterBackground(
                appLockEnabled = true,
                timeout = AppLockTimeout.FIVE_MINUTES,
                backgroundedAtElapsedMs = 1_000L,
                nowElapsedMs = 301_000L,
            ),
        )
    }

    @Test
    fun appLockTimeout_durationsAndClockRegressionGuard() {
        assertEquals(0L, AppLockTimeout.IMMEDIATELY.durationMillis)
        assertEquals(30_000L, AppLockTimeout.THIRTY_SECONDS.durationMillis)
        assertEquals(60_000L, AppLockTimeout.ONE_MINUTE.durationMillis)
        assertEquals(300_000L, AppLockTimeout.FIVE_MINUTES.durationMillis)
        assertFalse(
            AppLockViewModel.shouldLockAfterBackground(
                appLockEnabled = true,
                timeout = AppLockTimeout.THIRTY_SECONDS,
                backgroundedAtElapsedMs = 50_000L,
                nowElapsedMs = 40_000L,
            ),
        )
    }

    @Test
    fun mapErrorCodeToResult_handlesAllCriticalEdgeCases() {
        assertEquals(
            BiometricAuthResult.UserCancelled,
            BiometricAuthManager.mapErrorCodeToResult(BiometricPrompt.ERROR_USER_CANCELED, "Cancelled"),
        )
        assertEquals(
            BiometricAuthResult.UserCancelled,
            BiometricAuthManager.mapErrorCodeToResult(BiometricPrompt.ERROR_CANCELED, "Cancelled"),
        )
        assertEquals(
            BiometricAuthResult.UserCancelled,
            BiometricAuthManager.mapErrorCodeToResult(BiometricPrompt.ERROR_NEGATIVE_BUTTON, "Cancel"),
        )
        assertEquals(
            BiometricAuthResult.TemporaryLockout("Too many attempts"),
            BiometricAuthManager.mapErrorCodeToResult(BiometricPrompt.ERROR_LOCKOUT, "Too many attempts"),
        )
        assertEquals(
            BiometricAuthResult.PermanentLockout("Locked out"),
            BiometricAuthManager.mapErrorCodeToResult(BiometricPrompt.ERROR_LOCKOUT_PERMANENT, "Locked out"),
        )
        assertEquals(
            BiometricAuthResult.NoDeviceSecurity("No screen lock"),
            BiometricAuthManager.mapErrorCodeToResult(BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL, "No screen lock"),
        )
        assertEquals(
            BiometricAuthResult.NoDeviceSecurity("No biometrics"),
            BiometricAuthManager.mapErrorCodeToResult(BiometricPrompt.ERROR_NO_BIOMETRICS, "No biometrics"),
        )
        assertEquals(
            BiometricAuthResult.BiometricChanged("Sensor unavailable"),
            BiometricAuthManager.mapErrorCodeToResult(BiometricPrompt.ERROR_HW_UNAVAILABLE, "Sensor unavailable"),
        )
        assertEquals(
            BiometricAuthResult.Error(BiometricPrompt.ERROR_TIMEOUT, "Timed out"),
            BiometricAuthManager.mapErrorCodeToResult(BiometricPrompt.ERROR_TIMEOUT, "Timed out"),
        )
    }
}
