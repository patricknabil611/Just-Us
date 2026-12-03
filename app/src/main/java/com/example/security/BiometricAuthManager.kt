package com.example.security

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Log
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Availability of secure device authentication (strong biometrics and/or device PIN/pattern/password).
 */
enum class DeviceLockStatus {
    AVAILABLE,
    NONE_ENROLLED,
    HARDWARE_UNAVAILABLE,
    UNSUPPORTED,
}

/**
 * Exhaustive result returned by [BiometricAuthManager.authenticate].
 */
sealed interface BiometricAuthResult {
    data object Succeeded : BiometricAuthResult
    data object UserCancelled : BiometricAuthResult
    data class TemporaryLockout(val rawMessage: String) : BiometricAuthResult
    data class PermanentLockout(val rawMessage: String) : BiometricAuthResult
    data class BiometricChanged(val rawMessage: String) : BiometricAuthResult
    data class NoDeviceSecurity(val rawMessage: String) : BiometricAuthResult
    data class Error(val errorCode: Int, val rawMessage: String) : BiometricAuthResult
}

/**
 * Central wrapper around Android's [BiometricPrompt] and [BiometricManager] using
 * `BIOMETRIC_STRONG | DEVICE_CREDENTIAL` on Android 11+ (API 30+) and the compatible
 * `BIOMETRIC_WEAK | DEVICE_CREDENTIAL` combination on Android 7–10 (API 24–29).
 *
 * Also maintains an optional Android Keystore sentinel key (`setInvalidatedByBiometricEnrollment`)
 * so enrolling or removing a fingerprint/face in Android Settings is genuinely detected.
 */
object BiometricAuthManager {

    private const val TAG = "BiometricAuthManager"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val SENTINEL_KEY_ALIAS = "justus_biometric_sentinel_v1"

