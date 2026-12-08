package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.example.ui.theme.PartnerColorId
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Display summary for an extra collaborator stored inside SharedList.extraMemberProfiles.
 */
@Immutable
data class ExtraMemberSummary(
    val uid: String,
    val displayName: String,
    val firstName: String,
    val email: String,
    val photoUrl: String? = null,
    val colorIdRaw: String? = null,
    val role: MemberRole = MemberRole.EDITOR,
) {
    fun resolvedColorId(): PartnerColorId {
        return PartnerColorId.entries.firstOrNull { it.name == colorIdRaw }
            ?: PartnerColorId.TEAL
    }
}

/**
 * Wire status values for /approvals/{approvalId}, strictly matching firestore.rules.
 */
enum class ApprovalStatus(val wireValue: String) {
    AWAITING_PARTNERS("awaiting_partners"),
    PENDING("pending"),
    APPROVED("approved"),
    REJECTED("rejected"),
    ACCEPTED("accepted"),
    DECLINED("declined"),
    CANCELLED("cancelled"),
    ;

    companion object {
        fun fromWire(raw: String?): ApprovalStatus {
            return entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: PENDING
        }
    }
}

/**
 * Firestore document model for /approvals/{approvalId}.
 * - Partner mode: addMember (1 request + other partner approves) & accessRequest (both partners approve).
 * - Solo mode: soloAccessRequest (deep-link visitor requests access; list owner approves/declines alone).
 */
@Keep
@IgnoreExtraProperties
@Immutable
data class CollaboratorApproval(
    @DocumentId val id: String = "",
    val type: String = TYPE_ADD_MEMBER,
    val listId: String = "",
    val coupleId: String? = null,
    val ownerUid: String? = null,
    val partnerUids: List<String> = emptyList(),
    val listTitle: String = "",
    val listIcon: String = "📝",
    val listColorHex: String = "#2F5BEA",
    val targetEmail: String = "",
    val requestedByUid: String = "",
    val requestedByName: String = "",
    val requestedByEmail: String = "",
    val status: String = ApprovalStatus.PENDING.wireValue,
    val grantedRole: String? = null,
    val firstApprovedByUid: String? = null,
    val firstApprovedByName: String? = null,
    val approvedByUid: String? = null,
    val approvedByName: String? = null,
    val targetUid: String? = null,
    val targetDisplayName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedStatus(): ApprovalStatus = ApprovalStatus.fromWire(status)
    fun isAccessRequest(): Boolean = type == TYPE_ACCESS_REQUEST
    fun isSoloAccessRequest(): Boolean = type == TYPE_SOLO_ACCESS_REQUEST
    fun resolvedGrantedRole(): MemberRole = MemberRole.fromWire(grantedRole)

    companion object {
        const val TYPE_ADD_MEMBER = "addMember"
        const val TYPE_ACCESS_REQUEST = "accessRequest"
        const val TYPE_SOLO_ACCESS_REQUEST = "soloAccessRequest"
    }
}

/**
 * Minimal non-sensitive share-link metadata stored at /shareLinks/{listId} for non-private lists.
 * Allows unauthorized deep-link visitors to see only the owner's first name and request access
 * without ever reading list items or notes.
 */
@Keep
@IgnoreExtraProperties
@Immutable
data class ShareLinkMetadata(
    @DocumentId val id: String = "",
    val listId: String = "",
    val ownerUid: String = "",
    val ownerFirstName: String = "",
    val ownerMode: String? = null,
    val coupleId: String? = null,
    val partnerUids: List<String> = emptyList(),
    val listTitle: String = "",
    val listIcon: String = "📝",
    val listColorHex: String = "#2F5BEA",
    val shareable: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun isSoloShareLink(): Boolean = coupleId.isNullOrBlank()
}

/**
 * Wire notification types for /notifications/{notificationId}.
 */
enum class NotificationType(val wireValue: String) {
    APPROVAL_REQUESTED("approval_requested"),
    APPROVAL_APPROVED("approval_approved"),
    APPROVAL_REJECTED("approval_rejected"),
    COLLABORATOR_INVITED("collaborator_invited"),
    MEMBER_REMOVED("member_removed"),
    MEMBER_ROLE_CHANGED("member_role_changed"),
    SOLO_MEMBER_ADDED("solo_member_added"),
    SOLO_ACCESS_REQUESTED("solo_access_requested"),
    PARTNER_SWITCHED_SOLO("partner_switched_solo"),
    ITEM_ADDED("item_added"),
    ITEM_EDITED("item_edited"),
    ITEM_COMPLETED("item_completed"),
    ITEM_REASSIGNED("item_reassigned"),
    ;

    fun isActivityType(): Boolean = this in setOf(
        ITEM_ADDED,
        ITEM_EDITED,
        ITEM_COMPLETED,
        ITEM_REASSIGNED,
    )

    companion object {
        fun fromWire(raw: String?): NotificationType {
            return entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) }
                ?: APPROVAL_REQUESTED
        }
    }
}

/**
 * Firestore document model for /notifications/{notificationId}.
 * Observed in real time for in-app local Android notifications AND triggers Cloud Functions FCM push.
 */
@Keep
@IgnoreExtraProperties
@Immutable
data class AppNotification(
    @DocumentId val id: String = "",
    val type: String = NotificationType.APPROVAL_REQUESTED.wireValue,
    val coupleId: String? = null,
    val listId: String? = null,
    val listTitle: String = "",
    val itemId: String? = null,
    val itemTitle: String? = null,
    val approvalId: String? = null,
    val memberRole: String? = null,
    val actorUid: String = "",
    val actorName: String = "",
    val recipientUid: String? = null,
    val recipientEmail: String? = null,
    val targetEmail: String? = null,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedType(): NotificationType = NotificationType.fromWire(type)
}
