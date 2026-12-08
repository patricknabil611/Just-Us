package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.example.core.display.HighRefreshRateHelper
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.notifications.AppForegroundTracker
import com.example.notifications.JustUsNotificationHelper
import com.example.notifications.LocalReminderStore
import com.example.security.AppLockViewModel
import com.example.share.JustUsShareLinks
import com.example.updater.UpdateWorkScheduler
import kotlinx.coroutines.launch

@Immutable
sealed interface AppDeepLinkTarget {
    val eventId: Long

    @Immutable
    data class OpenItem(
        val listId: String,
        val itemId: String? = null,
        val reminderId: String? = null,
        override val eventId: Long = System.nanoTime(),
    ) : AppDeepLinkTarget

    @Immutable
    data class OpenRequests(
        override val eventId: Long = System.nanoTime(),
    ) : AppDeepLinkTarget

    @Immutable
    data class OpenUpdates(
        override val eventId: Long = System.nanoTime(),
    ) : AppDeepLinkTarget

    @Immutable
    data class ImportContent(
        val sharedText: String? = null,
        val sharedSubject: String? = null,
        val sharedUris: List<Uri> = emptyList(),
        override val eventId: Long = System.nanoTime(),
    ) : AppDeepLinkTarget
}

class MainActivity : FragmentActivity() {

    private lateinit var preferencesRepository: UserPreferencesRepository
    private lateinit var appLockViewModel: AppLockViewModel
    private var latestPreferences: UserPreferences = UserPreferences()
    private var activeRefreshRateHz by mutableIntStateOf(60)
    private var pendingDeepLink by mutableStateOf<AppDeepLinkTarget?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        activeRefreshRateHz = HighRefreshRateHelper.applyHighestRefreshRate(this)
        preferencesRepository = UserPreferencesRepository(applicationContext)
        appLockViewModel = ViewModelProvider(this)[AppLockViewModel::class.java]

        // Apply screenshot & Recents preview protection synchronously before first frame
        applyWindowPrivacyFlags(
            appLockEnabled = LocalReminderStore.isAppLockEnabledSync(applicationContext),
            blockScreenshots = LocalReminderStore.isBlockScreenshotsSync(applicationContext),
        )

        lifecycleScope.launch {
            preferencesRepository.userPreferences.collect { prefs ->
                latestPreferences = prefs
                applyWindowPrivacyFlags(
                    appLockEnabled = prefs.appLockEnabled,
                    blockScreenshots = prefs.blockScreenshots,
                )
                appLockViewModel.syncAppLockPreference(prefs.appLockEnabled)
                UpdateWorkScheduler.syncSchedule(applicationContext, prefs.dailyBackgroundUpdateCheck)
            }
        }

        JustUsNotificationHelper.ensureAllChannels(applicationContext)
        extractDeepLink(intent)?.let { pendingDeepLink = it }

