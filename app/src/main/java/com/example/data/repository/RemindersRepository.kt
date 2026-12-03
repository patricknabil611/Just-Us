package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.model.ItemReminder
import com.example.data.model.ListItem
import com.example.data.model.ReminderChannel
import com.example.data.model.ReminderRepeat
import com.example.data.model.ReminderStatus
import com.example.data.model.SharedList
import com.example.data.model.UserNotificationPrefs
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.TimeZone

/**
 * Single source of truth for item reminders at /lists/{listId}/items/{itemId}/reminders/{reminderId}
 * and per-user notification preferences at /users/{uid}/prefs/notifications.
 * Automatically keeps parent ListItem.reminderCount accurate without requiring custom Firestore indexes.
 */
class RemindersRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in before accessing reminders.")
    }

    private fun remindersCollection(listId: String, itemId: String) =
        db.collection(ListsRepository.COLLECTION_LISTS)
            .document(listId)
            .collection(ListsRepository.COLLECTION_ITEMS)
            .document(itemId)
            .collection(COLLECTION_REMINDERS)

    private fun itemDocument(listId: String, itemId: String) =
        db.collection(ListsRepository.COLLECTION_LISTS)
            .document(listId)
            .collection(ListsRepository.COLLECTION_ITEMS)
            .document(itemId)

    private fun prefsDocument(userId: String) =
        db.collection("users")
            .document(userId)
            .collection(COLLECTION_PREFS)
            .document(UserNotificationPrefs.DOC_ID)

    fun observeItemReminders(
        listId: String,
        itemId: String,
        userId: String,
    ): Flow<List<ItemReminder>> = flow {
        require(listId.isNotBlank() && itemId.isNotBlank()) { "listId and itemId must not be blank" }
        val path = "${ListsRepository.COLLECTION_LISTS}/$listId/${ListsRepository.COLLECTION_ITEMS}/$itemId/$COLLECTION_REMINDERS"
        emitAll(
            remindersCollection(listId, itemId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ItemReminder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { rem ->
                        // Ensure denormalized listId/itemId are always populated
                        rem.copy(
                            listId = rem.listId.ifBlank { listId },
                            itemId = rem.itemId.ifBlank { itemId },
                        )
                    }.sortedBy { it.remindAtMillis() }
                }
                .catch { error ->
                    val firestoreError = error.unwrapFirestoreError()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    emit(emptyList())
                },
        )
    }

    suspend fun addReminder(
        list: SharedList,
        item: ListItem,
        remindAtMillis: Long,
        repeat: ReminderRepeat,
        customIntervalDays: Int?,
        repeatUntilMillis: Long?,
        notifyUids: List<String>,
        message: String,
        channel: ReminderChannel,
        snoozeMinutes: Int,
    ): Result<ItemReminder> {
        val path = "${ListsRepository.COLLECTION_LISTS}/${list.id}/${ListsRepository.COLLECTION_ITEMS}/${item.id}/$COLLECTION_REMINDERS"
        return try {
            val uid = requireUserId()
            val cleanNotifyUids = notifyUids
                .filter { it.isNotBlank() && it in list.memberUids }
                .distinct()
                .ifEmpty { listOf(uid) }
                .take(12)

            val docRef = remindersCollection(list.id, item.id).document()
            val remindAtTs = Timestamp(Date(remindAtMillis))
            val repeatUntilTs = repeatUntilMillis?.takeIf { repeat != ReminderRepeat.NONE }?.let { Timestamp(Date(it)) }
            val cleanCustomDays = if (repeat == ReminderRepeat.CUSTOM) {
                (customIntervalDays ?: 2).coerceIn(1, 365)
            } else {
                null
            }
            val cleanSnooze = snoozeMinutes.coerceIn(1, 1440)
            val cleanMessage = message.trim().take(300)

            val payload = mutableMapOf<String, Any>(
                "remindAt" to remindAtTs,
                "repeat" to repeat.wireValue,
                "notifyUids" to cleanNotifyUids,
                "message" to cleanMessage,
                "channel" to channel.wireValue,
                "snoozeMinutes" to cleanSnooze,
                "status" to ReminderStatus.ACTIVE.wireValue,
                "createdByUid" to uid,
                "listId" to list.id,
                "itemId" to item.id,
                "itemTitle" to item.title.trim().take(200),
                "listTitle" to list.title.trim().take(100),
                "listIcon" to list.icon.trim().ifEmpty { "📝" }.take(16),
                "listColorHex" to list.colorHex,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (cleanCustomDays != null) {
                payload["customIntervalDays"] = cleanCustomDays
            }
            if (repeatUntilTs != null) {
                payload["repeatUntil"] = repeatUntilTs
            }

            val batch = db.batch()
            batch.set(docRef, payload)
            batch.update(
                itemDocument(list.id, item.id),
                mapOf(
                    "reminderCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()

            Result.success(
                ItemReminder(
                    id = docRef.id,
                    remindAt = remindAtTs,
                    repeat = repeat.wireValue,
                    customIntervalDays = cleanCustomDays,
                    repeatUntil = repeatUntilTs,
                    notifyUids = cleanNotifyUids,
                    message = cleanMessage,
                    channel = channel.wireValue,
                    snoozeMinutes = cleanSnooze,
                    status = ReminderStatus.ACTIVE.wireValue,
                    createdByUid = uid,
                    listId = list.id,
                    itemId = item.id,
                    itemTitle = item.title.trim().take(200),
                    listTitle = list.title.trim().take(100),
                    listIcon = list.icon.trim().ifEmpty { "📝" }.take(16),
                    listColorHex = list.colorHex,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateReminder(
        list: SharedList,
        item: ListItem,
        reminderId: String,
        remindAtMillis: Long,
        repeat: ReminderRepeat,
        customIntervalDays: Int?,
        repeatUntilMillis: Long?,
        notifyUids: List<String>,
        message: String,
        channel: ReminderChannel,
        snoozeMinutes: Int,
        status: ReminderStatus = ReminderStatus.ACTIVE,
    ): Result<Unit> {
        val path = "${ListsRepository.COLLECTION_LISTS}/${list.id}/${ListsRepository.COLLECTION_ITEMS}/${item.id}/$COLLECTION_REMINDERS/$reminderId"
        return try {
            val uid = requireUserId()
            val cleanNotifyUids = notifyUids
                .filter { it.isNotBlank() && it in list.memberUids }
                .distinct()
                .ifEmpty { listOf(uid) }
                .take(12)

            val remindAtTs = Timestamp(Date(remindAtMillis))
            val repeatUntilTs = repeatUntilMillis?.takeIf { repeat != ReminderRepeat.NONE }?.let { Timestamp(Date(it)) }
            val cleanCustomDays = if (repeat == ReminderRepeat.CUSTOM) {
                (customIntervalDays ?: 2).coerceIn(1, 365)
            } else {
                null
            }

            val updates = mutableMapOf<String, Any?>(
                "remindAt" to remindAtTs,
                "repeat" to repeat.wireValue,
                "customIntervalDays" to cleanCustomDays,
                "repeatUntil" to repeatUntilTs,
                "notifyUids" to cleanNotifyUids,
                "message" to message.trim().take(300),
                "channel" to channel.wireValue,
                "snoozeMinutes" to snoozeMinutes.coerceIn(1, 1440),
                "status" to status.wireValue,
                "deliveredToUids" to emptyList<String>(),
                "seenByUids" to emptyList<String>(),
                "itemTitle" to item.title.trim().take(200),
                "listTitle" to list.title.trim().take(100),
                "listIcon" to list.icon.trim().ifEmpty { "📝" }.take(16),
                "listColorHex" to list.colorHex,
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            remindersCollection(list.id, item.id)
                .document(reminderId)
                .update(updates)
                .await()
            reconcileItemReminderCount(list.id, item.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReminder(
        listId: String,
        itemId: String,
        reminderId: String,
    ): Result<Unit> {
        val path = "${ListsRepository.COLLECTION_LISTS}/$listId/${ListsRepository.COLLECTION_ITEMS}/$itemId/$COLLECTION_REMINDERS/$reminderId"
        return try {
            requireUserId()
            remindersCollection(listId, itemId).document(reminderId).delete().await()
            reconcileItemReminderCount(listId, itemId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun markReminderDone(
        listId: String,
        itemId: String,
        reminderId: String,
        alsoCompleteItem: Boolean = false,
    ): Result<Unit> {
        val path = "${ListsRepository.COLLECTION_LISTS}/$listId/${ListsRepository.COLLECTION_ITEMS}/$itemId/$COLLECTION_REMINDERS/$reminderId"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            batch.update(
                remindersCollection(listId, itemId).document(reminderId),
                mapOf(
                    "status" to ReminderStatus.DONE.wireValue,
                    "seenByUids" to FieldValue.arrayUnion(uid),
                    "seenAtByUid.$uid" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            if (alsoCompleteItem) {
                batch.update(
                    itemDocument(listId, itemId),
                    mapOf(
                        "isDone" to true,
                        "doneByUid" to uid,
                        "doneAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            batch.commit().await()
            reconcileItemReminderCount(listId, itemId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun snoozeReminder(
        listId: String,
        itemId: String,
        reminderId: String,
        snoozeMinutes: Int,
    ): Result<Long> {
        val path = "${ListsRepository.COLLECTION_LISTS}/$listId/${ListsRepository.COLLECTION_ITEMS}/$itemId/$COLLECTION_REMINDERS/$reminderId"
        return try {
            val uid = requireUserId()
            val snoozedMillis = System.currentTimeMillis() + snoozeMinutes.coerceIn(1, 1440) * 60_000L
            remindersCollection(listId, itemId)
                .document(reminderId)
                .update(
                    mapOf(
                        "remindAt" to Timestamp(Date(snoozedMillis)),
                        "status" to ReminderStatus.ACTIVE.wireValue,
                        "deliveredToUids" to emptyList<String>(),
                        "seenByUids" to FieldValue.arrayUnion(uid),
                        "seenAtByUid.$uid" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            reconcileItemReminderCount(listId, itemId)
            Result.success(snoozedMillis)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markReminderDelivered(
        listId: String,
        itemId: String,
        reminderId: String,
    ): Result<Unit> {
        val path = "${ListsRepository.COLLECTION_LISTS}/$listId/${ListsRepository.COLLECTION_ITEMS}/$itemId/$COLLECTION_REMINDERS/$reminderId"
        return try {
            val uid = requireUserId()
            remindersCollection(listId, itemId)
                .document(reminderId)
                .update(
                    mapOf(
                        "deliveredToUids" to FieldValue.arrayUnion(uid),
                        "deliveredAtByUid.$uid" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markReminderSeen(
        listId: String,
        itemId: String,
        reminderId: String,
    ): Result<Unit> {
        val path = "${ListsRepository.COLLECTION_LISTS}/$listId/${ListsRepository.COLLECTION_ITEMS}/$itemId/$COLLECTION_REMINDERS/$reminderId"
        return try {
            val uid = requireUserId()
            remindersCollection(listId, itemId)
                .document(reminderId)
                .update(
                    mapOf(
                        "deliveredToUids" to FieldValue.arrayUnion(uid),
                        "seenByUids" to FieldValue.arrayUnion(uid),
                        "seenAtByUid.$uid" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun reconcileItemReminderCount(listId: String, itemId: String) {
        runCatching {
            val openCount = remindersCollection(listId, itemId)
                .get()
                .await()
                .documents
                .count { doc ->
                    ReminderStatus.fromWire(doc.getString("status")) != ReminderStatus.DONE
                }
            itemDocument(listId, itemId)
                .update(
                    mapOf(
                        "reminderCount" to openCount,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
        }
    }

    // -------------------------------------------------------------------------
    // Per-User Notification Preferences (/users/{uid}/prefs/notifications)
    // -------------------------------------------------------------------------

    fun observeNotificationPrefs(userId: String): Flow<UserNotificationPrefs> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/$COLLECTION_PREFS/${UserNotificationPrefs.DOC_ID}"
        emitAll(
            prefsDocument(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        UserNotificationPrefs()
                    } else {
                        snapshot.toObject(
                            UserNotificationPrefs::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ) ?: UserNotificationPrefs()
                    }
                }
                .catch { error ->
                    val firestoreError = error.unwrapFirestoreError()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    emit(UserNotificationPrefs())
                },
        )
    }

    suspend fun saveNotificationPrefs(
        userId: String,
        prefs: UserNotificationPrefs,
    ): Result<Unit> {
        val path = "users/$userId/$COLLECTION_PREFS/${UserNotificationPrefs.DOC_ID}"
        return try {
            val uid = requireUserId()
            require(uid == userId) { "Can only update your own notification preferences." }
            val payload = mapOf<String, Any>(
                "soundEnabled" to prefs.soundEnabled,
                "vibrationEnabled" to prefs.vibrationEnabled,
                "quietHoursEnabled" to prefs.quietHoursEnabled,
                "quietHoursStartMinutes" to prefs.quietHoursStartMinutes.coerceIn(0, 1439),
                "quietHoursEndMinutes" to prefs.quietHoursEndMinutes.coerceIn(0, 1439),
                "allowUrgentInQuietHours" to prefs.allowUrgentInQuietHours,
                "defaultSnoozeMinutes" to prefs.defaultSnoozeMinutes.coerceIn(1, 1440),
                "defaultReminderOffsetMinutes" to prefs.defaultReminderOffsetMinutes.coerceIn(0, 10080),
                "timezoneId" to (prefs.timezoneId?.takeIf { it.isNotBlank() } ?: TimeZone.getDefault().id).take(80),
                "hideNotificationContent" to prefs.hideNotificationContent,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            prefsDocument(userId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val COLLECTION_REMINDERS = "reminders"
        const val COLLECTION_PREFS = "prefs"
    }
}
