package com.example

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.core.ui.JustUsErrorState
import com.example.core.ui.JustUsLoadingState
import com.example.core.ui.UiState
import com.example.data.auth.GoogleAuthHelper
import com.example.data.auth.authStateFlow
import com.example.data.auth.findActivity
import com.example.data.firebase.FirestoreProvider
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.ApprovalsRepository
import com.example.data.repository.CategoriesRepository
import com.example.data.repository.CoupleRepository
import com.example.data.repository.ListsRepository
import com.example.data.repository.NotificationsRepository
import com.example.data.repository.RemindersRepository
import com.example.data.repository.UserRepository
import com.example.notifications.AppForegroundTracker
import com.example.notifications.DeviceTokenManager
import com.example.notifications.InAppNotificationBus
import com.example.notifications.InAppPushBanner
import com.example.notifications.JustUsNotificationHelper
import androidx.fragment.app.FragmentActivity
import com.example.notifications.LocalReminderStore
import com.example.security.AppLockStatusMirror
import com.example.security.AppLockViewModel
import com.example.security.BiometricAuthManager
import com.example.data.model.AppMode
import com.example.ui.navigation.JustUsNavShell
import com.example.ui.screens.auth.AuthScreen
import com.example.ui.screens.lists.ListsViewModel
import com.example.ui.screens.lock.AppLockScreen
import com.example.ui.screens.lock.PrivacyRecentsCurtain
import com.example.ui.screens.onboarding.ModeSelectorScreen
import com.example.ui.screens.onboarding.OnboardingScreen
import com.example.ui.screens.reminders.RemindersViewModel
import com.example.ui.screens.requests.ApprovalsViewModel
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.screens.splash.SplashRevealScreen
import com.example.ui.session.SessionViewModel
import com.example.ui.theme.JustUsTheme
import com.example.updater.AppUpdaterViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private enum class RootStage {
    SPLASH,
    AUTH,
    AUTHENTICATED,
}

private enum class PostAuthStage {
    MODE_SELECTOR,
    ONBOARDING,
    HOME,
}

/**
 * Root composable for Just Us.
 * Applies persisted theme, dynamic color, 4-level text scale, and live English/Arabic RTL
 * localization, then orchestrates:
 *   Splash Reveal -> Auth Gating (Google Sign-In) -> key(uid) { Onboarding -> Home Shell }.
 */
@Composable
fun JustUsApp(
    preferencesRepository: UserPreferencesRepository,
    appLockViewModel: AppLockViewModel,
    activeRefreshRateHz: Int,
    pendingDeepLink: AppDeepLinkTarget? = null,
    onConsumeDeepLink: () -> Unit = {},
) {
    val preferences by preferencesRepository.userPreferences.collectAsStateWithLifecycle(
        initialValue = UserPreferences(),
    )

    val settingsViewModel: SettingsViewModel = viewModel(
        factory = remember(preferencesRepository) {
            SettingsViewModel.Factory(preferencesRepository)
        },
    )

    val baseContext = LocalContext.current
    val appInstance = remember(baseContext) {
        baseContext.applicationContext as android.app.Application
    }
    val updaterViewModel: AppUpdaterViewModel = viewModel(
        factory = remember(appInstance, preferencesRepository) {
            AppUpdaterViewModel.Factory(appInstance, preferencesRepository)
        },
    )
    val baseConfig = LocalConfiguration.current

    val resolvedLocale = remember(preferences.language, baseConfig) {
        when (preferences.language) {
            AppLanguage.SYSTEM -> baseConfig.locales[0] ?: Locale.getDefault()
            AppLanguage.ENGLISH -> Locale.forLanguageTag("en")
            AppLanguage.ARABIC -> Locale.forLanguageTag("ar")
        }
    }

    val isArabic = resolvedLocale.language.equals("ar", ignoreCase = true)
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    val localizedContext = remember(baseContext, preferences.language, resolvedLocale) {
        if (preferences.language == AppLanguage.SYSTEM) {
            baseContext
        } else {
            val updatedConfig = Configuration(baseContext.resources.configuration).apply {
                setLocale(resolvedLocale)
                setLayoutDirection(resolvedLocale)
            }
            LocalizedContextWrapper(
                base = baseContext,
                localizedResourcesContext = baseContext.createConfigurationContext(updatedConfig),
            )
        }
    }

    // Capture host Activity owners BEFORE overriding LocalContext so rememberLauncherForActivityResult
    // and BackHandler always resolve MainActivity cleanly across all screens and locales.
    val activityResultRegistryOwner = LocalActivityResultRegistryOwner.current
    val onBackPressedDispatcherOwner = LocalOnBackPressedDispatcherOwner.current
    val providedLocals = buildList {
        add(LocalContext provides localizedContext)
        add(LocalConfiguration provides localizedContext.resources.configuration)
        add(LocalLayoutDirection provides layoutDirection)
        if (activityResultRegistryOwner != null) {
            add(LocalActivityResultRegistryOwner provides activityResultRegistryOwner)
        }
        if (onBackPressedDispatcherOwner != null) {
            add(LocalOnBackPressedDispatcherOwner provides onBackPressedDispatcherOwner)
        }
    }

    CompositionLocalProvider(*providedLocals.toTypedArray()) {
        JustUsTheme(
            themeMode = preferences.themeMode,
            dynamicColor = preferences.dynamicColor,
            textSize = preferences.textSize,
            isArabic = isArabic,
            reduceAnimations = preferences.reduceAnimations,
        ) {
            JustUsRootRouter(
                settingsViewModel = settingsViewModel,
                updaterViewModel = updaterViewModel,
                appLockViewModel = appLockViewModel,
                preferences = preferences,
                activeRefreshRateHz = activeRefreshRateHz,
                pendingDeepLink = pendingDeepLink,
                onConsumeDeepLink = onConsumeDeepLink,
            )
        }
    }
}

