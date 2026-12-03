package com.example.core.display

import android.app.Activity
import android.content.Context
import android.os.Build
import android.view.Display
import android.view.WindowManager
import kotlin.math.roundToInt

/**
 * Configures the Activity window to prefer the highest supported display refresh rate
 * (e.g. 90 Hz / 120 Hz / 144 Hz) at the current physical screen resolution.
 */
object HighRefreshRateHelper {

    /**
     * Requests the highest refresh rate [Display.Mode] matching the display's current
     * physical dimensions. Safe to call in [Activity.onCreate] and [Activity.onResume].
     */
    fun applyHighestRefreshRate(activity: Activity): Int {
        val display = getDisplayCompat(activity) ?: return DEFAULT_REFRESH_RATE_HZ
        val currentMode = display.mode ?: return display.refreshRate.roundToInt().coerceAtLeast(DEFAULT_REFRESH_RATE_HZ)
        val supportedModes = display.supportedModes

        if (supportedModes.isNullOrEmpty()) {
            return currentMode.refreshRate.roundToInt().coerceAtLeast(DEFAULT_REFRESH_RATE_HZ)
        }

        val bestMode = supportedModes
            .filter { mode ->
                mode.physicalWidth == currentMode.physicalWidth &&
                    mode.physicalHeight == currentMode.physicalHeight
            }
            .maxByOrNull { it.refreshRate }
            ?: currentMode

        val window = activity.window ?: return bestMode.refreshRate.roundToInt()
        val attributes = window.attributes
        if (attributes.preferredDisplayModeId != bestMode.modeId ||
            attributes.preferredRefreshRate != bestMode.refreshRate
        ) {
            attributes.preferredDisplayModeId = bestMode.modeId
            attributes.preferredRefreshRate = bestMode.refreshRate
            window.attributes = attributes
        }

        return bestMode.refreshRate.roundToInt().coerceAtLeast(DEFAULT_REFRESH_RATE_HZ)
    }

    /**
     * Returns the currently active or highest negotiated refresh rate in Hz.
     */
    fun getActiveRefreshRateHz(context: Context): Int {
        val display = getDisplayCompat(context) ?: return DEFAULT_REFRESH_RATE_HZ
        val rate = display.mode?.refreshRate ?: display.refreshRate
        return rate.roundToInt().coerceAtLeast(DEFAULT_REFRESH_RATE_HZ)
    }

    @Suppress("DEPRECATION")
    private fun getDisplayCompat(context: Context): Display? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                context.display
            } catch (_: UnsupportedOperationException) {
                (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay
            }
        } else {
            (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay
        }
    }

    private const val DEFAULT_REFRESH_RATE_HZ = 60
}
