package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.example.ui.theme.PartnerColorId
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class InviteStatus {
    PENDING,
    ACCEPTED,
    DECLINED,
    CANCELLED,
    ;

    companion object {
        fun fromRaw(raw: String?): InviteStatus {
            return entries.firstOrNull { it.name == raw } ?: PENDING
        }
    }
}

/**
 * Partner pairing invitation stored at /partnerInvites/{inviteId}.
 */
@Keep
@IgnoreExtraProperties
@Immutable
data class PartnerInvite(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val fromEmail: String = "",
    val fromDisplayName: String = "",
    val fromFirstName: String = "",
    val fromPhotoUrl: String? = null,
    val fromColorId: String = PartnerColorId.COBALT.name,
    val toEmail: String = "",
    val status: String = InviteStatus.PENDING.name,
    val coupleId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedStatus(): InviteStatus = InviteStatus.fromRaw(status)

    fun resolvedFromColorId(): PartnerColorId {
        return PartnerColorId.entries.firstOrNull { it.name == fromColorId }
            ?: PartnerColorId.COBALT
    }
}

/**
 * Paired two-partner couple document stored at /couples/{coupleId}.
 * Readable and updatable strictly by the two members in [memberUids].
 */
@Keep
@IgnoreExtraProperties
@Immutable
data class Couple(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val partnerAUid: String = "",
    val partnerBUid: String = "",
    val partnerAFirstName: String = "",
    val partnerADisplayName: String = "",
    val partnerAEmail: String = "",
    val partnerAPhotoUrl: String? = null,
    val partnerAColorId: String = PartnerColorId.COBALT.name,
    val partnerBFirstName: String = "",
    val partnerBDisplayName: String = "",
    val partnerBEmail: String = "",
    val partnerBPhotoUrl: String? = null,
    val partnerBColorId: String = PartnerColorId.ROSE.name,
    val inviteId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun otherPartner(currentUid: String): PartnerSummary? {
        return when (currentUid) {
            partnerAUid -> PartnerSummary(
                uid = partnerBUid,
                firstName = partnerBFirstName,
                displayName = partnerBDisplayName,
                email = partnerBEmail,
                photoUrl = partnerBPhotoUrl,
                colorId = PartnerColorId.entries.firstOrNull { it.name == partnerBColorId }
                    ?: PartnerColorId.ROSE,
            )
            partnerBUid -> PartnerSummary(
                uid = partnerAUid,
                firstName = partnerAFirstName,
                displayName = partnerADisplayName,
                email = partnerAEmail,
                photoUrl = partnerAPhotoUrl,
                colorId = PartnerColorId.entries.firstOrNull { it.name == partnerAColorId }
                    ?: PartnerColorId.COBALT,
            )
            else -> null
        }
    }

    fun partnerByUid(uid: String): PartnerSummary? = selfPartner(uid)

    fun selfPartner(currentUid: String): PartnerSummary? {
        return when (currentUid) {
            partnerAUid -> PartnerSummary(
                uid = partnerAUid,
                firstName = partnerAFirstName,
                displayName = partnerADisplayName,
                email = partnerAEmail,
                photoUrl = partnerAPhotoUrl,
                colorId = PartnerColorId.entries.firstOrNull { it.name == partnerAColorId }
                    ?: PartnerColorId.COBALT,
            )
            partnerBUid -> PartnerSummary(
                uid = partnerBUid,
                firstName = partnerBFirstName,
                displayName = partnerBDisplayName,
                email = partnerBEmail,
                photoUrl = partnerBPhotoUrl,
                colorId = PartnerColorId.entries.firstOrNull { it.name == partnerBColorId }
                    ?: PartnerColorId.ROSE,
            )
            else -> null
        }
    }
}

@Immutable
data class PartnerSummary(
    val uid: String,
    val firstName: String,
    val displayName: String,
    val email: String,
    val photoUrl: String?,
    val colorId: PartnerColorId,
)
