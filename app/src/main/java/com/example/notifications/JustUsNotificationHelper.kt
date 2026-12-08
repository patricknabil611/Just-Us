package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.AppNotification
import com.example.data.model.MemberRole
import com.example.data.model.NotificationType
import com.example.data.model.ReminderChannel
import com.example.data.model.UserNotificationPrefs

/**
 * Manages the 4 Just Us Android notification channels and posts localized notifications
 * for Reminders, Urgent reminders, List/Item Activity, and Collaborator Approvals.
 */
object JustUsNotificationHelper {

    const val CHANNEL_REMINDERS = "just_us_reminders"
    const val CHANNEL_URGENT_REMINDERS = "just_us_urgent_reminders"
    const val CHANNEL_ACTIVITY = "just_us_activity"
    const val CHANNEL_APPROVALS = "just_us_approvals"
    const val CHANNEL_UPDATES = "just_us_updates"

    /** Alias kept for compatibility with earlier Phase 4 references. */
    const val CHANNEL_COLLABORATORS = CHANNEL_APPROVALS

    const val EXTRA_OPEN_REQUESTS = "open_requests"
    const val EXTRA_OPEN_UPDATES = "open_updates"
    const val EXTRA_DEEP_LINK_LIST_ID = "deep_link_list_id"
    const val EXTRA_DEEP_LINK_ITEM_ID = "deep_link_item_id"
    const val EXTRA_DEEP_LINK_REMINDER_ID = "deep_link_reminder_id"

    /**
     * Matches FCM `android.notification.tag` (`justus_rem_<id>`) and FCM's internal ID (`0`)
     * so a local alarm and a server FCM push for the same reminder collapse into a single
     * notification slot with zero duplicates.
     */
    const val STABLE_TAG_NOTIFICATION_ID = 0

    fun reminderNotificationTag(reminderId: String): String = "justus_rem_$reminderId"

    fun cancelReminderNotification(context: Context, reminderId: String) {
        val nm = NotificationManagerCompat.from(context.applicationContext)
        nm.cancel(reminderNotificationTag(reminderId), STABLE_TAG_NOTIFICATION_ID)
        nm.cancel(("justus_rem_" + reminderId).hashCode())
    }

    fun ensureChannel(context: Context) {
        ensureAllChannels(context)
    }

