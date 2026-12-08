package com.example.data.model

import androidx.annotation.Keep
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.example.R
import com.example.ui.theme.ListColorPresets
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

/**
 * Permission role for extra collaborators stored in /lists/{listId}.memberRoles map.
 * Wire values strictly match firestore.rules ("editor" | "viewer").
 */
enum class MemberRole(
    val wireValue: String,
    @StringRes val labelRes: Int,
) {
    EDITOR("editor", R.string.member_role_can_edit),
    VIEWER("viewer", R.string.member_role_can_view),
    ;

    companion object {
        fun fromWire(value: String?): MemberRole {
            return entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) }
                ?: EDITOR
        }
    }
}

/**
 * Resolved effective access role for a specific user on a list.
 */
enum class ListAccessRole {
    OWNER,
    PARTNER,
    EDITOR,
    VIEWER,
    NONE,
    ;

    val canEditItems: Boolean
        get() = this == OWNER || this == PARTNER || this == EDITOR

    val canManageSettings: Boolean
        get() = this == OWNER || this == PARTNER
}

/**
 * Priority level for checklist items, serialized with exact Firestore strings:
 * "none", "low", "med", "high".
 */
enum class ItemPriority(
    val wireValue: String,
    @StringRes val labelRes: Int,
) {
    NONE("none", R.string.item_priority_none),
    LOW("low", R.string.item_priority_low),
    MED("med", R.string.item_priority_med),
    HIGH("high", R.string.item_priority_high),
    ;

    companion object {
        fun fromWire(value: String?): ItemPriority {
            return entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: NONE
        }
    }
}

/**
 * Firestore document model for /lists/{listId}.
 * Uses @PropertyName("isPrivate") so Kotlin's boolean getter maps cleanly to Firestore's "isPrivate".
 */
@Keep
@IgnoreExtraProperties
@Immutable
data class SharedList(
    @DocumentId val id: String = "",
    val title: String = "",
    val icon: String = "📝",
    val colorHex: String = ListColorPresets.DEFAULT_HEX,
    val category: String = "Other",
    @get:PropertyName("isPrivate")
    @set:PropertyName("isPrivate")
    var isPrivate: Boolean = false,
    val ownerUid: String = "",
    val coupleId: String? = null,
    val memberUids: List<String> = emptyList(),
    val extraMemberUids: List<String> = emptyList(),
    val extraMemberProfiles: Map<String, Map<String, Any?>> = emptyMap(),
    val memberRoles: Map<String, String> = emptyMap(),
    val lastJoinedApprovalId: String? = null,
    val lastJoinedInviteId: String? = null,
    val notifyOnActivity: Boolean = false,
    val activityNotifyUids: List<String> = emptyList(),
    val archived: Boolean = false,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    /**
     * Lists created in Solo mode (or prior to partner pairing) have coupleId == null.
     * Any list with coupleId != null is a Partner-shared list and ALWAYS enforces two-partner approval.
     */
    fun isSoloList(): Boolean = coupleId.isNullOrBlank()

    /**
     * Returns true ONLY if [uid] is one of the two couple partners (or owner of an unpaired/Solo/private
     * list). Extra collaborators always return false so UI mirrors server-side Firestore rules.
     */
    fun isPartnerForUser(uid: String, couple: Couple?): Boolean {
        if (uid.isBlank()) return false
        if (uid in extraMemberUids) return false
        if (isPrivate) return ownerUid == uid
        if (coupleId != null && couple != null && couple.id == coupleId) {
            return uid in couple.memberUids
        }
        return ownerUid == uid
    }

    /**
     * Resolves the caller's effective role on this list, mirroring firestore.rules server-side checks.
     */
    fun roleForUser(uid: String, couple: Couple?): ListAccessRole {
        if (uid.isBlank()) return ListAccessRole.NONE
        if (ownerUid == uid) return ListAccessRole.OWNER
        if (isPrivate) return ListAccessRole.NONE
        if (coupleId != null && couple != null && couple.id == coupleId && uid in couple.memberUids) {
            return ListAccessRole.PARTNER
        }
        if (uid !in memberUids) return ListAccessRole.NONE
        return when (MemberRole.fromWire(memberRoles[uid])) {
            MemberRole.VIEWER -> ListAccessRole.VIEWER
            MemberRole.EDITOR -> ListAccessRole.EDITOR
        }
    }

    fun canEditItemsForUser(uid: String, couple: Couple?): Boolean {
        return roleForUser(uid, couple).canEditItems
    }

    fun isViewerForUser(uid: String, couple: Couple?): Boolean {
        return roleForUser(uid, couple) == ListAccessRole.VIEWER
    }

    fun isExtraMember(uid: String, couple: Couple?): Boolean {
        return uid.isNotBlank() && !isPartnerForUser(uid, couple) && uid in memberUids
    }

    fun roleForExtraMember(memberUid: String): MemberRole {
        return MemberRole.fromWire(memberRoles[memberUid])
    }

    fun resolvedExtraMembers(): List<ExtraMemberSummary> {
        return extraMemberUids.distinct().map { memberUid ->
            val raw = extraMemberProfiles[memberUid]
            val email = (raw?.get("email") as? String).orEmpty()
            val displayName = (raw?.get("displayName") as? String)
                ?.takeIf { it.isNotBlank() }
                ?: email.substringBefore("@").ifBlank { "Collaborator" }
            val firstName = (raw?.get("firstName") as? String)
                ?.takeIf { it.isNotBlank() }
                ?: displayName.substringBefore(" ")
            val photoUrl = raw?.get("photoUrl") as? String
            val colorIdRaw = raw?.get("colorId") as? String
            ExtraMemberSummary(
                uid = memberUid,
                displayName = displayName,
                firstName = firstName,
                email = email,
                photoUrl = photoUrl,
                colorIdRaw = colorIdRaw,
                role = roleForExtraMember(memberUid),
            )
        }
    }
}