    /**
     * Returns the supported authenticator bitmask for the current Android API level.
     * On Android 11+ (API 30+), strictly uses `BIOMETRIC_STRONG | DEVICE_CREDENTIAL`
     * (or `DEVICE_CREDENTIAL` alone when biometric hardware is locked out).
     */
    fun allowedAuthenticators(forceDeviceCredentialOnly: Boolean = false): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (forceDeviceCredentialOnly) {
                Authenticators.DEVICE_CREDENTIAL
            } else {
                Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL
            }
        } else {
            // API 24–29 throws IllegalArgumentException if BIOMETRIC_STRONG is combined with
            // DEVICE_CREDENTIAL in PromptInfo; BIOMETRIC_WEAK | DEVICE_CREDENTIAL is the
            // official supported combination and still uses enrolled fingerprint + PIN fallback.
            Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL
        }
    }

    /**
     * Checks whether the device has a secure lock screen (biometrics or PIN/pattern/password).
     */
    fun checkDeviceLockStatus(context: Context): DeviceLockStatus {
        val biometricManager = BiometricManager.from(context)
        val result = biometricManager.canAuthenticate(allowedAuthenticators())
        val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isDeviceSecure = keyguardManager?.isDeviceSecure == true

        return when (result) {
            BiometricManager.BIOMETRIC_SUCCESS -> DeviceLockStatus.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                if (isDeviceSecure) DeviceLockStatus.AVAILABLE else DeviceLockStatus.NONE_ENROLLED
            }
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE,
            BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED,
            -> {
                if (isDeviceSecure) DeviceLockStatus.AVAILABLE else DeviceLockStatus.HARDWARE_UNAVAILABLE
            }
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
            BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED,
            -> {
                if (isDeviceSecure) DeviceLockStatus.AVAILABLE else DeviceLockStatus.NONE_ENROLLED
            }
            else -> if (isDeviceSecure) DeviceLockStatus.AVAILABLE else DeviceLockStatus.UNSUPPORTED
        }
    }

    /**
     * Returns true if strong biometrics are currently enrolled on this device.
     */
    fun hasStrongBiometricsEnrolled(context: Context): Boolean {
        val biometricManager = BiometricManager.from(context)
        return biometricManager.canAuthenticate(Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    /**
     * Ensures a biometric-bound Android Keystore sentinel key exists when strong biometrics are
     * enrolled. If the user later adds or removes a fingerprint/face in Android Settings,
     * [hasBiometricEnrollmentChanged] will detect [KeyPermanentlyInvalidatedException].
     */
    fun ensureBiometricSentinelKey(context: Context) {
        if (!hasStrongBiometricsEnrolled(context)) return
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(SENTINEL_KEY_ALIAS)) return
            createSentinelKey()
        }.onFailure { err ->
            Log.w(TAG, "Unable to initialize biometric sentinel key", err)
        }
    }

    /**
     * Checks whether the previously created biometric-bound Keystore key was permanently
     * invalidated due to new or removed biometric enrollments in Android Settings.
     */
    fun hasBiometricEnrollmentChanged(context: Context): Boolean {
        if (!hasStrongBiometricsEnrolled(context)) return false
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (!keyStore.containsAlias(SENTINEL_KEY_ALIAS)) {
                createSentinelKey()
                return false
            }
            val secretKey = keyStore.getKey(SENTINEL_KEY_ALIAS, null) as? SecretKey ?: return false
            val cipher = Cipher.getInstance(
                "${KeyProperties.KEY_ALGORITHM_AES}/${KeyProperties.BLOCK_MODE_CBC}/${KeyProperties.ENCRYPTION_PADDING_PKCS7}",
            )
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            false
        } catch (_: KeyPermanentlyInvalidatedException) {
            true
        } catch (err: Exception) {
            Log.w(TAG, "Biometric sentinel check skipped", err)
            false
        }
    }

    /**
     * Recreates the biometric sentinel key after the user successfully re-authenticates.
     */
    fun resetBiometricSentinelKey(context: Context) {
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(SENTINEL_KEY_ALIAS)) {
                keyStore.deleteEntry(SENTINEL_KEY_ALIAS)
            }
            if (hasStrongBiometricsEnrolled(context)) {
                createSentinelKey()
            }
        }.onFailure { err ->
            Log.w(TAG, "Unable to reset biometric sentinel key", err)
        }
    }

    private fun createSentinelKey() {
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            SENTINEL_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_CBC)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_PKCS7)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)

        keyGenerator.init(builder.build())
        keyGenerator.generateKey()
    }

    /**
     * Launches the system [BiometricPrompt] dialog allowing strong biometrics and device
     * credential fallback (PIN, pattern, password). Never sets a negative button when
     * `DEVICE_CREDENTIAL` is enabled (per Android BiometricPrompt contract).
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        forceDeviceCredentialOnly: Boolean = false,
        onFailedAttempt: () -> Unit = {},
        onResult: (BiometricAuthResult) -> Unit,
    ) {
        if (checkDeviceLockStatus(activity) != DeviceLockStatus.AVAILABLE) {
            onResult(BiometricAuthResult.NoDeviceSecurity(""))
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                resetBiometricSentinelKey(activity.applicationContext)
                onResult(BiometricAuthResult.Succeeded)
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                onFailedAttempt()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                onResult(mapErrorCodeToResult(errorCode, errString.toString()))
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(allowedAuthenticators(forceDeviceCredentialOnly))
            .setConfirmationRequired(false)
            .build()

        try {
            prompt.authenticate(promptInfo)
        } catch (err: Exception) {
            Log.e(TAG, "BiometricPrompt failed to launch", err)
            onResult(BiometricAuthResult.Error(-1, err.localizedMessage.orEmpty()))
        }
    }

    /**
     * Pure helper mapping Android [BiometricPrompt] error codes into typed [BiometricAuthResult]s.
     */
    fun mapErrorCodeToResult(errorCode: Int, message: String): BiometricAuthResult {
        return when (errorCode) {
            BiometricPrompt.ERROR_USER_CANCELED,
            BiometricPrompt.ERROR_CANCELED,
            BiometricPrompt.ERROR_NEGATIVE_BUTTON,
            -> BiometricAuthResult.UserCancelled

            BiometricPrompt.ERROR_LOCKOUT -> BiometricAuthResult.TemporaryLockout(message)
            BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> BiometricAuthResult.PermanentLockout(message)

            BiometricPrompt.ERROR_NO_BIOMETRICS,
            BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
            -> BiometricAuthResult.NoDeviceSecurity(message)

            BiometricPrompt.ERROR_HW_NOT_PRESENT,
            BiometricPrompt.ERROR_HW_UNAVAILABLE,
            -> BiometricAuthResult.BiometricChanged(message)

            else -> BiometricAuthResult.Error(errorCode, message)
        }
    }

    /**
     * Opens Android's biometric enrollment / device security settings screen so the user can
     * configure a fingerprint, face unlock, PIN, pattern, or password.
     */
    fun openSystemSecuritySettings(context: Context) {
        val intents = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(
                    Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                        putExtra(
                            Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                            Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL,
                        )
                    },
                )
            }
            add(Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD))
            add(Intent(Settings.ACTION_SECURITY_SETTINGS))
            add(Intent(Settings.ACTION_SETTINGS))
        }

        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return
            } catch (_: Exception) {
                // Try next fallback settings screen
            }
        }
    }
}
