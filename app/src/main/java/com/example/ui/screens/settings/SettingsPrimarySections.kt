package com.example.ui.screens.settings

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.ViewStream
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.motion.rememberReduceMotion
import com.example.data.model.UserNotificationPrefs
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.AppLockTimeout
import com.example.data.preferences.AppTextSize
import com.example.data.preferences.HomeViewMode
import com.example.data.preferences.ThemeMode
import com.example.data.preferences.UserPreferences
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.PartnerColorPicker
import com.example.ui.components.UserTagChip
import com.example.ui.session.SessionData
import com.example.ui.theme.PartnerColorId
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
internal fun AccountSettingsSection(
    sessionData: SessionData,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onOpenModeSheet: () -> Unit,
    onOpenInviteSheet: () -> Unit,
    onRequestSignOut: () -> Unit,
) {
    val profile = sessionData.profile
    val selectedColor = profile.resolvedColorId()
    val isSolo = profile.isSoloMode()
    val partner = sessionData.couple?.otherPartner(profile.uid)
    val modeLabel = stringResource(
        if (isSolo) R.string.mode_solo_title else R.string.mode_partner_title,
    )
    val summary = when {
        isSolo -> "${profile.firstName.ifBlank { profile.displayName }} · $modeLabel"
        partner != null -> "${profile.firstName.ifBlank { profile.displayName }} · ${stringResource(R.string.settings_paired_status, partner.firstName)}"
        else -> "${profile.firstName.ifBlank { profile.displayName }} · $modeLabel"
    }

    ExpandableSettingsSection(
        title = stringResource(R.string.settings_section_account),
        summary = summary,
        icon = Icons.Outlined.AccountCircle,
        expanded = expanded,
        onToggleExpanded = onToggleExpanded,
        testTagPrefix = "account",
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            PartnerAvatar(
                name = profile.firstName.ifBlank { profile.displayName },
                photoUrl = profile.photoUrl,
                colorId = selectedColor,
                size = 54.dp,
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile.displayName.ifBlank { profile.firstName },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = profile.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        SettingsDivider()

        // App mode row (Partner mode / Solo mode)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_app_mode_row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            ) {
                Icon(
                    imageVector = if (isSolo) Icons.Outlined.PersonOutline else Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.settings_app_mode_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = modeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            FilledTonalButton(
                onClick = onOpenModeSheet,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("settings_app_mode_change_button"),
            ) {
                Text(text = stringResource(R.string.settings_app_mode_change))
            }
        }

        if (!isSolo) {
            SettingsDivider()
            if (partner != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.settings_paired_status, partner.firstName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                    )
                    UserTagChip(
                        name = partner.firstName,
                        photoUrl = partner.photoUrl,
                        colorId = partner.colorId,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.settings_unpaired_status),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    FilledTonalButton(
                        onClick = onOpenInviteSheet,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("settings_invite_partner_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PersonAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.invite_card_action))
                    }
                }
            }
        } else if (partner != null) {
            SettingsDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.settings_partner_paused_status, partner.firstName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                )
                UserTagChip(
                    name = partner.firstName,
                    photoUrl = partner.photoUrl,
                    colorId = partner.colorId,
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedButton(
            onClick = onRequestSignOut,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("settings_sign_out_button"),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Logout,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.settings_sign_out))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceSettingsSection(
    preferences: UserPreferences,
    sessionData: SessionData,
    isUpdatingColor: Boolean,
    activeRefreshRateHz: Int,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onDefaultHomeViewChange: (HomeViewMode) -> Unit,
    onRememberLastViewChange: (Boolean) -> Unit,
    onTextSizeChange: (AppTextSize) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onUserColorSelected: (PartnerColorId) -> Unit,
    onReduceAnimationsChange: (Boolean) -> Unit,
) {
    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val systemReduceMotion = rememberReduceMotion()
    val profile = sessionData.profile
    val selectedColor = profile.resolvedColorId()

    val themeLabel = when (preferences.themeMode) {
        ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
        ThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
        ThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
    }
    val dynamicLabel = if (preferences.dynamicColor && supportsDynamicColor) {
        stringResource(R.string.settings_summary_dynamic_on)
    } else {
        stringResource(R.string.settings_summary_dynamic_off)
    }
    val textSizeLabel = when (preferences.textSize) {
        AppTextSize.SMALL -> stringResource(R.string.settings_text_size_small)
        AppTextSize.MEDIUM -> stringResource(R.string.settings_text_size_medium)
        AppTextSize.LARGE -> stringResource(R.string.settings_text_size_large)
        AppTextSize.EXTRA_LARGE -> stringResource(R.string.settings_text_size_extra_large)
    }

    ExpandableSettingsSection(
        title = stringResource(R.string.settings_section_appearance),
        summary = "$themeLabel · $dynamicLabel · $textSizeLabel",
        icon = Icons.Outlined.Palette,
        expanded = expanded,
        onToggleExpanded = onToggleExpanded,
        testTagPrefix = "appearance",
    ) {
        // 1. Theme (System / Light / Dark)
        Text(
            text = stringResource(R.string.settings_theme_mode_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(10.dp))
        val themeOptions = listOf(
            ThemeMode.SYSTEM to R.string.settings_theme_system,
            ThemeMode.LIGHT to R.string.settings_theme_light,
            ThemeMode.DARK to R.string.settings_theme_dark,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            themeOptions.forEachIndexed { index, (mode, labelRes) ->
                SegmentedButton(
                    selected = preferences.themeMode == mode,
                    onClick = { onThemeModeChange(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = themeOptions.size),
                    modifier = Modifier.testTag("settings_theme_${mode.name.lowercase()}"),
                    label = {
                        Text(
                            text = stringResource(labelRes),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }

        SettingsDivider()

        // 2. Dynamic color switch (wallpaper colors, default ON)
        SettingsSwitchRow(
            title = stringResource(R.string.settings_dynamic_color_title),
            subtitle = stringResource(
                if (supportsDynamicColor) {
                    R.string.settings_dynamic_color_subtitle
                } else {
                    R.string.settings_dynamic_color_unavailable
                },
            ),
            checked = preferences.dynamicColor && supportsDynamicColor,
            onCheckedChange = onDynamicColorChange,
            enabled = supportsDynamicColor,
            switchTestTag = "settings_dynamic_color_switch",
        )

        SettingsDivider()

        // 3. Default home view + Remember last view
        Text(
            text = stringResource(R.string.settings_default_home_view_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.settings_default_home_view_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(10.dp))
        val viewOptions = listOf(
            Triple(HomeViewMode.LIST, R.string.home_view_list, Icons.Outlined.ViewStream),
            Triple(HomeViewMode.GRID, R.string.home_view_grid, Icons.Rounded.GridView),
            Triple(HomeViewMode.KEEP, R.string.home_view_keep, Icons.Rounded.Dashboard),
            Triple(HomeViewMode.TIMELINE, R.string.home_view_timeline, Icons.Rounded.CalendarMonth),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            viewOptions.forEach { (mode, labelRes, icon) ->
                FilterChip(
                    selected = preferences.defaultHomeView == mode,
                    onClick = { onDefaultHomeViewChange(mode) },
                    shape = MaterialTheme.shapes.medium,
                    leadingIcon = {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    modifier = Modifier.testTag("settings_default_view_${mode.name.lowercase()}"),
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        SettingsSwitchRow(
            title = stringResource(R.string.settings_remember_last_view_title),
            subtitle = stringResource(R.string.settings_remember_last_view_subtitle),
            checked = preferences.rememberLastView,
            onCheckedChange = onRememberLastViewChange,
            switchTestTag = "settings_remember_last_view_switch",
        )

        SettingsDivider()

        // 4. Text size (4 levels) + live preview sentence
        Text(
            text = stringResource(R.string.settings_text_size_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(10.dp))
        val textSizeOptions = listOf(
            AppTextSize.SMALL to R.string.settings_text_size_small,
            AppTextSize.MEDIUM to R.string.settings_text_size_medium,
            AppTextSize.LARGE to R.string.settings_text_size_large,
            AppTextSize.EXTRA_LARGE to R.string.settings_text_size_extra_large,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            textSizeOptions.forEach { (size, labelRes) ->
                val selected = preferences.textSize == size
                FilterChip(
                    selected = selected,
                    onClick = { onTextSizeChange(size) },
                    shape = MaterialTheme.shapes.medium,
                    label = { Text(text = stringResource(labelRes), style = MaterialTheme.typography.labelLarge) },
                    leadingIcon = if (selected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize),
                            )
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.testTag("settings_text_size_${size.name.lowercase()}"),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_text_size_preview_box"),
        ) {
            Text(
                text = stringResource(R.string.settings_text_size_preview),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }

        SettingsDivider()

        // 5. Language (System / English / العربية)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.Language,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.settings_language_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        val languageOptions = listOf(
            AppLanguage.SYSTEM to R.string.settings_language_system,
            AppLanguage.ENGLISH to R.string.settings_language_english,
            AppLanguage.ARABIC to R.string.settings_language_arabic,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            languageOptions.forEachIndexed { index, (language, labelRes) ->
                SegmentedButton(
                    selected = preferences.language == language,
                    onClick = { onLanguageChange(language) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = languageOptions.size),
                    modifier = Modifier.testTag("settings_language_${language.name.lowercase()}"),
                    label = {
                        Text(
                            text = stringResource(labelRes),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }

        SettingsDivider()

        // 6. User color (12-color fixed palette)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ColorLens,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = stringResource(R.string.settings_user_color_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.settings_partner_palette_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            UserTagChip(
                name = profile.firstName.ifBlank { stringResource(R.string.greeting_fallback_name) },
                photoUrl = profile.photoUrl,
                colorId = selectedColor,
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        PartnerColorPicker(
            selectedColorId = selectedColor,
            onColorSelected = onUserColorSelected,
            enabled = !isUpdatingColor,
        )

        SettingsDivider()

        // 7. Reduce animations switch + Display refresh rate badge
        SettingsSwitchRow(
            title = stringResource(R.string.settings_reduce_animations_title),
            subtitle = if (systemReduceMotion) {
                stringResource(R.string.settings_reduce_animations_system_on)
            } else {
                stringResource(R.string.settings_reduce_animations_subtitle)
            },
            checked = preferences.reduceAnimations || systemReduceMotion,
            onCheckedChange = onReduceAnimationsChange,
            leadingIcon = Icons.Outlined.Animation,
            switchTestTag = "settings_reduce_animations_switch",
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.settings_refresh_rate_title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.settings_refresh_rate_value, activeRefreshRateHz),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun NotificationsSettingsSection(
    notificationPrefs: UserNotificationPrefs,
    hideNotificationContent: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateNotificationPrefs: (UserNotificationPrefs) -> Unit,
    onHideNotificationContentChange: (Boolean) -> Unit,
    onSendTestNotification: () -> Unit,
) {
    var quietPickerTarget by remember { mutableStateOf<SettingsQuietPickerTarget?>(null) }

    val activeTarget = quietPickerTarget
    if (activeTarget != null) {
        val currentMins = if (activeTarget == SettingsQuietPickerTarget.START) {
            notificationPrefs.quietHoursStartMinutes
        } else {
            notificationPrefs.quietHoursEndMinutes
        }
        val pickerState = rememberTimePickerState(
            initialHour = (currentMins / 60).coerceIn(0, 23),
            initialMinute = (currentMins % 60).coerceIn(0, 59),
        )
        AlertDialog(
            onDismissRequest = { quietPickerTarget = null },
            shape = MaterialTheme.shapes.extraLarge,
            confirmButton = {
                TextButton(
                    onClick = {
                        val totalMinutes = pickerState.hour * 60 + pickerState.minute
                        val updated = if (activeTarget == SettingsQuietPickerTarget.START) {
                            notificationPrefs.copy(quietHoursStartMinutes = totalMinutes)
                        } else {
                            notificationPrefs.copy(quietHoursEndMinutes = totalMinutes)
                        }
                        onUpdateNotificationPrefs(updated)
                        quietPickerTarget = null
                    },
                ) { Text(stringResource(R.string.dialog_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { quietPickerTarget = null }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
            text = { TimePicker(state = pickerState) },
        )
    }

    val soundSummary = stringResource(
        if (notificationPrefs.soundEnabled) {
            R.string.settings_notif_summary_sound_on
        } else {
            R.string.settings_notif_summary_sound_off
        },
    )
    val summary = if (notificationPrefs.quietHoursEnabled) {
        val quietPart = stringResource(
            R.string.settings_notif_summary_quiet,
            formatSettingsMinutesOfDay(notificationPrefs.quietHoursStartMinutes),
            formatSettingsMinutesOfDay(notificationPrefs.quietHoursEndMinutes),
        )
        "$soundSummary · $quietPart"
    } else {
        soundSummary
    }

    ExpandableSettingsSection(
        title = stringResource(R.string.settings_notifications_title),
        summary = summary,
        icon = Icons.Outlined.NotificationsActive,
        expanded = expanded,
        onToggleExpanded = onToggleExpanded,
        testTagPrefix = "notifications",
    ) {
        // Sound
        SettingsSwitchRow(
            title = stringResource(R.string.notif_prefs_sound_title),
            subtitle = stringResource(R.string.notif_prefs_sound_desc),
            checked = notificationPrefs.soundEnabled,
            onCheckedChange = { onUpdateNotificationPrefs(notificationPrefs.copy(soundEnabled = it)) },
            leadingIcon = Icons.Outlined.VolumeUp,
            switchTestTag = "settings_notif_sound_switch",
        )

        SettingsDivider()

        // Vibration
        SettingsSwitchRow(
            title = stringResource(R.string.notif_prefs_vibration_title),
            subtitle = stringResource(R.string.notif_prefs_vibration_desc),
            checked = notificationPrefs.vibrationEnabled,
            onCheckedChange = { onUpdateNotificationPrefs(notificationPrefs.copy(vibrationEnabled = it)) },
            leadingIcon = Icons.Outlined.Vibration,
            switchTestTag = "settings_notif_vibration_switch",
        )

        SettingsDivider()

        // Quiet hours + From/To + Urgent bypass
        SettingsSwitchRow(
            title = stringResource(R.string.notif_prefs_quiet_hours_title),
            subtitle = stringResource(R.string.notif_prefs_quiet_hours_desc),
            checked = notificationPrefs.quietHoursEnabled,
            onCheckedChange = { onUpdateNotificationPrefs(notificationPrefs.copy(quietHoursEnabled = it)) },
            leadingIcon = Icons.Outlined.Bedtime,
            leadingIconTint = MaterialTheme.colorScheme.tertiary,
            switchTestTag = "settings_notif_quiet_hours_switch",
        )

        AnimatedVisibility(
            visible = notificationPrefs.quietHoursEnabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { quietPickerTarget = SettingsQuietPickerTarget.START },
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("settings_notif_quiet_from_button"),
                    ) {
                        Text(
                            text = "${stringResource(R.string.notif_prefs_quiet_from)}: ${formatSettingsMinutesOfDay(notificationPrefs.quietHoursStartMinutes)}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = { quietPickerTarget = SettingsQuietPickerTarget.END },
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("settings_notif_quiet_to_button"),
                    ) {
                        Text(
                            text = "${stringResource(R.string.notif_prefs_quiet_to)}: ${formatSettingsMinutesOfDay(notificationPrefs.quietHoursEndMinutes)}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                SettingsSwitchRow(
                    title = stringResource(R.string.notif_prefs_urgent_bypass_title),
                    subtitle = stringResource(R.string.notif_prefs_urgent_bypass_desc),
                    checked = notificationPrefs.allowUrgentInQuietHours,
                    onCheckedChange = { onUpdateNotificationPrefs(notificationPrefs.copy(allowUrgentInQuietHours = it)) },
                    switchTestTag = "settings_notif_urgent_bypass_switch",
                )
            }
        }

        SettingsDivider()

        // Default snooze
        Text(
            text = stringResource(R.string.notif_prefs_default_snooze),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(5, 10, 15, 30, 60).forEach { mins ->
                FilterChip(
                    selected = notificationPrefs.defaultSnoozeMinutes == mins,
                    onClick = { onUpdateNotificationPrefs(notificationPrefs.copy(defaultSnoozeMinutes = mins)) },
                    shape = MaterialTheme.shapes.medium,
                    label = {
                        Text(
                            text = if (mins == 60) {
                                stringResource(R.string.reminder_snooze_hours_option, 1)
                            } else {
                                stringResource(R.string.reminder_snooze_minutes_option, mins)
                            },
                        )
                    },
                    modifier = Modifier.testTag("settings_notif_snooze_$mins"),
                )
            }
        }

        SettingsDivider()

        // Default reminder offset
        Text(
            text = stringResource(R.string.notif_prefs_default_offset),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(0, 10, 30, 60).forEach { offsetMins ->
                FilterChip(
                    selected = notificationPrefs.defaultReminderOffsetMinutes == offsetMins,
                    onClick = {
                        onUpdateNotificationPrefs(
                            notificationPrefs.copy(defaultReminderOffsetMinutes = offsetMins),
                        )
                    },
                    shape = MaterialTheme.shapes.medium,
                    label = {
                        Text(
                            text = when (offsetMins) {
                                0 -> stringResource(R.string.notif_prefs_offset_at_due)
                                60 -> stringResource(R.string.notif_prefs_offset_hours, 1)
                                else -> stringResource(R.string.notif_prefs_offset_minutes, offsetMins)
                            },
                        )
                    },
                    modifier = Modifier.testTag("settings_notif_offset_$offsetMins"),
                )
            }
        }

        SettingsDivider()

        // Hide notification content
        SettingsSwitchRow(
            title = stringResource(R.string.settings_hide_notif_content_title),
            subtitle = stringResource(R.string.settings_hide_notif_content_subtitle),
            checked = hideNotificationContent,
            onCheckedChange = onHideNotificationContentChange,
            leadingIcon = Icons.Outlined.VisibilityOff,
            switchTestTag = "settings_hide_notif_content_switch",
        )

        SettingsDivider()

        // Test notification button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_notif_test_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.settings_notif_test_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(
                onClick = onSendTestNotification,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .height(44.dp)
                    .testTag("settings_test_notification_button"),
            ) {
                Text(text = stringResource(R.string.settings_notif_test_button))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SecuritySettingsSection(
    preferences: UserPreferences,
    securityFeedbackMessage: String?,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleAppLock: (Boolean) -> Unit,
    onAppLockTimeoutChange: (AppLockTimeout) -> Unit,
    onTogglePrivateListLock: (Boolean) -> Unit,
    onBlockScreenshotsChange: (Boolean) -> Unit,
) {
    val summaryParts = buildList {
        add(
            stringResource(
                if (preferences.appLockEnabled) {
                    R.string.settings_security_summary_locked
                } else {
                    R.string.settings_security_summary_unlocked
                },
            ),
        )
        if (preferences.requireAuthForPrivateLists) {
            add(stringResource(R.string.settings_security_summary_private_locked))
        }
    }

    ExpandableSettingsSection(
        title = stringResource(R.string.settings_section_security),
        summary = summaryParts.joinToString(" · "),
        icon = Icons.Outlined.Shield,
        expanded = expanded,
        onToggleExpanded = onToggleExpanded,
        testTagPrefix = "security",
    ) {
        if (!securityFeedbackMessage.isNullOrBlank()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
                    .testTag("settings_security_feedback"),
            ) {
                Text(
                    text = securityFeedbackMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }

        // 1. Lock app switch
        SettingsSwitchRow(
            title = stringResource(R.string.settings_app_lock_title),
            subtitle = stringResource(R.string.settings_app_lock_subtitle),
            checked = preferences.appLockEnabled,
            onCheckedChange = onToggleAppLock,
            switchTestTag = "settings_app_lock_switch",
        )

        AnimatedVisibility(
            visible = preferences.appLockEnabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                Text(
                    text = stringResource(R.string.settings_app_lock_timeout_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                val timeoutOptions = listOf(
                    AppLockTimeout.IMMEDIATELY to R.string.settings_app_lock_timeout_immediately,
                    AppLockTimeout.THIRTY_SECONDS to R.string.settings_app_lock_timeout_30s,
                    AppLockTimeout.ONE_MINUTE to R.string.settings_app_lock_timeout_1m,
                    AppLockTimeout.FIVE_MINUTES to R.string.settings_app_lock_timeout_5m,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    timeoutOptions.forEach { (timeout, labelRes) ->
                        val selected = preferences.appLockTimeout == timeout
                        FilterChip(
                            selected = selected,
                            onClick = { onAppLockTimeoutChange(timeout) },
                            shape = MaterialTheme.shapes.medium,
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                                    )
                                }
                            } else {
                                null
                            },
                            label = {
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            modifier = Modifier.testTag("settings_lock_timeout_${timeout.name.lowercase()}"),
                        )
                    }
                }
            }
        }

        SettingsDivider()

        // 2. Require authentication to open private lists
        SettingsSwitchRow(
            title = stringResource(R.string.settings_private_list_lock_title),
            subtitle = stringResource(R.string.settings_private_list_lock_subtitle),
            checked = preferences.requireAuthForPrivateLists,
            onCheckedChange = onTogglePrivateListLock,
            switchTestTag = "settings_private_list_lock_switch",
        )

        SettingsDivider()

        // 3. Block screenshots
        SettingsSwitchRow(
            title = stringResource(R.string.settings_block_screenshots_title),
            subtitle = stringResource(R.string.settings_block_screenshots_subtitle),
            checked = preferences.blockScreenshots,
            onCheckedChange = onBlockScreenshotsChange,
            switchTestTag = "settings_block_screenshots_switch",
        )
    }
}

private enum class SettingsQuietPickerTarget { START, END }

private fun formatSettingsMinutesOfDay(totalMinutes: Int): String {
    val safe = totalMinutes.coerceIn(0, 1439)
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, safe / 60)
        set(Calendar.MINUTE, safe % 60)
    }
    return SimpleDateFormat("h:mm a", Locale.getDefault()).format(cal.time)
}