        setContent {
            JustUsApp(
                preferencesRepository = preferencesRepository,
                appLockViewModel = appLockViewModel,
                activeRefreshRateHz = activeRefreshRateHz,
                pendingDeepLink = pendingDeepLink,
                onConsumeDeepLink = { pendingDeepLink = null },
            )
        }
    }

    override fun onStart() {
        super.onStart()
        AppForegroundTracker.onActivityStarted()
        appLockViewModel.onAppForegrounded(latestPreferences)
    }

    override fun onStop() {
        if (!isChangingConfigurations) {
            appLockViewModel.onAppBackgrounded(latestPreferences)
        }
        AppForegroundTracker.onActivityStopped()
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        appLockViewModel.onWindowFocusChanged(
            hasFocus = hasFocus,
            appLockEnabled = latestPreferences.appLockEnabled,
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)?.let { pendingDeepLink = it }
    }

    override fun onResume() {
        super.onResume()
        activeRefreshRateHz = HighRefreshRateHelper.applyHighestRefreshRate(this)
        if (appLockViewModel.uiState.value.isAppLocked) {
            appLockViewModel.refreshDeviceSecurityChecks()
        }
    }

    private fun applyWindowPrivacyFlags(
        appLockEnabled: Boolean,
        blockScreenshots: Boolean,
    ) {
        if (blockScreenshots) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Hide app preview in the recent-apps switcher whenever App Lock or Block Screenshots is on
            setRecentsScreenshotEnabled(!appLockEnabled && !blockScreenshots)
        }
    }

    private fun extractDeepLink(intent: Intent?): AppDeepLinkTarget? {
        if (intent == null) return null

        val reminderIdExtra = intent.getStringExtra(JustUsNotificationHelper.EXTRA_DEEP_LINK_REMINDER_ID)
            ?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra("reminderId")?.takeIf { it.isNotBlank() }

        // 1. HTTPS Android App Links (/l/{listId}, /l/{listId}/i/{itemId}) and custom scheme fallback
        //    (justus://list/{listId}, justus://list/{listId}/item/{itemId}, justus://l/{listId}...)
        JustUsShareLinks.parseIncomingUri(intent.data)?.let { parsed ->
            return AppDeepLinkTarget.OpenItem(
                listId = parsed.listId,
                itemId = parsed.itemId,
                reminderId = reminderIdExtra,
            )
        }

        // 2. Local notification or FCM data payload extras (works when launched from killed/background FCM tray)
        val extraListId = intent.getStringExtra(JustUsNotificationHelper.EXTRA_DEEP_LINK_LIST_ID)
            ?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra("listId")?.takeIf { it.isNotBlank() }
        val extraItemId = intent.getStringExtra(JustUsNotificationHelper.EXTRA_DEEP_LINK_ITEM_ID)
            ?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra("itemId")?.takeIf { it.isNotBlank() }

        if (extraListId != null) {
            return AppDeepLinkTarget.OpenItem(
                listId = extraListId,
                itemId = extraItemId,
                reminderId = reminderIdExtra,
            )
        }

        val fcmChannel = intent.getStringExtra("channelId")
        val isOpenRequestsAction = intent.action == "OPEN_REQUESTS" ||
            intent.getBooleanExtra(JustUsNotificationHelper.EXTRA_OPEN_REQUESTS, false) ||
            fcmChannel == JustUsNotificationHelper.CHANNEL_APPROVALS
        if (isOpenRequestsAction) {
            return AppDeepLinkTarget.OpenRequests()
        }

        val isOpenUpdatesAction = intent.action == "OPEN_UPDATES" ||
            intent.getBooleanExtra(JustUsNotificationHelper.EXTRA_OPEN_UPDATES, false)
        if (isOpenUpdatesAction) {
            return AppDeepLinkTarget.OpenUpdates()
        }

        // 3. Android Share target (Google Keep, Samsung Notes, Google Docs, or file share -> Just Us)
        if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE) {
            val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.takeIf { it.isNotBlank() }
                ?: intent.getStringExtra(Intent.EXTRA_TITLE)?.takeIf { it.isNotBlank() }
            val textParts = buildList {
                intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() }?.let(::add)
                if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
                    intent.getCharSequenceArrayListExtra(Intent.EXTRA_TEXT)?.forEach { cs ->
                        cs?.toString()?.takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            val sharedText = textParts.distinct().joinToString("\n\n").takeIf { it.isNotBlank() }
            val sharedUris = extractSharedStreamUris(intent)
            if (sharedText != null || sharedUris.isNotEmpty()) {
                return AppDeepLinkTarget.ImportContent(
                    sharedText = sharedText,
                    sharedSubject = subject,
                    sharedUris = sharedUris,
                )
            }
        }

        return null
    }

    @Suppress("DEPRECATION")
    private fun extractSharedStreamUris(intent: Intent): List<Uri> {
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                listOfNotNull(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                list.orEmpty().filterNotNull()
            }
            else -> emptyList()
        }
    }
}
