"use strict";

const { test } = require("node:test");
const assert = require("node:assert/strict");
const {
  isMinuteInQuietWindow,
  shouldDeferForQuietHours,
  computeNextOccurrenceDate,
  advanceRepeatPast,
  reminderNotificationTag,
  buildReminderPushContent,
  buildNotificationDocText,
} = require("./reminderLogic");

test("quiet hours evaluates overnight window in recipient timezone and urgent bypass", () => {
  const prefs = {
    quietHoursEnabled: true,
    quietHoursStartMinutes: 22 * 60, // 22:00
    quietHoursEndMinutes: 7 * 60, // 07:00
    allowUrgentInQuietHours: true,
    timezoneId: "UTC",
  };

  // 23:30 UTC -> inside quiet hours for normal, bypassed for urgent
  const lateUtc = new Date("2026-05-10T23:30:00Z");
  assert.equal(shouldDeferForQuietHours(prefs, "normal", lateUtc), true);
  assert.equal(shouldDeferForQuietHours(prefs, "urgent", lateUtc), false);

  // If allowUrgentInQuietHours is false, urgent is also deferred
  assert.equal(
    shouldDeferForQuietHours({ ...prefs, allowUrgentInQuietHours: false }, "urgent", lateUtc),
    true
  );

  // Same instant in America/Los_Angeles (16:30 PDT) -> NOT in quiet hours
  assert.equal(
    shouldDeferForQuietHours({ ...prefs, timezoneId: "America/Los_Angeles" }, "normal", lateUtc),
    false
  );

  // Daytime window check
  assert.equal(isMinuteInQuietWindow(14 * 60, 13 * 60, 15 * 60), true);
  assert.equal(isMinuteInQuietWindow(15 * 60, 13 * 60, 15 * 60), false);
});

test("repeating reminder next occurrence & fast-forward logic", () => {
  const base = new Date("2026-06-01T08:00:00Z");
  assert.equal(computeNextOccurrenceDate(base, "none"), null);

  const daily = computeNextOccurrenceDate(base, "daily");
  assert.equal(daily.toISOString(), "2026-06-02T08:00:00.000Z");

  const custom = computeNextOccurrenceDate(base, "custom", 3);
  assert.equal(custom.toISOString(), "2026-06-04T08:00:00.000Z");

  const cutoff = new Date("2026-06-01T12:00:00Z");
  assert.equal(computeNextOccurrenceDate(base, "daily", null, cutoff), null);

  const now = new Date("2026-06-05T10:00:00Z");
  const fastForwarded = advanceRepeatPast(base, now, "daily");
  assert.equal(fastForwarded.toISOString(), "2026-06-06T08:00:00.000Z");
});

test("notification tag matches Android deduplication slot and formats urgent titles", () => {
  assert.equal(reminderNotificationTag("rem_abc"), "justus_rem_rem_abc");
  const urgent = buildReminderPushContent({
    channel: "urgent",
    itemTitle: "Pick up passport",
    listTitle: "Travel",
    listIcon: "✈️",
    message: "",
  });
  assert.equal(urgent.channelId, "just_us_urgent_reminders");
  assert.equal(urgent.title, "Urgent: Pick up passport");
  assert.equal(urgent.body, "Reminder from ✈️ Travel");
});

test("hideContent redacts sensitive reminder and activity notification text", () => {
  const hiddenReminder = buildReminderPushContent(
    {
      channel: "urgent",
      itemTitle: "Surprise anniversary ring",
      listTitle: "Secret Gifts",
      listIcon: "🎁",
      message: "Pick up at jeweler",
    },
    { hideContent: true }
  );
  assert.equal(hiddenReminder.title, "Just Us");
  assert.equal(hiddenReminder.body, "You have a reminder");
  assert.equal(hiddenReminder.channelId, "just_us_urgent_reminders");

  const hiddenActivity = buildNotificationDocText(
    {
      type: "item_added",
      actorName: "Sam",
      listTitle: "Private Notes",
      itemTitle: "Doctor appointment",
    },
    { hideContent: true }
  );
  assert.equal(hiddenActivity.title, "Just Us");
  assert.equal(hiddenActivity.body, "You have a new update");
  assert.equal(hiddenActivity.channelId, "just_us_activity");
});
