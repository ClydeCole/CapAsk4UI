package com.clydecole.capask4ui.display

import android.app.Activity
import android.os.Build
import android.util.Log
import android.view.Display
import kotlin.math.roundToInt

/**
 * 讀取面板支援的顯示模式，並向系統要求目前解析度下最快的模式。
 *
 * Compose 動畫以時間為基準（`tween` 毫秒、`spring` 物理），所以在 144Hz 面板上只會讓每段動畫
 * 產生更多影格 — 不會改變持續時間。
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

    /** 記錄所有支援的模式與目前使用中的模式。 */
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

    /** 記錄系統目前實際運行的模式。 */
    fun logCurrent(activity: Activity) {
        val current = displayOf(activity)?.mode ?: return
        Log.i(TAG, "now: mode=${current.modeId} @${current.refreshRate}Hz")
    }

    /** 此面板在目前解析度下提供的所有不同刷新率，由高到低。 */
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

    /** 顯示器目前實際的刷新率（整數 Hz）。 */
    fun currentRate(activity: Activity): Int? =
        displayOf(activity)?.mode?.refreshRate?.roundToInt()

    /**
     * 要求指定刷新率。傳 null 代表要求最快的可用模式。
     * 系統仍可能覆蓋這個要求（見 [requestHighest]）。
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
     * 要求目前解析度下可用的最高刷新率。
     *
     * 刻意只篩選目前寬高相符的模式：切到更快但同時改變解析度的模式會讓整個 UI 縮放改變。
     *
     * @return 要求的刷新率；無法讀取顯示器時為 null。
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
