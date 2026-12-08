package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.auth.GoogleAuthHelper
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.model.UserProfile
import com.example.ui.theme.PartnerColorId
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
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
 * Single source of truth for the signed-in user's /users/{uid} Firestore document.
 * Uses the provisioned named database ID from R.string.firestore_database_id.
 */
class UserRepository(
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
     * Observes /users/{userId} in real time with ESTIMATE server timestamp resolution.
     */
    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "$COLLECTION_USERS/$userId"
        emitAll(
            db.collection(COLLECTION_USERS).document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            UserProfile::class.java,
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

    /**
     * Ensures /users/{uid} exists on sign-in, saving uid, displayName, firstName, email, and photoUrl
     * while preserving existing userColorId, onboardingCompleted, coupleId, and createdAt on returning users.
     */
    suspend fun ensureUserProfile(firebaseUser: FirebaseUser): Result<Unit> {
        val uid = firebaseUser.uid
        val path = "$COLLECTION_USERS/$uid"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in user changed; refusing cross-user profile write." }

            val normalizedEmail = firebaseUser.email?.trim()?.lowercase().orEmpty()
            require(normalizedEmail.isNotBlank()) { "Google account email is required." }

            val displayName = firebaseUser.displayName?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.take(100)
                ?: normalizedEmail.substringBefore('@').take(100)

            val firstName = GoogleAuthHelper.extractFirstName(displayName, normalizedEmail)
                .ifBlank { displayName.take(60) }

            val photoUrl = firebaseUser.photoUrl?.toString()?.take(1000)

            val docRef = db.collection(COLLECTION_USERS).document(uid)
            val existingSnapshot = docRef.get().await()

            if (!existingSnapshot.exists()) {
                val createPayload = mutableMapOf<String, Any>(
                    "uid" to uid,
                    "displayName" to displayName,
                    "firstName" to firstName,
                    "email" to normalizedEmail,
                    "userColorId" to PartnerColorId.COBALT.name,
                    "onboardingCompleted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (photoUrl != null) {
                    createPayload["photoUrl"] = photoUrl
                }
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any?>(
                    "displayName" to displayName,
                    "firstName" to firstName,
                    "email" to normalizedEmail,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (photoUrl != null) {
                    updatePayload["photoUrl"] = photoUrl
                }
                @Suppress("UNCHECKED_CAST")
                val filteredPayload = updatePayload.filterValues { it != null } as Map<String, Any>
                docRef.update(filteredPayload).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Completes onboarding and saves the user's chosen fixed color ID.
     */
    suspend fun completeOnboarding(colorId: PartnerColorId): Result<Unit> {
        var path = COLLECTION_USERS
        return try {
            val uid = requireUserId()
            path = "$COLLECTION_USERS/$uid"
            db.collection(COLLECTION_USERS).document(uid)
                .update(
                    mapOf(
                        "userColorId" to colorId.name,
                        "onboardingCompleted" to true,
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
     * Updates the user's chosen color in /users/{uid}.
     */
    suspend fun updateUserColor(colorId: PartnerColorId): Result<Unit> {
        var path = COLLECTION_USERS
        return try {
            val uid = requireUserId()
            path = "$COLLECTION_USERS/$uid"
            db.collection(COLLECTION_USERS).document(uid)
                .update(
                    mapOf(
                        "userColorId" to colorId.name,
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
     * Syncs the active coupleId onto the signed-in user's own /users/{uid} document.
     */
    suspend fun syncCoupleId(coupleId: String): Result<Unit> {
        var path = COLLECTION_USERS
        return try {
            val uid = requireUserId()
            require(coupleId.isNotBlank()) { "coupleId must not be blank" }
            path = "$COLLECTION_USERS/$uid"
            db.collection(COLLECTION_USERS).document(uid)
                .update(
                    mapOf(
                        "coupleId" to coupleId,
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
     * Persists the user's chosen operating mode ("partner" | "solo") at /users/{uid}.mode.
     */
    suspend fun updateAppMode(mode: com.example.data.model.AppMode): Result<Unit> {
        var path = COLLECTION_USERS
        return try {
            val uid = requireUserId()
            path = "$COLLECTION_USERS/$uid"
            db.collection(COLLECTION_USERS).document(uid)
                .update(
                    mapOf(
                        "mode" to mode.wireValue,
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
        const val COLLECTION_USERS = "users"
    }
}
