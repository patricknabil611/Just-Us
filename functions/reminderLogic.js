"use strict";

/**
 * Pure helper utilities shared by Just Us Cloud Functions and unit tests.
 * Keeps quiet-hours evaluation, repeat calculation, and deduplication tags
 * 1:1 aligned with the Android client.
 */

function isMinuteInQuietWindow(currentMinutes, startMinutes, endMinutes) {
  if (startMinutes === endMinutes) return false;
  if (startMinutes < endMinutes) {
    return currentMinutes >= startMinutes && currentMinutes < endMinutes;
  }
  // Overnight quiet window (e.g. 22:00 -> 07:00)
  return currentMinutes >= startMinutes || currentMinutes < endMinutes;
}

function getLocalMinutesInTimeZone(date, timezoneId, utcOffsetMinutes) {
  if (typeof timezoneId === "string" && timezoneId.trim().length > 0) {
    try {
      const parts = new Intl.DateTimeFormat("en-US", {
        timeZone: timezoneId.trim(),
        hour12: false,
        hour: "2-digit",
        minute: "2-digit",
      }).formatToParts(date);
      const hourPart = parts.find((p) => p.type === "hour");
      const minutePart = parts.find((p) => p.type === "minute");
      if (hourPart && minutePart) {
        const hour = parseInt(hourPart.value, 10) % 24;
        const minute = parseInt(minutePart.value, 10);
        if (!Number.isNaN(hour) && !Number.isNaN(minute)) {
          return hour * 60 + minute;
        }
      }
    } catch (_err) {
      // Invalid IANA timezone string; fall back to numeric offset or UTC
    }
  }

  const offset = typeof utcOffsetMinutes === "number" && Number.isFinite(utcOffsetMinutes)
    ? utcOffsetMinutes
    : 0;
  const shifted = new Date(date.getTime() + offset * 60_000);
  return shifted.getUTCHours() * 60 + shifted.getUTCMinutes();
}

function shouldDeferForQuietHours(
  prefs,
  channel,
  nowDate,
  fallbackTimezoneId = null,
  fallbackUtcOffsetMinutes = 0
) {
  if (!prefs || prefs.quietHoursEnabled !== true) return false;
  if (channel === "urgent" && prefs.allowUrgentInQuietHours !== false) {
    return false;
  }
  const startMinutes = Number.isInteger(prefs.quietHoursStartMinutes)
    ? prefs.quietHoursStartMinutes
    : 22 * 60;
  const endMinutes = Number.isInteger(prefs.quietHoursEndMinutes)
    ? prefs.quietHoursEndMinutes
    : 7 * 60;
  const tz = prefs.timezoneId || fallbackTimezoneId || null;
  const currentMinutes = getLocalMinutesInTimeZone(nowDate, tz, fallbackUtcOffsetMinutes);
  return isMinuteInQuietWindow(currentMinutes, startMinutes, endMinutes);
}

function computeNextOccurrenceDate(
  currentDate,
  repeat,
  customIntervalDays = null,
  repeatUntilDate = null
) {
  const mode = String(repeat || "none").toLowerCase();
  if (mode === "none") return null;

  const next = new Date(currentDate.getTime());
  switch (mode) {
    case "daily":
      next.setUTCDate(next.getUTCDate() + 1);
      break;
    case "weekly":
      next.setUTCDate(next.getUTCDate() + 7);
      break;
    case "monthly":
      next.setUTCMonth(next.getUTCMonth() + 1);
      break;
    case "yearly":
      next.setUTCFullYear(next.getUTCFullYear() + 1);
      break;
    case "custom": {
      const interval = Math.min(365, Math.max(1, parseInt(customIntervalDays, 10) || 2));
      next.setUTCDate(next.getUTCDate() + interval);
      break;
    }
    default:
      return null;
  }

  if (repeatUntilDate && next.getTime() > repeatUntilDate.getTime()) {
    return null;
  }
  return next;
}

function advanceRepeatPast(
  startDate,
  nowDate,
  repeat,
  customIntervalDays = null,
  repeatUntilDate = null
) {
  const mode = String(repeat || "none").toLowerCase();
  if (mode === "none") return null;

  let candidate = new Date(startDate.getTime());
  let guard = 0;
  while (candidate.getTime() <= nowDate.getTime() && guard < 1000) {
    const next = computeNextOccurrenceDate(candidate, mode, customIntervalDays, repeatUntilDate);
    if (!next) return null;
    candidate = next;
    guard += 1;
  }
  return candidate.getTime() > nowDate.getTime() ? candidate : null;
}

/**
 * Matches JustUsNotificationHelper.reminderNotificationTag(reminderId) on Android so
 * local AlarmManager and server FCM collapse into the same notification slot.
 */
function reminderNotificationTag(reminderId) {
  return `justus_rem_${reminderId}`;
}

