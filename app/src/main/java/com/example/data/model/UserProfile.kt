package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.example.ui.theme.PartnerColorId
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Private user profile persisted at /users/{uid}.
 * Readable and writable exclusively by its owner per firestore.rules.
 */
@Keep
@IgnoreExtraProperties
@Immutable
data class UserProfile(
    val uid: String = "",
    val displayName: String = "",
    val firstName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val userColorId: String = PartnerColorId.COBALT.name,
    val onboardingCompleted: Boolean = false,
    val coupleId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedColorId(): PartnerColorId {
        return PartnerColorId.entries.firstOrNull { it.name == userColorId }
            ?: PartnerColorId.COBALT
    }
}