/**
 * Pending or accepted Solo-mode list invitation stored at /lists/{listId}/invites/{inviteId}.
 * Activates automatically when the invited Google email signs in (zero approval required).
 */
@Keep
@IgnoreExtraProperties
@Immutable
data class ListInvite(
    @DocumentId val id: String = "",
    val listId: String = "",
    val listTitle: String = "",
    val listIcon: String = "📝",
    val listColorHex: String = ListColorPresets.DEFAULT_HEX,
    val ownerUid: String = "",
    val ownerName: String = "",
    val email: String = "",
    val role: String = MemberRole.EDITOR.wireValue,
    val status: String = STATUS_PENDING,
    val targetUid: String? = null,
    val targetDisplayName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedRole(): MemberRole = MemberRole.fromWire(role)
    fun isPending(): Boolean = status.equals(STATUS_PENDING, ignoreCase = true)

    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_ACCEPTED = "accepted"
        const val STATUS_REVOKED = "revoked"
    }
}

/**
 * Firestore document model for /lists/{listId}/items/{itemId}.
 * Uses @PropertyName("isDone") so Kotlin's boolean getter maps cleanly to Firestore's "isDone".
 */
@Keep
@IgnoreExtraProperties
@Immutable
data class ListItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val notes: String = "",
    @get:PropertyName("isDone")
    @set:PropertyName("isDone")
    var isDone: Boolean = false,
    val doneByUid: String? = null,
    val doneAt: Timestamp? = null,
    val dueDate: Timestamp? = null,
    val hasDueTime: Boolean = false,
    val createdByUid: String = "",
    val assignedToUids: List<String> = emptyList(),
    val priority: String = ItemPriority.NONE.wireValue,
    val notifyOnActivity: Boolean = false,
    val activityNotifyUids: List<String> = emptyList(),
    val reminderCount: Int = 0,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedPriority(): ItemPriority = ItemPriority.fromWire(priority)
}

/**
 * Firestore document model for /couples/{coupleId}/categories/{categoryId}
 * (and /users/{uid}/categories/{categoryId} in Solo mode or before pairing).
 */
@Keep
@IgnoreExtraProperties
@Immutable
data class ListCategory(
    @DocumentId val id: String = "",
    val name: String = "",
    val emoji: String = "✨",
    val color: String = ListColorPresets.DEFAULT_HEX,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Immutable
data class DefaultCategorySeed(
    val id: String,
    val canonicalName: String,
    @StringRes val labelRes: Int,
    val emoji: String,
    val colorHex: String,
    val sortOrder: Long,
)

object DefaultCategories {
    val entries: List<DefaultCategorySeed> = listOf(
        DefaultCategorySeed("default_home", "Home", R.string.category_default_home, "🏠", "#2F5BEA", 0L),
        DefaultCategorySeed("default_groceries", "Groceries", R.string.category_default_groceries, "🛒", "#1E9E6B", 1L),
        DefaultCategorySeed("default_travel", "Travel", R.string.category_default_travel, "✈️", "#0E9AA7", 2L),
        DefaultCategorySeed("default_dates", "Dates", R.string.category_default_dates, "💕", "#FF6FA5", 3L),
        DefaultCategorySeed("default_goals", "Goals", R.string.category_default_goals, "🎯", "#7C5CFA", 4L),
        DefaultCategorySeed("default_money", "Money", R.string.category_default_money, "💰", "#D99100", 5L),
        DefaultCategorySeed("default_gifts", "Gifts", R.string.category_default_gifts, "🎁", "#F26B4E", 6L),
        DefaultCategorySeed("default_other", "Other", R.string.category_default_other, "✨", "#5A6B8C", 7L),
    )

    val listEmojis: List<String> = listOf(
        "🛒", "🏠", "✈️", "💕", "🎯", "💰", "🎁", "✨",
        "🍽️", "🎬", "📚", "🎉", "🌿", "🐾", "🏋️", "🚗",
        "🧾", "🛠️", "🧳", "🎂", "☕", "🎵", "📝", "💡",
    )

    fun fallbackList(): List<ListCategory> = entries.map { seed ->
        ListCategory(
            id = seed.id,
            name = seed.canonicalName,
            emoji = seed.emoji,
            color = seed.colorHex,
            sortOrder = seed.sortOrder,
        )
    }

    /**
     * Resolves a localized string resource for default category names when the user hasn't
     * renamed them, falling back to the raw name for custom or renamed categories.
     */
    @StringRes
    fun localizedResForName(name: String): Int? {
        return entries.firstOrNull { it.canonicalName.equals(name.trim(), ignoreCase = true) }?.labelRes
    }
}
