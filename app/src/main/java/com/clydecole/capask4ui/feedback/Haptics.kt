package com.clydecole.capask4ui.feedback

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.clydecole.capask4ui.config.SettingsStore

/**
 * Short buzzes: one when the volume-up trigger is accepted, one when an answer arrives.
 *
 * The accessibility service swallows the key before any app sees it, so without a vibration
 * the user has no way to tell a registered press from a missed one — the answer only shows up
 * seconds later.
 *
 * Deliberately unconditional: no DND / ringer check, because the whole point is confirmation
 * and `VIBRATE` needs no runtime permission. Do not switch it to `performHapticFeedback`,
 * which depends on the app having a focused window (we have none while another app is open).
 */
object Haptics {

    /** Anything longer and a "tap" turns into a ring; shorter than this is not felt. */
    private const val MIN_MILLIS = 1L
    private const val MAX_MILLIS = 500L

    /** Short confirmation tick shared by button clicks, switches and segment changes. */
    const val CLICK_MILLIS = 15L

    /** Which 震動 toggle governs a click. */
    enum class ClickKind { Segment, Button, Back }

    fun isEnabled(kind: ClickKind): Boolean = SettingsStore.vibration.let { vibration ->
        when (kind) {
            ClickKind.Segment -> vibration.onSegment
            ClickKind.Button -> vibration.onButton
            ClickKind.Back -> vibration.onBack
        }
    }

    fun click(context: Context, kind: ClickKind) {
        if (isEnabled(kind)) tick(context, CLICK_MILLIS)
    }

    fun tick(context: Context, millis: Long) {
        val duration = millis.coerceIn(MIN_MILLIS, MAX_MILLIS)
        val vibrator = vibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        try {
            vibrator.vibrate(
                VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } catch (_: RuntimeException) {
            // Some OEMs throw when haptics are switched off system-wide; a missing buzz must
            // never take the AI request down with it.
        }
    }

    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
}