@Composable
private fun JustUsRootRouter(
    settingsViewModel: SettingsViewModel,
    updaterViewModel: AppUpdaterViewModel,
    appLockViewModel: AppLockViewModel,
    preferences: UserPreferences,
    activeRefreshRateHz: Int,
    pendingDeepLink: AppDeepLinkTarget?,
    onConsumeDeepLink: () -> Unit,
) {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current

    var splashRevealDone by remember { mutableStateOf(false) }
    var autoSignInChecked by remember { mutableStateOf(auth.currentUser != null) }

    // Attempt silent auto-sign-in during the short logo reveal if not already signed in
    LaunchedEffect(Unit) {
        try {
            if (auth.currentUser == null) {
                val activity = view.context.findActivity()
                if (activity != null) {
                    GoogleAuthHelper.attemptAutoSignIn(
                        activity = activity,
                        credentialManager = CredentialManager.create(activity),
                        auth = auth,
                    )
                }
            }
        } finally {
            autoSignInChecked = true
        }
    }

    val stage = when {
        !splashRevealDone || !autoSignInChecked -> RootStage.SPLASH
        currentUser == null -> RootStage.AUTH
        else -> RootStage.AUTHENTICATED
    }

    AnimatedContent(
        targetState = stage,
        transitionSpec = {
            JustUsMotion.fadeThroughEnter(reduceMotion) togetherWith
                JustUsMotion.fadeThroughExit(reduceMotion)
        },
        label = "root_stage_transition",
    ) { activeStage ->
        when (activeStage) {
            RootStage.SPLASH -> {
                SplashRevealScreen(
                    onRevealComplete = { splashRevealDone = true },
                )
            }
            RootStage.AUTH -> {
                AuthScreen(
                    onSignedIn = { /* AuthStateListener drives transition to AUTHENTICATED */ },
                    hasPendingDeepLink = pendingDeepLink != null,
                )
            }
            RootStage.AUTHENTICATED -> {
                val user = currentUser
                if (user != null) {
                    val appLockState by appLockViewModel.uiState.collectAsStateWithLifecycle()
                    val localizedContext = LocalContext.current

                    Box(modifier = Modifier.fillMaxSize()) {
                        // Key composition and SessionViewModel by uid so sign-out / account switch
                        // cleanly disposes old Firestore listeners and creates fresh state.
                        key(user.uid) {
                            AuthenticatedSessionRoot(
                                firebaseUser = user,
                                settingsViewModel = settingsViewModel,
                                updaterViewModel = updaterViewModel,
                                appLockViewModel = appLockViewModel,
                                preferences = preferences,
                                isAppLocked = appLockState.isAppLocked,
                                activeRefreshRateHz = activeRefreshRateHz,
                                pendingDeepLink = if (appLockState.isAppLocked) null else pendingDeepLink,
                                onConsumeDeepLink = onConsumeDeepLink,
                                onSignOut = {
                                    val activity = view.context.findActivity()
                                    val appContext = view.context.applicationContext
                                    val signingOutUid = auth.currentUser?.uid
                                    scope.launch {
                                        withContext(NonCancellable) {
                                            appLockViewModel.onSignOut()
                                            // Remove FCM token from /users/{uid}/devices/{deviceId} while still authenticated
                                            DeviceTokenManager.unregisterCurrentDeviceOnSignOut(
                                                context = appContext,
                                                uid = signingOutUid,
                                            )
                                            if (activity != null) {
                                                val credentialManager = CredentialManager.create(activity)
                                                GoogleAuthHelper.signOut(credentialManager, auth)
                                            } else {
                                                auth.signOut()
                                            }
                                        }
                                    }
                                },
                            )
                        }

                        // Full-screen Material You Pro App Lock overlay
                        if (appLockState.isAppLocked) {
                            val promptTitle = localizedContext.getString(R.string.biometric_prompt_unlock_app_title)
                            val promptSubtitle = localizedContext.getString(R.string.biometric_prompt_unlock_app_subtitle)
                            AppLockScreen(
                                state = appLockState,
                                onRequestUnlock = { forcePinOnly ->
                                    val fragmentActivity = view.context.findActivity() as? FragmentActivity
                                    if (fragmentActivity != null) {
                                        appLockViewModel.setAuthPromptInProgress(true)
                                        BiometricAuthManager.authenticate(
                                            activity = fragmentActivity,
                                            title = promptTitle,
                                            subtitle = promptSubtitle,
                                            forceDeviceCredentialOnly = forcePinOnly,
                                            onFailedAttempt = appLockViewModel::onAppUnlockFailedAttempt,
                                            onResult = appLockViewModel::onAppUnlockResult,
                                        )
                                    }
                                },
                                onOpenSystemSecuritySettings = {
                                    BiometricAuthManager.openSystemSecuritySettings(localizedContext)
                                },
                                onDisableAppLockRecovery = {
                                    settingsViewModel.setAppLockEnabled(false)
                                    appLockViewModel.syncAppLockPreference(false)
                                },
                            )
                        } else if (appLockState.isPrivacyCurtainVisible) {
                            PrivacyRecentsCurtain()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedSessionRoot(
    firebaseUser: FirebaseUser,
    settingsViewModel: SettingsViewModel,
    updaterViewModel: AppUpdaterViewModel,
    appLockViewModel: AppLockViewModel,
    preferences: UserPreferences,
    isAppLocked: Boolean,
    activeRefreshRateHz: Int,
    pendingDeepLink: AppDeepLinkTarget?,
    onConsumeDeepLink: () -> Unit,
    onSignOut: () -> Unit,
) {
    val uid = firebaseUser.uid
    val sessionViewModel: SessionViewModel = viewModel(
        key = "session_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = FirestoreProvider.getDatabase(app)
                SessionViewModel(
                    currentUserId = uid,
                    firebaseUser = firebaseUser,
                    userRepository = UserRepository(db),
                    coupleRepository = CoupleRepository(db),
                    listsRepository = ListsRepository(db),
                    notificationsRepository = NotificationsRepository(db),
                )
            }
        },
    )

    val listsViewModel: ListsViewModel = viewModel(
        key = "lists_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = FirestoreProvider.getDatabase(app)
                ListsViewModel(
                    currentUserId = uid,
                    listsRepository = ListsRepository(db),
                    categoriesRepository = CategoriesRepository(db),
                    notificationsRepository = NotificationsRepository(db),
                    actorNameProvider = {
                        firebaseUser.displayName?.trim()?.substringBefore(" ")
                            ?.takeIf { it.isNotBlank() } ?: "Partner"
                    },
                )
            }
        },
    )

    val remindersViewModel: RemindersViewModel = viewModel(
        key = "reminders_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = FirestoreProvider.getDatabase(app)
                RemindersViewModel(
                    appContext = app.applicationContext,
                    currentUserId = uid,
                    remindersRepository = RemindersRepository(db),
                )
            }
        },
    )

    val approvalsViewModel: ApprovalsViewModel = viewModel(
        key = "approvals_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = FirestoreProvider.getDatabase(app)
                val notificationsRepository = NotificationsRepository(db)
                ApprovalsViewModel(
                    userId = uid,
                    userEmail = firebaseUser.email,
                    approvalsRepository = ApprovalsRepository(db, notificationsRepository),
                    notificationsRepository = notificationsRepository,
                    listsRepository = ListsRepository(db),
                )
            }
        },
    )

    val localizedContext = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* User grant/deny handled safely by JustUsNotificationHelper */ }

    // Register & refresh this device's FCM token + timezone under /users/{uid}/devices/{deviceId}
    LaunchedEffect(uid, localizedContext) {
        DeviceTokenManager.registerCurrentToken(
            context = localizedContext.applicationContext,
            uid = uid,
        )
    }

    // Surface incoming real-time collaborator & activity notifications (in-app banner when foregrounded)
    LaunchedEffect(uid, localizedContext) {
        approvalsViewModel.notificationEvents.collect { notification ->
            val (title, body) = JustUsNotificationHelper.formatTitleAndBody(localizedContext, notification)
            val isActivity = notification.resolvedType().isActivityType()
            val channelId = if (isActivity) {
                JustUsNotificationHelper.CHANNEL_ACTIVITY
            } else {
                JustUsNotificationHelper.CHANNEL_APPROVALS
            }
            val hideContent = LocalReminderStore.isHideNotificationContentSync(localizedContext)
            val displayTitle = if (hideContent) localizedContext.getString(R.string.app_name) else title
            val displayBody = if (hideContent) localizedContext.getString(R.string.notif_hidden_update_body) else body
            if (AppForegroundTracker.isForeground && !AppLockStatusMirror.isAppLocked) {
                InAppNotificationBus.emit(
                    InAppPushBanner(
                        title = displayTitle,
                        body = displayBody,
                        channelId = channelId,
                        isUrgent = false,
                        isReminder = false,
                        listId = if (isActivity) notification.listId else null,
                        itemId = if (isActivity) notification.itemId else null,
                        openRequests = !isActivity,
                    ),
                )
            } else {
                JustUsNotificationHelper.postCollaboratorNotification(localizedContext, notification)
            }
        }
    }

    val sessionUiState by sessionViewModel.sessionState.collectAsStateWithLifecycle()
    val actionState by sessionViewModel.actionState.collectAsStateWithLifecycle()
    val reduceMotion = LocalReduceMotion.current

    when (val state = sessionUiState) {
        UiState.Loading, UiState.Empty -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                JustUsLoadingState()
            }
        }
        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                JustUsErrorState(
                    message = state.detail?.takeIf { it.isNotBlank() }
                        ?: stringResource(state.messageRes),
                    onRetry = sessionViewModel::retryProfileSync,
                )
            }
        }
        is UiState.Success -> {
            val data = state.data
            LaunchedEffect(data.profile.mode) {
                if (data.profile.hasExplicitMode()) {
                    settingsViewModel.setCachedAppMode(data.profile.resolvedMode())
                }
            }
            val postAuthStage = when {
                !data.profile.hasExplicitMode() -> PostAuthStage.MODE_SELECTOR
                !data.profile.onboardingCompleted -> PostAuthStage.ONBOARDING
                else -> PostAuthStage.HOME
            }
            AnimatedContent(
                targetState = postAuthStage,
                transitionSpec = {
                    JustUsMotion.fadeThroughEnter(reduceMotion) togetherWith
                        JustUsMotion.fadeThroughExit(reduceMotion)
                },
                label = "post_auth_stage_transition",
            ) { stage ->
                when (stage) {
                    PostAuthStage.MODE_SELECTOR -> {
                        ModeSelectorScreen(
                            initialMode = AppMode.PARTNER,
                            isSaving = actionState.isSavingMode,
                            errorMessage = actionState.modeError,
                            onContinue = { chosenMode ->
                                settingsViewModel.setCachedAppMode(chosenMode)
                                sessionViewModel.selectInitialMode(chosenMode)
                            },
                        )
                    }
                    PostAuthStage.ONBOARDING -> {
                        OnboardingScreen(
                            userProfile = data.profile,
                            isSaving = actionState.isCompletingOnboarding,
                            errorMessage = actionState.onboardingError,
                            onComplete = sessionViewModel::completeOnboarding,
                        )
                    }
                    PostAuthStage.HOME -> {
                        // Request Android 13+ notification permission once signed in and onboarded
                        LaunchedEffect(uid) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    localizedContext,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (!granted) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        }

                        // Quiet automatic check on app open (at most once every 12 hours) once unlocked
                        LaunchedEffect(
                            isAppLocked,
                            preferences.autoCheckUpdatesOnOpen,
                            preferences.lastUpdateCheckAtMillis,
                        ) {
                            if (!isAppLocked) {
                                updaterViewModel.maybeAutoCheckOnAppOpen(preferences)
                            }
                        }

                        JustUsNavShell(
                            sessionData = data,
                            actionState = actionState,
                            sessionViewModel = sessionViewModel,
                            listsViewModel = listsViewModel,
                            remindersViewModel = remindersViewModel,
                            approvalsViewModel = approvalsViewModel,
                            settingsViewModel = settingsViewModel,
                            updaterViewModel = updaterViewModel,
                            appLockViewModel = appLockViewModel,
                            preferences = preferences,
                            isAppLocked = isAppLocked,
                            activeRefreshRateHz = activeRefreshRateHz,
                            pendingDeepLink = pendingDeepLink,
                            onConsumeDeepLink = onConsumeDeepLink,
                            onSignOut = onSignOut,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Wraps the host Activity context so Activity capabilities (startActivity, theme, window,
 * ActivityResultRegistryOwner, OnBackPressedDispatcherOwner, and findActivity()) stay intact
 * while getResources() serves the overridden English/Arabic locale configuration.
 */
internal class LocalizedContextWrapper(
    base: Context,
    private val localizedResourcesContext: Context,
) : ContextWrapper(base) {
    override fun getResources(): Resources = localizedResourcesContext.resources
}
