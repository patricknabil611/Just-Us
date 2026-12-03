"use strict";

const { onSchedule } = require("firebase-functions/v2/scheduler");
const { onDocumentCreated, onDocumentWritten } = require("firebase-functions/v2/firestore");
const admin = require("firebase-admin");
const { getFirestore, FieldValue, Timestamp } = require("firebase-admin/firestore");
const {
  shouldDeferForQuietHours,
  advanceRepeatPast,
  reminderNotificationTag,
  buildReminderPushContent,
  buildNotificationDocText,
} = require("./reminderLogic");

admin.initializeApp();

// Matches R.string.firestore_database_id in the Android app
const DATABASE_ID = "ai-studio-android-justus-4904766c-6039-4e61-b491-17efe24fe176";
const REGION = "us-central1";
const db = getFirestore(admin.app(), DATABASE_ID);

// =============================================================================
// Shared Helpers: Recipient Prefs, Device Tokens, FCM Multicast & Token Cleanup
// =============================================================================

async function loadRecipientContext(uid) {
  const userRef = db.collection("users").doc(uid);
  const [prefsSnap, devicesSnap] = await Promise.all([
    userRef.collection("prefs").doc("notifications").get(),
    userRef.collection("devices").get(),
  ]);

  const prefs = prefsSnap.exists ? prefsSnap.data() : {};
  const tokens = [];
  const tokenDocRefs = [];
  let fallbackTimezoneId = null;
  let fallbackUtcOffsetMinutes = 0;

  devicesSnap.forEach((doc) => {
    const token = doc.get("token");
    if (typeof token === "string" && token.length >= 10) {
      tokens.push(token);
      tokenDocRefs.push(doc.ref);
    }
    if (!fallbackTimezoneId && typeof doc.get("timezoneId") === "string") {
      fallbackTimezoneId = doc.get("timezoneId");
    }
    if (typeof doc.get("utcOffsetMinutes") === "number") {
      fallbackUtcOffsetMinutes = doc.get("utcOffsetMinutes");
    }
  });

  return { prefs, tokens, tokenDocRefs, fallbackTimezoneId, fallbackUtcOffsetMinutes };
}

async function sendMulticastAndPruneTokens({
  tokens,
  tokenDocRefs,
  title,
  body,
  data,
  channelId,
  tag,
  clickAction,
  prefs,
}) {
  if (!tokens || tokens.length === 0) {
    return { successCount: 0, failureCount: 0 };
  }

  const soundEnabled = prefs?.soundEnabled !== false;
  const vibrationEnabled = prefs?.vibrationEnabled !== false;

  const androidNotification = {
    channelId,
    tag,
    clickAction,
    defaultSound: soundEnabled,
    defaultVibrateTimings: vibrationEnabled,
  };

  const response = await admin.messaging().sendEachForMulticast({
    tokens,
    notification: { title, body },
    data,
    android: {
      priority: "high",
      collapseKey: tag,
      notification: androidNotification,
    },
  });

  const cleanup = [];
  response.responses.forEach((res, idx) => {
    if (!res.success && res.error) {
      const code = res.error.code;
      if (
        code === "messaging/registration-token-not-registered" ||
        code === "messaging/invalid-registration-token"
      ) {
        cleanup.push(tokenDocRefs[idx].delete());
      }
    }
  });
  if (cleanup.length > 0) {
    await Promise.allSettled(cleanup);
  }

  return {
    successCount: response.successCount,
    failureCount: response.failureCount,
  };
}

async function hasRecentNotificationDoc(matchFields, windowMs = 15_000) {
  try {
    let query = db.collection("notifications");
    for (const [k, v] of Object.entries(matchFields)) {
      if (v !== undefined && v !== null) {
        query = query.where(k, "==", v);
      }
    }
    const snap = await query.limit(5).get();
    const cutoff = Date.now() - windowMs;
    for (const doc of snap.docs) {
      const createdAt = doc.get("createdAt");
      const tsMillis = createdAt && typeof createdAt.toMillis === "function" ? createdAt.toMillis() : 0;
      if (tsMillis >= cutoff) {
        return true;
      }
    }
  } catch (err) {
    console.warn("hasRecentNotificationDoc check skipped:", err.message);
  }
  return false;
}

