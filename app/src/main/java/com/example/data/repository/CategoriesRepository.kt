package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.model.DefaultCategories
import com.example.data.model.ListCategory
import com.example.ui.theme.normalizeHexColor
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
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
 * Single source of truth for list categories:
 * - Paired couples: /couples/{coupleId}/categories/{categoryId}
 * - Unpaired personal mode: /users/{userId}/categories/{categoryId}
 *
 * Automatically seeds the 8 default categories once if the collection is empty.
 */
class CategoriesRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {

    private val seededScopes = mutableSetOf<String>()

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in before accessing categories.")
    }

    private fun categoriesCollection(userId: String, coupleId: String?): CollectionReference {
        return if (!coupleId.isNullOrBlank()) {
            db.collection(CoupleRepository.COLLECTION_COUPLES)
                .document(coupleId)
                .collection(COLLECTION_CATEGORIES)
        } else {
            db.collection(UserRepository.COLLECTION_USERS)
                .document(userId)
                .collection(COLLECTION_CATEGORIES)
        }
    }

    private fun scopeKey(userId: String, coupleId: String?): String {
        return if (!coupleId.isNullOrBlank()) "couple:$coupleId" else "user:$userId"
    }

    fun observeCategories(userId: String, coupleId: String?): Flow<List<ListCategory>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val col = categoriesCollection(userId, coupleId)
        val path = col.path

        emitAll(
            col.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ListCategory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).sortedWith(
                        compareBy<ListCategory> { it.sortOrder }.thenBy { it.name.lowercase() },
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

    /**
     * Seeds the 8 default categories once per couple/user scope if the collection is currently empty.
     */
    suspend fun ensureDefaultCategoriesSeeded(userId: String, coupleId: String?): Result<Unit> {
        val key = scopeKey(userId, coupleId)
        if (key in seededScopes) return Result.success(Unit)
        val col = categoriesCollection(userId, coupleId)
        return try {
            requireUserId()
            val existing = col.limit(1).get().await()
            if (existing.isEmpty) {
                val batch = db.batch()
                DefaultCategories.entries.forEach { seed ->
                    val docRef = col.document(seed.id)
                    batch.set(
                        docRef,
                        mapOf(
                            "name" to seed.canonicalName,
                            "emoji" to seed.emoji,
                            "color" to normalizeHexColor(seed.colorHex),
                            "sortOrder" to seed.sortOrder,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
                batch.commit().await()
            }
            seededScopes.add(key)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, col.path)
            Result.failure(e)
        }
    }

    suspend fun addCategory(
        coupleId: String?,
        name: String,
        emoji: String,
        colorHex: String,
        nextSortOrder: Long,
    ): Result<Unit> {
        var path = COLLECTION_CATEGORIES
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(40)
            val cleanEmoji = emoji.trim().ifEmpty { "✨" }.take(16)
            require(cleanName.isNotEmpty()) { "Category name cannot be empty." }

            val col = categoriesCollection(uid, coupleId)
            val docRef = col.document()
            path = docRef.path

            docRef.set(
                mapOf(
                    "name" to cleanName,
                    "emoji" to cleanEmoji,
                    "color" to normalizeHexColor(colorHex),
                    "sortOrder" to nextSortOrder,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCategory(
        coupleId: String?,
        categoryId: String,
        name: String,
        emoji: String,
        colorHex: String,
    ): Result<Unit> {
        var path = "$COLLECTION_CATEGORIES/$categoryId"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(40)
            val cleanEmoji = emoji.trim().ifEmpty { "✨" }.take(16)
            require(cleanName.isNotEmpty()) { "Category name cannot be empty." }
            require(categoryId.isNotBlank()) { "categoryId must not be blank" }

            val docRef = categoriesCollection(uid, coupleId).document(categoryId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "emoji" to cleanEmoji,
                    "color" to normalizeHexColor(colorHex),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(
        coupleId: String?,
        categoryId: String,
    ): Result<Unit> {
        var path = "$COLLECTION_CATEGORIES/$categoryId"
        return try {
            val uid = requireUserId()
            require(categoryId.isNotBlank()) { "categoryId must not be blank" }
            val docRef = categoriesCollection(uid, coupleId).document(categoryId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val COLLECTION_CATEGORIES = "categories"
    }
}