function buildReminderPushContent(reminder, options = {}) {
  const isUrgent = String(reminder.channel || "normal").toLowerCase() === "urgent";
  const channelId = isUrgent ? "just_us_urgent_reminders" : "just_us_reminders";
  if (options.hideContent === true) {
    return {
      title: "Just Us",
      body: "You have a reminder",
      channelId,
      isUrgent,
    };
  }
  const listIcon = reminder.listIcon ? `${reminder.listIcon} ` : "";
  const listTitle = reminder.listTitle || "Just Us";
  const listLabel = `${listIcon}${listTitle}`.trim();
  const baseTitle = reminder.itemTitle || listLabel;
  const title = isUrgent ? `Urgent: ${baseTitle}` : baseTitle;
  const customMessage = typeof reminder.message === "string" ? reminder.message.trim() : "";
  const body = customMessage.length > 0 ? customMessage : `Reminder from ${listLabel}`;
  return { title, body, channelId, isUrgent };
}

function buildNotificationDocText(data, options = {}) {
  const isApprovalType =
    data.type === "approval_requested" ||
    data.type === "approval_approved" ||
    data.type === "approval_rejected" ||
    data.type === "collaborator_invited" ||
    data.type === "member_removed" ||
    data.type === "member_role_changed" ||
    data.type === "solo_member_added" ||
    data.type === "solo_access_requested" ||
    data.type === "partner_switched_solo";
  if (options.hideContent === true) {
    return {
      title: "Just Us",
      body: "You have a new update",
      channelId: isApprovalType ? "just_us_approvals" : "just_us_activity",
    };
  }

  const actor = data.actorName || "Your partner";
  const listTitle = data.listTitle || "a shared list";
  const itemTitle = data.itemTitle || "an item";
  const target = data.targetEmail || "a collaborator";
  const roleLabel = String(data.memberRole || "editor").toLowerCase() === "viewer"
    ? "Can view"
    : "Can edit";

  switch (data.type) {
    case "approval_requested":
      return {
        title: "Approval needed",
        body: `${actor} wants to add ${target} to "${listTitle}".`,
        channelId: "just_us_approvals",
      };
    case "approval_approved":
      return {
        title: "Collaborator approved",
        body: `${actor} approved adding ${target} to "${listTitle}".`,
        channelId: "just_us_approvals",
      };
    case "approval_rejected":
      return {
        title: "Collaborator request declined",
        body: `${actor} declined adding ${target} to "${listTitle}".`,
        channelId: "just_us_approvals",
      };
    case "collaborator_invited":
      return {
        title: "You're invited to a list",
        body: `${actor} invited you to collaborate on "${listTitle}". Open Requests to join.`,
        channelId: "just_us_approvals",
      };
    case "member_removed":
      return {
        title: "List access updated",
        body: `${actor} removed you from "${listTitle}".`,
        channelId: "just_us_approvals",
      };
    case "member_role_changed":
      return {
        title: "List permission updated",
        body: `${actor} changed your access to "${listTitle}" (${roleLabel}).`,
        channelId: "just_us_approvals",
      };
    case "solo_member_added":
      return {
        title: "List shared with you",
        body: `${actor} shared "${listTitle}" with you (${roleLabel}).`,
        channelId: "just_us_approvals",
      };
    case "solo_access_requested":
      return {
        title: "Access requested",
        body: `${actor} (${target}) requested access to "${listTitle}".`,
        channelId: "just_us_approvals",
      };
    case "partner_switched_solo":
      return {
        title: "Mode changed",
        body: `${actor} switched to Solo mode. Your shared lists are still available.`,
        channelId: "just_us_approvals",
      };
    case "item_added":
      return {
        title: `New item in ${listTitle}`,
        body: `${actor} added "${itemTitle}".`,
        channelId: "just_us_activity",
      };
    case "item_edited":
      return {
        title: `Updated in ${listTitle}`,
        body: `${actor} edited "${itemTitle}".`,
        channelId: "just_us_activity",
      };
    case "item_completed":
      return {
        title: `Completed in ${listTitle}`,
        body: `${actor} marked "${itemTitle}" done.`,
        channelId: "just_us_activity",
      };
    case "item_reassigned":
      return {
        title: `Assigned in ${listTitle}`,
        body: `${actor} reassigned "${itemTitle}".`,
        channelId: "just_us_activity",
      };
    default:
      return {
        title: "Just Us",
        body: `Update on "${listTitle}".`,
        channelId: "just_us_activity",
      };
  }
}

module.exports = {
  isMinuteInQuietWindow,
  getLocalMinutesInTimeZone,
  shouldDeferForQuietHours,
  computeNextOccurrenceDate,
  advanceRepeatPast,
  reminderNotificationTag,
  buildReminderPushContent,
  buildNotificationDocText,
};
