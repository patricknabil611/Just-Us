package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.R
import com.example.data.firebase.FirestoreProvider
import com.example.data.model.ReminderChannel
import com.example.data.model.ReminderRepeat
import com.example.data.model.ReminderStatus
import com.example.security.AppLockStatusMirror
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Date

/**
 * Triggered by Android's [android.app.AlarmManager] when an exact local reminder fires.
 * Evaluates quiet hours (allowing Urgent reminders to bypass only when configured), deduplicates
 * against server FCM arrivals for the same occurrence, posts either an in-app foreground banner
 * or a system notification under the shared stable tag, records the delivery receipt to Firestore,
 * and advances repeating reminders or marks one-shots as fired.
 */
class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(ReminderAlarmScheduler.EXTRA_REMINDER_ID)
            ?.takeIf { it.isNotBlank() }
            ?: return

        val appContext = context.applicationContext
        val reminder = LocalReminderStore.getById(appContext, reminderId) ?: return
        val currentUid = Firebase.auth.currentUser?.uid
        // Never fire a reminder locally if another user is now signed in
        if (!currentUid.isNullOrBlank() && reminder.ownerUid.isNotBlank() && reminder.ownerUid != currentUid) {
            return
        }

        val prefs = LocalReminderStore.getUserPrefs(appContext)
        val nowMillis = System.currentTimeMillis()

        val isUrgent = reminder.resolvedChannel() == ReminderChannel.URGENT
        val inQuietHours = prefs.isInQuietHours(nowMillis)
        if (inQuietHours && !(isUrgent && prefs.allowUrgentInQuietHours)) {
            val deferUntil = prefs.nextQuietHoursEndMillis(nowMillis)
            ReminderAlarmScheduler.scheduleReminder(
                appContext,
                reminder.copy(remindAtMillis = deferUntil),
            )
            return
        }

        val occurrenceKey = LocalReminderStore.buildOccurrenceKey(reminder.reminderId, reminder.remindAtMillis)
        val isFreshOccurrence = LocalReminderStore.claimOccurrenceDelivery(
            context = appContext,
            occurrenceKey = occurrenceKey,
            nowMillis = nowMillis,
        )

        if (isFreshOccurrence) {
            if (AppForegroundTracker.isForeground && !AppLockStatusMirror.isAppLocked) {
                val hideContent = prefs.hideNotificationContent || LocalReminderStore.isHideNotificationContentSync(appContext)
                val listLabel = buildString {
                    if (reminder.listIcon.isNotBlank()) {
                        append(reminder.listIcon)
                        append(" ")
                    }
                    append(reminder.listTitle.ifBlank { appContext.getString(R.string.app_name) })
                }
                val title = if (hideContent) {
                    appContext.getString(R.string.app_name)
                } else if (isUrgent) {
                    appContext.getString(R.string.notif_reminder_urgent_prefix, reminder.itemTitle.ifBlank { listLabel })
                } else {
                    reminder.itemTitle.ifBlank { listLabel }
                }
                val body = if (hideContent) {
                    appContext.getString(R.string.notif_hidden_reminder_body)
                } else {
                    reminder.message.trim().ifEmpty {
                        appContext.getString(R.string.notif_reminder_default_body, listLabel)
                    }
                }
                InAppNotificationBus.emit(
                    InAppPushBanner(
                        title = title,
                        body = body,
                        channelId = if (isUrgent) {
                            JustUsNotificationHelper.CHANNEL_URGENT_REMINDERS
                        } else {
                            JustUsNotificationHelper.CHANNEL_REMINDERS
                        },
                        isUrgent = isUrgent,
                        isReminder = true,
                        reminderId = reminder.reminderId,
                        listId = reminder.listId,
                        itemId = reminder.itemId,
                        snoozeMinutes = reminder.snoozeMinutes,
                    ),
                )
            } else {
                JustUsNotificationHelper.postReminderNotification(appContext, reminder, prefs)
            }
        }

        val repeat = reminder.resolvedRepeat()
        val nextOccurrenceMillis = if (repeat != ReminderRepeat.NONE) {
            ReminderAlarmScheduler.advanceRepeatPast(
                startMillis = reminder.remindAtMillis,
                nowMillis = nowMillis,
                repeat = repeat,
                customIntervalDays = reminder.customIntervalDays,
                repeatUntilMillis = reminder.repeatUntilMillis,
            )
        } else {
            null
        }

        if (nextOccurrenceMillis != null) {
            ReminderAlarmScheduler.scheduleReminder(
                appContext,
                reminder.copy(remindAtMillis = nextOccurrenceMillis),
            )
        } else {
            LocalReminderStore.remove(appContext, reminderId)
        }

        val uid = currentUid ?: return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = FirestoreProvider.getDatabase(appContext)
                val reminderRef = db.collection("lists")
                    .document(reminder.listId)
                    .collection("items")
                    .document(reminder.itemId)
                    .collection("reminders")
                    .document(reminder.reminderId)

                val snap = reminderRef.get().await()
                if (!snap.exists()) return@launch

                @Suppress("UNCHECKED_CAST")
                val notifyUids = (snap.get("notifyUids") as? List<*>)
                    ?.mapNotNull { it as? String }
                    .orEmpty()
                val singleSelfRecipient = notifyUids.isEmpty() || (notifyUids.size == 1 && notifyUids.first() == uid)

                val updates = mutableMapOf<String, Any>(
                    "deliveredToUids" to FieldValue.arrayUnion(uid),
                    "deliveredAtByUid.$uid" to FieldValue.serverTimestamp(),
                    "lastFiredAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )

                // Only advance/close the shared reminder locally when this user is the sole recipient;
                // when other recipients (partner/collaborators) are also targeted, let the server
                // Cloud Function finish delivering to them before closing/advancing the reminder.
                if (singleSelfRecipient) {
                    if (nextOccurrenceMillis != null) {
                        updates["remindAt"] = Timestamp(Date(nextOccurrenceMillis))
                        updates["status"] = ReminderStatus.ACTIVE.wireValue
                    } else {
                        updates["status"] = ReminderStatus.FIRED.wireValue
                    }
                }

                reminderRef.update(updates).await()
            } catch (e: Exception) {
                Log.w(TAG, "Deferred Firestore update after reminder alarm fired", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "ReminderAlarmReceiver"
    }
}
