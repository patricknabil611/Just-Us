package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.model.AppMode
import com.example.data.model.Couple
import com.example.data.model.ItemPriority
import com.example.data.model.ListInvite
import com.example.data.model.ListItem
import com.example.data.model.MemberRole
import com.example.data.model.NotificationType
import com.example.data.model.ShareLinkMetadata
import com.example.data.model.SharedList
import com.example.data.model.UserProfile
import com.example.ui.theme.normalizeHexColor
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import android.util.Log
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Date
import java.util.Locale

/**
 * Single source of truth for /lists/{listId} and /lists/{listId}/items/{itemId}.
 * All queries strictly match firestore.rules predicates using single-field indexes.
 */
class ListsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in before accessing lists.")
    }

    /**
     * Waits briefly for server acknowledgement when online so genuine permission/validation
     * errors surface immediately, while returning cleanly when offline because Firestore has
     * already committed the mutation to its persistent local cache and will sync on reconnect.
     */
    private suspend fun <T> Task<T>.awaitOfflineSafe(path: String) {
        addOnFailureListener { err ->
            Log.w(TAG, "Deferred Firestore write failed for $path", err)
        }
        withTimeoutOrNull(OFFLINE_WRITE_ACK_TIMEOUT_MS) { await() }
    }

    /**
     * Observes all lists visible to [userId] (shared lists where userId is a member + userId's
     * own private lists). Private lists always store memberUids == [ownerUid].
     */
    fun observeLists(userId: String): Flow<List<SharedList>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        emitAll(
            db.collection(COLLECTION_LISTS)
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SharedList::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                        .filter { list ->
                            !list.isPrivate || list.ownerUid == userId
                        }
                        .sortedWith(
                            compareByDescending<SharedList> { it.pinned }
                                .thenByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L },
                        )
                }
                .catch { error ->
                    val firestoreError = error.unwrapFirestoreError()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, COLLECTION_LISTS)
                    }
                    throw error
                },
        )
    }

    fun observeList(listId: String, userId: String): Flow<SharedList?> = flow {
        require(listId.isNotBlank()) { "listId must not be blank" }
        val path = "$COLLECTION_LISTS/$listId"
        emitAll(
            db.collection(COLLECTION_LISTS)
                .document(listId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            SharedList::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = error.unwrapFirestoreError()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                },
        )
    }

    fun observeListItems(listId: String, userId: String): Flow<List<ListItem>> = flow {
        require(listId.isNotBlank()) { "listId must not be blank" }
        val path = "$COLLECTION_LISTS/$listId/$COLLECTION_ITEMS"
        emitAll(
            db.collection(COLLECTION_LISTS)
                .document(listId)
                .collection(COLLECTION_ITEMS)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ListItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedWith(
                        compareBy<ListItem> { it.sortOrder }
                            .thenBy { it.createdAt?.seconds ?: 0L }
                            .thenBy { it.id },
                    )
                }
                .catch { error ->
                    val firestoreError = error.unwrapFirestoreError()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun createList(
        title: String,
        icon: String,
        colorHex: String,
        category: String,
        isPrivate: Boolean,
        couple: Couple?,
        notifyOnActivity: Boolean = false,
        activityNotifyUids: List<String> = emptyList(),
    ): Result<String> {
        var path = COLLECTION_LISTS
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(100)
            val cleanIcon = icon.trim().ifEmpty { "📝" }.take(16)
            val cleanCategory = category.trim().ifEmpty { "Other" }.take(60)
            require(cleanTitle.isNotEmpty()) { "List title cannot be empty." }

            val coupleId = couple?.id?.takeIf { it.isNotBlank() }
            val memberUids = resolveMemberUids(
                ownerUid = uid,
                isPrivate = isPrivate,
                couple = couple,
            )
            val effectiveNotify = !isPrivate && notifyOnActivity
            val cleanNotifyUids = if (effectiveNotify) {
                activityNotifyUids.filter { it in memberUids }.distinct().take(12)
            } else {
                emptyList()
            }

            val listRef = db.collection(COLLECTION_LISTS).document()
            path = listRef.path

            val payload = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "icon" to cleanIcon,
                "colorHex" to normalizeHexColor(colorHex),
                "category" to cleanCategory,
                "isPrivate" to isPrivate,
                "ownerUid" to uid,
                "memberUids" to memberUids,
                "notifyOnActivity" to effectiveNotify,
                "activityNotifyUids" to cleanNotifyUids,
                "archived" to false,
                "pinned" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (coupleId != null) {
                payload["coupleId"] = coupleId
            }

            listRef.set(payload).awaitOfflineSafe(path)
            Result.success(listRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateList(
        existingList: SharedList,
        title: String,
        icon: String,
        colorHex: String,
        category: String,
        isPrivate: Boolean,
        couple: Couple?,
        notifyOnActivity: Boolean = existingList.notifyOnActivity,
        activityNotifyUids: List<String> = existingList.activityNotifyUids,
    ): Result<Unit> {
        val path = "$COLLECTION_LISTS/${existingList.id}"
        return try {
            val uid = requireUserId()
            require(existingList.id.isNotBlank()) { "listId must not be blank" }
            val cleanTitle = title.trim().take(100)
            val cleanIcon = icon.trim().ifEmpty { "📝" }.take(16)
            val cleanCategory = category.trim().ifEmpty { "Other" }.take(60)
            require(cleanTitle.isNotEmpty()) { "List title cannot be empty." }

            val updates = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "icon" to cleanIcon,
                "colorHex" to normalizeHexColor(colorHex),
                "category" to cleanCategory,
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            var effectiveMembers = existingList.memberUids
            var effectivePrivate = existingList.isPrivate
            // Only the owner is permitted to mutate privacy / membership / coupleId.
            // Preserve approved extra collaborators when privacy & couple assignment are unchanged.
            if (uid == existingList.ownerUid) {
                val effectiveCoupleId = couple?.id?.takeIf { it.isNotBlank() } ?: existingList.coupleId
                val privacyChanged = isPrivate != existingList.isPrivate
                val coupleLinkedNow = existingList.coupleId == null && effectiveCoupleId != null
                if (privacyChanged || coupleLinkedNow) {
                    val memberUids = resolveMemberUids(
                        ownerUid = existingList.ownerUid,
                        isPrivate = isPrivate,
                        couple = couple,
                    )
                    effectiveMembers = memberUids
                    effectivePrivate = isPrivate
                    updates["isPrivate"] = isPrivate
                    updates["memberUids"] = memberUids
                    updates["extraMemberUids"] = emptyList<String>()
                    updates["extraMemberProfiles"] = emptyMap<String, Any>()
                    updates["memberRoles"] = emptyMap<String, String>()
                    if (effectiveCoupleId != null) {
                        updates["coupleId"] = effectiveCoupleId
                    }
                }
            }

            val effectiveNotify = !effectivePrivate && notifyOnActivity
            val cleanNotifyUids = if (effectiveNotify) {
                activityNotifyUids.filter { it in effectiveMembers }.distinct().take(12)
            } else {
                emptyList()
            }
            updates["notifyOnActivity"] = effectiveNotify
            updates["activityNotifyUids"] = cleanNotifyUids

            db.collection(COLLECTION_LISTS)
                .document(existingList.id)
                .update(updates)
                .awaitOfflineSafe(path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Immediately removes an extra collaborator from a shared list (either partner may call this
     * with no approval required) and notifies the removed collaborator.
     */
    suspend fun removeExtraMember(
        list: SharedList,
        targetUid: String,
        actorName: String,
        notificationsRepository: NotificationsRepository,
    ): Result<Unit> {
        val path = "$COLLECTION_LISTS/${list.id}"
        return try {
            val uid = requireUserId()
            require(list.id.isNotBlank()) { "listId must not be blank" }
            require(targetUid in list.extraMemberUids) { "Target user is not an extra collaborator." }

            val updatedExtraUids = list.extraMemberUids.filterNot { it == targetUid }
            val updatedMemberUids = list.memberUids.filterNot { it == targetUid }
            val updatedProfiles = list.extraMemberProfiles.filterKeys { it != targetUid }
            val updatedRoles = list.memberRoles.filterKeys { it != targetUid }

            db.collection(COLLECTION_LISTS)
                .document(list.id)
                .update(
                    mapOf(
                        "memberUids" to updatedMemberUids,
                        "extraMemberUids" to updatedExtraUids,
                        "extraMemberProfiles" to updatedProfiles,
                        "memberRoles" to updatedRoles,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()

            val targetEmail = (list.extraMemberProfiles[targetUid]?.get("email") as? String)
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            notificationsRepository.createNotification(
                type = NotificationType.MEMBER_REMOVED,
                coupleId = list.coupleId?.takeIf { it.isNotBlank() },
                listId = list.id,
                listTitle = list.title,
                actorUid = uid,
                actorName = actorName,
                recipientUid = targetUid,
                recipientEmail = targetEmail,
                targetEmail = targetEmail,
            )

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Phase 12: Solo Mode Instant Sharing, Pending Invites & Role Management
    // -------------------------------------------------------------------------

    fun observeListInvites(listId: String, ownerUid: String): Flow<List<ListInvite>> = flow {
        if (listId.isBlank() || ownerUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "$COLLECTION_LISTS/$listId/$COLLECTION_INVITES"
        emitAll(
            db.collection(COLLECTION_LISTS)
                .document(listId)
                .collection(COLLECTION_INVITES)
                .whereEqualTo("ownerUid", ownerUid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ListInvite::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                        .filter { it.isPending() }
                        .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = error.unwrapFirestoreError()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing Solo invites for $path", firestoreError ?: error)
                    emit(emptyList())
                },
        )
    }

    fun observeMyPendingSoloInvites(userEmail: String?): Flow<List<ListInvite>> {
        val cleanEmail = userEmail?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            ?: return flowOf(emptyList())
        return flow {
            emitAll(
                db.collectionGroup(COLLECTION_INVITES)
                    .whereEqualTo("email", cleanEmail)
                    .whereEqualTo("status", ListInvite.STATUS_PENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            ListInvite::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ).filter { it.listId.isNotBlank() && it.isPending() }
                    }
                    .catch { error ->
                        val firestoreError = error.unwrapFirestoreError()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing incoming Solo invites", firestoreError ?: error)
                        emit(emptyList())
                    },
            )
        }
    }

    /**
     * Solo mode instant sharing: creates a pending /lists/{listId}/invites/{inviteId} with the
     * selected role (Can edit / Can view) and sends an immediate notification to [targetEmail].
     * No partner approval is required (only allowed when list.coupleId == null and owner.mode == solo).
     */
    suspend fun createSoloListInvite(
        list: SharedList,
        owner: UserProfile,
        targetEmail: String,
        role: MemberRole,
        notificationsRepository: NotificationsRepository,
    ): Result<String> {
        var path = "$COLLECTION_LISTS/${list.id}/$COLLECTION_INVITES"
        return try {
            val uid = requireUserId()
            require(list.id.isNotBlank()) { "listId must not be blank" }
            require(list.isSoloList()) { "Partner-shared lists require partner approval." }
            require(list.ownerUid == uid) { "Only the list owner can add people." }
            val cleanEmail = targetEmail.trim().lowercase(Locale.ROOT)
            require(cleanEmail.isNotBlank()) { "Please enter a valid Google email." }
            require(!cleanEmail.equals(owner.email.trim(), ignoreCase = true)) {
                "You already own this list."
            }

            // If this Solo list was previously marked Private (e.g., after a mode switch),
            // make it shareable first so the invite rule and self-join succeed cleanly.
            if (list.isPrivate) {
                db.collection(COLLECTION_LISTS)
                    .document(list.id)
                    .update(
                        mapOf(
                            "isPrivate" to false,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                    .await()
            }

            val ownerName = owner.displayName.ifBlank { owner.firstName.ifBlank { "Owner" } }.take(100)
            val inviteRef = db.collection(COLLECTION_LISTS)
                .document(list.id)
                .collection(COLLECTION_INVITES)
                .document()
            path = inviteRef.path

            val payload = hashMapOf<String, Any>(
                "listId" to list.id,
                "listTitle" to list.title.trim().take(100).ifEmpty { "Shared list" },
                "listIcon" to list.icon.trim().take(16).ifEmpty { "📝" },
                "listColorHex" to normalizeHexColor(list.colorHex),
                "ownerUid" to uid,
                "ownerName" to ownerName,
                "email" to cleanEmail,
                "role" to role.wireValue,
                "status" to ListInvite.STATUS_PENDING,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            inviteRef.set(payload).await()

            notificationsRepository.createNotification(
                type = NotificationType.SOLO_MEMBER_ADDED,
                coupleId = null,
                listId = list.id,
                listTitle = list.title,
                actorUid = uid,
                actorName = ownerName,
                recipientEmail = cleanEmail,
                targetEmail = cleanEmail,
                memberRole = role,
            )

            Result.success(inviteRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Automatically activates a pending Solo list invite when the recipient is signed in:
     * atomically marks the invite accepted and adds the user with their assigned role to the list.
     */
    suspend fun claimPendingSoloInvite(
        invite: ListInvite,
        joiner: UserProfile,
    ): Result<Unit> {
        val path = "$COLLECTION_LISTS/${invite.listId}/$COLLECTION_INVITES/${invite.id}"
        return try {
            val uid = requireUserId()
            require(invite.listId.isNotBlank() && invite.id.isNotBlank()) { "Invalid invite" }
            val displayName = joiner.displayName.ifBlank { joiner.firstName.ifBlank { "Member" } }.take(100)
            val firstName = joiner.firstName.ifBlank { displayName.substringBefore(" ") }.take(60)
            val email = joiner.email.trim().lowercase(Locale.ROOT)

            val inviteRef = db.collection(COLLECTION_LISTS)
                .document(invite.listId)
                .collection(COLLECTION_INVITES)
                .document(invite.id)
            val listRef = db.collection(COLLECTION_LISTS).document(invite.listId)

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
                inviteRef,
                mapOf(
                    "status" to ListInvite.STATUS_ACCEPTED,
                    "targetUid" to uid,
                    "targetDisplayName" to displayName,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.update(
                listRef,
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "extraMemberUids" to FieldValue.arrayUnion(uid),
                    "extraMemberProfiles.$uid" to profileEntry,
                    "memberRoles.$uid" to invite.resolvedRole().wireValue,
                    "lastJoinedInviteId" to invite.id,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSoloInviteRole(
        listId: String,
        inviteId: String,
        newRole: MemberRole,
    ): Result<Unit> {
        val path = "$COLLECTION_LISTS/$listId/$COLLECTION_INVITES/$inviteId"
        return try {
            requireUserId()
            db.collection(COLLECTION_LISTS)
                .document(listId)
                .collection(COLLECTION_INVITES)
                .document(inviteId)
                .update(
                    mapOf(
                        "role" to newRole.wireValue,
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

    suspend fun revokeSoloInvite(
        listId: String,
        inviteId: String,
    ): Result<Unit> {
        val path = "$COLLECTION_LISTS/$listId/$COLLECTION_INVITES/$inviteId"
        return try {
            requireUserId()
            db.collection(COLLECTION_LISTS)
                .document(listId)
                .collection(COLLECTION_INVITES)
                .document(inviteId)
                .update(
                    mapOf(
                        "status" to ListInvite.STATUS_REVOKED,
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
     * Changes an active collaborator's role (Can edit <-> Can view) on a Solo list and notifies them.
     */
    suspend fun updateSoloMemberRole(
        list: SharedList,
        targetUid: String,
        newRole: MemberRole,
        actorName: String,
        notificationsRepository: NotificationsRepository,
    ): Result<Unit> {
        val path = "$COLLECTION_LISTS/${list.id}"
        return try {
            val uid = requireUserId()
            require(list.isSoloList() && list.ownerUid == uid) { "Only the Solo list owner can change roles." }
            require(targetUid in list.extraMemberUids) { "Target user is not a member of this list." }

            val updatedRoles = list.memberRoles.toMutableMap().apply {
                put(targetUid, newRole.wireValue)
            }
            db.collection(COLLECTION_LISTS)
                .document(list.id)
                .update(
                    mapOf(
                        "memberRoles" to updatedRoles,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()

            val targetEmail = (list.extraMemberProfiles[targetUid]?.get("email") as? String)
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            notificationsRepository.createNotification(
                type = NotificationType.MEMBER_ROLE_CHANGED,
                coupleId = null,
                listId = list.id,
                listTitle = list.title,
                actorUid = uid,
                actorName = actorName,
                recipientUid = targetUid,
                recipientEmail = targetEmail,
                targetEmail = targetEmail,
                memberRole = newRole,
            )

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Called when switching from Solo mode -> Partner mode:
     * For privacy, sets all existing Solo lists owned by the user to Private until the user
     * explicitly chooses to share them with their partner. Never deletes any lists or items.
     */
    suspend fun setAllPersonalSoloListsPrivate(lists: List<SharedList>): Result<Unit> {
        return try {
            val uid = requireUserId()
            val toPrivatize = lists.filter { list ->
                list.ownerUid == uid && list.isSoloList() && !list.isPrivate
            }
            if (toPrivatize.isEmpty()) return Result.success(Unit)

            toPrivatize.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { list ->
                    val ref = db.collection(COLLECTION_LISTS).document(list.id)
                    batch.update(
                        ref,
                        mapOf(
                            "isPrivate" to true,
                            "memberUids" to listOf(uid),
                            "extraMemberUids" to emptyList<String>(),
                            "extraMemberProfiles" to emptyMap<String, Any>(),
                            "memberRoles" to emptyMap<String, String>(),
                            "notifyOnActivity" to false,
                            "activityNotifyUids" to emptyList<String>(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
                batch.commit().await()
            }

            toPrivatize.forEach { list ->
                runCatching {
                    db.collection(COLLECTION_SHARE_LINKS).document(list.id).delete().await()
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, COLLECTION_LISTS)
            Result.failure(e)
        }
    }

    /**
     * When a user pairs with a partner after creating non-private personal lists,
     * share those non-private lists with the newly formed couple automatically.
     */
    suspend fun syncPersonalSharedListsWithCouple(
        lists: List<SharedList>,
        couple: Couple,
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val toSync = lists.filter { list ->
                !list.isPrivate &&
                    list.ownerUid == uid &&
                    list.extraMemberUids.isEmpty() &&
                    (list.coupleId != couple.id || !list.memberUids.containsAll(couple.memberUids))
            }
            if (toSync.isEmpty()) return Result.success(Unit)

            val batch = db.batch()
            toSync.forEach { list ->
                val ref = db.collection(COLLECTION_LISTS).document(list.id)
                batch.update(
                    ref,
                    mapOf(
                        "coupleId" to couple.id,
                        "memberUids" to couple.memberUids,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, COLLECTION_LISTS)
            Result.failure(e)
        }
    }

    suspend fun setPinned(listId: String, pinned: Boolean): Result<Unit> {
        val path = "$COLLECTION_LISTS/$listId"
        return try {
            requireUserId()
            db.collection(COLLECTION_LISTS)
                .document(listId)
                .update(
                    mapOf(
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .awaitOfflineSafe(path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setArchived(listId: String, archived: Boolean): Result<Unit> {
        val path = "$COLLECTION_LISTS/$listId"
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "archived" to archived,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (archived) {
                updates["pinned"] = false
            }
            db.collection(COLLECTION_LISTS)
                .document(listId)
                .update(updates)
                .awaitOfflineSafe(path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Duplicates a list and all of its items. Creates the new list document first so item
     * security rules (canAccessParentList) see the parent document before items are batch-written.
     */
    suspend fun duplicateList(
        sourceList: SharedList,
        duplicateSuffix: String,
        couple: Couple?,
    ): Result<String> {
        var path = "$COLLECTION_LISTS/${sourceList.id}"
        return try {
            val uid = requireUserId()
            val newTitle = (sourceList.title.trim() + duplicateSuffix).take(100)
            val newListResult = createList(
                title = newTitle,
                icon = sourceList.icon,
                colorHex = sourceList.colorHex,
                category = sourceList.category,
                isPrivate = sourceList.isPrivate,
                couple = couple,
            )
            val newListId = newListResult.getOrThrow()
            path = "$COLLECTION_LISTS/$newListId/$COLLECTION_ITEMS"

            val sourceItems = db.collection(COLLECTION_LISTS)
                .document(sourceList.id)
                .collection(COLLECTION_ITEMS)
                .get()
                .await()
                .toObjects(ListItem::class.java)

            if (sourceItems.isNotEmpty()) {
                val targetItemsCol = db.collection(COLLECTION_LISTS)
                    .document(newListId)
                    .collection(COLLECTION_ITEMS)

                sourceItems.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { item ->
                        val newItemRef = targetItemsCol.document()
                        val itemPayload = buildItemCreatePayload(
                            title = item.title,
                            notes = item.notes,
                            isDone = false,
                            doneByUid = null,
                            doneAt = null,
                            dueDate = item.dueDate,
                            hasDueTime = item.hasDueTime,
                            createdByUid = uid,
                            assignedToUids = if (sourceList.isPrivate) listOf(uid) else item.assignedToUids,
                            priority = item.resolvedPriority(),
                            sortOrder = item.sortOrder,
                        )
                        batch.set(newItemRef, itemPayload)
                    }
                    batch.commit().await()
                }
            }

            Result.success(newListId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Deletes a list and its items. Deletes items first (or in same batch while parent exists)
     * so canAccessParentList succeeds on every item delete.
     */
    suspend fun deleteList(listId: String): Result<Unit> {
        val path = "$COLLECTION_LISTS/$listId"
        return try {
            requireUserId()
            // Remove share link metadata first while parent /lists/{listId} still exists
            // so either couple partner passes the delete rule cleanly.
            runCatching {
                db.collection(COLLECTION_SHARE_LINKS).document(listId).delete().await()
            }
            val listRef = db.collection(COLLECTION_LISTS).document(listId)
            val itemsSnapshot = listRef.collection(COLLECTION_ITEMS).get().await()

            val itemDocs = itemsSnapshot.documents
            if (itemDocs.size <= 400) {
                val batch = db.batch()
                itemDocs.forEach { batch.delete(it.reference) }
                batch.delete(listRef)
                batch.commit().await()
            } else {
                itemDocs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
                listRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun bulkArchiveLists(listIds: Collection<String>, archived: Boolean = true): Result<Unit> {
        return try {
            requireUserId()
            val cleanIds = listIds.filter { it.isNotBlank() }.distinct()
            if (cleanIds.isEmpty()) return Result.success(Unit)

            cleanIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { listId ->
                    val ref = db.collection(COLLECTION_LISTS).document(listId)
                    val updates = mutableMapOf<String, Any>(
                        "archived" to archived,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    if (archived) {
                        updates["pinned"] = false
                    }
                    batch.update(ref, updates)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, COLLECTION_LISTS)
            Result.failure(e)
        }
    }

    suspend fun bulkChangeCategory(listIds: Collection<String>, category: String): Result<Unit> {
        return try {
            requireUserId()
            val cleanIds = listIds.filter { it.isNotBlank() }.distinct()
            if (cleanIds.isEmpty()) return Result.success(Unit)
            val cleanCategory = category.trim().ifEmpty { "Other" }.take(60)

            cleanIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { listId ->
                    val ref = db.collection(COLLECTION_LISTS).document(listId)
                    batch.update(
                        ref,
                        mapOf(
                            "category" to cleanCategory,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, COLLECTION_LISTS)
            Result.failure(e)
        }
    }

    suspend fun bulkDeleteLists(listIds: Collection<String>): Result<Unit> {
        return try {
            requireUserId()
            val cleanIds = listIds.filter { it.isNotBlank() }.distinct()
            for (listId in cleanIds) {
                deleteList(listId).getOrThrow()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, COLLECTION_LISTS)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Item CRUD Operations (/lists/{listId}/items/{itemId})
    // -------------------------------------------------------------------------

    suspend fun addItem(
        listId: String,
        title: String,
        notes: String = "",
        dueDate: Timestamp? = null,
        hasDueTime: Boolean = false,
        assignedToUids: List<String>,
        priority: ItemPriority = ItemPriority.NONE,
        sortOrder: Long,
        notifyOnActivity: Boolean = false,
        activityNotifyUids: List<String> = emptyList(),
    ): Result<String> {
        val path = "$COLLECTION_LISTS/$listId/$COLLECTION_ITEMS"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "Item title cannot be empty." }

            val itemRef = db.collection(COLLECTION_LISTS)
                .document(listId)
                .collection(COLLECTION_ITEMS)
                .document()

            val payload = buildItemCreatePayload(
                title = cleanTitle,
                notes = notes.trim().take(2000),
                isDone = false,
                doneByUid = null,
                doneAt = null,
                dueDate = dueDate,
                hasDueTime = dueDate != null && hasDueTime,
                createdByUid = uid,
                assignedToUids = assignedToUids.distinct().take(4),
                priority = priority,
                sortOrder = sortOrder,
                notifyOnActivity = notifyOnActivity,
                activityNotifyUids = activityNotifyUids.distinct().take(12),
                reminderCount = 0,
            )

            itemRef.set(payload).awaitOfflineSafe(path)
            touchListUpdatedAt(listId)
            Result.success(itemRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateItem(
        listId: String,
        itemId: String,
        title: String,
        notes: String,
        dueDate: Timestamp?,
        hasDueTime: Boolean,
        assignedToUids: List<String>,
        priority: ItemPriority,
        notifyOnActivity: Boolean? = null,
        activityNotifyUids: List<String>? = null,
    ): Result<Unit> {
        val path = "$COLLECTION_LISTS/$listId/$COLLECTION_ITEMS/$itemId"
        return try {
            requireUserId()
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "Item title cannot be empty." }

            val updates = mutableMapOf<String, Any?>(
                "title" to cleanTitle,
                "notes" to notes.trim().take(2000),
                "dueDate" to dueDate,
                "hasDueTime" to (dueDate != null && hasDueTime),
                "assignedToUids" to assignedToUids.distinct().take(4),
                "priority" to priority.wireValue,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (notifyOnActivity != null) {
                updates["notifyOnActivity"] = notifyOnActivity
            }
            if (activityNotifyUids != null) {
                updates["activityNotifyUids"] = if (notifyOnActivity == false) {
                    emptyList()
                } else {
                    activityNotifyUids.distinct().take(12)
                }
            }

            db.collection(COLLECTION_LISTS)
                .document(listId)
                .collection(COLLECTION_ITEMS)
                .document(itemId)
                .update(updates)
                .awaitOfflineSafe(path)
            touchListUpdatedAt(listId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleItemDone(
        listId: String,
        itemId: String,
        isDone: Boolean,
    ): Result<Unit> {
        val path = "$COLLECTION_LISTS/$listId/$COLLECTION_ITEMS/$itemId"
        return try {
            val uid = requireUserId()
            val updates = mapOf<String, Any?>(
                "isDone" to isDone,
                "doneByUid" to if (isDone) uid else null,
                "doneAt" to if (isDone) FieldValue.serverTimestamp() else null,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection(COLLECTION_LISTS)
                .document(listId)
                .collection(COLLECTION_ITEMS)
                .document(itemId)
                .update(updates)
                .awaitOfflineSafe(path)
            touchListUpdatedAt(listId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteItem(listId: String, itemId: String): Result<Unit> {
        val path = "$COLLECTION_LISTS/$listId/$COLLECTION_ITEMS/$itemId"
        return try {
            requireUserId()
            db.collection(COLLECTION_LISTS)
                .document(listId)
                .collection(COLLECTION_ITEMS)
                .document(itemId)
                .delete()
                .awaitOfflineSafe(path)
            touchListUpdatedAt(listId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Restores a recently deleted item (Undo snackbar action) with its original fields intact.
     */
    suspend fun restoreItem(listId: String, item: ListItem): Result<Unit> {
        val path = "$COLLECTION_LISTS/$listId/$COLLECTION_ITEMS"
        return try {
            val uid = requireUserId()
            val itemRef = if (item.id.isNotBlank()) {
                db.collection(COLLECTION_LISTS)
                    .document(listId)
                    .collection(COLLECTION_ITEMS)
                    .document(item.id)
            } else {
                db.collection(COLLECTION_LISTS)
                    .document(listId)
                    .collection(COLLECTION_ITEMS)
                    .document()
            }

            val payload = buildItemCreatePayload(
                title = item.title,
                notes = item.notes,
                isDone = item.isDone,
                doneByUid = if (item.isDone) (item.doneByUid ?: uid) else null,
                doneAt = if (item.isDone) item.doneAt else null,
                dueDate = item.dueDate,
                hasDueTime = item.dueDate != null && item.hasDueTime,
                createdByUid = uid,
                assignedToUids = item.assignedToUids,
                priority = item.resolvedPriority(),
                sortOrder = item.sortOrder,
                notifyOnActivity = item.notifyOnActivity,
                activityNotifyUids = item.activityNotifyUids,
                reminderCount = item.reminderCount.coerceAtLeast(0),
            )

            itemRef.set(payload).awaitOfflineSafe(path)
            touchListUpdatedAt(listId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Persists drag-to-reorder sortOrder updates in a single atomic WriteBatch.
     */
    suspend fun reorderItems(listId: String, orderedItems: List<ListItem>): Result<Unit> {
        val path = "$COLLECTION_LISTS/$listId/$COLLECTION_ITEMS"
        return try {
            requireUserId()
            if (orderedItems.isEmpty()) return Result.success(Unit)
            val itemsCol = db.collection(COLLECTION_LISTS)
                .document(listId)
                .collection(COLLECTION_ITEMS)

            val batch = db.batch()
            orderedItems.forEachIndexed { index, item ->
                val targetSortOrder = (index + 1) * SORT_ORDER_STEP
                if (item.id.isNotBlank() && item.sortOrder != targetSortOrder) {
                    batch.update(
                        itemsCol.document(item.id),
                        mapOf(
                            "sortOrder" to targetSortOrder,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }
            batch.commit().awaitOfflineSafe(path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Renames a list title in place (preserving all other fields and permissions).
     */
    suspend fun updateListTitle(listId: String, newTitle: String): Result<Unit> {
        val path = "$COLLECTION_LISTS/$listId"
        return try {
            requireUserId()
            val cleanTitle = newTitle.trim().take(100)
            require(cleanTitle.isNotEmpty()) { "List title cannot be empty." }
            db.collection(COLLECTION_LISTS)
                .document(listId)
                .update(
                    mapOf(
                        "title" to cleanTitle,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .awaitOfflineSafe(path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Batch-inserts multiple items (used when pasting multi-line text into an inline item).
     */
    suspend fun addItemsBatch(
        listId: String,
        titles: List<String>,
        assignedToUids: List<String>,
        notes: String = "",
        startingSortOrder: Long,
        sortOrderStep: Long = SORT_ORDER_STEP,
    ): Result<List<String>> {
        val path = "$COLLECTION_LISTS/$listId/$COLLECTION_ITEMS"
        return try {
            val uid = requireUserId()
            val cleanTitles = titles.mapNotNull { it.trim().take(200).takeIf(String::isNotEmpty) }
            if (cleanTitles.isEmpty()) return Result.success(emptyList())

            val itemsCol = db.collection(COLLECTION_LISTS)
                .document(listId)
                .collection(COLLECTION_ITEMS)
            val createdIds = mutableListOf<String>()
            var currentSort = startingSortOrder

            cleanTitles.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { title ->
                    val ref = itemsCol.document()
                    val payload = buildItemCreatePayload(
                        title = title,
                        notes = notes.trim().take(2000),
                        isDone = false,
                        doneByUid = null,
                        doneAt = null,
                        dueDate = null,
                        hasDueTime = false,
                        createdByUid = uid,
                        assignedToUids = assignedToUids.distinct().take(4),
                        priority = ItemPriority.NONE,
                        sortOrder = currentSort,
                    )
                    batch.set(ref, payload)
                    createdIds.add(ref.id)
                    currentSort += sortOrderStep
                }
                batch.commit().awaitOfflineSafe(path)
            }
            touchListUpdatedAt(listId)
            Result.success(createdIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Unchecks all provided completed items in atomic WriteBatch chunks.
     */
    suspend fun uncheckItemsBatch(listId: String, itemIds: List<String>): Result<Unit> {
        val path = "$COLLECTION_LISTS/$listId/$COLLECTION_ITEMS"
        return try {
            requireUserId()
            val cleanIds = itemIds.filter { it.isNotBlank() }.distinct()
            if (cleanIds.isEmpty()) return Result.success(Unit)
            val itemsCol = db.collection(COLLECTION_LISTS)
                .document(listId)
                .collection(COLLECTION_ITEMS)

            cleanIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id ->
                    batch.update(
                        itemsCol.document(id),
                        mapOf<String, Any?>(
                            "isDone" to false,
                            "doneByUid" to null,
                            "doneAt" to null,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
                batch.commit().awaitOfflineSafe(path)
            }
            touchListUpdatedAt(listId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Deletes all provided completed items in atomic WriteBatch chunks.
     */
    suspend fun deleteItemsBatch(listId: String, itemIds: List<String>): Result<Unit> {
        val path = "$COLLECTION_LISTS/$listId/$COLLECTION_ITEMS"
        return try {
            requireUserId()
            val cleanIds = itemIds.filter { it.isNotBlank() }.distinct()
            if (cleanIds.isEmpty()) return Result.success(Unit)
            val itemsCol = db.collection(COLLECTION_LISTS)
                .document(listId)
                .collection(COLLECTION_ITEMS)

            cleanIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id ->
                    batch.delete(itemsCol.document(id))
                }
                batch.commit().awaitOfflineSafe(path)
            }
            touchListUpdatedAt(listId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Commits all reviewed import targets (new lists + shareLinks + items, and/or items appended to
     * existing lists) in ONE atomic Firestore transaction when total writes <= [MAX_TRANSACTION_WRITES].
     * For very large files (> 450 writes), runs the primary transaction for all list headers + the first
     * chunk of items, then streams remaining items in 400-item batches — rolling back automatically if
     * any overflow batch fails. Returns an immutable [AppliedImportReceipt] enabling exact Undo.
     */
    suspend fun applyImportTransaction(
        targets: List<ImportCommitTarget>,
        couple: Couple?,
        ownerFirstName: String,
        ownerMode: AppMode,
    ): Result<AppliedImportReceipt> {
        val path = COLLECTION_LISTS
        return try {
            val uid = requireUserId()
            val cleanOwnerName = ownerFirstName.trim().take(60).ifEmpty { "Owner" }

            // 1. Prepare deterministic DocumentReferences and validated payloads before touching Firestore.
            val newListWrites = mutableListOf<PreparedDocWrite>()
            val shareLinkWrites = mutableListOf<PreparedDocWrite>()
            val existingListRefsToVerify = linkedMapOf<String, DocumentReference>()
            val itemWrites = mutableListOf<PreparedItemWrite>()

            val createdListIds = mutableListOf<String>()
            val createdShareLinkIds = mutableListOf<String>()
            val insertedItemIdsByListId = linkedMapOf<String, MutableList<String>>()
            val runningSortOrderByListId = mutableMapOf<String, Long>()

            for (target in targets) {
                val cleanItems = target.items.mapNotNull { spec ->
                    val cleanTitle = spec.title.trim().take(200)
                    if (cleanTitle.isEmpty()) null else spec.copy(title = cleanTitle)
                }
                if (cleanItems.isEmpty()) continue

                val targetListRef: DocumentReference
                val targetListId: String

                when (target) {
                    is ImportCommitTarget.NewList -> {
                        val cleanTitle = target.title.trim().take(100)
                        require(cleanTitle.isNotEmpty()) { "List title cannot be empty." }
                        val cleanIcon = target.icon.trim().ifEmpty { "📥" }.take(16)
                        val cleanCategory = target.category.trim().ifEmpty { "Other" }.take(60)
                        val normalizedColor = normalizeHexColor(target.colorHex)
                        val effectiveCouple = if (ownerMode == AppMode.SOLO) null else couple
                        val effectiveIsPrivate = if (ownerMode == AppMode.SOLO) false else target.isPrivate
                        val coupleId = effectiveCouple?.id?.takeIf { it.isNotBlank() }
                        val memberUids = resolveMemberUids(
                            ownerUid = uid,
                            isPrivate = effectiveIsPrivate,
                            couple = effectiveCouple,
                        )

                        targetListRef = db.collection(COLLECTION_LISTS).document()
                        targetListId = targetListRef.id
                        createdListIds.add(targetListId)

                        val listPayload = mutableMapOf<String, Any>(
                            "title" to cleanTitle,
                            "icon" to cleanIcon,
                            "colorHex" to normalizedColor,
                            "category" to cleanCategory,
                            "isPrivate" to effectiveIsPrivate,
                            "ownerUid" to uid,
                            "memberUids" to memberUids,
                            "notifyOnActivity" to false,
                            "activityNotifyUids" to emptyList<String>(),
                            "archived" to false,
                            "pinned" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                        if (coupleId != null) {
                            listPayload["coupleId"] = coupleId
                        }
                        newListWrites.add(PreparedDocWrite(targetListRef, listPayload))

                        if (!effectiveIsPrivate) {
                            val shareLinkRef = db.collection(COLLECTION_SHARE_LINKS).document(targetListId)
                            val sharePayload = hashMapOf<String, Any>(
                                "listId" to targetListId,
                                "ownerUid" to uid,
                                "ownerFirstName" to cleanOwnerName,
                                "ownerMode" to ownerMode.wireValue,
                                "listTitle" to cleanTitle,
                                "listIcon" to cleanIcon,
                                "listColorHex" to normalizedColor,
                                "shareable" to true,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                            if (coupleId != null && effectiveCouple.memberUids.size == 2) {
                                sharePayload["coupleId"] = coupleId
                                sharePayload["partnerUids"] = effectiveCouple.memberUids
                            }
                            shareLinkWrites.add(PreparedDocWrite(shareLinkRef, sharePayload))
                            createdShareLinkIds.add(targetListId)
                        }
                    }

                    is ImportCommitTarget.ExistingList -> {
                        require(target.listId.isNotBlank()) { "Target listId must not be blank." }
                        targetListId = target.listId
                        targetListRef = db.collection(COLLECTION_LISTS).document(targetListId)
                        existingListRefsToVerify[targetListId] = targetListRef
                    }
                }

                var currentSort = runningSortOrderByListId.getOrPut(targetListId) { target.startingSortOrder }
                val itemsCol = targetListRef.collection(COLLECTION_ITEMS)
                val idBucket = insertedItemIdsByListId.getOrPut(targetListId) { mutableListOf() }

                for (spec in cleanItems) {
                    currentSort += SORT_ORDER_STEP
                    val itemRef = itemsCol.document()
                    val payload = buildItemCreatePayload(
                        title = spec.title,
                        notes = "",
                        isDone = spec.isDone,
                        doneByUid = if (spec.isDone) uid else null,
                        doneAt = null,
                        dueDate = spec.dueDateMillis?.let { Timestamp(Date(it)) },
                        hasDueTime = false,
                        createdByUid = uid,
                        assignedToUids = spec.assignedToUids.distinct().take(4),
                        priority = ItemPriority.NONE,
                        sortOrder = currentSort,
                    )
                    itemWrites.add(PreparedItemWrite(targetListId, itemRef.id, itemRef, payload))
                    idBucket.add(itemRef.id)
                }
                runningSortOrderByListId[targetListId] = currentSort
            }

            if (itemWrites.isEmpty()) {
                return Result.success(
                    AppliedImportReceipt(
                        createdListIds = emptyList(),
                        createdShareLinkIds = emptyList(),
                        insertedItemIdsByListId = emptyMap(),
                        totalImportedItems = 0,
                        totalTouchedLists = 0,
                        singleTargetListId = null,
                    ),
                )
            }

            val headerWriteCount = newListWrites.size + shareLinkWrites.size + existingListRefsToVerify.size
            val primaryItemLimit = (MAX_TRANSACTION_WRITES - headerWriteCount).coerceAtLeast(1)
            val primaryItems = itemWrites.take(primaryItemLimit)
            val overflowItems = itemWrites.drop(primaryItemLimit)

            // 2. Execute primary commit in ONE atomic Firestore transaction (with single-batch offline fallback).
            val primaryCommitSucceeded = try {
                db.runTransaction { tx ->
                    // All reads MUST precede writes in a Firestore transaction.
                    for ((_, existingRef) in existingListRefsToVerify) {
                        val snap = tx.get(existingRef)
                        if (!snap.exists()) {
                            throw IllegalStateException("Selected target list is no longer available.")
                        }
                    }
                    for (write in newListWrites) {
                        tx.set(write.ref, write.payload)
                    }
                    for (write in shareLinkWrites) {
                        tx.set(write.ref, write.payload)
                    }
                    for (itemWrite in primaryItems) {
                        tx.set(itemWrite.ref, itemWrite.payload)
                    }
                    for ((_, existingRef) in existingListRefsToVerify) {
                        tx.update(existingRef, "updatedAt", FieldValue.serverTimestamp())
                    }
                }.await()
                true
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                    // Device is offline: commit the exact same primary set as a single atomic WriteBatch
                    // so offline imports succeed and sync atomically once reconnected.
                    val batch = db.batch()
                    for (write in newListWrites) batch.set(write.ref, write.payload)
                    for (write in shareLinkWrites) batch.set(write.ref, write.payload)
                    for (itemWrite in primaryItems) batch.set(itemWrite.ref, itemWrite.payload)
                    for ((_, existingRef) in existingListRefsToVerify) {
                        batch.update(existingRef, "updatedAt", FieldValue.serverTimestamp())
                    }
                    batch.commit().awaitOfflineSafe(path)
                    true
                } else {
                    throw e
                }
            }

            // 3. For very large files (> 450 ops), stream overflow items in 400-item batches and roll
            //    back everything committed so far if any chunk fails.
            if (primaryCommitSucceeded && overflowItems.isNotEmpty()) {
                val committedByList = linkedMapOf<String, MutableList<String>>()
                primaryItems.forEach { w ->
                    committedByList.getOrPut(w.listId) { mutableListOf() }.add(w.itemId)
                }
                try {
                    overflowItems.chunked(400).forEach { chunk ->
                        val batch = db.batch()
                        chunk.forEach { w -> batch.set(w.ref, w.payload) }
                        batch.commit().awaitOfflineSafe(path)
                        chunk.forEach { w ->
                            committedByList.getOrPut(w.listId) { mutableListOf() }.add(w.itemId)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (overflowError: Exception) {
                    val partialReceipt = AppliedImportReceipt(
                        createdListIds = createdListIds.toList(),
                        createdShareLinkIds = createdShareLinkIds.toList(),
                        insertedItemIdsByListId = committedByList.mapValues { it.value.toList() },
                        totalImportedItems = committedByList.values.sumOf { it.size },
                        totalTouchedLists = committedByList.size,
                        singleTargetListId = committedByList.keys.singleOrNull(),
                    )
                    runCatching { undoImport(partialReceipt) }
                    throw overflowError
                }
            }

            val touchedListIds = insertedItemIdsByListId.keys.toList()
            Result.success(
                AppliedImportReceipt(
                    createdListIds = createdListIds.toList(),
                    createdShareLinkIds = createdShareLinkIds.toList(),
                    insertedItemIdsByListId = insertedItemIdsByListId.mapValues { it.value.toList() },
                    totalImportedItems = itemWrites.size,
                    totalTouchedLists = touchedListIds.size,
                    singleTargetListId = touchedListIds.singleOrNull(),
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Exact rollback for a previously applied import using [AppliedImportReceipt]:
     * - Existing lists: removes ONLY the exact item IDs created by that import (preserving pre-existing items).
     * - Newly created lists: removes their shareLink metadata, their imported items, and the list documents.
     */
    suspend fun undoImport(receipt: AppliedImportReceipt): Result<Unit> {
        val path = COLLECTION_LISTS
        return try {
            requireUserId()
            val createdListSet = receipt.createdListIds.toSet()

            // 1. Delete /shareLinks/{listId} for created non-private lists FIRST while parent list docs still exist.
            for (shareId in receipt.createdShareLinkIds) {
                runCatching {
                    db.collection(COLLECTION_SHARE_LINKS).document(shareId).delete().awaitOfflineSafe(
                        "$COLLECTION_SHARE_LINKS/$shareId",
                    )
                }
            }

            // 2. Remove exact imported items from existing lists (leaving pre-existing items untouched).
            for ((listId, itemIds) in receipt.insertedItemIdsByListId) {
                if (listId in createdListSet || itemIds.isEmpty()) continue
                val listRef = db.collection(COLLECTION_LISTS).document(listId)
                val itemsCol = listRef.collection(COLLECTION_ITEMS)
                val itemChunks = itemIds.chunked(400)
                itemChunks.forEachIndexed { idx, chunk ->
                    val batch = db.batch()
                    chunk.forEach { itemId -> batch.delete(itemsCol.document(itemId)) }
                    if (idx == itemChunks.lastIndex) {
                        batch.update(listRef, "updatedAt", FieldValue.serverTimestamp())
                    }
                    batch.commit().awaitOfflineSafe("$COLLECTION_LISTS/$listId/$COLLECTION_ITEMS")
                }
            }

            // 3. Delete newly created lists along with their imported items (items first so parent rules pass).
            for (listId in receipt.createdListIds) {
                val listRef = db.collection(COLLECTION_LISTS).document(listId)
                val itemsCol = listRef.collection(COLLECTION_ITEMS)
                val itemIds = receipt.insertedItemIdsByListId[listId].orEmpty()
                if (itemIds.size <= 400) {
                    val batch = db.batch()
                    itemIds.forEach { itemId -> batch.delete(itemsCol.document(itemId)) }
                    batch.delete(listRef)
                    batch.commit().awaitOfflineSafe("$COLLECTION_LISTS/$listId")
                } else {
                    itemIds.chunked(400).forEach { chunk ->
                        val batch = db.batch()
                        chunk.forEach { itemId -> batch.delete(itemsCol.document(itemId)) }
                        batch.commit().awaitOfflineSafe("$COLLECTION_LISTS/$listId/$COLLECTION_ITEMS")
                    }
                    listRef.delete().awaitOfflineSafe("$COLLECTION_LISTS/$listId")
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private data class PreparedDocWrite(
        val ref: DocumentReference,
        val payload: Map<String, Any>,
    )

    private data class PreparedItemWrite(
        val listId: String,
        val itemId: String,
        val ref: DocumentReference,
        val payload: Map<String, Any>,
    )

    private fun resolveMemberUids(
        ownerUid: String,
        isPrivate: Boolean,
        couple: Couple?,
    ): List<String> {
        if (isPrivate) return listOf(ownerUid)
        if (couple != null && ownerUid in couple.memberUids && couple.memberUids.size == 2) {
            return couple.memberUids
        }
        return listOf(ownerUid)
    }

    private fun buildItemCreatePayload(
        title: String,
        notes: String,
        isDone: Boolean,
        doneByUid: String?,
        doneAt: Timestamp?,
        dueDate: Timestamp?,
        hasDueTime: Boolean,
        createdByUid: String,
        assignedToUids: List<String>,
        priority: ItemPriority,
        sortOrder: Long,
        notifyOnActivity: Boolean = false,
        activityNotifyUids: List<String> = emptyList(),
        reminderCount: Int = 0,
    ): Map<String, Any> {
        val payload = mutableMapOf<String, Any>(
            "title" to title.trim().take(200),
            "notes" to notes.trim().take(2000),
            "isDone" to isDone,
            "hasDueTime" to (dueDate != null && hasDueTime),
            "createdByUid" to createdByUid,
            "assignedToUids" to assignedToUids.distinct().take(4),
            "priority" to priority.wireValue,
            "sortOrder" to sortOrder,
            "notifyOnActivity" to notifyOnActivity,
            "activityNotifyUids" to if (notifyOnActivity) activityNotifyUids.distinct().take(12) else emptyList(),
            "reminderCount" to reminderCount.coerceAtLeast(0),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (doneByUid != null) {
            payload["doneByUid"] = doneByUid
        }
        if (doneAt != null) {
            payload["doneAt"] = doneAt
        } else if (isDone) {
            payload["doneAt"] = FieldValue.serverTimestamp()
        }
        if (dueDate != null) {
            payload["dueDate"] = dueDate
        }
        return payload
    }

    private suspend fun touchListUpdatedAt(listId: String) {
        runCatching {
            db.collection(COLLECTION_LISTS)
                .document(listId)
                .update("updatedAt", FieldValue.serverTimestamp())
                .await()
        }
    }

    // -------------------------------------------------------------------------
    // Phase 8: /shareLinks/{listId} minimal metadata (non-private lists ONLY)
    // -------------------------------------------------------------------------

    /**
     * Publishes or updates minimal share-link metadata for a SHARED list (never private lists,
     * never list items or notes) so unauthorized deep-link recipients see the owner's first name
     * and can request access through the two-sided approval workflow.
     */
    suspend fun upsertShareLinkMetadata(
        list: SharedList,
        ownerFirstName: String,
        couple: Couple?,
        ownerMode: AppMode = if (list.isSoloList()) AppMode.SOLO else AppMode.PARTNER,
    ): Result<Unit> {
        if (list.isPrivate || list.id.isBlank()) {
            return Result.success(Unit)
        }
        val path = "$COLLECTION_SHARE_LINKS/${list.id}"
        return try {
            requireUserId()
            val cleanOwnerName = ownerFirstName.trim().take(60).ifEmpty { "Owner" }
            val cleanTitle = list.title.trim().take(100).ifEmpty { "Shared list" }
            val cleanIcon = list.icon.trim().take(16).ifEmpty { "📝" }

            val payload = hashMapOf<String, Any>(
                "listId" to list.id,
                "ownerUid" to list.ownerUid,
                "ownerFirstName" to cleanOwnerName,
                "ownerMode" to ownerMode.wireValue,
                "listTitle" to cleanTitle,
                "listIcon" to cleanIcon,
                "listColorHex" to normalizeHexColor(list.colorHex),
                "shareable" to true,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val effectiveCoupleId = list.coupleId?.takeIf { it.isNotBlank() }
            if (effectiveCoupleId != null && couple != null && couple.id == effectiveCoupleId && couple.memberUids.size == 2) {
                payload["coupleId"] = effectiveCoupleId
                payload["partnerUids"] = couple.memberUids
            }

            db.collection(COLLECTION_SHARE_LINKS)
                .document(list.id)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Non-fatal metadata sync (e.g. extra collaborator tapping Share cannot overwrite
            // partner-owned /shareLinks doc, which already exists).
            Result.failure(e)
        }
    }

    /**
     * Deletes /shareLinks/{listId} when a list is switched to Private or deleted.
     */
    suspend fun deleteShareLinkMetadata(listId: String): Result<Unit> {
        if (listId.isBlank()) return Result.success(Unit)
        return try {
            requireUserId()
            db.collection(COLLECTION_SHARE_LINKS)
                .document(listId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches single-document /shareLinks/{listId} metadata for a signed-in user who lacks access
     * to /lists/{listId}. Returns null for private, unshared, or deleted lists without leaking info.
     */
    suspend fun getShareLinkMetadata(listId: String): ShareLinkMetadata? {
        if (listId.isBlank()) return null
        return try {
            requireUserId()
            val snapshot = db.collection(COLLECTION_SHARE_LINKS)
                .document(listId)
                .get()
                .await()
            if (!snapshot.exists()) {
                null
            } else {
                snapshot.toObject(
                    ShareLinkMetadata::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )?.takeIf { it.shareable }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val TAG = "ListsRepository"
        private const val OFFLINE_WRITE_ACK_TIMEOUT_MS = 1800L
        private const val MAX_TRANSACTION_WRITES = 450
        const val COLLECTION_LISTS = "lists"
        const val COLLECTION_ITEMS = "items"
        const val COLLECTION_INVITES = "invites"
        const val COLLECTION_SHARE_LINKS = "shareLinks"
        const val SORT_ORDER_STEP = 1000L
    }
}

/**
 * Payload specification for a single reviewed item being committed during "Apply import".
 */
data class ImportedItemSpec(
    val title: String,
    val isDone: Boolean = false,
    val dueDateMillis: Long? = null,
    val assignedToUids: List<String> = emptyList(),
)

/**
 * Target list specification inside a single atomic [ListsRepository.applyImportTransaction] commit.
 */
sealed interface ImportCommitTarget {
    val items: List<ImportedItemSpec>
    val startingSortOrder: Long

    data class NewList(
        val title: String,
        val icon: String = "📥",
        val colorHex: String,
        val category: String = "Other",
        val isPrivate: Boolean,
        override val items: List<ImportedItemSpec>,
        override val startingSortOrder: Long = 0L,
    ) : ImportCommitTarget

    data class ExistingList(
        val listId: String,
        override val items: List<ImportedItemSpec>,
        override val startingSortOrder: Long = 0L,
    ) : ImportCommitTarget
}

/**
 * Immutable receipt returned by [ListsRepository.applyImportTransaction], recording every exact
 * list ID, share-link ID, and item ID created so Undo removes strictly what was imported.
 */
data class AppliedImportReceipt(
    val createdListIds: List<String>,
    val createdShareLinkIds: List<String>,
    val insertedItemIdsByListId: Map<String, List<String>>,
    val totalImportedItems: Int,
    val totalTouchedLists: Int,
    val singleTargetListId: String?,
)
