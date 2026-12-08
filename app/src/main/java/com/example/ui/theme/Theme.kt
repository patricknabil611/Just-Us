package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.core.motion.LocalReduceMotion
import com.example.core.motion.rememberReduceMotion
import com.example.data.preferences.AppTextSize
import com.example.data.preferences.ThemeMode

val LocalAppTextSize = compositionLocalOf { AppTextSize.MEDIUM }

@Composable
fun JustUsTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    textSize: AppTextSize = AppTextSize.MEDIUM,
    isArabic: Boolean = false,
    reduceAnimations: Boolean = false,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = when {
        dynamicColor && supportsDynamicColor -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> JustUsDarkColorScheme
        else -> JustUsLightColorScheme
    }

    val typography = remember(textSize, isArabic) {
        createJustUsTypography(textSize = textSize, isArabic = isArabic)
    }

    val partnerColors = remember(colorScheme.primary, darkTheme) {
        buildHarmonizedPartnerPalette(
            schemePrimary = colorScheme.primary,
            darkTheme = darkTheme,
        )
    }

    val systemReduceMotion = rememberReduceMotion()
    val reduceMotion = systemReduceMotion || reduceAnimations

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val tonalNotesColors = if (darkTheme) DarkTonalNotesColors else LightTonalNotesColors

    CompositionLocalProvider(
        LocalPartnerColors provides partnerColors,
        LocalTonalNotesColors provides tonalNotesColors,
        LocalAppTextSize provides textSize,
        LocalReduceMotion provides reduceMotion,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = JustUsShapes,
            content = content,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