// =============================================================================
// 1. Scheduled Function (every 1 minute): Dispatch Due Reminders via FCM
//    Uses indexed collectionGroup("reminders") query on (status ASC, remindAt ASC).
// =============================================================================

exports.dispatchDueReminders = onSchedule(
  {
    schedule: "every 1 minutes",
    region: REGION,
    timeZone: "Etc/UTC",
    retryCount: 0,
  },
  async () => {
    const nowDate = new Date();
    const nowTs = Timestamp.fromDate(nowDate);

    const dueSnap = await db
      .collectionGroup("reminders")
      .where("status", "==", "active")
      .where("remindAt", "<=", nowTs)
      .orderBy("remindAt", "asc")
      .limit(200)
      .get();

    if (dueSnap.empty) return;

    await Promise.allSettled(
      dueSnap.docs.map(async (remDoc) => {
        const data = remDoc.data();
        if (!data) return;

        // Verify parent item is still active (if completed or deleted, mark reminder done)
        const itemRef = remDoc.ref.parent.parent;
        if (itemRef) {
          const itemSnap = await itemRef.get();
          if (!itemSnap.exists || itemSnap.get("isDone") === true) {
            await remDoc.ref.update({
              status: "done",
              updatedAt: FieldValue.serverTimestamp(),
            });
            return;
          }
        }

        const notifyUids = Array.isArray(data.notifyUids)
          ? data.notifyUids.filter((u) => typeof u === "string" && u.length > 0)
          : [];
        if (notifyUids.length === 0) {
          await remDoc.ref.update({
            status: "fired",
            lastFiredAt: FieldValue.serverTimestamp(),
            updatedAt: FieldValue.serverTimestamp(),
          });
          return;
        }

        const alreadyDelivered = new Set(
          Array.isArray(data.deliveredToUids) ? data.deliveredToUids : []
        );
        const tag = reminderNotificationTag(remDoc.id);
        const remindAtDate =
          data.remindAt && typeof data.remindAt.toDate === "function"
            ? data.remindAt.toDate()
            : nowDate;
        const occurrenceKey = `${remDoc.id}_${Math.floor(remindAtDate.getTime() / 60_000)}`;

        let hasDeferredRecipients = false;
        const newlyDeliveredUids = [];

        for (const recipientUid of notifyUids) {
          if (alreadyDelivered.has(recipientUid)) continue;

          const {
            prefs,
            tokens,
            tokenDocRefs,
            fallbackTimezoneId,
            fallbackUtcOffsetMinutes,
          } = await loadRecipientContext(recipientUid);

          if (
            shouldDeferForQuietHours(
              prefs,
              data.channel || "normal",
              nowDate,
              fallbackTimezoneId,
              fallbackUtcOffsetMinutes
            )
          ) {
            hasDeferredRecipients = true;
            continue;
          }

          const hideContent = prefs?.hideNotificationContent === true;
          const { title, body, channelId } = buildReminderPushContent(data, { hideContent });

          if (tokens.length > 0) {
            const result = await sendMulticastAndPruneTokens({
              tokens,
              tokenDocRefs,
              title,
              body,
              channelId,
              tag,
              clickAction: "OPEN_ITEM",
              prefs,
              data: {
                type: "reminder_due",
                reminderId: String(remDoc.id),
                listId: String(data.listId || ""),
                itemId: String(data.itemId || ""),
                itemTitle: hideContent ? "" : String(data.itemTitle || ""),
                listTitle: hideContent ? "" : String(data.listTitle || ""),
                listIcon: hideContent ? "" : String(data.listIcon || "📝"),
                message: hideContent ? "" : String(data.message || ""),
                hiddenContent: hideContent ? "true" : "false",
                channel: String(data.channel || "normal"),
                channelId,
                remindAtMillis: String(remindAtDate.getTime()),
                snoozeMinutes: String(data.snoozeMinutes || 10),
                occurrenceKey,
                tag,
              },
            });
            if (result.successCount > 0) {
              newlyDeliveredUids.push(recipientUid);
              alreadyDelivered.add(recipientUid);
            }
          } else {
            // Recipient has no registered FCM token right now; mark processed so we don't spin every minute
            alreadyDelivered.add(recipientUid);
          }
        }

        const updates = {
          updatedAt: FieldValue.serverTimestamp(),
        };

        if (newlyDeliveredUids.length > 0) {
          updates.deliveredToUids = FieldValue.arrayUnion(...newlyDeliveredUids);
          for (const uid of newlyDeliveredUids) {
            updates[`deliveredAtByUid.${uid}`] = FieldValue.serverTimestamp();
          }
        }

        const allHandled = !hasDeferredRecipients && notifyUids.every((u) => alreadyDelivered.has(u));

        if (allHandled) {
          const repeatMode = String(data.repeat || "none").toLowerCase();
          const repeatUntilDate =
            data.repeatUntil && typeof data.repeatUntil.toDate === "function"
              ? data.repeatUntil.toDate()
              : null;

          const nextDate =
            repeatMode !== "none"
              ? advanceRepeatPast(
                  remindAtDate,
                  nowDate,
                  repeatMode,
                  data.customIntervalDays,
                  repeatUntilDate
                )
              : null;

          updates.lastFiredAt = FieldValue.serverTimestamp();
          if (nextDate) {
            updates.remindAt = Timestamp.fromDate(nextDate);
            updates.status = "active";
            // Reset per-occurrence delivery/seen tracking for the upcoming recurrence
            updates.deliveredToUids = [];
            updates.seenByUids = [];
          } else {
            updates.status = "fired";
          }
        }

        if (Object.keys(updates).length > 1 || allHandled) {
          await remDoc.ref.update(updates);
        }
      })
    );
  }
);

