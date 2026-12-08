package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppMode
import com.example.notifications.LocalReminderStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.justUsPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "just_us_preferences",
)

/**
 * Offline-first single source of truth for user appearance, localization, and security preferences.
 */
class UserPreferencesRepository(context: Context) {

    private val appContext: Context = context.applicationContext
    private val dataStore: DataStore<Preferences> = appContext.justUsPreferencesDataStore

    val userPreferences: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val appLockEnabled = prefs[KEY_APP_LOCK_ENABLED] ?: false
            val blockScreenshots = prefs[KEY_BLOCK_SCREENSHOTS] ?: false
            val hideNotifContent = prefs[KEY_HIDE_NOTIFICATION_CONTENT] ?: false
            LocalReminderStore.saveSecurityFlagsSync(
                context = appContext,
                appLockEnabled = appLockEnabled,
                blockScreenshots = blockScreenshots,
                hideNotificationContent = hideNotifContent,
            )
            UserPreferences(
                dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: true,
                themeMode = prefs[KEY_THEME_MODE]
                    ?.let { name -> ThemeMode.entries.find { it.name == name } }
                    ?: ThemeMode.SYSTEM,
                textSize = prefs[KEY_TEXT_SIZE]
                    ?.let { name -> AppTextSize.entries.find { it.name == name } }
                    ?: AppTextSize.MEDIUM,
                language = prefs[KEY_LANGUAGE]
                    ?.let { name -> AppLanguage.entries.find { it.name == name } }
                    ?: AppLanguage.SYSTEM,
                defaultHomeView = prefs[KEY_DEFAULT_HOME_VIEW]
                    ?.let { name -> HomeViewMode.entries.find { it.name == name } }
                    ?: HomeViewMode.LIST,
                rememberLastView = prefs[KEY_REMEMBER_LAST_VIEW] ?: false,
                lastUsedHomeView = prefs[KEY_LAST_USED_HOME_VIEW]
                    ?.let { name -> HomeViewMode.entries.find { it.name == name } }
                    ?: HomeViewMode.LIST,
                appLockEnabled = appLockEnabled,
                appLockTimeout = prefs[KEY_APP_LOCK_TIMEOUT]
                    ?.let { name -> AppLockTimeout.entries.find { it.name == name } }
                    ?: AppLockTimeout.IMMEDIATELY,
                blockScreenshots = blockScreenshots,
                requireAuthForPrivateLists = prefs[KEY_REQUIRE_AUTH_PRIVATE_LISTS] ?: false,
                hideNotificationContent = hideNotifContent,
                reduceAnimations = prefs[KEY_REDUCE_ANIMATIONS] ?: false,
                lastSeenVersionCode = prefs[KEY_LAST_SEEN_VERSION_CODE] ?: 0,
                autoCheckUpdatesOnOpen = prefs[KEY_AUTO_CHECK_UPDATES_ON_OPEN] ?: true,
                dailyBackgroundUpdateCheck = prefs[KEY_DAILY_BACKGROUND_UPDATE_CHECK] ?: false,
                lastUpdateCheckAtMillis = prefs[KEY_LAST_UPDATE_CHECK_AT] ?: 0L,
                lastNotifiedUpdateTag = prefs[KEY_LAST_NOTIFIED_UPDATE_TAG] ?: "",
                cachedAppMode = AppMode.fromWireOrNull(prefs[KEY_CACHED_APP_MODE]),
            )
        }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_DYNAMIC_COLOR] = enabled
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.name
        }
    }

    suspend fun setTextSize(size: AppTextSize) {
        dataStore.edit { prefs ->
            prefs[KEY_TEXT_SIZE] = size.name
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { prefs ->
            prefs[KEY_LANGUAGE] = language.name
        }
    }

    suspend fun setDefaultHomeView(mode: HomeViewMode) {
        dataStore.edit { prefs ->
            prefs[KEY_DEFAULT_HOME_VIEW] = mode.name
        }
    }

    suspend fun setRememberLastView(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_REMEMBER_LAST_VIEW] = enabled
        }
    }

    suspend fun setLastUsedHomeView(mode: HomeViewMode) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_USED_HOME_VIEW] = mode.name
        }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        LocalReminderStore.setAppLockEnabledSync(appContext, enabled)
        dataStore.edit { prefs ->
            prefs[KEY_APP_LOCK_ENABLED] = enabled
        }
    }

    suspend fun setAppLockTimeout(timeout: AppLockTimeout) {
        dataStore.edit { prefs ->
            prefs[KEY_APP_LOCK_TIMEOUT] = timeout.name
        }
    }

    suspend fun setBlockScreenshots(enabled: Boolean) {
        LocalReminderStore.setBlockScreenshotsSync(appContext, enabled)
        dataStore.edit { prefs ->
            prefs[KEY_BLOCK_SCREENSHOTS] = enabled
        }
    }

    suspend fun setRequireAuthForPrivateLists(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_REQUIRE_AUTH_PRIVATE_LISTS] = enabled
        }
    }

    suspend fun setHideNotificationContent(enabled: Boolean) {
        LocalReminderStore.setHideNotificationContentSync(appContext, enabled)
        dataStore.edit { prefs ->
            prefs[KEY_HIDE_NOTIFICATION_CONTENT] = enabled
        }
    }

    suspend fun setReduceAnimations(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_REDUCE_ANIMATIONS] = enabled
        }
    }

    suspend fun setLastSeenVersionCode(versionCode: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_SEEN_VERSION_CODE] = versionCode
        }
    }

    suspend fun setAutoCheckUpdatesOnOpen(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_AUTO_CHECK_UPDATES_ON_OPEN] = enabled
        }
    }

    suspend fun setDailyBackgroundUpdateCheck(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_DAILY_BACKGROUND_UPDATE_CHECK] = enabled
        }
    }

    suspend fun setLastUpdateCheckAtMillis(timestampMillis: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_UPDATE_CHECK_AT] = timestampMillis
        }
    }

    suspend fun setLastNotifiedUpdateTag(tag: String) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_NOTIFIED_UPDATE_TAG] = tag
        }
    }

    suspend fun setCachedAppMode(mode: AppMode?) {
        dataStore.edit { prefs ->
            if (mode == null) {
                prefs.remove(KEY_CACHED_APP_MODE)
            } else {
                prefs[KEY_CACHED_APP_MODE] = mode.wireValue
            }
        }
    }

    private companion object {
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_TEXT_SIZE = stringPreferencesKey("text_size")
        val KEY_LANGUAGE = stringPreferencesKey("language")
        val KEY_DEFAULT_HOME_VIEW = stringPreferencesKey("default_home_view")
        val KEY_REMEMBER_LAST_VIEW = booleanPreferencesKey("remember_last_view")
        val KEY_LAST_USED_HOME_VIEW = stringPreferencesKey("last_used_home_view")
        val KEY_APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val KEY_APP_LOCK_TIMEOUT = stringPreferencesKey("app_lock_timeout")
        val KEY_BLOCK_SCREENSHOTS = booleanPreferencesKey("block_screenshots")
        val KEY_REQUIRE_AUTH_PRIVATE_LISTS = booleanPreferencesKey("require_auth_private_lists")
        val KEY_HIDE_NOTIFICATION_CONTENT = booleanPreferencesKey("hide_notification_content")
        val KEY_REDUCE_ANIMATIONS = booleanPreferencesKey("reduce_animations")
        val KEY_LAST_SEEN_VERSION_CODE = intPreferencesKey("last_seen_version_code")
        val KEY_AUTO_CHECK_UPDATES_ON_OPEN = booleanPreferencesKey("auto_check_updates_on_open")
        val KEY_DAILY_BACKGROUND_UPDATE_CHECK = booleanPreferencesKey("daily_background_update_check")
        val KEY_LAST_UPDATE_CHECK_AT = longPreferencesKey("last_update_check_at")
        val KEY_LAST_NOTIFIED_UPDATE_TAG = stringPreferencesKey("last_notified_update_tag")
        val KEY_CACHED_APP_MODE = stringPreferencesKey("cached_app_mode")
    }
}
