package com.example.data.model

import androidx.annotation.Keep
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.example.R
import com.example.ui.theme.ListColorPresets
import com.example.ui.theme.PartnerColorId
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Calendar

/**
 * Repeat cadence for an item reminder, serialized to exact Firestore wire values.
 */
enum class ReminderRepeat(
    val wireValue: String,
    @StringRes val labelRes: Int,
) {
    NONE("none", R.string.reminder_repeat_none),
    DAILY("daily", R.string.reminder_repeat_daily),
    WEEKLY("weekly", R.string.reminder_repeat_weekly),
    MONTHLY("monthly", R.string.reminder_repeat_monthly),
    YEARLY("yearly", R.string.reminder_repeat_yearly),
    CUSTOM("custom", R.string.reminder_repeat_custom),
    ;

    companion object {
        fun fromWire(raw: String?): ReminderRepeat {
            return entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: NONE
        }
    }
}

/**
 * Channel priority for a reminder: "normal" (Reminders channel) or "urgent" (Urgent reminders channel).
 */
enum class ReminderChannel(
    val wireValue: String,
    @StringRes val labelRes: Int,
) {
    NORMAL("normal", R.string.reminder_channel_normal),
    URGENT("urgent", R.string.reminder_channel_urgent),
    ;

    companion object {
        fun fromWire(raw: String?): ReminderChannel {
            return entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: NORMAL
        }
    }
}

/**
 * Lifecycle state of an item reminder.
 */
enum class ReminderStatus(val wireValue: String) {
    ACTIVE("active"),
    FIRED("fired"),
    DONE("done"),
    ;

    companion object {
        fun fromWire(raw: String?): ReminderStatus {
            return entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: ACTIVE
        }
    }
}

/**
 * Firestore document model for /lists/{listId}/items/{itemId}/reminders/{reminderId}.
 */
@Keep
@IgnoreExtraProperties
@Immutable
data class ItemReminder(
    @DocumentId val id: String = "",
    val remindAt: Timestamp? = null,
    val repeat: String = ReminderRepeat.NONE.wireValue,
    val customIntervalDays: Int? = null,
    val repeatUntil: Timestamp? = null,
    val notifyUids: List<String> = emptyList(),
    val message: String = "",
    val channel: String = ReminderChannel.NORMAL.wireValue,
    val snoozeMinutes: Int = 10,
    val status: String = ReminderStatus.ACTIVE.wireValue,
    val createdByUid: String = "",
    val listId: String = "",
    val itemId: String = "",
    val itemTitle: String = "",
    val listTitle: String = "",
    val listIcon: String = "📝",
    val listColorHex: String = ListColorPresets.DEFAULT_HEX,
    val deliveredToUids: List<String> = emptyList(),
    val deliveredAtByUid: Map<String, Timestamp> = emptyMap(),
    val seenByUids: List<String> = emptyList(),
    val seenAtByUid: Map<String, Timestamp> = emptyMap(),
    val lastFiredAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedRepeat(): ReminderRepeat = ReminderRepeat.fromWire(repeat)
    fun resolvedChannel(): ReminderChannel = ReminderChannel.fromWire(channel)
    fun resolvedStatus(): ReminderStatus = ReminderStatus.fromWire(status)
    fun remindAtMillis(): Long = remindAt?.toDate()?.time ?: 0L
}

enum class ReminderReceiptKind {
    SEEN,
    DELIVERED,
    SCHEDULED_FOR_OTHERS,
}

@Immutable
data class ReminderDeliveryReceipt(
    val kind: ReminderReceiptKind,
    val namesLabel: String,
)

/**
 * Resolves the human-readable delivery/seen receipt badge for OTHER recipients (partner or extra
 * collaborators) on a reminder so the sender sees "Seen by {name}", "Delivered to {name}", or
 * "Scheduled for {name}" when a reminder targets someone else's phone.
 */
fun resolveReminderDeliveryReceipt(
    reminder: ItemReminder,
    currentUserId: String,
    personByUid: Map<String, ListMemberOption>,
): ReminderDeliveryReceipt? {
    val otherRecipients = reminder.notifyUids.filter { it.isNotBlank() && it != currentUserId }
    if (otherRecipients.isEmpty()) return null

    fun formatNames(uids: List<String>): String {
        return uids.map { uid ->
            val person = personByUid[uid]
            person?.firstName?.takeIf { it.isNotBlank() }
                ?: person?.displayName?.substringBefore(" ")?.takeIf { it.isNotBlank() }
                ?: "Partner"
        }.distinct().joinToString(", ")
    }

    val seenOthers = otherRecipients.filter { it in reminder.seenByUids }
    if (seenOthers.isNotEmpty()) {
        return ReminderDeliveryReceipt(
            kind = ReminderReceiptKind.SEEN,
            namesLabel = formatNames(seenOthers),
        )
    }

    val deliveredOthers = otherRecipients.filter { it in reminder.deliveredToUids }
    if (deliveredOthers.isNotEmpty()) {
        return ReminderDeliveryReceipt(
            kind = ReminderReceiptKind.DELIVERED,
            namesLabel = formatNames(deliveredOthers),
        )
    }

    // Reminder targets ONLY the partner / other member (never fires locally on my phone)
    if (currentUserId !in reminder.notifyUids && reminder.resolvedStatus() == ReminderStatus.ACTIVE) {
        return ReminderDeliveryReceipt(
            kind = ReminderReceiptKind.SCHEDULED_FOR_OTHERS,
            namesLabel = formatNames(otherRecipients),
        )
    }

    return null
}

