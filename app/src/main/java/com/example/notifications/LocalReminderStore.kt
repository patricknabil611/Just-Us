package com.example.notifications

import android.content.Context
import com.example.data.model.ItemReminder
import com.example.data.model.ReminderChannel
import com.example.data.model.ReminderRepeat
import com.example.data.model.UserNotificationPrefs
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight, synchronous local snapshot of a scheduled reminder stored in SharedPreferences
 * so AlarmManager receivers and boot reschedulers work 100% offline with zero startup latency.
 */
data class ScheduledLocalReminder(
    val reminderId: String,
    val listId: String,
    val itemId: String,
    val itemTitle: String,
    val listTitle: String,
    val listIcon: String,
    val message: String,
    val channelWire: String,
    val repeatWire: String,
    val customIntervalDays: Int?,
    val repeatUntilMillis: Long?,
    val remindAtMillis: Long,
    val snoozeMinutes: Int,
    val ownerUid: String,
) {
    fun resolvedChannel(): ReminderChannel = ReminderChannel.fromWire(channelWire)
    fun resolvedRepeat(): ReminderRepeat = ReminderRepeat.fromWire(repeatWire)
    fun notificationId(): Int = ("justus_rem_" + reminderId).hashCode()

    fun toJson(): JSONObject = JSONObject().apply {
        put("reminderId", reminderId)
        put("listId", listId)
        put("itemId", itemId)
        put("itemTitle", itemTitle)
        put("listTitle", listTitle)
        put("listIcon", listIcon)
        put("message", message)
        put("channelWire", channelWire)
        put("repeatWire", repeatWire)
        if (customIntervalDays != null) put("customIntervalDays", customIntervalDays)
        if (repeatUntilMillis != null) put("repeatUntilMillis", repeatUntilMillis)
        put("remindAtMillis", remindAtMillis)
        put("snoozeMinutes", snoozeMinutes)
        put("ownerUid", ownerUid)
    }

    companion object {
        fun fromItemReminder(reminder: ItemReminder, ownerUid: String): ScheduledLocalReminder {
            return ScheduledLocalReminder(
                reminderId = reminder.id,
                listId = reminder.listId,
                itemId = reminder.itemId,
                itemTitle = reminder.itemTitle,
                listTitle = reminder.listTitle,
                listIcon = reminder.listIcon,
                message = reminder.message,
                channelWire = reminder.channel,
                repeatWire = reminder.repeat,
                customIntervalDays = reminder.customIntervalDays,
                repeatUntilMillis = reminder.repeatUntil?.toDate()?.time,
                remindAtMillis = reminder.remindAtMillis(),
                snoozeMinutes = reminder.snoozeMinutes.coerceIn(1, 1440),
                ownerUid = ownerUid,
            )
        }

        fun fromJson(obj: JSONObject): ScheduledLocalReminder? {
            val id = obj.optString("reminderId").takeIf { it.isNotBlank() } ?: return null
            val listId = obj.optString("listId").takeIf { it.isNotBlank() } ?: return null
            val itemId = obj.optString("itemId").takeIf { it.isNotBlank() } ?: return null
            val remindAt = obj.optLong("remindAtMillis", 0L)
            if (remindAt <= 0L) return null
            return ScheduledLocalReminder(
                reminderId = id,
                listId = listId,
                itemId = itemId,
                itemTitle = obj.optString("itemTitle", ""),
                listTitle = obj.optString("listTitle", ""),
                listIcon = obj.optString("listIcon", "📝"),
                message = obj.optString("message", ""),
                channelWire = obj.optString("channelWire", ReminderChannel.NORMAL.wireValue),
                repeatWire = obj.optString("repeatWire", ReminderRepeat.NONE.wireValue),
                customIntervalDays = if (obj.has("customIntervalDays")) obj.optInt("customIntervalDays") else null,
                repeatUntilMillis = if (obj.has("repeatUntilMillis")) obj.optLong("repeatUntilMillis") else null,
                remindAtMillis = remindAt,
                snoozeMinutes = obj.optInt("snoozeMinutes", 10).coerceIn(1, 1440),
                ownerUid = obj.optString("ownerUid", ""),
            )
        }
    }
}

