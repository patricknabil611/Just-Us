package com.example.core.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Consistent light tactile feedback helpers across checkboxes, toggles, swipe actions, and drags.
 * Uses Android's native [HapticFeedbackConstants] so user system haptic preferences are respected.
 */
object JustUsHaptics {

    /** Crisp light tick for checkboxes, switches, and segmented controls. */
    fun lightTap(view: View) {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            HapticFeedbackConstants.KEYBOARD_TAP
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(constant)
    }

    /** Gentle confirmation tap for swipe-to-done, swipe-to-delete, and primary completions. */
    fun confirm(view: View) {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        view.performHapticFeedback(constant)
    }

    /** Subtle long-press feedback for drag-to-reorder and multi-selection entry. */
    fun dragStart(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
}
