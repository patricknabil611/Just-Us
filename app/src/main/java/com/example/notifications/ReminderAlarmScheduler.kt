package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.model.ItemReminder
import com.example.data.model.ReminderRepeat
import com.example.data.model.ReminderStatus
import java.util.Calendar

/**
 * Schedules, cancels, reconciles, and reschedules exact offline reminders via Android's
 * [AlarmManager]. Uses [AlarmManager.setExactAndAllowWhileIdle] when exact alarms are allowed,
 * with a safe fallback to [AlarmManager.setAndAllowWhileIdle] if permission is revoked.
 */
object ReminderAlarmScheduler {

    private const val TAG = "ReminderAlarmScheduler"
    const val EXTRA_REMINDER_ID = "extra_reminder_id"

    fun scheduleReminder(context: Context, reminder: ScheduledLocalReminder) {
        val appContext = context.applicationContext
        if (reminder.reminderId.isBlank() || reminder.remindAtMillis <= 0L) return

        LocalReminderStore.upsert(appContext, reminder)

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return
        val pendingIntent = buildAlarmPendingIntent(appContext, reminder.reminderId)

        val triggerAt = reminder.remindAtMillis.coerceAtLeast(System.currentTimeMillis() + 1_000L)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAt,
                        pendingIntent,
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAt,
                        pendingIntent,
                    )
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent,
                )
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "Exact alarm permission denied; falling back to inexact idle alarm", se)
            runCatching {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent,
                )
            }
        }
    }

    fun cancelReminder(context: Context, reminderId: String) {
        if (reminderId.isBlank()) return
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val pendingIntent = buildAlarmPendingIntent(appContext, reminderId)
        alarmManager?.cancel(pendingIntent)
        pendingIntent.cancel()
        LocalReminderStore.remove(appContext, reminderId)
    }

    fun cancelAllForUser(context: Context, userId: String) {
        if (userId.isBlank()) return
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val removed = LocalReminderStore.clearForUser(appContext, userId)
        removed.forEach { local ->
            val pendingIntent = buildAlarmPendingIntent(appContext, local.reminderId)
            alarmManager?.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    /**
     * Reconciles all active Firestore reminders intended for [userId] with the device's
     * AlarmManager and [LocalReminderStore].
     */
    fun syncActiveRemindersForUser(
        context: Context,
        userId: String,
        reminders: List<ItemReminder>,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val appContext = context.applicationContext
        val desired = reminders
            .filter { rem ->
                rem.id.isNotBlank() &&
                    rem.resolvedStatus() == ReminderStatus.ACTIVE &&
                    userId in rem.notifyUids &&
                    rem.remindAtMillis() > 0L
            }
            .associateBy { it.id }

        val existing = LocalReminderStore.getAll(appContext)
            .filter { it.ownerUid.isBlank() || it.ownerUid == userId }

        // Cancel reminders that were deleted, completed, or no longer notify this user
        existing.forEach { local ->
            if (local.reminderId !in desired) {
                cancelReminder(appContext, local.reminderId)
            }
        }

        // Schedule or refresh active reminders (skip far-in-the-past one-shots that already missed by >24h)
        val existingById = existing.associateBy { it.reminderId }
        desired.values.forEach { remote ->
            val targetTime = remote.remindAtMillis()
            val repeat = remote.resolvedRepeat()
            val effectiveTrigger = if (targetTime < nowMillis && repeat != ReminderRepeat.NONE) {
                advanceRepeatPast(
                    startMillis = targetTime,
                    nowMillis = nowMillis,
                    repeat = repeat,
                    customIntervalDays = remote.customIntervalDays,
                    repeatUntilMillis = remote.repeatUntil?.toDate()?.time,
                )
            } else if (targetTime < nowMillis - 24L * 60L * 60L * 1000L) {
                null
            } else {
                targetTime
            }

            if (effectiveTrigger == null) {
                cancelReminder(appContext, remote.id)
                return@forEach
            }

            val localModel = ScheduledLocalReminder.fromItemReminder(remote, userId).copy(
                remindAtMillis = effectiveTrigger,
            )
            val prev = existingById[remote.id]
            if (prev != localModel) {
                scheduleReminder(appContext, localModel)
            }
        }
    }

    /**
     * Re-schedules every stored reminder after device reboot, package update, time/timezone change,
     * or when the user grants SCHEDULE_EXACT_ALARM permission.
     */
    fun rescheduleAllFromLocalStore(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val appContext = context.applicationContext
        val stored = LocalReminderStore.getAll(appContext)
        stored.forEach { reminder ->
            val repeat = reminder.resolvedRepeat()
            val nextTrigger = if (reminder.remindAtMillis > nowMillis) {
                reminder.remindAtMillis
            } else if (repeat != ReminderRepeat.NONE) {
                advanceRepeatPast(
                    startMillis = reminder.remindAtMillis,
                    nowMillis = nowMillis,
                    repeat = repeat,
                    customIntervalDays = reminder.customIntervalDays,
                    repeatUntilMillis = reminder.repeatUntilMillis,
                )
            } else if (nowMillis - reminder.remindAtMillis <= 12L * 60L * 60L * 1000L) {
                // Missed during reboot/off-state within last 12 hours: deliver promptly
                nowMillis + 3_000L
            } else {
                null
            }

            if (nextTrigger != null) {
                scheduleReminder(appContext, reminder.copy(remindAtMillis = nextTrigger))
            } else {
                cancelReminder(appContext, reminder.reminderId)
            }
        }
    }

    /**
     * Computes the next occurrence timestamp strictly after [currentMillis] for a repeating reminder,
     * or null if [repeat] is [ReminderRepeat.NONE] or the next occurrence exceeds [repeatUntilMillis].
     */
    fun computeNextOccurrenceMillis(
        currentMillis: Long,
        repeat: ReminderRepeat,
        customIntervalDays: Int? = null,
        repeatUntilMillis: Long? = null,
    ): Long? {
        if (repeat == ReminderRepeat.NONE) return null
        val cal = Calendar.getInstance().apply { timeInMillis = currentMillis }
        when (repeat) {
            ReminderRepeat.NONE -> return null
            ReminderRepeat.DAILY -> cal.add(Calendar.DAY_OF_YEAR, 1)
            ReminderRepeat.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            ReminderRepeat.MONTHLY -> cal.add(Calendar.MONTH, 1)
            ReminderRepeat.YEARLY -> cal.add(Calendar.YEAR, 1)
            ReminderRepeat.CUSTOM -> {
                val interval = (customIntervalDays ?: 2).coerceIn(1, 365)
                cal.add(Calendar.DAY_OF_YEAR, interval)
            }
        }
        val nextMillis = cal.timeInMillis
        if (repeatUntilMillis != null && nextMillis > repeatUntilMillis) {
            return null
        }
        return nextMillis
    }

    fun advanceRepeatPast(
        startMillis: Long,
        nowMillis: Long,
        repeat: ReminderRepeat,
        customIntervalDays: Int? = null,
        repeatUntilMillis: Long? = null,
    ): Long? {
        if (repeat == ReminderRepeat.NONE) return null
        var candidate = startMillis
        var guard = 0
        while (candidate <= nowMillis && guard < 1000) {
            val next = computeNextOccurrenceMillis(
                currentMillis = candidate,
                repeat = repeat,
                customIntervalDays = customIntervalDays,
                repeatUntilMillis = repeatUntilMillis,
            ) ?: return null
            candidate = next
            guard++
        }
        return if (candidate > nowMillis) candidate else null
    }

    private fun buildAlarmPendingIntent(context: Context, reminderId: String): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = "com.justus.app.ACTION_REMINDER_ALARM"
            putExtra(EXTRA_REMINDER_ID, reminderId)
        }
        val requestCode = ("justus_alarm_" + reminderId).hashCode()
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
