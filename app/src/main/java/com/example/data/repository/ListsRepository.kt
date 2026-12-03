package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.model.Couple
import com.example.data.model.ItemPriority
import com.example.data.model.ListItem
import com.example.data.model.NotificationType
import com.example.data.model.ShareLinkMetadata
import com.example.data.model.SharedList
import com.example.ui.theme.normalizeHexColor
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

            listRef.set(payload).await()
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

            db.collection(COLLECTION_LISTS)
                .document(list.id)
                .update(
                    mapOf(
                        "memberUids" to updatedMemberUids,
                        "extraMemberUids" to updatedExtraUids,
                        "extraMemberProfiles" to updatedProfiles,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()

            val coupleId = list.coupleId
            if (!coupleId.isNullOrBlank()) {
                val targetEmail = (list.extraMemberProfiles[targetUid]?.get("email") as? String)
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                notificationsRepository.createNotification(
                    type = NotificationType.MEMBER_REMOVED,
                    coupleId = coupleId,
                    listId = list.id,
                    listTitle = list.title,
                    actorUid = uid,
                    actorName = actorName,
                    recipientUid = targetUid,
                    recipientEmail = targetEmail,
                    targetEmail = targetEmail,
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
                .await()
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

            itemRef.set(payload).await()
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
                .await()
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
                .await()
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
                .await()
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

            itemRef.set(payload).await()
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
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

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
        const val COLLECTION_LISTS = "lists"
        const val COLLECTION_ITEMS = "items"
        const val COLLECTION_SHARE_LINKS = "shareLinks"
        const val SORT_ORDER_STEP = 1000L
    }
}
