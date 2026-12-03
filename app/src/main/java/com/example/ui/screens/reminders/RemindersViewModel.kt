package com.example.ui.screens.reminders

import android.content.Context
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.model.ItemReminder
import com.example.data.model.ListItem
import com.example.data.model.ReminderChannel
import com.example.data.model.ReminderRepeat
import com.example.data.model.ReminderStatus
import com.example.data.model.SharedList
import com.example.data.model.UserNotificationPrefs
import com.example.data.repository.RemindersRepository
import com.example.notifications.LocalReminderStore
import com.example.notifications.ReminderAlarmScheduler
import com.example.notifications.ScheduledLocalReminder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class ReminderSnackbarEvent(
    val id: Long = System.nanoTime(),
    @StringRes val messageRes: Int,
    val formatArgInt: Int? = null,
)

@Immutable
data class RemindersActionState(
    val selectedPersonUid: String? = null, // null == All
    val isPrefsSheetVisible: Boolean = false,
    val isSaving: Boolean = false,
    val snackbarEvent: ReminderSnackbarEvent? = null,
)

/**
 * Per-UID ViewModel that aggregates all item reminders across visible lists (zero custom Firestore
 * indexes required by tracking items with reminderCount > 0), keeps Android's exact local
 * [ReminderAlarmScheduler] synchronized offline, and manages /users/{uid}/prefs/notifications.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RemindersViewModel(
    private val appContext: Context,
    private val currentUserId: String,
    private val remindersRepository: RemindersRepository,
) : ViewModel() {

    private val listsFlow = MutableStateFlow<List<SharedList>>(emptyList())
    private val listItemsMapFlow = MutableStateFlow<Map<String, List<ListItem>>>(emptyMap())

    private val _actionState = MutableStateFlow(RemindersActionState())
    val actionState: StateFlow<RemindersActionState> = _actionState.asStateFlow()

    val notificationPrefsState: StateFlow<UserNotificationPrefs> = remindersRepository
        .observeNotificationPrefs(currentUserId)
        .onEach { prefs ->
            LocalReminderStore.saveUserPrefs(appContext, prefs)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = LocalReminderStore.getUserPrefs(appContext),
        )

    /**
     * All reminders across every item that has `reminderCount > 0`, enriched with live list/item
     * metadata so renames or color changes propagate immediately.
     */
    val allRemindersState: StateFlow<List<ItemReminder>> = listItemsMapFlow
        .map { itemsMap ->
            itemsMap.entries.flatMap { (listId, items) ->
                items.filter { it.id.isNotBlank() && it.reminderCount > 0 }
                    .map { item -> listId to item.id }
            }.sortedWith(compareBy({ it.first }, { it.second }))
        }
        .distinctUntilChanged()
        .flatMapLatest { itemKeys ->
            if (itemKeys.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(
                    itemKeys.map { (listId, itemId) ->
                        remindersRepository.observeItemReminders(listId, itemId, currentUserId)
                            .catch { error ->
                                Log.w(TAG, "Error observing reminders for $listId/$itemId", error)
                                emit(emptyList())
                            }
                    },
                ) { arrays ->
                    arrays.flatMap { it }
                }
            }
        }
        .combine(combine(listsFlow, listItemsMapFlow) { l, m -> l to m }) { reminders, (lists, itemsMap) ->
            val listById = lists.associateBy { it.id }
            val itemByKey = buildMap {
                itemsMap.forEach { (lid, items) ->
                    items.forEach { item -> put(lid to item.id, item) }
                }
            }
            reminders
                .map { rem ->
                    val liveList = listById[rem.listId]
                    val liveItem = itemByKey[rem.listId to rem.itemId]
                    rem.copy(
                        itemTitle = liveItem?.title?.takeIf { it.isNotBlank() } ?: rem.itemTitle,
                        listTitle = liveList?.title?.takeIf { it.isNotBlank() } ?: rem.listTitle,
                        listIcon = liveList?.icon?.takeIf { it.isNotBlank() } ?: rem.listIcon,
                        listColorHex = liveList?.colorHex?.takeIf { it.isNotBlank() } ?: rem.listColorHex,
                    )
                }
                .filter { rem ->
                    val liveItem = itemByKey[rem.listId to rem.itemId]
                    val status = rem.resolvedStatus()
                    val itemNotDone = liveItem == null || !liveItem.isDone
                    if (!itemNotDone) return@filter false
                    when (status) {
                        ReminderStatus.ACTIVE -> true
                        ReminderStatus.FIRED -> {
                            // Keep recently fired reminders visible for 24h so sender sees "Delivered to" / "Seen by"
                            val refMillis = rem.lastFiredAt?.toDate()?.time
                                ?: rem.updatedAt?.toDate()?.time
                                ?: rem.remindAtMillis()
                            System.currentTimeMillis() - refMillis <= 24L * 60L * 60L * 1000L
                        }
                        ReminderStatus.DONE -> false
                    }
                }
                .sortedBy { it.remindAtMillis() }
        }
        .onEach { visibleReminders ->
            // Only schedule local alarms for ACTIVE reminders that include currentUserId in notifyUids
            ReminderAlarmScheduler.syncActiveRemindersForUser(
                context = appContext,
                userId = currentUserId,
                reminders = visibleReminders.filter { it.resolvedStatus() == ReminderStatus.ACTIVE },
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    fun updateListsSnapshot(lists: List<SharedList>, itemsMap: Map<String, List<ListItem>>) {
        listsFlow.value = lists
        listItemsMapFlow.value = itemsMap
    }

    fun observeRemindersForItem(listId: String, itemId: String): Flow<List<ItemReminder>> {
        return remindersRepository.observeItemReminders(listId, itemId, currentUserId)
    }

    fun setPersonFilter(personUid: String?) {
        _actionState.update { state ->
            val next = if (state.selectedPersonUid == personUid) null else personUid
            state.copy(selectedPersonUid = next)
        }
    }

    fun openPrefsSheet() {
        _actionState.update { it.copy(isPrefsSheetVisible = true) }
    }

    fun dismissPrefsSheet() {
        _actionState.update { it.copy(isPrefsSheetVisible = false) }
    }

    fun saveReminder(
        list: SharedList,
        item: ListItem,
        existingReminderId: String?,
        remindAtMillis: Long,
        repeat: ReminderRepeat,
        customIntervalDays: Int?,
        repeatUntilMillis: Long?,
        notifyUids: List<String>,
        message: String,
        channel: ReminderChannel,
        snoozeMinutes: Int,
        onComplete: ((Boolean) -> Unit)? = null,
    ) {
        if (_actionState.value.isSaving) return
        _actionState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val success = if (existingReminderId.isNullOrBlank()) {
                val result = remindersRepository.addReminder(
                    list = list,
                    item = item,
                    remindAtMillis = remindAtMillis,
                    repeat = repeat,
                    customIntervalDays = customIntervalDays,
                    repeatUntilMillis = repeatUntilMillis,
                    notifyUids = notifyUids,
                    message = message,
                    channel = channel,
                    snoozeMinutes = snoozeMinutes,
                )
                result.getOrNull()?.let { created ->
                    if (currentUserId in created.notifyUids) {
                        ReminderAlarmScheduler.scheduleReminder(
                            appContext,
                            ScheduledLocalReminder.fromItemReminder(created, currentUserId),
                        )
                    }
                }
                result.isSuccess
            } else {
                val result = remindersRepository.updateReminder(
                    list = list,
                    item = item,
                    reminderId = existingReminderId,
                    remindAtMillis = remindAtMillis,
                    repeat = repeat,
                    customIntervalDays = customIntervalDays,
                    repeatUntilMillis = repeatUntilMillis,
                    notifyUids = notifyUids,
                    message = message,
                    channel = channel,
                    snoozeMinutes = snoozeMinutes,
                    status = ReminderStatus.ACTIVE,
                )
                if (result.isSuccess) {
                    if (currentUserId in notifyUids) {
                        ReminderAlarmScheduler.scheduleReminder(
                            appContext,
                            ScheduledLocalReminder(
                                reminderId = existingReminderId,
                                listId = list.id,
                                itemId = item.id,
                                itemTitle = item.title,
                                listTitle = list.title,
                                listIcon = list.icon,
                                message = message.trim(),
                                channelWire = channel.wireValue,
                                repeatWire = repeat.wireValue,
                                customIntervalDays = if (repeat == ReminderRepeat.CUSTOM) customIntervalDays else null,
                                repeatUntilMillis = if (repeat != ReminderRepeat.NONE) repeatUntilMillis else null,
                                remindAtMillis = remindAtMillis,
                                snoozeMinutes = snoozeMinutes,
                                ownerUid = currentUserId,
                            ),
                        )
                    } else {
                        ReminderAlarmScheduler.cancelReminder(appContext, existingReminderId)
                    }
                }
                result.isSuccess
            }

            _actionState.update {
                it.copy(
                    isSaving = false,
                    snackbarEvent = ReminderSnackbarEvent(
                        messageRes = if (success) R.string.reminder_saved_snackbar else R.string.state_error_title,
                    ),
                )
            }
            onComplete?.invoke(success)
        }
    }

    fun deleteReminder(reminder: ItemReminder, onComplete: ((Boolean) -> Unit)? = null) {
        if (reminder.id.isBlank()) return
        ReminderAlarmScheduler.cancelReminder(appContext, reminder.id)
        viewModelScope.launch {
            val result = remindersRepository.deleteReminder(
                listId = reminder.listId,
                itemId = reminder.itemId,
                reminderId = reminder.id,
            )
            _actionState.update {
                it.copy(
                    snackbarEvent = ReminderSnackbarEvent(
                        messageRes = if (result.isSuccess) R.string.reminder_deleted_snackbar else R.string.state_error_title,
                    ),
                )
            }
            onComplete?.invoke(result.isSuccess)
        }
    }

    fun completeReminder(reminder: ItemReminder, alsoCompleteItem: Boolean = true) {
        if (reminder.id.isBlank()) return
        ReminderAlarmScheduler.cancelReminder(appContext, reminder.id)
        viewModelScope.launch {
            val result = remindersRepository.markReminderDone(
                listId = reminder.listId,
                itemId = reminder.itemId,
                reminderId = reminder.id,
                alsoCompleteItem = alsoCompleteItem,
            )
            _actionState.update {
                it.copy(
                    snackbarEvent = ReminderSnackbarEvent(
                        messageRes = if (result.isSuccess) R.string.reminder_done_snackbar else R.string.state_error_title,
                    ),
                )
            }
        }
    }

    fun snoozeReminder(reminder: ItemReminder, snoozeMinutes: Int) {
        if (reminder.id.isBlank()) return
        viewModelScope.launch {
            val result = remindersRepository.snoozeReminder(
                listId = reminder.listId,
                itemId = reminder.itemId,
                reminderId = reminder.id,
                snoozeMinutes = snoozeMinutes,
            )
            result.getOrNull()?.let { newMillis ->
                if (currentUserId in reminder.notifyUids) {
                    ReminderAlarmScheduler.scheduleReminder(
                        appContext,
                        ScheduledLocalReminder.fromItemReminder(reminder, currentUserId).copy(
                            remindAtMillis = newMillis,
                        ),
                    )
                }
            }
            _actionState.update {
                it.copy(
                    snackbarEvent = if (result.isSuccess) {
                        ReminderSnackbarEvent(
                            messageRes = R.string.reminder_snoozed_snackbar,
                            formatArgInt = snoozeMinutes,
                        )
                    } else {
                        ReminderSnackbarEvent(messageRes = R.string.state_error_title)
                    },
                )
            }
        }
    }

    fun markReminderSeen(listId: String, itemId: String, reminderId: String) {
        if (listId.isBlank() || itemId.isBlank() || reminderId.isBlank()) return
        viewModelScope.launch {
            remindersRepository.markReminderSeen(
                listId = listId,
                itemId = itemId,
                reminderId = reminderId,
            )
        }
    }

    fun completeReminderById(listId: String, itemId: String, reminderId: String) {
        if (listId.isBlank() || itemId.isBlank() || reminderId.isBlank()) return
        ReminderAlarmScheduler.cancelReminder(appContext, reminderId)
        com.example.notifications.JustUsNotificationHelper.cancelReminderNotification(appContext, reminderId)
        viewModelScope.launch {
            val result = remindersRepository.markReminderDone(
                listId = listId,
                itemId = itemId,
                reminderId = reminderId,
                alsoCompleteItem = true,
            )
            _actionState.update {
                it.copy(
                    snackbarEvent = ReminderSnackbarEvent(
                        messageRes = if (result.isSuccess) R.string.reminder_done_snackbar else R.string.state_error_title,
                    ),
                )
            }
        }
    }

    fun snoozeReminderById(listId: String, itemId: String, reminderId: String, snoozeMinutes: Int) {
        if (listId.isBlank() || itemId.isBlank() || reminderId.isBlank()) return
        com.example.notifications.JustUsNotificationHelper.cancelReminderNotification(appContext, reminderId)
        viewModelScope.launch {
            val result = remindersRepository.snoozeReminder(
                listId = listId,
                itemId = itemId,
                reminderId = reminderId,
                snoozeMinutes = snoozeMinutes,
            )
            result.getOrNull()?.let { newMillis ->
                val existingLocal = LocalReminderStore.getById(appContext, reminderId)
                if (existingLocal != null) {
                    ReminderAlarmScheduler.scheduleReminder(
                        appContext,
                        existingLocal.copy(remindAtMillis = newMillis),
                    )
                }
            }
            _actionState.update {
                it.copy(
                    snackbarEvent = if (result.isSuccess) {
                        ReminderSnackbarEvent(
                            messageRes = R.string.reminder_snoozed_snackbar,
                            formatArgInt = snoozeMinutes,
                        )
                    } else {
                        ReminderSnackbarEvent(messageRes = R.string.state_error_title)
                    },
                )
            }
        }
    }

    fun saveNotificationPrefs(prefs: UserNotificationPrefs) {
        if (_actionState.value.isSaving) return
        val merged = prefs.copy(
            hideNotificationContent = LocalReminderStore.isHideNotificationContentSync(appContext),
        )
        _actionState.update { it.copy(isSaving = true) }
        LocalReminderStore.saveUserPrefs(appContext, merged)
        viewModelScope.launch {
            val result = remindersRepository.saveNotificationPrefs(currentUserId, merged)
            _actionState.update {
                it.copy(
                    isSaving = false,
                    isPrefsSheetVisible = if (result.isSuccess) false else it.isPrefsSheetVisible,
                    snackbarEvent = ReminderSnackbarEvent(
                        messageRes = if (result.isSuccess) R.string.notif_prefs_saved_snackbar else R.string.state_error_title,
                    ),
                )
            }
        }
    }

    fun updateNotificationPrefsInline(prefs: UserNotificationPrefs) {
        val merged = prefs.copy(
            hideNotificationContent = LocalReminderStore.isHideNotificationContentSync(appContext),
        )
        LocalReminderStore.saveUserPrefs(appContext, merged)
        viewModelScope.launch {
            remindersRepository.saveNotificationPrefs(currentUserId, merged)
        }
    }

    /**
     * Mirrors the "Hide notification content" security switch to Firestore so server-side
     * Cloud Functions also redact sensitive item text on background/killed-app FCM pushes.
     */
    fun syncHideNotificationContent(enabled: Boolean) {
        LocalReminderStore.setHideNotificationContentSync(appContext, enabled)
        val updated = notificationPrefsState.value.copy(hideNotificationContent = enabled)
        LocalReminderStore.saveUserPrefs(appContext, updated)
        viewModelScope.launch {
            remindersRepository.saveNotificationPrefs(currentUserId, updated)
        }
    }

    fun consumeSnackbar() {
        _actionState.update { it.copy(snackbarEvent = null) }
    }

    private companion object {
        const val TAG = "RemindersVM"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