    fun ensureAllChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        if (manager.getNotificationChannel(CHANNEL_REMINDERS) == null) {
            val remindersChannel = NotificationChannel(
                CHANNEL_REMINDERS,
                context.getString(R.string.notif_channel_reminders_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notif_channel_reminders_desc)
                enableVibration(true)
            }
            manager.createNotificationChannel(remindersChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_URGENT_REMINDERS) == null) {
            val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val urgentChannel = NotificationChannel(
                CHANNEL_URGENT_REMINDERS,
                context.getString(R.string.notif_channel_urgent_reminders_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notif_channel_urgent_reminders_desc)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 400L, 200L, 400L, 200L, 600L)
                setSound(alarmSound, audioAttrs)
                setBypassDnd(true)
            }
            manager.createNotificationChannel(urgentChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_ACTIVITY) == null) {
            val activityChannel = NotificationChannel(
                CHANNEL_ACTIVITY,
                context.getString(R.string.notif_channel_activity_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_activity_desc)
                enableVibration(true)
            }
            manager.createNotificationChannel(activityChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_APPROVALS) == null) {
            val approvalsChannel = NotificationChannel(
                CHANNEL_APPROVALS,
                context.getString(R.string.notif_channel_approvals_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_approvals_desc)
                enableVibration(true)
            }
            manager.createNotificationChannel(approvalsChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_UPDATES) == null) {
            val updatesChannel = NotificationChannel(
                CHANNEL_UPDATES,
                context.getString(R.string.notif_channel_updates_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_updates_desc)
                enableVibration(true)
            }
            manager.createNotificationChannel(updatesChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun buildItemDeepLinkUri(listId: String, itemId: String): Uri {
        return Uri.parse("justus://list/${Uri.encode(listId)}/item/${Uri.encode(itemId)}")
    }

    fun buildItemDeepLinkPendingIntent(
        context: Context,
        listId: String,
        itemId: String,
        requestCode: Int,
        reminderId: String? = null,
    ): PendingIntent {
        val launchIntent = Intent(
            Intent.ACTION_VIEW,
            buildItemDeepLinkUri(listId, itemId),
            context,
            MainActivity::class.java,
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_DEEP_LINK_LIST_ID, listId)
            putExtra(EXTRA_DEEP_LINK_ITEM_ID, itemId)
            if (!reminderId.isNullOrBlank()) {
                putExtra(EXTRA_DEEP_LINK_REMINDER_ID, reminderId)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun postReminderNotification(
        context: Context,
        reminder: ScheduledLocalReminder,
        prefs: UserNotificationPrefs = LocalReminderStore.getUserPrefs(context),
    ) {
        ensureAllChannels(context)
        if (!hasNotificationPermission(context)) return

        val isUrgent = reminder.resolvedChannel() == ReminderChannel.URGENT
        val channelId = if (isUrgent) CHANNEL_URGENT_REMINDERS else CHANNEL_REMINDERS
        val notifId = reminder.notificationId()

        val hideContent = prefs.hideNotificationContent || LocalReminderStore.isHideNotificationContentSync(context)
        val listLabel = buildString {
            if (reminder.listIcon.isNotBlank()) {
                append(reminder.listIcon)
                append(" ")
            }
            append(reminder.listTitle.ifBlank { context.getString(R.string.app_name) })
        }
        val title = if (hideContent) {
            context.getString(R.string.app_name)
        } else if (isUrgent) {
            context.getString(R.string.notif_reminder_urgent_prefix, reminder.itemTitle.ifBlank { listLabel })
        } else {
            reminder.itemTitle.ifBlank { listLabel }
        }
        val body = if (hideContent) {
            context.getString(R.string.notif_hidden_reminder_body)
        } else {
            reminder.message.trim().ifEmpty {
                context.getString(R.string.notif_reminder_default_body, listLabel)
            }
        }

        val contentIntent = buildItemDeepLinkPendingIntent(
            context = context,
            listId = reminder.listId,
            itemId = reminder.itemId,
            requestCode = notifId,
            reminderId = reminder.reminderId,
        )

        val doneIntent = buildActionPendingIntent(
            context = context,
            action = ReminderActionReceiver.ACTION_MARK_DONE,
            reminder = reminder,
            requestCode = ("done_" + reminder.reminderId).hashCode(),
        )
        val snooze10Intent = buildActionPendingIntent(
            context = context,
            action = ReminderActionReceiver.ACTION_SNOOZE_10M,
            reminder = reminder,
            requestCode = ("snooze10_" + reminder.reminderId).hashCode(),
        )
        val snooze1hIntent = buildActionPendingIntent(
            context = context,
            action = ReminderActionReceiver.ACTION_SNOOZE_1H,
            reminder = reminder,
            requestCode = ("snooze60_" + reminder.reminderId).hashCode(),
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .apply {
                if (!hideContent) {
                    setSubText(listLabel)
                    setStyle(NotificationCompat.BigTextStyle().bigText(body))
                }
            }
            .setVisibility(
                if (hideContent) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC,
            )
            .setCategory(if (isUrgent) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (isUrgent) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .addAction(0, context.getString(R.string.notif_action_done), doneIntent)
            .addAction(0, context.getString(R.string.notif_action_snooze_10m), snooze10Intent)
            .addAction(0, context.getString(R.string.notif_action_snooze_1h), snooze1hIntent)

        if (!prefs.soundEnabled && !prefs.vibrationEnabled) {
            builder.setSilent(true)
        } else {
            if (!prefs.soundEnabled) {
                builder.setSound(null)
            }
            if (!prefs.vibrationEnabled) {
                builder.setVibrate(longArrayOf(0L))
            }
        }

        val stableTag = reminderNotificationTag(reminder.reminderId)
        runCatching {
            NotificationManagerCompat.from(context).notify(
                stableTag,
                STABLE_TAG_NOTIFICATION_ID,
                builder.build(),
            )
        }
    }

    private fun buildActionPendingIntent(
        context: Context,
        action: String,
        reminder: ScheduledLocalReminder,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderActionReceiver.EXTRA_REMINDER_ID, reminder.reminderId)
            putExtra(ReminderActionReceiver.EXTRA_LIST_ID, reminder.listId)
            putExtra(ReminderActionReceiver.EXTRA_ITEM_ID, reminder.itemId)
            putExtra(ReminderActionReceiver.EXTRA_NOTIFICATION_ID, reminder.notificationId())
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun formatTitleAndBody(context: Context, notification: AppNotification): Pair<String, String> {
        val actor = notification.actorName.ifBlank { context.getString(R.string.list_people_role_partner) }
        val target = notification.targetEmail.orEmpty().ifBlank { context.getString(R.string.list_people_role_collaborator) }
        val listTitle = notification.listTitle.ifBlank { context.getString(R.string.app_name) }
        val itemTitle = notification.itemTitle.orEmpty().ifBlank { listTitle }

        return when (notification.resolvedType()) {
            NotificationType.APPROVAL_REQUESTED -> {
                context.getString(R.string.notif_approval_requested_title) to
                    context.getString(R.string.notif_approval_requested_body, actor, target, listTitle)
            }
            NotificationType.APPROVAL_APPROVED -> {
                context.getString(R.string.notif_approval_approved_title) to
                    context.getString(R.string.notif_approval_approved_body, actor, target, listTitle)
            }
            NotificationType.APPROVAL_REJECTED -> {
                context.getString(R.string.notif_approval_rejected_title) to
                    context.getString(R.string.notif_approval_rejected_body, actor, target, listTitle)
            }
            NotificationType.COLLABORATOR_INVITED -> {
                context.getString(R.string.notif_collaborator_invited_title) to
                    context.getString(R.string.notif_collaborator_invited_body, actor, listTitle)
            }
            NotificationType.MEMBER_REMOVED -> {
                context.getString(R.string.notif_member_removed_title) to
                    context.getString(R.string.notif_member_removed_body, actor, listTitle)
            }
            NotificationType.MEMBER_ROLE_CHANGED -> {
                val roleLabel = context.getString(MemberRole.fromWire(notification.memberRole).labelRes)
                context.getString(R.string.notif_member_role_changed_title) to
                    context.getString(R.string.notif_member_role_changed_body, actor, listTitle, roleLabel)
            }
            NotificationType.SOLO_MEMBER_ADDED -> {
                val roleLabel = context.getString(MemberRole.fromWire(notification.memberRole).labelRes)
                context.getString(R.string.notif_solo_member_added_title) to
                    context.getString(R.string.notif_solo_member_added_body, actor, listTitle, roleLabel)
            }
            NotificationType.SOLO_ACCESS_REQUESTED -> {
                context.getString(R.string.notif_solo_access_requested_title) to
                    context.getString(R.string.notif_solo_access_requested_body, actor, target, listTitle)
            }
            NotificationType.PARTNER_SWITCHED_SOLO -> {
                context.getString(R.string.notif_partner_switched_solo_title) to
                    context.getString(R.string.notif_partner_switched_solo_body, actor)
            }
            NotificationType.ITEM_ADDED -> {
                context.getString(R.string.notif_item_added_title, listTitle) to
                    context.getString(R.string.notif_item_added_body, actor, itemTitle)
            }
            NotificationType.ITEM_EDITED -> {
                context.getString(R.string.notif_item_edited_title, listTitle) to
                    context.getString(R.string.notif_item_edited_body, actor, itemTitle)
            }
            NotificationType.ITEM_COMPLETED -> {
                context.getString(R.string.notif_item_completed_title, listTitle) to
                    context.getString(R.string.notif_item_completed_body, actor, itemTitle)
            }
            NotificationType.ITEM_REASSIGNED -> {
                context.getString(R.string.notif_item_reassigned_title, listTitle) to
                    context.getString(R.string.notif_item_reassigned_body, actor, itemTitle)
            }
        }
    }

    fun postCollaboratorNotification(context: Context, notification: AppNotification) {
        val (title, body) = formatTitleAndBody(context, notification)
        val isActivity = notification.resolvedType().isActivityType()
        val channelId = if (isActivity) CHANNEL_ACTIVITY else CHANNEL_APPROVALS
        postRawNotification(
            context = context,
            notificationId = notification.id.hashCode(),
            title = title,
            body = body,
            channelId = channelId,
            listId = if (isActivity) notification.listId else null,
            itemId = if (isActivity) notification.itemId else null,
            openRequests = !isActivity,
        )
    }

    fun postRawNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        channelId: String = CHANNEL_APPROVALS,
        listId: String? = null,
        itemId: String? = null,
        openRequests: Boolean = channelId == CHANNEL_APPROVALS,
    ) {
        ensureAllChannels(context)
        if (!hasNotificationPermission(context)) return

        val prefs = LocalReminderStore.getUserPrefs(context)
        if (channelId == CHANNEL_ACTIVITY && prefs.isInQuietHours()) {
            // Respect user's quiet hours for non-urgent activity alerts
            return
        }

        val pendingIntent = if (!listId.isNullOrBlank() && !itemId.isNullOrBlank()) {
            buildItemDeepLinkPendingIntent(
                context = context,
                listId = listId,
                itemId = itemId,
                requestCode = notificationId,
            )
        } else {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (openRequests) {
                    putExtra(EXTRA_OPEN_REQUESTS, true)
                }
            }
            PendingIntent.getActivity(
                context,
                notificationId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val hideContent = prefs.hideNotificationContent || LocalReminderStore.isHideNotificationContentSync(context)
        val isReminderChannel = channelId == CHANNEL_REMINDERS || channelId == CHANNEL_URGENT_REMINDERS
        val resolvedTitle = if (hideContent) context.getString(R.string.app_name) else title
        val resolvedBody = if (hideContent) {
            context.getString(
                if (isReminderChannel) R.string.notif_hidden_reminder_body else R.string.notif_hidden_update_body,
            )
        } else {
            body
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(resolvedTitle)
            .setContentText(resolvedBody)
            .apply {
                if (!hideContent) {
                    setStyle(NotificationCompat.BigTextStyle().bigText(resolvedBody))
                }
            }
            .setVisibility(
                if (hideContent) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC,
            )
            .setPriority(
                if (isReminderChannel) {
                    NotificationCompat.PRIORITY_HIGH
                } else {
                    NotificationCompat.PRIORITY_DEFAULT
                },
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (!prefs.soundEnabled && !prefs.vibrationEnabled) {
            builder.setSilent(true)
        } else {
            if (!prefs.soundEnabled) builder.setSound(null)
            if (!prefs.vibrationEnabled) builder.setVibrate(longArrayOf(0L))
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    /**
     * Sends an immediate test notification on the reminders channel using the user's active
     * sound, vibration, and "Hide notification content" settings (bypasses quiet hours because
     * the user explicitly requested a test).
     */
    fun postTestNotification(
        context: Context,
        prefs: UserNotificationPrefs = LocalReminderStore.getUserPrefs(context),
    ): Boolean {
        ensureAllChannels(context)
        if (!hasNotificationPermission(context)) return false

        val hideContent = prefs.hideNotificationContent || LocalReminderStore.isHideNotificationContentSync(context)
        val title = if (hideContent) {
            context.getString(R.string.app_name)
        } else {
            context.getString(R.string.notif_test_title)
        }
        val body = if (hideContent) {
            context.getString(R.string.notif_hidden_reminder_body)
        } else {
            context.getString(R.string.notif_test_body)
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            TEST_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .apply {
                if (!hideContent) {
                    setStyle(NotificationCompat.BigTextStyle().bigText(body))
                }
            }
            .setVisibility(
                if (hideContent) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC,
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (!prefs.soundEnabled && !prefs.vibrationEnabled) {
            builder.setSilent(true)
        } else {
            if (!prefs.soundEnabled) builder.setSound(null)
            if (!prefs.vibrationEnabled) builder.setVibrate(longArrayOf(0L))
        }

        return runCatching {
            NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, builder.build())
            true
        }.getOrDefault(false)
    }

    /**
     * Posts a local notification when the daily WorkManager background check detects a newer
     * Just Us release on GitHub. Tapping opens Settings > Updates directly.
     */
    fun postAppUpdateNotification(
        context: Context,
        versionLabel: String,
        releaseSummary: String? = null,
    ): Boolean {
        ensureAllChannels(context)
        if (!hasNotificationPermission(context)) return false

        val prefs = LocalReminderStore.getUserPrefs(context)
        val hideContent = prefs.hideNotificationContent || LocalReminderStore.isHideNotificationContentSync(context)
        val title = context.getString(R.string.notif_update_available_title, versionLabel)
        val body = if (hideContent || releaseSummary.isNullOrBlank()) {
            context.getString(R.string.notif_update_available_body, versionLabel)
        } else {
            releaseSummary.take(180)
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = "OPEN_UPDATES"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_UPDATES, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            UPDATE_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        return runCatching {
            NotificationManagerCompat.from(context).notify(UPDATE_NOTIFICATION_ID, builder.build())
            true
        }.getOrDefault(false)
    }

    private const val TEST_NOTIFICATION_ID = 90_901
    private const val UPDATE_NOTIFICATION_ID = 90_902
}
