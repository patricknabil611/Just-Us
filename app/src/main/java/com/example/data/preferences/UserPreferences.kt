package com.example.data.preferences

import androidx.compose.runtime.Immutable
import com.example.data.model.AppMode

/**
 * Light / dark theme preference. Defaults to following the system theme.
 */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

/**
 * App-wide text scale levels applied cleanly to the entire Material 3 Typography scale.
 */
enum class AppTextSize(val scale: Float) {
    SMALL(0.88f),
    MEDIUM(1.00f),
    LARGE(1.14f),
    EXTRA_LARGE(1.28f),
}

/**
 * Supported languages with full RTL mirroring for Arabic.
 */
enum class AppLanguage(val languageTag: String?) {
    SYSTEM(null),
    ENGLISH("en"),
    ARABIC("ar"),
}

/**
 * Supported Home view layouts switched via the segmented control or configured in Settings.
 */
enum class HomeViewMode {
    LIST,
    GRID,
    KEEP,
    TIMELINE,
}

/**
 * Auto-lock delay after the app enters the background.
 */
enum class AppLockTimeout(val durationMillis: Long) {
    IMMEDIATELY(0L),
    THIRTY_SECONDS(30_000L),
    ONE_MINUTE(60_000L),
    FIVE_MINUTES(300_000L),
}

/**
 * Immutable snapshot of appearance, display, and security preferences.
 * Dynamic color is ON by default as part of the Material You Pro design direction.
 */
@Immutable
data class UserPreferences(
    val dynamicColor: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val textSize: AppTextSize = AppTextSize.MEDIUM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val defaultHomeView: HomeViewMode = HomeViewMode.LIST,
    val rememberLastView: Boolean = false,
    val lastUsedHomeView: HomeViewMode = HomeViewMode.LIST,
    val appLockEnabled: Boolean = false,
    val appLockTimeout: AppLockTimeout = AppLockTimeout.IMMEDIATELY,
    val blockScreenshots: Boolean = false,
    val requireAuthForPrivateLists: Boolean = false,
    val hideNotificationContent: Boolean = false,
    val reduceAnimations: Boolean = false,
    val lastSeenVersionCode: Int = 0,
    val autoCheckUpdatesOnOpen: Boolean = true,
    val dailyBackgroundUpdateCheck: Boolean = false,
    val lastUpdateCheckAtMillis: Long = 0L,
    val lastNotifiedUpdateTag: String = "",
    val cachedAppMode: AppMode? = null,
)
