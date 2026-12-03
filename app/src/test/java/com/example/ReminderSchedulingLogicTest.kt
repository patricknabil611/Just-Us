package com.example

import com.example.data.model.ItemReminder
import com.example.data.model.ListMemberOption
import com.example.data.model.ReminderReceiptKind
import com.example.data.model.ReminderRepeat
import com.example.data.model.ReminderStatus
import com.example.data.model.UserNotificationPrefs
import com.example.data.model.resolveReminderDeliveryReceipt
import com.example.notifications.JustUsNotificationHelper
import com.example.notifications.LocalReminderStore
import com.example.notifications.ReminderAlarmScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReminderSchedulingLogicTest {

    @Test
    fun quietHours_overnightWindow_handlesBeforeAndAfterMidnight() {
        val start = 22 * 60 // 22:00
        val end = 7 * 60    // 07:00

        assertTrue(UserNotificationPrefs.isMinuteInQuietWindow(22 * 60, start, end))
        assertTrue(UserNotificationPrefs.isMinuteInQuietWindow(23 * 60 + 59, start, end))
        assertTrue(UserNotificationPrefs.isMinuteInQuietWindow(0, start, end))
        assertTrue(UserNotificationPrefs.isMinuteInQuietWindow(6 * 60 + 59, start, end))
        assertFalse(UserNotificationPrefs.isMinuteInQuietWindow(7 * 60, start, end))
        assertFalse(UserNotificationPrefs.isMinuteInQuietWindow(15 * 60, start, end))
        assertFalse(UserNotificationPrefs.isMinuteInQuietWindow(21 * 60 + 59, start, end))
    }

    @Test
    fun quietHours_daytimeWindow_andEqualBounds() {
        val start = 13 * 60 // 13:00
        val end = 15 * 60   // 15:00

        assertFalse(UserNotificationPrefs.isMinuteInQuietWindow(12 * 60 + 59, start, end))
        assertTrue(UserNotificationPrefs.isMinuteInQuietWindow(13 * 60, start, end))
        assertTrue(UserNotificationPrefs.isMinuteInQuietWindow(14 * 60 + 30, start, end))
        assertFalse(UserNotificationPrefs.isMinuteInQuietWindow(15 * 60, start, end))

        // Equal start and end means empty window
        assertFalse(UserNotificationPrefs.isMinuteInQuietWindow(13 * 60, 13 * 60, 13 * 60))
    }

    @Test
    fun nextQuietHoursEndMillis_defersOvernightToNextMorning() {
        val prefs = UserNotificationPrefs(
            quietHoursEnabled = true,
            quietHoursStartMinutes = 22 * 60,
            quietHoursEndMinutes = 7 * 60,
        )

        val calLate = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 23, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val expectedNextMorning = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 11, 7, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertTrue(prefs.isInQuietHours(calLate.timeInMillis))
        assertEquals(expectedNextMorning.timeInMillis, prefs.nextQuietHoursEndMillis(calLate.timeInMillis))

        val calEarly = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 11, 2, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertTrue(prefs.isInQuietHours(calEarly.timeInMillis))
        assertEquals(expectedNextMorning.timeInMillis, prefs.nextQuietHoursEndMillis(calEarly.timeInMillis))
    }

    @Test
    fun computeNextOccurrence_supportsAllCadencesAndRepeatUntilCutoff() {
        val base = Calendar.getInstance(TimeZone.getDefault()).apply {
            set(2026, Calendar.MARCH, 15, 9, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertNull(ReminderAlarmScheduler.computeNextOccurrenceMillis(base, ReminderRepeat.NONE))

        val daily = ReminderAlarmScheduler.computeNextOccurrenceMillis(base, ReminderRepeat.DAILY)
        assertNotNull(daily)
        val dailyCal = Calendar.getInstance().apply { timeInMillis = daily!! }
        assertEquals(16, dailyCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, dailyCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, dailyCal.get(Calendar.MINUTE))

        val weekly = ReminderAlarmScheduler.computeNextOccurrenceMillis(base, ReminderRepeat.WEEKLY)
        assertNotNull(weekly)
        val weeklyCal = Calendar.getInstance().apply { timeInMillis = weekly!! }
        assertEquals(22, weeklyCal.get(Calendar.DAY_OF_MONTH))

        val monthly = ReminderAlarmScheduler.computeNextOccurrenceMillis(base, ReminderRepeat.MONTHLY)
        assertNotNull(monthly)
        val monthlyCal = Calendar.getInstance().apply { timeInMillis = monthly!! }
        assertEquals(Calendar.APRIL, monthlyCal.get(Calendar.MONTH))
        assertEquals(15, monthlyCal.get(Calendar.DAY_OF_MONTH))

        val yearly = ReminderAlarmScheduler.computeNextOccurrenceMillis(base, ReminderRepeat.YEARLY)
        assertNotNull(yearly)
        val yearlyCal = Calendar.getInstance().apply { timeInMillis = yearly!! }
        assertEquals(2027, yearlyCal.get(Calendar.YEAR))

        val custom = ReminderAlarmScheduler.computeNextOccurrenceMillis(
            currentMillis = base,
            repeat = ReminderRepeat.CUSTOM,
            customIntervalDays = 3,
        )
        assertNotNull(custom)
        val customCal = Calendar.getInstance().apply { timeInMillis = custom!! }
        assertEquals(18, customCal.get(Calendar.DAY_OF_MONTH))

        // Cutoff strictly before next daily occurrence returns null
        val cutoffBeforeNext = base + 12L * 60L * 60L * 1000L
        assertNull(
            ReminderAlarmScheduler.computeNextOccurrenceMillis(
                currentMillis = base,
                repeat = ReminderRepeat.DAILY,
                repeatUntilMillis = cutoffBeforeNext,
            ),
        )
    }

    @Test
    fun advanceRepeatPast_fastForwardsAcrossMissedDays() {
        val start = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 1, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 5, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val next = ReminderAlarmScheduler.advanceRepeatPast(
            startMillis = start,
            nowMillis = now,
            repeat = ReminderRepeat.DAILY,
        )
        assertNotNull(next)
        val cal = Calendar.getInstance().apply { timeInMillis = next!! }
        assertEquals(Calendar.JUNE, cal.get(Calendar.MONTH))
        assertEquals(6, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, cal.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun resolveReminderDeliveryReceipt_prioritizesSeenOverDeliveredAndScheduled() {
        val people = mapOf(
            "uid_me" to ListMemberOption(uid = "uid_me", firstName = "Alex", displayName = "Alex Rivera"),
            "uid_partner" to ListMemberOption(uid = "uid_partner", firstName = "Sam", displayName = "Sam Lee"),
        )

        // Self-only reminder shows no partner receipt badge
        val selfOnly = ItemReminder(
            id = "rem_1",
            notifyUids = listOf("uid_me"),
            status = ReminderStatus.ACTIVE.wireValue,
        )
        assertNull(resolveReminderDeliveryReceipt(selfOnly, "uid_me", people))

        // Partner-only active reminder shows Scheduled for Sam
        val scheduledForPartner = ItemReminder(
            id = "rem_2",
            notifyUids = listOf("uid_partner"),
            status = ReminderStatus.ACTIVE.wireValue,
        )
        val scheduledReceipt = resolveReminderDeliveryReceipt(scheduledForPartner, "uid_me", people)
        assertNotNull(scheduledReceipt)
        assertEquals(ReminderReceiptKind.SCHEDULED_FOR_OTHERS, scheduledReceipt!!.kind)
        assertEquals("Sam", scheduledReceipt.namesLabel)

        // Delivered to partner shows Delivered to Sam
        val delivered = scheduledForPartner.copy(
            status = ReminderStatus.FIRED.wireValue,
            deliveredToUids = listOf("uid_partner"),
        )
        val deliveredReceipt = resolveReminderDeliveryReceipt(delivered, "uid_me", people)
        assertNotNull(deliveredReceipt)
        assertEquals(ReminderReceiptKind.DELIVERED, deliveredReceipt!!.kind)
        assertEquals("Sam", deliveredReceipt.namesLabel)

        // Seen takes priority over Delivered
        val seen = delivered.copy(seenByUids = listOf("uid_partner"))
        val seenReceipt = resolveReminderDeliveryReceipt(seen, "uid_me", people)
        assertNotNull(seenReceipt)
        assertEquals(ReminderReceiptKind.SEEN, seenReceipt!!.kind)
        assertEquals("Sam", seenReceipt.namesLabel)
    }

    @Test
    fun stableTagAndOccurrenceKey_matchCloudFunctionFormat() {
        assertEquals("justus_rem_rem_123", JustUsNotificationHelper.reminderNotificationTag("rem_123"))

        val remindAtMillis = 1_776_000_000_000L // exact minute multiple: 29_600_000
        assertEquals(
            "rem_123_29600000",
            LocalReminderStore.buildOccurrenceKey("rem_123", remindAtMillis),
        )
        // Within the same minute bucket produces the exact same key
        assertEquals(
            "rem_123_29600000",
            LocalReminderStore.buildOccurrenceKey("rem_123", remindAtMillis + 42_000L),
        )
    }
}
