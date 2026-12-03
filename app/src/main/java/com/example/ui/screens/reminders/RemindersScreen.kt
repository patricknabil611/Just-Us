package com.example.ui.screens.reminders

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.ui.JustUsEmptyState
import com.example.data.model.ItemReminder
import com.example.data.model.ListMemberOption
import com.example.data.model.ReminderChannel
import com.example.data.model.ReminderRepeat
import com.example.data.model.ReminderStatus
import com.example.data.model.SharedList
import com.example.data.model.resolveReminderDeliveryReceipt
import com.example.notifications.ReminderPermissionsHelper
import com.example.notifications.ReminderReliabilityStatus
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.ReminderReceiptBadge
import com.example.ui.components.formatReminderTimeOnly
import com.example.ui.session.SessionData
import com.example.ui.theme.LocalPartnerColors
import com.example.ui.theme.rememberHarmonizedListColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class ReminderDayBucket(
    val key: String,
    val label: String,
    val isOverdue: Boolean,
    val reminders: List<ItemReminder>,
)

/**
 * Full Phase 5 Reminders tab:
 * - Upcoming reminders across all lists grouped by day (Overdue, Today, Tomorrow, formatted dates)
 * - Filterable by person with colored avatar chips (All, Me, Partner, Extra members)
 * - Friendly in-app permission & battery optimization setup card with live ON_RESUME refresh
 * - Quick Done / Snooze buttons and tap-to-open-item deep linking
 * - Notification preferences sheet (sound, vibration, quiet hours, default snooze & offset)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    viewModel: RemindersViewModel,
    sessionData: SessionData,
    visibleLists: List<SharedList>,
    onOpenItem: (listId: String, itemId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val allReminders by viewModel.allRemindersState.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    val notificationPrefs by viewModel.notificationPrefsState.collectAsStateWithLifecycle()

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val partnerPalette = LocalPartnerColors.current

    var reliabilityStatus by remember {
        mutableStateOf(ReminderPermissionsHelper.checkStatus(context))
    }

    // Automatically refresh permission / exact alarm / battery optimization state on ON_RESUME
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reliabilityStatus = ReminderPermissionsHelper.checkStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        reliabilityStatus = ReminderPermissionsHelper.checkStatus(context)
    }

    val snackbarEvent = actionState.snackbarEvent
    LaunchedEffect(snackbarEvent?.id) {
        if (snackbarEvent != null) {
            val text = if (snackbarEvent.formatArgInt != null) {
                context.getString(snackbarEvent.messageRes, snackbarEvent.formatArgInt)
            } else {
                context.getString(snackbarEvent.messageRes)
            }
            snackbarHostState.showSnackbar(text)
            viewModel.consumeSnackbar()
        }
    }

    // Build person options (Me, Partner, plus any extra collaborators from visible shared lists)
    val personOptions = remember(sessionData, visibleLists) {
        buildList {
            val me = sessionData.profile
            add(
                ListMemberOption(
                    uid = me.uid,
                    firstName = me.firstName.ifBlank { me.displayName.substringBefore(" ") },
                    displayName = me.displayName,
                    photoUrl = me.photoUrl,
                    colorId = me.resolvedColorId(),
                    isMe = true,
                    isPartner = false,
                ),
            )
            val partner = sessionData.couple?.otherPartner(me.uid)
            if (partner != null) {
                add(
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
            visibleLists.flatMap { it.resolvedExtraMembers() }
                .distinctBy { it.uid }
                .forEach { extra ->
                    if (none { it.uid == extra.uid }) {
                        add(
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
        }
    }
    val personByUid = remember(personOptions) { personOptions.associateBy { it.uid } }

    val filteredReminders = remember(allReminders, actionState.selectedPersonUid) {
        val filterUid = actionState.selectedPersonUid
        if (filterUid.isNullOrBlank()) {
            allReminders
        } else {
            allReminders.filter { filterUid in it.notifyUids }
        }
    }

    val overdueLabel = stringResource(R.string.reminders_group_overdue)
    val todayLabel = stringResource(R.string.reminders_group_today)
    val tomorrowLabel = stringResource(R.string.reminders_group_tomorrow)
    val recentlySentLabel = stringResource(R.string.reminders_group_recently_sent)

    val dayBuckets = remember(filteredReminders, overdueLabel, todayLabel, tomorrowLabel, recentlySentLabel) {
        groupRemindersByDay(
            reminders = filteredReminders,
            overdueLabel = overdueLabel,
            todayLabel = todayLabel,
            tomorrowLabel = tomorrowLabel,
            recentlySentLabel = recentlySentLabel,
        )
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .testTag("reminders_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.reminders_screen_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (scrollBehavior.state.collapsedFraction < 0.55f) {
                            Text(
                                text = if (filteredReminders.isEmpty()) {
                                    stringResource(R.string.reminders_screen_subtitle_empty)
                                } else {
                                    stringResource(R.string.reminders_screen_subtitle_count, filteredReminders.size)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = viewModel::openPrefsSheet,
                        modifier = Modifier.testTag("reminders_open_prefs_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.cd_open_notification_prefs),
                        )
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                scrollBehavior = scrollBehavior,
                modifier = Modifier.testTag("reminders_large_top_app_bar"),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Reliability & Permissions setup card (Notifications, Exact Alarms, Battery Exemption)
                item(key = "reliability_card") {
                    ReminderReliabilityCard(
                        status = reliabilityStatus,
                        onRequestNotifications = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                ReminderPermissionsHelper.openNotificationSettings(context)
                            }
                        },
                        onRequestExactAlarms = {
                            ReminderPermissionsHelper.openExactAlarmSettings(context)
                        },
                        onRequestBatteryExemption = {
                            ReminderPermissionsHelper.openBatteryOptimizationSettings(context)
                        },
                    )
                }

                // Person filter row (All, Me, Partner, Extra members)
                if (personOptions.size > 1) {
                    item(key = "person_filter_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .testTag("reminders_person_filter_row"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilterChip(
                                selected = actionState.selectedPersonUid == null,
                                onClick = { viewModel.setPersonFilter(null) },
                                label = { Text(stringResource(R.string.reminders_filter_all)) },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.testTag("reminders_filter_all"),
                            )
                            personOptions.forEach { person ->
                                val isSelected = actionState.selectedPersonUid == person.uid
                                val swatch = partnerPalette[person.colorId]
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.setPersonFilter(person.uid) },
                                    label = {
                                        Text(
                                            text = if (person.isMe) {
                                                stringResource(R.string.item_assignee_me)
                                            } else {
                                                person.firstName.ifBlank { person.displayName }
                                            },
                                        )
                                    },
                                    leadingIcon = {
                                        PartnerAvatar(
                                            name = person.firstName.ifBlank { person.displayName },
                                            photoUrl = person.photoUrl,
                                            colorId = person.colorId,
                                            size = 20.dp,
                                            borderWidth = 1.5.dp,
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = swatch.container,
                                        selectedLabelColor = swatch.onContainer,
                                    ),
                                    border = if (isSelected) {
                                        BorderStroke(1.dp, swatch.accent.copy(alpha = 0.6f))
                                    } else {
                                        FilterChipDefaults.filterChipBorder(enabled = true, selected = false)
                                    },
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier.testTag("reminders_filter_${person.uid}"),
                                )
                            }
                        }
                    }
                }

                if (dayBuckets.isEmpty()) {
                    item(key = "reminders_empty_state") {
                        val isFiltered = actionState.selectedPersonUid != null && allReminders.isNotEmpty()
                        JustUsEmptyState(
                            title = stringResource(
                                if (isFiltered) R.string.reminders_empty_filtered_title else R.string.reminders_empty_title,
                            ),
                            subtitle = stringResource(
                                if (isFiltered) R.string.reminders_empty_filtered_subtitle else R.string.reminders_empty_subtitle,
                            ),
                            icon = Icons.Outlined.NotificationsActive,
                            iconContentDescription = null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .testTag("reminders_empty_state"),
                        )
                    }
                } else {
                    dayBuckets.forEach { bucket ->
                        item(key = "header_${bucket.key}") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, start = 4.dp),
                            ) {
                                Text(
                                    text = bucket.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (bucket.isOverdue) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = if (bucket.isOverdue) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    },
                                ) {
                                    Text(
                                        text = bucket.reminders.size.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (bucket.isOverdue) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }

                        items(
                            items = bucket.reminders,
                            key = { "${bucket.key}_${it.id}" },
                        ) { reminder ->
                            UpcomingReminderCard(
                                reminder = reminder,
                                currentUserId = sessionData.profile.uid,
                                isOverdue = bucket.isOverdue,
                                personByUid = personByUid,
                                onOpenItem = { onOpenItem(reminder.listId, reminder.itemId) },
                                onComplete = { viewModel.completeReminder(reminder, alsoCompleteItem = true) },
                                onSnooze = { viewModel.snoozeReminder(reminder, reminder.snoozeMinutes) },
                            )
                        }
                    }
                }

                item(key = "reminders_bottom_pad") {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun ReminderReliabilityCard(
    status: ReminderReliabilityStatus,
    onRequestNotifications: () -> Unit,
    onRequestExactAlarms: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
) {
    if (status.allReady) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reminders_reliability_ready_pill"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.reminders_reliability_all_good),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        return
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reminders_reliability_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.reminders_reliability_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.reminders_reliability_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            ReliabilityCheckRow(
                icon = Icons.Outlined.NotificationsActive,
                title = stringResource(R.string.reminders_perm_notifications_title),
                description = stringResource(R.string.reminders_perm_notifications_desc),
                enabled = status.notificationsEnabled,
                actionLabel = stringResource(R.string.reminders_perm_action_allow),
                onAction = onRequestNotifications,
                testTag = "reminders_perm_notifications_btn",
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            ReliabilityCheckRow(
                icon = Icons.Outlined.Alarm,
                title = stringResource(R.string.reminders_perm_exact_alarm_title),
                description = stringResource(R.string.reminders_perm_exact_alarm_desc),
                enabled = status.exactAlarmsAllowed,
                actionLabel = stringResource(R.string.reminders_perm_action_open_settings),
                onAction = onRequestExactAlarms,
                testTag = "reminders_perm_exact_alarm_btn",
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            ReliabilityCheckRow(
                icon = Icons.Outlined.BatterySaver,
                title = stringResource(R.string.reminders_perm_battery_title),
                description = stringResource(R.string.reminders_perm_battery_desc),
                enabled = status.ignoringBatteryOptimizations,
                actionLabel = stringResource(R.string.reminders_perm_action_open_settings),
                onAction = onRequestBatteryExemption,
                testTag = "reminders_perm_battery_btn",
            )
        }
    }
}

@Composable
private fun ReliabilityCheckRow(
    icon: ImageVector,
    title: String,
    description: String,
    enabled: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        if (enabled) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.reminders_perm_status_enabled),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        } else {
            FilledTonalButton(
                onClick = onAction,
                shape = MaterialTheme.shapes.medium,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .height(40.dp)
                    .testTag(testTag),
            ) {
                Text(text = actionLabel)
            }
        }
    }
}

@Composable
private fun UpcomingReminderCard(
    reminder: ItemReminder,
    currentUserId: String,
    isOverdue: Boolean,
    personByUid: Map<String, ListMemberOption>,
    onOpenItem: () -> Unit,
    onComplete: () -> Unit,
    onSnooze: () -> Unit,
) {
    val listTokens = rememberHarmonizedListColors(reminder.listColorHex)
    val isUrgent = reminder.resolvedChannel() == ReminderChannel.URGENT
    val repeatMode = reminder.resolvedRepeat()
    val recipients = remember(reminder.notifyUids, personByUid) {
        reminder.notifyUids.mapNotNull { personByUid[it] }
    }
    val receipt = remember(reminder, currentUserId, personByUid) {
        resolveReminderDeliveryReceipt(reminder, currentUserId, personByUid)
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        border = if (isUrgent) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
        } else {
            null
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .clickable(onClick = onOpenItem)
            .testTag("upcoming_reminder_card_${reminder.id}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Harmonized list color accent bar
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .height(86.dp)
                    .background(if (isOverdue) MaterialTheme.colorScheme.error else listTokens.accent),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                // Time + Urgent + Repeat row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = formatReminderTimeOnly(reminder.remindAtMillis()),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isOverdue) MaterialTheme.colorScheme.error else listTokens.accent,
                    )
                    if (isUrgent) {
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.errorContainer,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PriorityHigh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = stringResource(R.string.reminders_urgent_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                    if (repeatMode != ReminderRepeat.NONE) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Repeat,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = if (repeatMode == ReminderRepeat.CUSTOM && reminder.customIntervalDays != null) {
                                    stringResource(
                                        R.string.reminder_repeat_custom_every_n_days,
                                        reminder.customIntervalDays,
                                    )
                                } else {
                                    stringResource(repeatMode.labelRes)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Item title
                Text(
                    text = reminder.itemTitle.ifBlank { reminder.listTitle },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                // Optional custom message
                if (reminder.message.isNotBlank()) {
                    Text(
                        text = reminder.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // List pill + recipient avatars
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = listTokens.container,
                    ) {
                        Text(
                            text = "${reminder.listIcon} ${reminder.listTitle}",
                            style = MaterialTheme.typography.labelSmall,
                            color = listTokens.onContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    if (recipients.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            recipients.forEach { member ->
                                PartnerAvatar(
                                    name = member.firstName.ifBlank { member.displayName },
                                    photoUrl = member.photoUrl,
                                    colorId = member.colorId,
                                    size = 20.dp,
                                    borderWidth = 1.5.dp,
                                )
                            }
                        }
                    }
                }

                if (receipt != null) {
                    ReminderReceiptBadge(receipt = receipt)
                }
            }

            // Quick inline Snooze & Done buttons
            Column(
                modifier = Modifier.padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                FilledTonalIconButton(
                    onClick = onComplete,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("reminder_complete_btn_${reminder.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = stringResource(R.string.cd_complete_reminder),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onSnooze,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("reminder_snooze_btn_${reminder.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Snooze,
                        contentDescription = stringResource(R.string.cd_snooze_reminder),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private fun groupRemindersByDay(
    reminders: List<ItemReminder>,
    overdueLabel: String,
    todayLabel: String,
    tomorrowLabel: String,
    recentlySentLabel: String,
): List<ReminderDayBucket> {
    if (reminders.isEmpty()) return emptyList()
    val now = System.currentTimeMillis()
    val todayCal = Calendar.getInstance()
    val tomorrowCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
    val dayKeyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val dayTitleFmt = SimpleDateFormat("EEEE, MMM d", Locale.getDefault())

    val overdue = mutableListOf<ItemReminder>()
    val recentlySent = mutableListOf<ItemReminder>()
    val byDay = linkedMapOf<String, Pair<String, MutableList<ItemReminder>>>()

    reminders.sortedBy { it.remindAtMillis() }.forEach { rem ->
        if (rem.resolvedStatus() == ReminderStatus.FIRED) {
            recentlySent.add(rem)
            return@forEach
        }
        val millis = rem.remindAtMillis()
        if (millis <= 0L) return@forEach
        if (millis < now - 60_000L) {
            overdue.add(rem)
        } else {
            val cal = Calendar.getInstance().apply { timeInMillis = millis }
            val dateKey = dayKeyFmt.format(Date(millis))
            val label = when {
                cal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
                    cal.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR) -> todayLabel
                cal.get(Calendar.YEAR) == tomorrowCal.get(Calendar.YEAR) &&
                    cal.get(Calendar.DAY_OF_YEAR) == tomorrowCal.get(Calendar.DAY_OF_YEAR) -> tomorrowLabel
                else -> dayTitleFmt.format(Date(millis))
            }
            byDay.getOrPut(dateKey) { label to mutableListOf() }.second.add(rem)
        }
    }

    return buildList {
        if (overdue.isNotEmpty()) {
            add(
                ReminderDayBucket(
                    key = "overdue",
                    label = overdueLabel,
                    isOverdue = true,
                    reminders = overdue,
                ),
            )
        }
        byDay.forEach { (key, pair) ->
            add(
                ReminderDayBucket(
                    key = key,
                    label = pair.first,
                    isOverdue = false,
                    reminders = pair.second,
                ),
            )
        }
        if (recentlySent.isNotEmpty()) {
            add(
                ReminderDayBucket(
                    key = "recently_sent",
                    label = recentlySentLabel,
                    isOverdue = false,
                    reminders = recentlySent.sortedByDescending {
                        it.lastFiredAt?.toDate()?.time ?: it.remindAtMillis()
                    },
                ),
            )
        }
    }
}
