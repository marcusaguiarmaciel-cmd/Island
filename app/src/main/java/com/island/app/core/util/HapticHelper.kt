package com.island.app.core.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Provides subtle iOS-like haptic ticks using Android's predefined linear actuator effects
 * (ideal for the X-axis haptic motor on Samsung Galaxy S26).
 */
class HapticHelper(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun lightTap() {
        performPredefined(
            predefinedEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.EFFECT_TICK
            } else {
                0
            },
            fallbackMs = 10L,
            fallbackAmplitude = 60
        )
    }

    fun expandConfirm() {
        performPredefined(
            predefinedEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.EFFECT_CLICK
            } else {
                0
            },
            fallbackMs = 16L,
            fallbackAmplitude = 110
        )
    }

    fun dismissPop() {
        performPredefined(
            predefinedEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                VibrationEffect.EFFECT_HEAVY_CLICK
            } else {
                0
            },
            fallbackMs = 20L,
            fallbackAmplitude = 140
        )
    }

    private fun performPredefined(
        predefinedEffect: Int,
        fallbackMs: Long,
        fallbackAmplitude: Int
    ) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vib.vibrate(VibrationEffect.createPredefined(predefinedEffect))
            } else {
                vib.vibrate(VibrationEffect.createOneShot(fallbackMs, fallbackAmplitude))
            }
        }
    }
}
