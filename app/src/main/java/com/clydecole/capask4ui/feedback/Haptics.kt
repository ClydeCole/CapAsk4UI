package com.clydecole.capask4ui.feedback

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.clydecole.capask4ui.config.SettingsStore

/**
 * 短震動：音量鍵觸發被接受時一次，答案送達時一次。
 *
 * 無障礙服務會在任何 App 看到按鍵之前就吃掉它，所以沒有震動的話，使用者根本分不出按鍵
 * 有沒有被接收 — 答案要幾秒後才會出現。
 *
 * 刻意無條件震動：不檢查勿擾模式／鈴聲音量，因為重點就是確認回饋，而 `VIBRATE` 不需要
 * 執行期權限。不要改成 `performHapticFeedback`，那需要 App 有取得焦點的視窗
 * （在其他 App 開啟時我們沒有）。
 */
object Haptics {

    /** 再長一點「點一下」就變成響鈴；比這個更短則感覺不到。 */
    private const val MIN_MILLIS = 1L
    private const val MAX_MILLIS = 500L

    /** 按鈕點擊、開關與分段選擇共用的短確認震動。 */
    const val CLICK_MILLIS = 15L

    /** 哪一個震動開關控制這種點擊。 */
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
            // 有些 OEM 在系統層關閉觸覺回饋時會擲例外；少了震動絕不能
            // 連帶讓 AI 請求失敗。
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