// =============================================================================
// 2. Notification Queue Dispatcher: /notifications/{notificationId}
//    Handles activity alerts, approval requests, decisions, invitations, removals.
// =============================================================================

exports.dispatchCollaboratorNotification = onDocumentCreated(
  {
    document: "notifications/{notificationId}",
    database: DATABASE_ID,
    region: REGION,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const data = snap.data();
    if (!data) return;

    let recipientUid = data.recipientUid || null;
    if (!recipientUid && data.recipientEmail) {
      try {
        const userRecord = await admin.auth().getUserByEmail(data.recipientEmail);
        recipientUid = userRecord.uid;
      } catch (_err) {
        console.info("Recipient has not registered an account yet:", data.recipientEmail);
        return;
      }
    }
    if (!recipientUid) return;

    const {
      prefs,
      tokens,
      tokenDocRefs,
      fallbackTimezoneId,
      fallbackUtcOffsetMinutes,
    } = await loadRecipientContext(recipientUid);
    if (tokens.length === 0) return;

    const hideContent = prefs?.hideNotificationContent === true;
    const { title, body, channelId } = buildNotificationDocText(data, { hideContent });

    // Respect recipient's quiet hours for non-urgent activity alerts
    if (
      channelId === "just_us_activity" &&
      shouldDeferForQuietHours(
        prefs,
        "normal",
        new Date(),
        fallbackTimezoneId,
        fallbackUtcOffsetMinutes
      )
    ) {
      return;
    }

    const tag = `justus_notif_${event.params.notificationId}`;
    const clickAction = channelId === "just_us_approvals" ? "OPEN_REQUESTS" : "OPEN_ITEM";

    await sendMulticastAndPruneTokens({
      tokens,
      tokenDocRefs,
      title,
      body,
      channelId,
      tag,
      clickAction,
      prefs,
      data: {
        type: String(data.type || ""),
        channelId,
        listId: String(data.listId || ""),
        listTitle: hideContent ? "" : String(data.listTitle || ""),
        itemId: String(data.itemId || ""),
        itemTitle: hideContent ? "" : String(data.itemTitle || ""),
        hiddenContent: hideContent ? "true" : "false",
        approvalId: String(data.approvalId || ""),
        notificationId: String(event.params.notificationId || ""),
        tag,
      },
    });
  }
);