/**
 * Offline persistence layer for scheduled local alarms and per-user notification preferences.
 * Backed by SharedPreferences so BroadcastReceivers can read/write immediately without waiting
 * for network or asynchronous disk I/O.
 */
object LocalReminderStore {

    private const val PREFS_NAME = "just_us_local_reminders"
    private const val KEY_REMINDERS_JSON = "scheduled_reminders_json"
    private const val KEY_USER_PREFS_JSON = "user_notification_prefs_json"
    private const val KEY_DELIVERED_OCCURRENCES_JSON = "delivered_occurrences_json"
    private const val KEY_APP_LOCK_ENABLED = "security_app_lock_enabled"
    private const val KEY_BLOCK_SCREENSHOTS = "security_block_screenshots"
    private const val KEY_HIDE_NOTIFICATION_CONTENT = "security_hide_notification_content"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun getAll(context: Context): List<ScheduledLocalReminder> {
        val raw = prefs(context).getString(KEY_REMINDERS_JSON, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    ScheduledLocalReminder.fromJson(obj)?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun getById(context: Context, reminderId: String): ScheduledLocalReminder? {
        return getAll(context).firstOrNull { it.reminderId == reminderId }
    }

    @Synchronized
    fun upsert(context: Context, reminder: ScheduledLocalReminder) {
        val updated = getAll(context)
            .filterNot { it.reminderId == reminder.reminderId } + reminder
        saveAll(context, updated)
    }

    @Synchronized
    fun remove(context: Context, reminderId: String) {
        val updated = getAll(context).filterNot { it.reminderId == reminderId }
        saveAll(context, updated)
    }

    @Synchronized
    fun saveAll(context: Context, reminders: List<ScheduledLocalReminder>) {
        val array = JSONArray()
        reminders.forEach { array.put(it.toJson()) }
        prefs(context).edit().putString(KEY_REMINDERS_JSON, array.toString()).apply()
    }

    @Synchronized
    fun clearForUser(context: Context, userId: String): List<ScheduledLocalReminder> {
        val all = getAll(context)
        val removed = all.filter { it.ownerUid.isBlank() || it.ownerUid == userId }
        val kept = all.filterNot { it.ownerUid.isBlank() || it.ownerUid == userId }
        saveAll(context, kept)
        return removed
    }

    /**
     * Records a delivered reminder occurrence key (e.g. "${reminderId}_${remindAtMinute}") and
     * returns true if this is a NEW delivery, or false if the same occurrence was already alerted
     * within [dedupWindowMs] (preventing duplicate alerts when both local AlarmManager and FCM arrive).
     */
    @Synchronized
    fun claimOccurrenceDelivery(
        context: Context,
        occurrenceKey: String,
        nowMillis: Long = System.currentTimeMillis(),
        dedupWindowMs: Long = 120_000L,
    ): Boolean {
        if (occurrenceKey.isBlank()) return true
        val raw = prefs(context).getString(KEY_DELIVERED_OCCURRENCES_JSON, null)
        val map = runCatching { if (raw != null) JSONObject(raw) else JSONObject() }
            .getOrDefault(JSONObject())

        // Prune expired entries (> 10 minutes old) to keep SharedPreferences tiny
        val pruneCutoff = nowMillis - 10L * 60L * 1000L
        val keysToRemove = mutableListOf<String>()
        val iter = map.keys()
        while (iter.hasNext()) {
            val k = iter.next()
            if (map.optLong(k, 0L) < pruneCutoff) {
                keysToRemove.add(k)
            }
        }
        keysToRemove.forEach { map.remove(it) }

        val prevTs = map.optLong(occurrenceKey, 0L)
        if (prevTs > 0L && (nowMillis - prevTs) in 0L..dedupWindowMs) {
            return false
        }

        map.put(occurrenceKey, nowMillis)
        prefs(context).edit().putString(KEY_DELIVERED_OCCURRENCES_JSON, map.toString()).apply()
        return true
    }

    fun buildOccurrenceKey(reminderId: String, remindAtMillis: Long): String {
        val minuteBucket = if (remindAtMillis > 0L) remindAtMillis / 60_000L else System.currentTimeMillis() / 60_000L
        return "${reminderId}_$minuteBucket"
    }

    @Synchronized
    fun saveUserPrefs(context: Context, userPrefs: UserNotificationPrefs) {
        val json = JSONObject().apply {
            put("soundEnabled", userPrefs.soundEnabled)
            put("vibrationEnabled", userPrefs.vibrationEnabled)
            put("quietHoursEnabled", userPrefs.quietHoursEnabled)
            put("quietHoursStartMinutes", userPrefs.quietHoursStartMinutes)
            put("quietHoursEndMinutes", userPrefs.quietHoursEndMinutes)
            put("allowUrgentInQuietHours", userPrefs.allowUrgentInQuietHours)
            put("defaultSnoozeMinutes", userPrefs.defaultSnoozeMinutes)
            put("defaultReminderOffsetMinutes", userPrefs.defaultReminderOffsetMinutes)
            put("hideNotificationContent", userPrefs.hideNotificationContent)
        }
        prefs(context).edit().putString(KEY_USER_PREFS_JSON, json.toString()).apply()
    }

    @Synchronized
    fun getUserPrefs(context: Context): UserNotificationPrefs {
        val raw = prefs(context).getString(KEY_USER_PREFS_JSON, null) ?: return UserNotificationPrefs(
            hideNotificationContent = isHideNotificationContentSync(context),
        )
        return runCatching {
            val json = JSONObject(raw)
            UserNotificationPrefs(
                soundEnabled = json.optBoolean("soundEnabled", true),
                vibrationEnabled = json.optBoolean("vibrationEnabled", true),
                quietHoursEnabled = json.optBoolean("quietHoursEnabled", false),
                quietHoursStartMinutes = json.optInt("quietHoursStartMinutes", 22 * 60),
                quietHoursEndMinutes = json.optInt("quietHoursEndMinutes", 7 * 60),
                allowUrgentInQuietHours = json.optBoolean("allowUrgentInQuietHours", true),
                defaultSnoozeMinutes = json.optInt("defaultSnoozeMinutes", 10),
                defaultReminderOffsetMinutes = json.optInt("defaultReminderOffsetMinutes", 10),
                hideNotificationContent = json.optBoolean("hideNotificationContent", isHideNotificationContentSync(context)),
            )
        }.getOrDefault(UserNotificationPrefs())
    }

    @Synchronized
    fun saveSecurityFlagsSync(
        context: Context,
        appLockEnabled: Boolean,
        blockScreenshots: Boolean,
        hideNotificationContent: Boolean,
    ) {
        prefs(context).edit()
            .putBoolean(KEY_APP_LOCK_ENABLED, appLockEnabled)
            .putBoolean(KEY_BLOCK_SCREENSHOTS, blockScreenshots)
            .putBoolean(KEY_HIDE_NOTIFICATION_CONTENT, hideNotificationContent)
            .apply()
    }

    @Synchronized
    fun setAppLockEnabledSync(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_APP_LOCK_ENABLED, enabled).apply()
    }

    @Synchronized
    fun isAppLockEnabledSync(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_APP_LOCK_ENABLED, false)
    }

    @Synchronized
    fun setBlockScreenshotsSync(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BLOCK_SCREENSHOTS, enabled).apply()
    }

    @Synchronized
    fun isBlockScreenshotsSync(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_BLOCK_SCREENSHOTS, false)
    }

    @Synchronized
    fun setHideNotificationContentSync(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HIDE_NOTIFICATION_CONTENT, enabled).apply()
    }

    @Synchronized
    fun isHideNotificationContentSync(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_HIDE_NOTIFICATION_CONTENT, false)
    }
}
