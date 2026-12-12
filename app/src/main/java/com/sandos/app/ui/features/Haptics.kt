package com.sandos.app.ui.features

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

enum class SandosHaptic {
    ADD,
    FREEBIE_UNLOCKED,
    ORDER_PLACED,
    ERROR,
}

/** #21 Custom Haptic Signatures across the Sandos flow. */
fun View.sandosHaptic(kind: SandosHaptic) {
    when (kind) {
        SandosHaptic.ADD -> performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        SandosHaptic.FREEBIE_UNLOCKED -> {
            if (Build.VERSION.SDK_INT >= 30) {
                performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            } else {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
        }
        SandosHaptic.ORDER_PLACED -> {
            if (Build.VERSION.SDK_INT >= 30) {
                performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            } else {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
        }
        SandosHaptic.ERROR -> {
            if (Build.VERSION.SDK_INT >= 30) {
                performHapticFeedback(HapticFeedbackConstants.REJECT)
            } else {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
        }
    }
}
