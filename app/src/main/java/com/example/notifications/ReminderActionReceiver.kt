package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.firebase.FirestoreProvider
import com.example.data.model.ReminderStatus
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
 * Handles inline notification actions ("Done", "Snooze 10 min", "Snooze 1 hour") directly in the
 * background WITHOUT opening the app. Cancels both local and FCM notifications under the shared
 * stable tag, updates local AlarmManager + [LocalReminderStore], and writes back to Firestore
 * (including seen receipts and item completion) so the other partner's view updates in realtime.
 */
class ReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID)?.takeIf { it.isNotBlank() } ?: return
        val listId = intent.getStringExtra(EXTRA_LIST_ID)?.takeIf { it.isNotBlank() } ?: return
        val itemId = intent.getStringExtra(EXTRA_ITEM_ID)?.takeIf { it.isNotBlank() } ?: return

        val appContext = context.applicationContext
        JustUsNotificationHelper.cancelReminderNotification(appContext, reminderId)

        when (action) {
            ACTION_MARK_DONE -> handleMarkDone(appContext, listId, itemId, reminderId)
            ACTION_SNOOZE_10M -> handleSnooze(appContext, listId, itemId, reminderId, snoozeMinutes = 10)
            ACTION_SNOOZE_1H -> handleSnooze(appContext, listId, itemId, reminderId, snoozeMinutes = 60)
        }
    }

    private fun handleMarkDone(
        appContext: Context,
        listId: String,
        itemId: String,
        reminderId: String,
    ) {
        ReminderAlarmScheduler.cancelReminder(appContext, reminderId)

        val uid = Firebase.auth.currentUser?.uid ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = FirestoreProvider.getDatabase(appContext)
                val itemRef = db.collection("lists")
                    .document(listId)
                    .collection("items")
                    .document(itemId)
                val reminderRef = itemRef.collection("reminders").document(reminderId)

                val batch = db.batch()
                batch.update(
                    reminderRef,
                    mapOf(
                        "status" to ReminderStatus.DONE.wireValue,
                        "seenByUids" to FieldValue.arrayUnion(uid),
                        "seenAtByUid.$uid" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                batch.update(
                    itemRef,
                    mapOf(
                        "isDone" to true,
                        "doneByUid" to uid,
                        "doneAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                batch.commit().await()

                // Reconcile parent item's open reminder count for realtime partner views
                runCatching {
                    val remaining = itemRef.collection("reminders").get().await().documents.count { doc ->
                        ReminderStatus.fromWire(doc.getString("status")) != ReminderStatus.DONE
                    }
                    itemRef.update(
                        mapOf(
                            "reminderCount" to remaining,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to sync Done notification action to Firestore", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleSnooze(
        appContext: Context,
        listId: String,
        itemId: String,
        reminderId: String,
        snoozeMinutes: Int,
    ) {
        val snoozedAtMillis = System.currentTimeMillis() + snoozeMinutes * 60_000L
        val uid = Firebase.auth.currentUser?.uid
        val existingLocal = LocalReminderStore.getById(appContext, reminderId)
        val updatedLocal = (existingLocal ?: ScheduledLocalReminder(
            reminderId = reminderId,
            listId = listId,
            itemId = itemId,
            itemTitle = "",
            listTitle = "",
            listIcon = "📝",
            message = "",
            channelWire = "normal",
            repeatWire = "none",
            customIntervalDays = null,
            repeatUntilMillis = null,
            remindAtMillis = snoozedAtMillis,
            snoozeMinutes = snoozeMinutes,
            ownerUid = uid.orEmpty(),
        )).copy(remindAtMillis = snoozedAtMillis)

        ReminderAlarmScheduler.scheduleReminder(appContext, updatedLocal)

        if (uid.isNullOrBlank()) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = FirestoreProvider.getDatabase(appContext)
                db.collection("lists")
                    .document(listId)
                    .collection("items")
                    .document(itemId)
                    .collection("reminders")
                    .document(reminderId)
                    .update(
                        mapOf(
                            "remindAt" to Timestamp(Date(snoozedAtMillis)),
                            "status" to ReminderStatus.ACTIVE.wireValue,
                            "deliveredToUids" to emptyList<String>(),
                            "seenByUids" to FieldValue.arrayUnion(uid),
                            "seenAtByUid.$uid" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                    .await()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to sync Snooze notification action to Firestore", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "ReminderActionReceiver"
        const val ACTION_MARK_DONE = "com.justus.app.ACTION_REMINDER_DONE"
        const val ACTION_SNOOZE_10M = "com.justus.app.ACTION_REMINDER_SNOOZE_10M"
        const val ACTION_SNOOZE_1H = "com.justus.app.ACTION_REMINDER_SNOOZE_1H"
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_LIST_ID = "extra_list_id"
        const val EXTRA_ITEM_ID = "extra_item_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
