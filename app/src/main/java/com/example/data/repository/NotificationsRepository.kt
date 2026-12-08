package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.model.AppNotification
import com.example.data.model.NotificationType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.Locale

/**
 * Manages /notifications/{notificationId} and /users/{uid}/devices/{deviceId} (FCM tokens).
 */
class NotificationsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {

    fun observeNotificationsForUser(
        userId: String,
        userEmail: String?,
    ): Flow<List<AppNotification>> {
        val normalizedEmail = userEmail?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }

        val byUidFlow: Flow<List<AppNotification>> = flow {
            require(userId.isNotBlank()) { "userId must not be blank" }
            emitAll(
                db.collection(COLLECTION_NOTIFICATIONS)
                    .whereEqualTo("recipientUid", userId)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            AppNotification::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    }
                    .catch { error ->
                        val firestoreError = error.unwrapFirestoreError()
                        if (firestoreError == null && error is CancellationException) throw error
                        val ex = firestoreError ?: (error as? Exception)
                        if (ex != null && auth.currentUser?.uid == userId) {
                            handleFirestoreError(ex, OperationType.LIST, COLLECTION_NOTIFICATIONS)
                        }
                        emit(emptyList())
                    },
            )
        }

        val byEmailFlow: Flow<List<AppNotification>> = if (normalizedEmail == null) {
            flowOf(emptyList())
        } else {
            flow {
                emitAll(
                    db.collection(COLLECTION_NOTIFICATIONS)
                        .whereEqualTo("recipientEmail", normalizedEmail)
                        .snapshots()
                        .map { snapshot ->
                            snapshot.toObjects(
                                AppNotification::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                            )
                        }
                        .catch { error ->
                            val firestoreError = error.unwrapFirestoreError()
                            if (firestoreError == null && error is CancellationException) throw error
                            val ex = firestoreError ?: (error as? Exception)
                            if (ex != null && auth.currentUser?.uid == userId) {
                                handleFirestoreError(ex, OperationType.LIST, COLLECTION_NOTIFICATIONS)
                            }
                            emit(emptyList())
                        },
                )
            }
        }

        return combine(byUidFlow, byEmailFlow) { byUid, byEmail ->
            (byUid + byEmail)
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt?.seconds ?: it.updatedAt?.seconds ?: 0L }
                .take(30)
        }
    }

    suspend fun createNotification(
        type: NotificationType,
        coupleId: String? = null,
        listId: String? = null,
        listTitle: String,
        actorUid: String,
        actorName: String,
        recipientUid: String? = null,
        recipientEmail: String? = null,
        approvalId: String? = null,
        targetEmail: String? = null,
        itemId: String? = null,
        itemTitle: String? = null,
        memberRole: com.example.data.model.MemberRole? = null,
    ): Result<String> {
        var path = COLLECTION_NOTIFICATIONS
        return try {
            val docRef = db.collection(COLLECTION_NOTIFICATIONS).document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "type" to type.wireValue,
                "listTitle" to listTitle.trim().take(100).ifEmpty { "Shared list" },
                "actorUid" to actorUid,
                "actorName" to actorName.trim().take(100).ifEmpty { "Partner" },
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!coupleId.isNullOrBlank()) {
                payload["coupleId"] = coupleId
            }
            if (!listId.isNullOrBlank()) {
                payload["listId"] = listId
            }
            if (!approvalId.isNullOrBlank()) {
                payload["approvalId"] = approvalId
            }
            if (!itemId.isNullOrBlank()) {
                payload["itemId"] = itemId
            }
            if (!itemTitle.isNullOrBlank()) {
                payload["itemTitle"] = itemTitle.trim().take(200)
            }
            if (memberRole != null) {
                payload["memberRole"] = memberRole.wireValue
            }
            if (!recipientUid.isNullOrBlank()) {
                payload["recipientUid"] = recipientUid
            }
            val cleanRecipientEmail = recipientEmail?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            if (cleanRecipientEmail != null) {
                payload["recipientEmail"] = cleanRecipientEmail
            }
            val cleanTargetEmail = targetEmail?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            if (cleanTargetEmail != null) {
                payload["targetEmail"] = cleanTargetEmail
            }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Emits real-time activity notifications to all opted-in list/item members (excluding [actorUid])
     * whenever an item is added, edited, completed, or reassigned. Supports both Partner lists
     * and Solo lists shared with collaborators.
     */
    suspend fun emitItemActivityNotifications(
        list: com.example.data.model.SharedList,
        item: com.example.data.model.ListItem?,
        itemId: String,
        itemTitle: String,
        type: NotificationType,
        actorUid: String,
        actorName: String,
    ) {
        if (list.isPrivate || list.memberUids.size <= 1) return
        val coupleId = list.coupleId?.takeIf { it.isNotBlank() }
        val listRecipients = if (list.notifyOnActivity) list.activityNotifyUids else emptyList()
        val itemRecipients = if (item?.notifyOnActivity == true) item.activityNotifyUids else emptyList()
        val recipients = (listRecipients + itemRecipients)
            .distinct()
            .filter { uid -> uid.isNotBlank() && uid != actorUid && uid in list.memberUids }

        for (recipientUid in recipients) {
            createNotification(
                type = type,
                coupleId = coupleId,
                listId = list.id,
                listTitle = list.title,
                actorUid = actorUid,
                actorName = actorName,
                recipientUid = recipientUid,
                itemId = itemId,
                itemTitle = itemTitle,
            )
        }
    }

    suspend fun markRead(notificationId: String): Result<Unit> {
        val path = "$COLLECTION_NOTIFICATIONS/$notificationId"
        return try {
            if (notificationId.isBlank()) return Result.success(Unit)
            db.collection(COLLECTION_NOTIFICATIONS)
                .document(notificationId)
                .update(
                    mapOf(
                        "read" to true,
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

    suspend fun saveDeviceToken(
        uid: String,
        token: String,
        deviceId: String? = null,
        timezoneId: String? = null,
        utcOffsetMinutes: Int? = null,
        appVersion: String? = null,
    ): Result<Unit> {
        if (uid.isBlank() || token.length < 10) return Result.success(Unit)
        val resolvedDeviceId = deviceId?.takeIf { it.isNotBlank() }
            ?: ("android_" + sha256Prefix(token))
        val path = "users/$uid/$SUBCOLLECTION_DEVICES/$resolvedDeviceId"
        return try {
            val payload = mutableMapOf<String, Any>(
                "token" to token,
                "platform" to "android",
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            timezoneId?.trim()?.take(80)?.takeIf { it.isNotEmpty() }?.let {
                payload["timezoneId"] = it
            }
            if (utcOffsetMinutes != null) {
                payload["utcOffsetMinutes"] = utcOffsetMinutes.coerceIn(-840, 840)
            }
            appVersion?.trim()?.take(40)?.takeIf { it.isNotEmpty() }?.let {
                payload["appVersion"] = it
            }
            db.collection("users")
                .document(uid)
                .collection(SUBCOLLECTION_DEVICES)
                .document(resolvedDeviceId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDeviceToken(uid: String, deviceId: String): Result<Unit> {
        if (uid.isBlank() || deviceId.isBlank()) return Result.success(Unit)
        val path = "users/$uid/$SUBCOLLECTION_DEVICES/$deviceId"
        return try {
            db.collection("users")
                .document(uid)
                .collection(SUBCOLLECTION_DEVICES)
                .document(deviceId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun sha256Prefix(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val COLLECTION_NOTIFICATIONS = "notifications"
        const val SUBCOLLECTION_DEVICES = "devices"
    }
}