// =============================================================================
// 3. Direct Firestore Trigger: Item Activity (item added/edited/completed/reassigned)
//    Guarantees partner notification even when changes happen offline or from
//    a background notification "Done" action (deduplicated against /notifications).
// =============================================================================

exports.onItemActivityWrite = onDocumentWritten(
  {
    document: "lists/{listId}/items/{itemId}",
    database: DATABASE_ID,
    region: REGION,
  },
  async (event) => {
    const before = event.data?.before?.exists ? event.data.before.data() : null;
    const after = event.data?.after?.exists ? event.data.after.data() : null;
    if (!after) return; // Ignore deletions

    const { listId, itemId } = event.params;
    const listSnap = await db.collection("lists").doc(listId).get();
    if (!listSnap.exists) return;
    const list = listSnap.data();
    if (!list || list.isPrivate === true) return;

    const listRecipients = list.notifyOnActivity === true && Array.isArray(list.activityNotifyUids)
      ? list.activityNotifyUids
      : [];
    const itemRecipients = after.notifyOnActivity === true && Array.isArray(after.activityNotifyUids)
      ? after.activityNotifyUids
      : [];
    const memberSet = new Set(Array.isArray(list.memberUids) ? list.memberUids : []);

    let eventType = null;
    let actorUid = null;

    if (!before) {
      eventType = "item_added";
      actorUid = after.createdByUid || null;
    } else if (before.isDone === false && after.isDone === true) {
      eventType = "item_completed";
      actorUid = after.doneByUid || null;
    } else {
      const prevAssigned = JSON.stringify([...(before.assignedToUids || [])].sort());
      const nextAssigned = JSON.stringify([...(after.assignedToUids || [])].sort());
      if (prevAssigned !== nextAssigned) {
        eventType = "item_reassigned";
      } else if (
        before.title !== after.title ||
        before.notes !== after.notes ||
        before.priority !== after.priority ||
        (before.dueDate?.toMillis?.() || 0) !== (after.dueDate?.toMillis?.() || 0)
      ) {
        eventType = "item_edited";
      }
    }

    if (!eventType) return;

    const recipients = [...new Set([...listRecipients, ...itemRecipients])].filter(
      (uid) => typeof uid === "string" && uid.length > 0 && uid !== actorUid && memberSet.has(uid)
    );
    if (recipients.length === 0) return;

    // Skip if client already queued a /notifications doc for this exact item & event
    const alreadyQueued = await hasRecentNotificationDoc({
      listId,
      itemId,
      type: eventType,
    });
    if (alreadyQueued) return;

    let actorName = "Your partner";
    if (actorUid) {
      const actorSnap = await db.collection("users").doc(actorUid).get();
      if (actorSnap.exists) {
        actorName = actorSnap.get("firstName") || actorSnap.get("displayName") || actorName;
      }
    }

    const textPayload = buildNotificationDocText({
      type: eventType,
      actorName,
      listTitle: list.title,
      itemTitle: after.title,
    });

    await Promise.allSettled(
      recipients.map(async (recipientUid) => {
        const {
          prefs,
          tokens,
          tokenDocRefs,
          fallbackTimezoneId,
          fallbackUtcOffsetMinutes,
        } = await loadRecipientContext(recipientUid);
        if (tokens.length === 0) return;
        if (
          shouldDeferForQuietHours(
            prefs,
            "normal",
            new Date(),
            fallbackTimezoneId,
            fallbackUtcOffsetMinutes
          )
        ) {
          return;
        }
        const tag = `justus_activity_${listId}_${itemId}_${eventType}`;
        await sendMulticastAndPruneTokens({
          tokens,
          tokenDocRefs,
          title: textPayload.title,
          body: textPayload.body,
          channelId: textPayload.channelId,
          tag,
          clickAction: "OPEN_ITEM",
          prefs,
          data: {
            type: eventType,
            channelId: textPayload.channelId,
            listId: String(listId),
            listTitle: String(list.title || ""),
            itemId: String(itemId),
            itemTitle: String(after.title || ""),
            tag,
          },
        });
      })
    );
  }
);

