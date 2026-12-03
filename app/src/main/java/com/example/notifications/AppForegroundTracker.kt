package com.example.notifications

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.atomic.AtomicInteger

/**
 * Lightweight, thread-safe tracker for whether Just Us currently has a visible foreground Activity.
 * Used by [JustUsFirebaseMessagingService] and [ReminderAlarmReceiver] to present an animated
 * in-app Material 3 banner when the user is actively using the app instead of stacking shade alerts.
 */
object AppForegroundTracker {
    private val startedActivities = AtomicInteger(0)

    val isForeground: Boolean
        get() = startedActivities.get() > 0

    fun onActivityStarted() {
        startedActivities.incrementAndGet()
    }

    fun onActivityStopped() {
        startedActivities.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
    }
}

@Immutable
data class InAppPushBanner(
    val id: Long = System.nanoTime(),
    val title: String,
    val body: String,
    val channelId: String,
    val isUrgent: Boolean = false,
    val isReminder: Boolean = false,
    val reminderId: String? = null,
    val listId: String? = null,
    val itemId: String? = null,
    val snoozeMinutes: Int = 10,
    val openRequests: Boolean = false,
)

/**
 * In-process event bus that delivers foreground FCM and reminder alerts to [JustUsNavShell]
 * for animated in-app Material 3 banner display.
 */
object InAppNotificationBus {
    private val _events = MutableSharedFlow<InAppPushBanner>(extraBufferCapacity = 8)
    val events: SharedFlow<InAppPushBanner> = _events.asSharedFlow()

    fun emit(banner: InAppPushBanner) {
        _events.tryEmit(banner)
    }
}
