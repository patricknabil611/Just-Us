package com.example.core.time

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import kotlinx.coroutines.delay
import java.util.Calendar

/**
 * Local time-of-day greeting periods:
 * - 05:00–11:59 -> MORNING ("Good morning, {name}")
 * - 12:00–16:59 -> AFTERNOON ("Good afternoon, {name}")
 * - 17:00–20:59 -> EVENING ("Good evening, {name}")
 * - 21:00–04:59 -> NIGHT ("Good night, {name}")
 */
enum class GreetingPeriod(@StringRes val greetingRes: Int) {
    MORNING(R.string.greeting_morning),
    AFTERNOON(R.string.greeting_afternoon),
    EVENING(R.string.greeting_evening),
    NIGHT(R.string.greeting_night),
    ;

    companion object {
        fun forHour(hourOfDay: Int): GreetingPeriod = when (hourOfDay) {
            in 5..11 -> MORNING
            in 12..16 -> AFTERNOON
            in 17..20 -> EVENING
            else -> NIGHT
        }

        fun current(calendar: Calendar = Calendar.getInstance()): GreetingPeriod {
            return forHour(calendar.get(Calendar.HOUR_OF_DAY))
        }

        /**
         * Calculates milliseconds until the next greeting boundary (05:00, 12:00, 17:00, or 21:00).
         */
        fun millisUntilNextBoundary(now: Calendar = Calendar.getInstance()): Long {
            val currentHour = now.get(Calendar.HOUR_OF_DAY)
            val nextBoundaryHour = when {
                currentHour < 5 -> 5
                currentHour < 12 -> 12
                currentHour < 17 -> 17
                currentHour < 21 -> 21
                else -> 5 // Next day 05:00
            }

            val next = (now.clone() as Calendar).apply {
                if (currentHour >= 21) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
                set(Calendar.HOUR_OF_DAY, nextBoundaryHour)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 50)
            }
            return (next.timeInMillis - now.timeInMillis).coerceAtLeast(1_000L)
        }
    }
}

/**
 * Remembers the current local [GreetingPeriod] and automatically updates across time
 * boundaries while the app stays open or resumes from background.
 */
@Composable
fun rememberCurrentGreetingPeriod(): GreetingPeriod {
    var period by remember { mutableStateOf(GreetingPeriod.current()) }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Re-evaluate immediately whenever the app resumes after sleep/backgrounding
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                period = GreetingPeriod.current()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Schedule an exact wakeup right after the next boundary while active
    LaunchedEffect(period) {
        while (true) {
            val waitMs = GreetingPeriod.millisUntilNextBoundary()
            delay(waitMs)
            val updated = GreetingPeriod.current()
            if (updated != period) {
                period = updated
                break
            }
        }
    }

    return period
}