// =============================================================================
// 4. Direct Firestore Trigger: Approval Requests, Decisions & Invitations
//    Guarantees server-side push delivery for /approvals/{approvalId} changes
//    (deduplicated against client-created /notifications docs).
// =============================================================================

exports.onApprovalStateWrite = onDocumentWritten(
  {
    document: "approvals/{approvalId}",
    database: DATABASE_ID,
    region: REGION,
  },
  async (event) => {
    const before = event.data?.before?.exists ? event.data.before.data() : null;
    const after = event.data?.after?.exists ? event.data.after.data() : null;
    if (!after) return;

    const approvalId = event.params.approvalId;
    const prevStatus = before ? before.status : null;
    const nextStatus = after.status;
    if (prevStatus === nextStatus) return;

    const targets = [];

    if (!before && nextStatus === "pending") {
      const otherPartnerUid = (after.partnerUids || []).find((u) => u !== after.requestedByUid);
      if (otherPartnerUid) {
        targets.push({
          type: "approval_requested",
          recipientUid: otherPartnerUid,
          actorName: after.requestedByName || "Your partner",
        });
      }
    } else if (prevStatus === "pending" && nextStatus === "approved") {
      if (after.requestedByUid) {
        targets.push({
          type: "approval_approved",
          recipientUid: after.requestedByUid,
          actorName: after.approvedByName || "Your partner",
        });
      }
      if (after.targetEmail) {
        targets.push({
          type: "collaborator_invited",
          recipientEmail: after.targetEmail,
          actorName: after.approvedByName || after.requestedByName || "A partner",
        });
      }
    } else if (prevStatus === "pending" && nextStatus === "rejected") {
      if (after.requestedByUid) {
        targets.push({
          type: "approval_rejected",
          recipientUid: after.requestedByUid,
          actorName: after.approvedByName || "Your partner",
        });
      }
    }

    await Promise.allSettled(
      targets.map(async (target) => {
        const alreadyQueued = await hasRecentNotificationDoc({
          approvalId,
          type: target.type,
        });
        if (alreadyQueued) return;

        let recipientUid = target.recipientUid || null;
        if (!recipientUid && target.recipientEmail) {
          try {
            const userRecord = await admin.auth().getUserByEmail(target.recipientEmail);
            recipientUid = userRecord.uid;
          } catch (_err) {
            return;
          }
        }
        if (!recipientUid) return;

        const { prefs, tokens, tokenDocRefs } = await loadRecipientContext(recipientUid);
        if (tokens.length === 0) return;

        const textPayload = buildNotificationDocText({
          type: target.type,
          actorName: target.actorName,
          listTitle: after.listTitle,
          targetEmail: after.targetEmail,
        });
        const tag = `justus_approval_${approvalId}_${target.type}`;

        await sendMulticastAndPruneTokens({
          tokens,
          tokenDocRefs,
          title: textPayload.title,
          body: textPayload.body,
          channelId: textPayload.channelId,
          tag,
          clickAction: "OPEN_REQUESTS",
          prefs,
          data: {
            type: target.type,
            channelId: textPayload.channelId,
            listId: String(after.listId || ""),
            listTitle: String(after.listTitle || ""),
            approvalId: String(approvalId),
            tag,
          },
        });
      })
    );
  }
);
