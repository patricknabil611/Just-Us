package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.model.Couple
import com.example.data.model.InviteStatus
import com.example.data.model.PartnerInvite
import com.example.data.model.UserProfile
import com.example.ui.theme.PartnerColorId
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
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Manages partner pairing invites (/partnerInvites/{inviteId}) and coupled links (/couples/{coupleId}).
 * Every query strictly mirrors firestore.rules predicates (rules are not filters).
 */
class CoupleRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    /**
     * Observes the active /couples/{coupleId} document containing [userId].
     */
    fun observeCouple(userId: String): Flow<Couple?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        emitAll(
            db.collection(COLLECTION_COUPLES)
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Couple::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).firstOrNull()
                }
                .catch { error ->
                    val firestoreError = error.unwrapFirestoreError()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, COLLECTION_COUPLES)
                    }
                    throw error
                },
        )
    }

    /**
     * Observes incoming pending partner invites addressed to the signed-in user's lowercase email.
     */
    fun observeIncomingPendingInvites(userId: String, userEmail: String): Flow<List<PartnerInvite>> = flow {
        val normalizedEmail = userEmail.trim().lowercase()
        if (userId.isBlank() || normalizedEmail.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection(COLLECTION_INVITES)
                .whereEqualTo("toEmail", normalizedEmail)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PartnerInvite::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                        .filter { it.resolvedStatus() == InviteStatus.PENDING }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = error.unwrapFirestoreError()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, COLLECTION_INVITES)
                    }
                    throw error
                },
        )
    }

    /**
     * Observes outgoing pending partner invites created by [userId].
     */
    fun observeOutgoingPendingInvites(userId: String): Flow<List<PartnerInvite>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        emitAll(
            db.collection(COLLECTION_INVITES)
                .whereEqualTo("fromUid", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PartnerInvite::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                        .filter { it.resolvedStatus() == InviteStatus.PENDING }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = error.unwrapFirestoreError()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, COLLECTION_INVITES)
                    }
                    throw error
                },
        )
    }

    /**
     * Sends a partner invite to [partnerEmail] from [senderProfile].
     */
    suspend fun sendPartnerInvite(
        senderProfile: UserProfile,
        partnerEmail: String,
    ): Result<Unit> {
        var path = COLLECTION_INVITES
        return try {
            val uid = requireUserId()
            check(uid == senderProfile.uid) { "Signed-in user mismatch" }

            val normalizedTarget = partnerEmail.trim().lowercase()
            val normalizedSender = senderProfile.email.trim().lowercase()
            require(EMAIL_REGEX.matches(normalizedTarget)) { "Invalid partner email format" }
            require(normalizedTarget != normalizedSender) { "Cannot invite your own email" }

            val inviteRef = db.collection(COLLECTION_INVITES).document()
            path = inviteRef.path

            val payload = mutableMapOf<String, Any?>(
                "fromUid" to uid,
                "fromEmail" to normalizedSender,
                "fromDisplayName" to senderProfile.displayName.take(100),
                "fromFirstName" to senderProfile.firstName.take(60),
                "fromPhotoUrl" to senderProfile.photoUrl?.take(1000),
                "fromColorId" to senderProfile.resolvedColorId().name,
                "toEmail" to normalizedTarget,
                "status" to InviteStatus.PENDING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            @Suppress("UNCHECKED_CAST")
            inviteRef.set(payload as Map<String, Any>).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically accepts a pending invite, creates /couples/{coupleId} linking both UIDs,
     * and updates the accepting user's /users/{uid}.coupleId in a single WriteBatch.
     */
    suspend fun acceptInvite(
        invite: PartnerInvite,
        accepterProfile: UserProfile,
    ): Result<String> {
        var path = "$COLLECTION_INVITES/${invite.id}"
        return try {
            val uid = requireUserId()
            check(uid == accepterProfile.uid) { "Signed-in user mismatch" }
            require(invite.id.isNotBlank()) { "Invite ID must not be blank" }
            require(invite.fromUid != uid) { "Cannot accept your own invite" }

            val coupleRef = db.collection(COLLECTION_COUPLES).document()
            val inviteRef = db.collection(COLLECTION_INVITES).document(invite.id)
            val userRef = db.collection(UserRepository.COLLECTION_USERS).document(uid)
            path = coupleRef.path

            val couplePayload = mutableMapOf<String, Any?>(
                "memberUids" to listOf(invite.fromUid, uid),
                "partnerAUid" to invite.fromUid,
                "partnerBUid" to uid,
                "partnerAFirstName" to invite.fromFirstName.take(60),
                "partnerADisplayName" to invite.fromDisplayName.take(100),
                "partnerAEmail" to invite.fromEmail.trim().lowercase(),
                "partnerAPhotoUrl" to invite.fromPhotoUrl?.take(1000),
                "partnerAColorId" to invite.resolvedFromColorId().name,
                "partnerBFirstName" to accepterProfile.firstName.take(60),
                "partnerBDisplayName" to accepterProfile.displayName.take(100),
                "partnerBEmail" to accepterProfile.email.trim().lowercase(),
                "partnerBPhotoUrl" to accepterProfile.photoUrl?.take(1000),
                "partnerBColorId" to accepterProfile.resolvedColorId().name,
                "inviteId" to invite.id,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            @Suppress("UNCHECKED_CAST")
            val batch = db.batch()
            batch.set(coupleRef, couplePayload as Map<String, Any>)
            batch.update(
                inviteRef,
                mapOf(
                    "status" to InviteStatus.ACCEPTED.name,
                    "coupleId" to coupleRef.id,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.update(
                userRef,
                mapOf(
                    "coupleId" to coupleRef.id,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()

            Result.success(coupleRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Declines an incoming pending invite.
     */
    suspend fun declineInvite(inviteId: String): Result<Unit> {
        val path = "$COLLECTION_INVITES/$inviteId"
        return try {
            requireUserId()
            require(inviteId.isNotBlank()) { "Invite ID must not be blank" }
            db.collection(COLLECTION_INVITES).document(inviteId)
                .update(
                    mapOf(
                        "status" to InviteStatus.DECLINED.name,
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

    /**
     * Cancels an outgoing pending invite created by the signed-in user.
     */
    suspend fun cancelInvite(inviteId: String): Result<Unit> {
        val path = "$COLLECTION_INVITES/$inviteId"
        return try {
            requireUserId()
            require(inviteId.isNotBlank()) { "Invite ID must not be blank" }
            db.collection(COLLECTION_INVITES).document(inviteId)
                .update(
                    mapOf(
                        "status" to InviteStatus.CANCELLED.name,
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

    /**
     * Mirrors the signed-in user's chosen color onto their own side of /couples/{coupleId}.
     */
    suspend fun updateMyColorInCouple(
        couple: Couple,
        colorId: PartnerColorId,
    ): Result<Unit> {
        val path = "$COLLECTION_COUPLES/${couple.id}"
        return try {
            val uid = requireUserId()
            require(couple.id.isNotBlank()) { "Couple ID must not be blank" }
            val colorField = when (uid) {
                couple.partnerAUid -> "partnerAColorId"
                couple.partnerBUid -> "partnerBColorId"
                else -> throw IllegalStateException("Current user is not a member of couple ${couple.id}")
            }
            db.collection(COLLECTION_COUPLES).document(couple.id)
                .update(
                    mapOf(
                        colorField to colorId.name,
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

    companion object {
        const val COLLECTION_INVITES = "partnerInvites"
        const val COLLECTION_COUPLES = "couples"
        val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    }
}
