package com.example.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.ui.UiState
import com.example.data.model.AppMode
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.AppLockTimeout
import com.example.data.preferences.AppTextSize
import com.example.data.preferences.HomeViewMode
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * MVVM ViewModel for app settings:
 * Dynamic color, Light/Dark/System theme, Default home view & remember last view,
 * 4-level text scale, and English/Arabic language.
 */
class SettingsViewModel(
    private val preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    val uiState: StateFlow<UiState<UserPreferences>> = preferencesRepository.userPreferences
        .map<UserPreferences, UiState<UserPreferences>> { UiState.Success(it) }
        .catch { emit(UiState.Error(detail = it.localizedMessage)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading,
        )

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDynamicColor(enabled)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setTextSize(size: AppTextSize) {
        viewModelScope.launch {
            preferencesRepository.setTextSize(size)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setLanguage(language)
        }
    }

    fun setDefaultHomeView(mode: HomeViewMode) {
        viewModelScope.launch {
            preferencesRepository.setDefaultHomeView(mode)
        }
    }

    fun setRememberLastView(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setRememberLastView(enabled)
        }
    }

    fun setLastUsedHomeView(mode: HomeViewMode) {
        viewModelScope.launch {
            preferencesRepository.setLastUsedHomeView(mode)
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAppLockEnabled(enabled)
        }
    }

    fun setAppLockTimeout(timeout: AppLockTimeout) {
        viewModelScope.launch {
            preferencesRepository.setAppLockTimeout(timeout)
        }
    }

    fun setBlockScreenshots(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setBlockScreenshots(enabled)
        }
    }

    fun setRequireAuthForPrivateLists(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setRequireAuthForPrivateLists(enabled)
        }
    }

    fun setHideNotificationContent(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setHideNotificationContent(enabled)
        }
    }

    fun setReduceAnimations(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setReduceAnimations(enabled)
        }
    }

    fun markVersionSeen(versionCode: Int) {
        viewModelScope.launch {
            preferencesRepository.setLastSeenVersionCode(versionCode)
        }
    }

    fun setAutoCheckUpdatesOnOpen(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoCheckUpdatesOnOpen(enabled)
        }
    }

    fun setDailyBackgroundUpdateCheck(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDailyBackgroundUpdateCheck(enabled)
        }
    }

    fun setCachedAppMode(mode: AppMode?) {
        viewModelScope.launch {
            preferencesRepository.setCachedAppMode(mode)
        }
    }

    class Factory(
        private val preferencesRepository: UserPreferencesRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return SettingsViewModel(preferencesRepository) as T
        }
    }
}
