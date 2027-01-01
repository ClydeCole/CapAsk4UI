package com.clydecole.capask4ui.display

import android.app.Activity
import android.os.Build
import android.util.Log
import android.view.Display
import kotlin.math.roundToInt

/**
 * Reads the display modes the panel supports and asks the system for the fastest one
 * at the current resolution.
 *
 * Compose animations are time based (`tween` milliseconds, `spring` physics), so running
 * on a 144Hz panel only produces more frames per animation — it does not change duration.
 */
object RefreshRate {

    private const val TAG = "CapAskDisplay"

    private fun displayOf(activity: Activity): Display? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay
        }

    /** Logs every supported mode and the one currently active. */
    fun logModes(activity: Activity) {
        val display = displayOf(activity) ?: return
        val current = display.mode
        Log.i(
            TAG,
            "current: mode=${current.modeId} " +
                "${current.physicalWidth}x${current.physicalHeight}@${current.refreshRate}Hz"
        )
        display.supportedModes
            .sortedBy { it.refreshRate }
            .forEach { mode ->
                Log.i(
                    TAG,
                    "mode ${mode.modeId}: " +
                        "${mode.physicalWidth}x${mode.physicalHeight}@${mode.refreshRate}Hz"
                )
            }
    }

    /** Logs the mode the system is actually running right now. */
    fun logCurrent(activity: Activity) {
        val current = displayOf(activity)?.mode ?: return
        Log.i(TAG, "now: mode=${current.modeId} @${current.refreshRate}Hz")
    }

    /** Every distinct refresh rate this panel offers at the current resolution, highest first. */
    fun availableRates(activity: Activity): List<Int> {
        val display = displayOf(activity) ?: return emptyList()
        val current = display.mode
        return display.supportedModes
            .filter {
                it.physicalWidth == current.physicalWidth &&
                    it.physicalHeight == current.physicalHeight
            }
            .map { it.refreshRate.roundToInt() }
            .distinct()
            .sortedDescending()
    }

    /** The refresh rate the display is running at right now, in whole Hz. */
    fun currentRate(activity: Activity): Int? =
        displayOf(activity)?.mode?.refreshRate?.roundToInt()

    /**
     * Asks for a specific refresh rate. Pass null to request the fastest available mode.
     * The system may still override the request (see [requestHighest]).
     */
    fun requestRate(activity: Activity, hz: Int?): Int? {
        if (hz == null) {
            requestHighest(activity)
            return null
        }
        val display = displayOf(activity) ?: return null
        val current = display.mode
        val target = display.supportedModes
            .filter {
                it.physicalWidth == current.physicalWidth &&
                    it.physicalHeight == current.physicalHeight &&
                    it.refreshRate.roundToInt() == hz
            }
            .maxByOrNull { it.refreshRate }
            ?: return requestRate(activity, hz = null)

        val attributes = activity.window.attributes
        @Suppress("DEPRECATION")
        attributes.preferredDisplayModeId = target.modeId
        activity.window.attributes = attributes
        Log.i(TAG, "requested ${hz}Hz (mode ${target.modeId})")
        return hz
    }

    /**
     * Requests the highest refresh rate available at the current resolution.
     *
     * Modes are filtered to the current width/height on purpose: switching to a faster
     * mode that also changes resolution would resize the whole UI.
     *
     * @return the requested refresh rate, or null when the display could not be read.
     */
    fun requestHighest(activity: Activity): Float? {
        val display = displayOf(activity) ?: return null
        val current = display.mode

        val fastest = display.supportedModes
            .filter {
                it.physicalWidth == current.physicalWidth &&
                    it.physicalHeight == current.physicalHeight
            }
            .maxByOrNull { it.refreshRate }
            ?: return null

        if (fastest.modeId == current.modeId) {
            Log.i(TAG, "already at highest mode (${fastest.refreshRate}Hz)")
            return fastest.refreshRate
        }

        val attributes = activity.window.attributes
        @Suppress("DEPRECATION")
        attributes.preferredDisplayModeId = fastest.modeId
        activity.window.attributes = attributes

        Log.i(TAG, "requested mode ${fastest.modeId} (${fastest.refreshRate}Hz)")
        return fastest.refreshRate
    }
}
