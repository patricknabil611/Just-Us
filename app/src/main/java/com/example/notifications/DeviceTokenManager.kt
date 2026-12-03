package com.example.notifications

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.data.firebase.FirestoreProvider
import com.example.data.repository.NotificationsRepository
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await
import java.util.TimeZone
import java.util.UUID

/**
 * Manages the stable per-device installation ID and FCM registration lifecycle under
 * /users/{uid}/devices/{deviceId}:
 * - Persists a deterministic deviceId per app installation so token refreshes overwrite
 *   the same Firestore document instead of leaving orphaned tokens.
 * - Stores timezoneId & utcOffsetMinutes so Cloud Functions respect each recipient's local
 *   quiet hours accurately.
 * - Deletes the device document cleanly on sign-out before FirebaseAuth.signOut().
 */
object DeviceTokenManager {

    private const val TAG = "DeviceTokenManager"
    private const val PREFS_NAME = "just_us_device_identity"
    private const val KEY_DEVICE_ID = "stable_device_id"
    private const val KEY_LAST_REGISTERED_UID = "last_registered_uid"

    @Synchronized
    fun getOrCreateDeviceId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() }
        if (existing != null) return existing
        val generated = "android_" + UUID.randomUUID().toString().replace("-", "").take(20)
        prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
        return generated
    }

    suspend fun registerCurrentToken(
        context: Context,
        uid: String,
        explicitToken: String? = null,
    ) {
        if (uid.isBlank()) return
        val appContext = context.applicationContext
        runCatching {
            val token = explicitToken?.takeIf { it.length >= 10 }
                ?: FirebaseMessaging.getInstance().token.await()
            if (token.isNullOrBlank() || token.length < 10) return

            val deviceId = getOrCreateDeviceId(appContext)
            val tz = TimeZone.getDefault()
            val utcOffsetMinutes = (tz.getOffset(System.currentTimeMillis()) / 60_000).coerceIn(-840, 840)

            val db = FirestoreProvider.getDatabase(appContext)
            val repo = NotificationsRepository(db = db)
            repo.saveDeviceToken(
                uid = uid,
                deviceId = deviceId,
                token = token,
                timezoneId = tz.id,
                utcOffsetMinutes = utcOffsetMinutes,
                appVersion = BuildConfig.VERSION_NAME,
            )

            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_REGISTERED_UID, uid)
                .apply()
        }.onFailure { err ->
            Log.d(TAG, "FCM token registration skipped/deferred: ${err.message}")
        }
    }

    /**
     * Removes this device's FCM token from /users/{uid}/devices/{deviceId} while the user
     * is still authenticated, so the phone stops receiving pushes for the signed-out account.
     */
    suspend fun unregisterCurrentDeviceOnSignOut(
        context: Context,
        uid: String?,
    ) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val targetUid = uid?.takeIf { it.isNotBlank() }
            ?: prefs.getString(KEY_LAST_REGISTERED_UID, null)
            ?: return

        val deviceId = prefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() }
        if (deviceId != null) {
            runCatching {
                val db = FirestoreProvider.getDatabase(appContext)
                val repo = NotificationsRepository(db = db)
                repo.deleteDeviceToken(uid = targetUid, deviceId = deviceId)
            }.onFailure { err ->
                Log.w(TAG, "Failed to delete device token on sign-out: ${err.message}")
            }
        }

        // Also cancel all local alarms belonging to the signed-out user
        ReminderAlarmScheduler.cancelAllForUser(appContext, targetUid)

        prefs.edit().remove(KEY_LAST_REGISTERED_UID).apply()
    }
}
