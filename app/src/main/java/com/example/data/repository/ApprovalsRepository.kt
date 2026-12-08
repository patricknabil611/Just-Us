package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.model.ApprovalStatus
import com.example.data.model.CollaboratorApproval
import com.example.data.model.Couple
import com.example.data.model.MemberRole
import com.example.data.model.NotificationType
import com.example.data.model.ShareLinkMetadata
import com.example.data.model.SharedList
import com.example.data.model.UserProfile
import com.example.ui.theme.normalizeHexColor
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

/**
 * Repository for /approvals/{approvalId} — two-sided partner approval for extra list collaborators.
 *
 * All queries strictly mirror firestore.rules predicates:
 * - Partners query whereArrayContains("partnerUids", uid)
 * - Target users query whereEqualTo("targetEmail", email) + whereIn("status", ["approved", "accepted", "declined"])
 */
class ApprovalsRepository(
    private val db: FirebaseFirestore,
    private val notificationsRepository: NotificationsRepository,
    private val auth: FirebaseAuth = Firebase.auth,
) {

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in before managing collaborator requests.")
    }

    fun observeCoupleApprovals(userId: String): Flow<List<CollaboratorApproval>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        emitAll(
            db.collection(COLLECTION_APPROVALS)
                .whereArrayContains("partnerUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CollaboratorApproval::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = error.unwrapFirestoreError()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.LIST, COLLECTION_APPROVALS)
                    }
                    throw error
                },
        )
    }

    fun observeIncomingInvitations(userEmail: String?): Flow<List<CollaboratorApproval>> {
        val cleanEmail = userEmail?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            ?: return flowOf(emptyList())
        return flow {
            val activeUid = auth.currentUser?.uid
            emitAll(
                db.collection(COLLECTION_APPROVALS)
                    .whereEqualTo("targetEmail", cleanEmail)
                    .whereIn(
                        "status",
                        listOf(
                            ApprovalStatus.APPROVED.wireValue,
                            ApprovalStatus.ACCEPTED.wireValue,
                            ApprovalStatus.DECLINED.wireValue,
                        ),
                    )
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            CollaboratorApproval::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ).sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                    }
                    .catch { error ->
                        val firestoreError = error.unwrapFirestoreError()
                        if (firestoreError == null && error is CancellationException) throw error
                        val ex = firestoreError ?: (error as? Exception)
                        if (ex != null && activeUid != null && auth.currentUser?.uid == activeUid) {
                            handleFirestoreError(ex, OperationType.LIST, COLLECTION_APPROVALS)
                        }
                        emit(emptyList())
                    },
            )
        }
    }

    /**
     * Observes the signed-in user's latest link-based accessRequest (if any) for [listId],
     * enabling the No Access screen to update live as Partner 1 and Partner 2 approve.
     */
    fun observeMyAccessRequestForList(
        listId: String,
        userId: String,
        userEmail: String?,
    ): Flow<CollaboratorApproval?> {
        val cleanEmail = userEmail?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            ?: return flowOf(null)
        if (listId.isBlank() || userId.isBlank()) return flowOf(null)
        return flow {
            emitAll(
                db.collection(COLLECTION_APPROVALS)
                    .whereEqualTo("targetEmail", cleanEmail)
                    .whereEqualTo("requestedByUid", userId)
                    .whereIn(
                        "type",
                        listOf(
                            CollaboratorApproval.TYPE_ACCESS_REQUEST,
                            CollaboratorApproval.TYPE_SOLO_ACCESS_REQUEST,
                        ),
                    )
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            CollaboratorApproval::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                            .filter { it.listId == listId && it.resolvedStatus() != ApprovalStatus.CANCELLED }
                            .maxByOrNull { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                    }
                    .catch { error ->
                        val firestoreError = error.unwrapFirestoreError()
                        if (firestoreError == null && error is CancellationException) throw error
                        emit(null)
                    },
            )
        }
    }

    /**
     * Phase 8: Signed-in non-member opens a shared list deep link and taps "Request access".
     * Creates /approvals/{id} with type="accessRequest", status="awaiting_partners",
     * requiring BOTH distinct partners to approve before the requester can join.
     */
    suspend fun submitAccessRequest(
        shareMeta: ShareLinkMetadata,
        requester: UserProfile,
    ): Result<String> {
        var path = COLLECTION_APPROVALS
        return try {
            val uid = requireUserId()
            val cleanEmail = requester.email.trim().lowercase(Locale.ROOT)
            require(cleanEmail.isNotBlank()) { "A verified Google email is required to request access." }
            val requesterName = requester.displayName.ifBlank { requester.firstName.ifBlank { "Friend" } }

            val approvalRef = db.collection(COLLECTION_APPROVALS).document()
            path = approvalRef.path

            if (shareMeta.isSoloShareLink()) {
                require(uid != shareMeta.ownerUid) { "You already own this list." }
                val payload = hashMapOf<String, Any?>(
                    "type" to CollaboratorApproval.TYPE_SOLO_ACCESS_REQUEST,
                    "listId" to shareMeta.listId,
                    "ownerUid" to shareMeta.ownerUid,
                    "partnerUids" to listOf(shareMeta.ownerUid),
                    "listTitle" to shareMeta.listTitle.trim().take(100).ifEmpty { "Shared list" },
                    "listIcon" to shareMeta.listIcon.trim().take(16).ifEmpty { "📝" },
                    "listColorHex" to normalizeHexColor(shareMeta.listColorHex),
                    "targetEmail" to cleanEmail,
                    "targetUid" to uid,
                    "targetDisplayName" to requesterName.take(100),
                    "requestedByUid" to uid,
                    "requestedByName" to requesterName.take(100),
                    "requestedByEmail" to cleanEmail,
                    "status" to ApprovalStatus.PENDING.wireValue,
                    "approvedByUid" to null,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                approvalRef.set(payload).await()

                notificationsRepository.createNotification(
                    type = NotificationType.SOLO_ACCESS_REQUESTED,
                    coupleId = null,
                    listId = shareMeta.listId,
                    listTitle = shareMeta.listTitle,
                    actorUid = uid,
                    actorName = requesterName,
                    recipientUid = shareMeta.ownerUid,
                    approvalId = approvalRef.id,
                    targetEmail = cleanEmail,
                )
                return Result.success(approvalRef.id)
            }

            val coupleId = shareMeta.coupleId?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("This list is not linked to a couple yet.")
            require(shareMeta.partnerUids.size == 2) { "This list does not have two paired partners." }
            require(uid !in shareMeta.partnerUids) { "Partners already have access to shared lists." }

            val payload = hashMapOf<String, Any?>(
                "type" to CollaboratorApproval.TYPE_ACCESS_REQUEST,
                "listId" to shareMeta.listId,
                "coupleId" to coupleId,
                "partnerUids" to shareMeta.partnerUids,
                "listTitle" to shareMeta.listTitle.trim().take(100).ifEmpty { "Shared list" },
                "listIcon" to shareMeta.listIcon.trim().take(16).ifEmpty { "📝" },
                "listColorHex" to normalizeHexColor(shareMeta.listColorHex),
                "targetEmail" to cleanEmail,
                "targetUid" to uid,
                "targetDisplayName" to requesterName.take(100),
                "requestedByUid" to uid,
                "requestedByName" to requesterName.take(100),
                "requestedByEmail" to cleanEmail,
                "status" to ApprovalStatus.AWAITING_PARTNERS.wireValue,
                "firstApprovedByUid" to null,
                "approvedByUid" to null,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            approvalRef.set(payload).await()

            // Notify BOTH partners so either can give the first approval
            shareMeta.partnerUids.forEach { partnerUid ->
                notificationsRepository.createNotification(
                    type = NotificationType.APPROVAL_REQUESTED,
                    coupleId = coupleId,
                    listId = shareMeta.listId,
                    listTitle = shareMeta.listTitle,
                    actorUid = uid,
                    actorName = requesterName,
                    recipientUid = partnerUid,
                    approvalId = approvalRef.id,
                    targetEmail = cleanEmail,
                )
            }

            Result.success(approvalRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Step 1: One partner requests adding [targetEmail] to a SHARED [list].
     * Creates /approvals/{id} with status="pending", approvedByUid=null,
     * and dispatches an approval_requested notification to the OTHER partner.
     */
    suspend fun requestAddCollaborator(
        list: SharedList,
        couple: Couple,
        requester: UserProfile,
        targetEmail: String,
    ): Result<String> {
        var path = COLLECTION_APPROVALS
        return try {
            val uid = requireUserId()
            require(!list.isPrivate) { "Private lists cannot have extra collaborators." }
            require(couple.id.isNotBlank() && couple.memberUids.size == 2) { "Pair with your partner first." }
            require(uid in couple.memberUids) { "Only couple partners can request collaborators." }

            val cleanTargetEmail = targetEmail.trim().lowercase(Locale.ROOT)
            val requesterEmail = requester.email.trim().lowercase(Locale.ROOT)
            val requesterName = requester.displayName.ifBlank { requester.firstName.ifBlank { "Partner" } }

            val approvalRef = db.collection(COLLECTION_APPROVALS).document()
            path = approvalRef.path

            val payload = hashMapOf<String, Any?>(
                "type" to CollaboratorApproval.TYPE_ADD_MEMBER,
                "listId" to list.id,
                "coupleId" to couple.id,
                "partnerUids" to couple.memberUids,
                "listTitle" to list.title.trim().take(100).ifEmpty { "Shared list" },
                "listIcon" to list.icon.trim().take(16).ifEmpty { "📝" },
                "listColorHex" to normalizeHexColor(list.colorHex),
                "targetEmail" to cleanTargetEmail,
                "requestedByUid" to uid,
                "requestedByName" to requesterName.take(100),
                "requestedByEmail" to requesterEmail,
                "status" to ApprovalStatus.PENDING.wireValue,
                "approvedByUid" to null,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            approvalRef.set(payload).await()

            // Notify the OTHER partner
            val otherPartner = couple.otherPartner(uid)
            if (otherPartner != null) {
                notificationsRepository.createNotification(
                    type = NotificationType.APPROVAL_REQUESTED,
                    coupleId = couple.id,
                    listId = list.id,
                    listTitle = list.title,
                    actorUid = uid,
                    actorName = requesterName,
                    recipientUid = otherPartner.uid,
                    approvalId = approvalRef.id,
                    targetEmail = cleanTargetEmail,
                )
            }

            Result.success(approvalRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Step 2 (Approve): Approves a pending collaborator request.
     * - For partner-initiated `addMember`: the OTHER partner approves -> status becomes `approved`.
     * - For link-initiated `accessRequest`:
     *   - 1st partner approves (`awaiting_partners` -> `pending`, sets `firstApprovedByUid`),
     *     notifies the OTHER partner, returns `Result.success(false)` (awaiting 2nd partner).
     *   - 2nd DISTINCT partner approves (`pending` -> `approved`, sets `approvedByUid`),
     *     notifies Partner 1 + requester, returns `Result.success(true)` (fully approved).
     */
    suspend fun approveRequest(
        approval: CollaboratorApproval,
        approver: UserProfile,
        grantedRole: MemberRole = MemberRole.EDITOR,
    ): Result<Boolean> {
        val path = "$COLLECTION_APPROVALS/${approval.id}"
        return try {
            val uid = requireUserId()
            val approverName = approver.displayName.ifBlank { approver.firstName.ifBlank { "Partner" } }
            val currentStatus = approval.resolvedStatus()

            if (approval.isSoloAccessRequest()) {
                require(uid == approval.ownerUid) { "Only the list owner can approve this request." }
                require(currentStatus == ApprovalStatus.PENDING) { "Request is no longer pending." }
                db.collection(COLLECTION_APPROVALS)
                    .document(approval.id)
                    .update(
                        mapOf(
                            "status" to ApprovalStatus.APPROVED.wireValue,
                            "approvedByUid" to uid,
                            "approvedByName" to approverName.take(100),
                            "grantedRole" to grantedRole.wireValue,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                    .await()

                notificationsRepository.createNotification(
                    type = NotificationType.COLLABORATOR_INVITED,
                    coupleId = null,
                    listId = approval.listId,
                    listTitle = approval.listTitle,
                    actorUid = uid,
                    actorName = approverName,
                    recipientUid = approval.targetUid?.takeIf { it.isNotBlank() },
                    recipientEmail = approval.targetEmail,
                    approvalId = approval.id,
                    targetEmail = approval.targetEmail,
                    memberRole = grantedRole,
                )
                return Result.success(true)
            }

            if (approval.isAccessRequest() && currentStatus == ApprovalStatus.AWAITING_PARTNERS) {
                require(uid in approval.partnerUids) { "Only couple partners can approve requests." }
                db.collection(COLLECTION_APPROVALS)
                    .document(approval.id)
                    .update(
                        mapOf(
                            "status" to ApprovalStatus.PENDING.wireValue,
                            "firstApprovedByUid" to uid,
                            "firstApprovedByName" to approverName.take(100),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                    .await()

                val otherPartnerUid = approval.partnerUids.firstOrNull { it != uid }
                if (!otherPartnerUid.isNullOrBlank()) {
                    notificationsRepository.createNotification(
                        type = NotificationType.APPROVAL_REQUESTED,
                        coupleId = approval.coupleId,
                        listId = approval.listId,
                        listTitle = approval.listTitle,
                        actorUid = uid,
                        actorName = approverName,
                        recipientUid = otherPartnerUid,
                        approvalId = approval.id,
                        targetEmail = approval.targetEmail,
                    )
                }
                return Result.success(false)
            }

            if (approval.isAccessRequest()) {
                require(currentStatus == ApprovalStatus.PENDING) { "Request is not awaiting second approval." }
                require(!approval.firstApprovedByUid.isNullOrBlank() && uid != approval.firstApprovedByUid) {
                    "Your partner must provide the second approval."
                }
            } else {
                require(uid != approval.requestedByUid) { "You cannot approve your own request." }
            }

            db.collection(COLLECTION_APPROVALS)
                .document(approval.id)
                .update(
                    mapOf(
                        "status" to ApprovalStatus.APPROVED.wireValue,
                        "approvedByUid" to uid,
                        "approvedByName" to approverName.take(100),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()

            // Notify Partner 1 (or requester for addMember) that partner approved
            val partnerToNotify = if (approval.isAccessRequest()) {
                approval.firstApprovedByUid
            } else {
                approval.requestedByUid
            }
            if (!partnerToNotify.isNullOrBlank()) {
                notificationsRepository.createNotification(
                    type = NotificationType.APPROVAL_APPROVED,
                    coupleId = approval.coupleId,
                    listId = approval.listId,
                    listTitle = approval.listTitle,
                    actorUid = uid,
                    actorName = approverName,
                    recipientUid = partnerToNotify,
                    approvalId = approval.id,
                    targetEmail = approval.targetEmail,
                )
            }

            // Notify the invited/requesting person by verified Google email (+ uid when known)
            notificationsRepository.createNotification(
                type = NotificationType.COLLABORATOR_INVITED,
                coupleId = approval.coupleId,
                listId = approval.listId,
                listTitle = approval.listTitle,
                actorUid = uid,
                actorName = approverName,
                recipientUid = approval.targetUid?.takeIf { it.isNotBlank() },
                recipientEmail = approval.targetEmail,
                approvalId = approval.id,
                targetEmail = approval.targetEmail,
            )

            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Step 2 (Decline): A partner or Solo list owner rejects a pending collaborator/access request.
     * Sets status="rejected" (approvedByUid remains null) and notifies the requester.
     */
    suspend fun rejectRequest(
        approval: CollaboratorApproval,
        rejecter: UserProfile,
    ): Result<Unit> {
        val path = "$COLLECTION_APPROVALS/${approval.id}"
        return try {
            val uid = requireUserId()
            val rejecterName = rejecter.displayName.ifBlank { rejecter.firstName.ifBlank { "Partner" } }

            if (approval.isSoloAccessRequest()) {
                require(uid == approval.ownerUid) { "Only the list owner can decline this request." }
                db.collection(COLLECTION_APPROVALS)
                    .document(approval.id)
                    .update(
                        mapOf(
                            "status" to ApprovalStatus.REJECTED.wireValue,
                            "approvedByName" to rejecterName.take(100),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                    .await()

                notificationsRepository.createNotification(
                    type = NotificationType.APPROVAL_REJECTED,
                    coupleId = null,
                    listId = approval.listId,
                    listTitle = approval.listTitle,
                    actorUid = uid,
                    actorName = rejecterName,
                    recipientUid = approval.requestedByUid,
                    approvalId = approval.id,
                    targetEmail = approval.targetEmail,
                )
                return Result.success(Unit)
            }

            if (approval.isAccessRequest()) {
                val status = approval.resolvedStatus()
                if (status == ApprovalStatus.PENDING) {
                    require(uid != approval.firstApprovedByUid) { "Only your partner can decide on this step." }
                }
            } else {
                require(uid != approval.requestedByUid) { "Use cancel for your own request." }
            }

            db.collection(COLLECTION_APPROVALS)
                .document(approval.id)
                .update(
                    mapOf(
                        "status" to ApprovalStatus.REJECTED.wireValue,
                        "approvedByName" to rejecterName.take(100),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()

            notificationsRepository.createNotification(
                type = NotificationType.APPROVAL_REJECTED,
                coupleId = approval.coupleId,
                listId = approval.listId,
                listTitle = approval.listTitle,
                actorUid = uid,
                actorName = rejecterName,
                recipientUid = approval.requestedByUid,
                approvalId = approval.id,
                targetEmail = approval.targetEmail,
            )

            if (approval.isAccessRequest() &&
                !approval.firstApprovedByUid.isNullOrBlank() &&
                approval.firstApprovedByUid != uid
            ) {
                notificationsRepository.createNotification(
                    type = NotificationType.APPROVAL_REJECTED,
                    coupleId = approval.coupleId,
                    listId = approval.listId,
                    listTitle = approval.listTitle,
                    actorUid = uid,
                    actorName = rejecterName,
                    recipientUid = approval.firstApprovedByUid,
                    approvalId = approval.id,
                    targetEmail = approval.targetEmail,
                )
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelRequest(approvalId: String): Result<Unit> {
        val path = "$COLLECTION_APPROVALS/$approvalId"
        return try {
            requireUserId()
            db.collection(COLLECTION_APPROVALS)
                .document(approvalId)
                .update(
                    mapOf(
                        "status" to ApprovalStatus.CANCELLED.wireValue,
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
     * Step 3 (Join): The invited user accepts an approved invitation.
     * Atomically updates /approvals/{id} (status="accepted") AND adds themselves to
     * /lists/{listId} (memberUids, extraMemberUids, extraMemberProfiles, lastJoinedApprovalId)
     * in a single WriteBatch verified server-side by firestore.rules.
     */
    suspend fun acceptCollaboratorInvitation(
        approval: CollaboratorApproval,
        joiner: UserProfile,
    ): Result<Unit> {
        val path = "$COLLECTION_APPROVALS/${approval.id}"
        return try {
            val uid = requireUserId()
            val displayName = joiner.displayName.ifBlank { joiner.firstName.ifBlank { "Collaborator" } }.take(100)
            val firstName = joiner.firstName.ifBlank { displayName.substringBefore(" ") }.take(60)
            val email = joiner.email.trim().lowercase(Locale.ROOT)

            val approvalRef = db.collection(COLLECTION_APPROVALS).document(approval.id)
            val listRef = db.collection(ListsRepository.COLLECTION_LISTS).document(approval.listId)

            val profileEntry = hashMapOf<String, Any?>(
                "uid" to uid,
                "displayName" to displayName,
                "firstName" to firstName,
                "email" to email,
                "colorId" to joiner.userColorId,
            )
            if (!joiner.photoUrl.isNullOrBlank()) {
                profileEntry["photoUrl"] = joiner.photoUrl
            }

            val batch = db.batch()
            batch.update(
                approvalRef,
                mapOf(
                    "status" to ApprovalStatus.ACCEPTED.wireValue,
                    "targetUid" to uid,
                    "targetDisplayName" to displayName,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            val listUpdates = mutableMapOf<String, Any>(
                "memberUids" to FieldValue.arrayUnion(uid),
                "extraMemberUids" to FieldValue.arrayUnion(uid),
                "extraMemberProfiles.$uid" to profileEntry,
                "lastJoinedApprovalId" to approval.id,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (approval.isSoloAccessRequest()) {
                listUpdates["memberRoles.$uid"] = approval.resolvedGrantedRole().wireValue
            }
            batch.update(listRef, listUpdates)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun declineCollaboratorInvitation(approvalId: String): Result<Unit> {
        val path = "$COLLECTION_APPROVALS/$approvalId"
        return try {
            requireUserId()
            db.collection(COLLECTION_APPROVALS)
                .document(approvalId)
                .update(
                    mapOf(
                        "status" to ApprovalStatus.DECLINED.wireValue,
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
        const val COLLECTION_APPROVALS = "approvals"
    }
}