/**
 * Per-user notification preferences stored at /users/{uid}/prefs/notifications
 * and mirrored locally for offline AlarmManager delivery & quiet hours evaluation.
 */
@Keep
@IgnoreExtraProperties
@Immutable
data class UserNotificationPrefs(
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStartMinutes: Int = 22 * 60, // 22:00
    val quietHoursEndMinutes: Int = 7 * 60,    // 07:00
    val allowUrgentInQuietHours: Boolean = true,
    val defaultSnoozeMinutes: Int = 10,
    val defaultReminderOffsetMinutes: Int = 10,
    val timezoneId: String? = null,
    val hideNotificationContent: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    /**
     * Returns true if [nowMillis] falls within the user's configured quiet hours window
     * (handles overnight windows such as 22:00 -> 07:00 as well as daytime windows).
     */
    fun isInQuietHours(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!quietHoursEnabled) return false
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val currentMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return isMinuteInQuietWindow(currentMinutes, quietHoursStartMinutes, quietHoursEndMinutes)
    }

    /**
     * Computes the next timestamp when quiet hours end after [nowMillis], so deferred
     * non-urgent reminders fire right when quiet hours finish.
     */
    fun nextQuietHoursEndMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val currentMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val endHour = quietHoursEndMinutes / 60
        val endMin = quietHoursEndMinutes % 60
        cal.set(Calendar.HOUR_OF_DAY, endHour)
        cal.set(Calendar.MINUTE, endMin)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= nowMillis || (quietHoursStartMinutes > quietHoursEndMinutes && currentMinutes >= quietHoursStartMinutes)) {
            if (cal.timeInMillis <= nowMillis) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
    }

    companion object {
        const val DOC_ID = "notifications"

        fun isMinuteInQuietWindow(
            currentMinutes: Int,
            startMinutes: Int,
            endMinutes: Int,
        ): Boolean {
            if (startMinutes == endMinutes) return false
            return if (startMinutes < endMinutes) {
                currentMinutes in startMinutes until endMinutes
            } else {
                // Overnight window (e.g., 22:00 -> 07:00)
                currentMinutes >= startMinutes || currentMinutes < endMinutes
            }
        }
    }
}

/**
 * Unified display descriptor for any person who can receive a reminder or activity alert
 * (Me, Partner, or an approved Extra Collaborator on a shared list).
 */
@Immutable
data class ListMemberOption(
    val uid: String,
    val firstName: String,
    val displayName: String,
    val photoUrl: String? = null,
    val colorId: PartnerColorId = PartnerColorId.COBALT,
    val isMe: Boolean = false,
    val isPartner: Boolean = false,
)

/**
 * Builds the ordered list of selectable members (Me, Partner if shared & paired, and Extra Members)
 * for a given [SharedList].
 */
fun buildListMemberOptions(
    list: SharedList?,
    myProfile: UserProfile,
    couple: Couple?,
): List<ListMemberOption> {
    val result = mutableListOf<ListMemberOption>()
    val myOption = ListMemberOption(
        uid = myProfile.uid,
        firstName = myProfile.firstName.ifBlank { myProfile.displayName.substringBefore(" ") },
        displayName = myProfile.displayName,
        photoUrl = myProfile.photoUrl,
        colorId = myProfile.resolvedColorId(),
        isMe = true,
        isPartner = false,
    )
    result.add(myOption)

    if (list == null || list.isPrivate) return result

    val partner = couple?.otherPartner(myProfile.uid)
    if (partner != null && partner.uid in list.memberUids) {
        result.add(
            ListMemberOption(
                uid = partner.uid,
                firstName = partner.firstName,
                displayName = partner.displayName,
                photoUrl = partner.photoUrl,
                colorId = partner.colorId,
                isMe = false,
                isPartner = true,
            ),
        )
    }

    list.resolvedExtraMembers().forEach { extra ->
        if (result.none { it.uid == extra.uid }) {
            result.add(
                ListMemberOption(
                    uid = extra.uid,
                    firstName = extra.firstName,
                    displayName = extra.displayName,
                    photoUrl = extra.photoUrl,
                    colorId = extra.resolvedColorId(),
                    isMe = false,
                    isPartner = false,
                ),
            )
        }
    }

    return result
}
