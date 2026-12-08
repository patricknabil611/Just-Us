package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.example.ui.theme.PartnerColorId
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Operating mode for Just Us, persisted at /users/{uid}.mode and cached locally.
 * - PARTNER: two-partner pairing, shared/private lists, two-sided collaborator approvals.
 * - SOLO: single-person workspace with instant list sharing and editor/viewer roles.
 */
enum class AppMode(val wireValue: String) {
    PARTNER("partner"),
    SOLO("solo"),
    ;

    companion object {
        fun fromWireOrNull(raw: String?): AppMode? {
            if (raw.isNullOrBlank()) return null
            return entries.firstOrNull { it.wireValue.equals(raw.trim(), ignoreCase = true) }
        }

        fun fromWire(raw: String?): AppMode = fromWireOrNull(raw) ?: PARTNER
    }
}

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
    val mode: String? = null,
    val onboardingCompleted: Boolean = false,
    val coupleId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedColorId(): PartnerColorId {
        return PartnerColorId.entries.firstOrNull { it.name == userColorId }
            ?: PartnerColorId.COBALT
    }

    /**
     * Returns true once the user has explicitly selected Partner or Solo mode.
     * Existing users updating from an earlier build have mode == null and are prompted ONCE.
     */
    fun hasExplicitMode(): Boolean = AppMode.fromWireOrNull(mode) != null

    /**
     * Safe default: legacy accounts without a saved mode default to PARTNER.
     */
    fun resolvedMode(): AppMode = AppMode.fromWire(mode)

    fun isSoloMode(): Boolean = resolvedMode() == AppMode.SOLO
}
