package com.example.notifications

import android.util.Log
import com.example.R
import com.example.data.firebase.FirestoreProvider
import com.example.data.model.ReminderChannel
import com.example.data.model.ReminderRepeat
import com.example.data.repository.RemindersRepository
import com.example.security.AppLockStatusMirror
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Receives Firebase Cloud Messaging (FCM) pushes for:
 * - Due item reminders scheduled for this user (from `dispatchDueReminders` Cloud Function)
 * - Shared list/item activity alerts (item added/edited/completed/reassigned)
 * - Collaborator approval requests, decisions, invitations, and member removals
 *
 * Keeps `/users/{uid}/devices/{deviceId}` refreshed on token changes, deduplicates reminders
 * against local exact alarms using both an occurrence window and a shared stable notification tag,
 * records Firestore delivery receipts, and surfaces an animated in-app banner when foregrounded.
 */
class JustUsFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val uid = Firebase.auth.currentUser?.uid ?: return
        serviceScope.launch {
            DeviceTokenManager.registerCurrentToken(
                context = applicationContext,
                uid = uid,
                explicitToken = token,
            )
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val appContext = applicationContext
        JustUsNotificationHelper.ensureAllChannels(appContext)

        val data = message.data
        val type = data["type"].orEmpty()
        val title = message.notification?.title
            ?: data["title"]
            ?: getString(R.string.app_name)
        val body = message.notification?.body
            ?: data["body"]
            ?: return

        val listId = data["listId"]?.takeIf { it.isNotBlank() }
        val itemId = data["itemId"]?.takeIf { it.isNotBlank() }
        val reminderId = data["reminderId"]?.takeIf { it.isNotBlank() }

        if (type == TYPE_REMINDER_DUE && reminderId != null && listId != null && itemId != null) {
            handleReminderPush(
                title = title,
                body = body,
                reminderId = reminderId,
                listId = listId,
                itemId = itemId,
                data = data,
            )
            return
        }

        val channelId = data["channelId"]?.takeIf { it.isNotBlank() }
            ?: if (type.startsWith("item_")) {
                JustUsNotificationHelper.CHANNEL_ACTIVITY
            } else {
                JustUsNotificationHelper.CHANNEL_APPROVALS
            }
        val openRequests = channelId == JustUsNotificationHelper.CHANNEL_APPROVALS

        val hideContent = LocalReminderStore.isHideNotificationContentSync(appContext) ||
            data["hiddenContent"].equals("true", ignoreCase = true)
        val displayTitle = if (hideContent) getString(R.string.app_name) else title
        val displayBody = if (hideContent) getString(R.string.notif_hidden_update_body) else body

        if (AppForegroundTracker.isForeground && !AppLockStatusMirror.isAppLocked) {
            InAppNotificationBus.emit(
                InAppPushBanner(
                    title = displayTitle,
                    body = displayBody,
                    channelId = channelId,
                    isUrgent = false,
                    isReminder = false,
                    listId = listId,
                    itemId = itemId,
                    openRequests = openRequests,
                ),
            )
            return
        }

        val idSeed = data["notificationId"] ?: data["tag"] ?: message.messageId ?: body
        JustUsNotificationHelper.postRawNotification(
            context = appContext,
            notificationId = idSeed.hashCode(),
            title = title,
            body = body,
            channelId = channelId,
            listId = listId,
            itemId = itemId,
            openRequests = openRequests,
        )
    }

    private fun handleReminderPush(
        title: String,
        body: String,
        reminderId: String,
        listId: String,
        itemId: String,
        data: Map<String, String>,
    ) {
        val appContext = applicationContext
        val remindAtMillis = data["remindAtMillis"]?.toLongOrNull() ?: System.currentTimeMillis()
        val occurrenceKey = data["occurrenceKey"]?.takeIf { it.isNotBlank() }
            ?: LocalReminderStore.buildOccurrenceKey(reminderId, remindAtMillis)
        val channelWire = data["channel"]?.takeIf { it.isNotBlank() } ?: ReminderChannel.NORMAL.wireValue
        val isUrgent = ReminderChannel.fromWire(channelWire) == ReminderChannel.URGENT
        val channelId = if (isUrgent) {
            JustUsNotificationHelper.CHANNEL_URGENT_REMINDERS
        } else {
            JustUsNotificationHelper.CHANNEL_REMINDERS
        }
        val snoozeMinutes = data["snoozeMinutes"]?.toIntOrNull()?.coerceIn(1, 1440) ?: 10

        // Record receipt back to Firestore so the sender immediately sees "Delivered to {name}"
        val uid = Firebase.auth.currentUser?.uid
        if (!uid.isNullOrBlank()) {
            serviceScope.launch {
                runCatching {
                    val db = FirestoreProvider.getDatabase(appContext)
                    RemindersRepository(db = db).markReminderDelivered(
                        listId = listId,
                        itemId = itemId,
                        reminderId = reminderId,
                    )
                }.onFailure { err ->
                    Log.w(TAG, "Failed to record reminder delivery receipt", err)
                }
            }
        }

        // Deduplicate against local exact AlarmManager delivery for the same occurrence
        val isFreshOccurrence = LocalReminderStore.claimOccurrenceDelivery(
            context = appContext,
            occurrenceKey = occurrenceKey,
        )
        if (!isFreshOccurrence) {
            return
        }

        val hideContent = LocalReminderStore.isHideNotificationContentSync(appContext) ||
            data["hiddenContent"].equals("true", ignoreCase = true)
        val displayTitle = if (hideContent) getString(R.string.app_name) else title
        val displayBody = if (hideContent) getString(R.string.notif_hidden_reminder_body) else body

        if (AppForegroundTracker.isForeground && !AppLockStatusMirror.isAppLocked) {
            InAppNotificationBus.emit(
                InAppPushBanner(
                    title = displayTitle,
                    body = displayBody,
                    channelId = channelId,
                    isUrgent = isUrgent,
                    isReminder = true,
                    reminderId = reminderId,
                    listId = listId,
                    itemId = itemId,
                    snoozeMinutes = snoozeMinutes,
                ),
            )
            return
        }

        // Post full interactive notification (Done / Snooze 10m / Snooze 1h) under shared stable tag
        val localSnapshot = ScheduledLocalReminder(
            reminderId = reminderId,
            listId = listId,
            itemId = itemId,
            itemTitle = data["itemTitle"].orEmpty().ifBlank { title },
            listTitle = data["listTitle"].orEmpty(),
            listIcon = data["listIcon"].orEmpty().ifBlank { "📝" },
            message = data["message"].orEmpty().ifBlank { body },
            channelWire = channelWire,
            repeatWire = ReminderRepeat.NONE.wireValue,
            customIntervalDays = null,
            repeatUntilMillis = null,
            remindAtMillis = remindAtMillis,
            snoozeMinutes = snoozeMinutes,
            ownerUid = uid.orEmpty(),
        )
        JustUsNotificationHelper.postReminderNotification(appContext, localSnapshot)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "JustUsFcmService"
        const val TYPE_REMINDER_DUE = "reminder_due"
    }
}
