package com.clydecole.capask4ui.service

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.ai.AiClient
import com.clydecole.capask4ui.capture.ScreenshotCapturer
import com.clydecole.capask4ui.capture.TextExtractor
import com.clydecole.capask4ui.config.AppConfig
import com.clydecole.capask4ui.config.AppResources
import com.clydecole.capask4ui.config.KeyAction
import com.clydecole.capask4ui.config.KeyBinding
import com.clydecole.capask4ui.config.KeyBindings
import com.clydecole.capask4ui.config.SettingsStore
import com.clydecole.capask4ui.feedback.Haptics
import com.clydecole.capask4ui.history.AskHistoryStore
import com.clydecole.capask4ui.history.AskRecord
import com.clydecole.capask4ui.history.AskSessionStore
import com.clydecole.capask4ui.logging.Diagnostics
import com.clydecole.capask4ui.notify.Notifier
import java.net.URI
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/**
 * 把音量鍵手勢轉換成 AI 請求。
 *
 * 短按／長按／雙擊在**每個**按鍵事件都會從 [SettingsStore.keyBindings] 重新讀取，所以設定頁
 * 的變更在下一次按鍵就生效，不必重啟服務。
 *
 * 手勢規則（見 [handleDown] / [handleUp]）：
 * - 按住 [KeyBindings.LONG_PRESS_MILLIS] 會在**手指還按著時**就觸發長按綁定並震動，
 *   這是告訴使用者可以放開的訊號。
 * - 提早放開就是短按。短按在放開時觸發 — 但若綁定了雙擊，就必須等
 *   [KeyBindings.doublePressMillis]，確認沒有第二次點擊。
 * - 在這個視窗內再按一次，會取消待決的單擊並執行雙擊綁定。
 *
 * 每個判斷也都會寫入 [Diagnostics]。那份日誌只有中繼資料：按鍵名稱、動作名稱、耗時與長度。
 * 絕不能包含螢幕文字、答案或 API key。
 */
class CapAskAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val busy = Mutex()
    private val ai = AiClient()

    /** 每顆實體按鍵一個狀態機，讓兩顆音量鍵不會互相干擾。 */
    private val gestures = HashMap<Int, Gesture>()

    private fun gestureFor(keyCode: Int): Gesture = gestures.getOrPut(keyCode) { Gesture() }

    private class Gesture {
        /**
         * 每次按鍵都遞增。計時器只會為啟動它的那次按鍵觸發，所以過期的長按／待決單擊工作
         * 絕不會作用在較新的手勢上。
         */
        var pressToken = 0L

        /** 串起同一次按鍵的所有日誌行；雙擊會沿用第一次按鍵的 id。 */
        var trace = 0L

        /** 這條 trace 第一次按下的 uptime，用於給使用者看的總耗時。 */
        var gestureStartedAt = 0L

        /** 最後一次按下的 uptime，用於 `held_ms` 欄位。 */
        var downAt = 0L

        var longFired = false
        var longJob: Job? = null

        /** 短按完成後等待雙擊視窗時設定。 */
        var pendingSingle: Job? = null

        /** 雙擊的第二次按下進行中時為 true。 */
        var doubleCandidate = false
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        SettingsStore.init(this)
        Diagnostics.init(this)
        AskHistoryStore.init(this)
        Notifier.ensureChannel(this)
        Diagnostics.event(
            "service_connected",
            "bindings" to SettingsStore.keyBindings.summary(),
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        Diagnostics.warn("service_interrupted")
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        if (keyCode != KeyEvent.KEYCODE_VOLUME_UP && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return false
        }

        val bindings = SettingsStore.keyBindings
        val volumeUp = keyCode == KeyEvent.KEYCODE_VOLUME_UP

        // 沒有綁定 -> 交給系統處理（音量仍然可用）。只記錄第一次
        // 按下：否則 repeat 與對應的放開會把日誌檔灌爆。
        if (!bindings.intercepts(volumeUp)) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                Diagnostics.debug(
                    "key_passthrough",
                    "key" to keyName(volumeUp),
                    "reason" to "not_bound",
                )
            }
            return false
        }

        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) handleDown(volumeUp, bindings)
            KeyEvent.ACTION_UP -> handleUp(volumeUp, bindings)
        }

        // 吃掉已綁定按鍵的所有事件，包含 repeat 與最後的放開，讓系統
        // 不會同時改變音量。
        return true
    }

    private fun handleDown(volumeUp: Boolean, bindings: KeyBindings) {
        val gesture = gestureFor(keyCodeOf(volumeUp))
        val now = SystemClock.uptimeMillis()
        // 雙擊視窗內的第二次按下是同一手勢的後半段，所以
        // 沿用第一次按下的 trace id 與開始時間。
        val trace = if (gesture.pendingSingle != null) {
            gesture.trace
        } else {
            Diagnostics.newTrace().also {
                gesture.trace = it
                gesture.gestureStartedAt = now
            }
        }
        gesture.downAt = now
        val token = ++gesture.pressToken
        gesture.longFired = false
        gesture.longJob?.cancel()
        gesture.longJob = null

        Diagnostics.debug(
            trace,
            "key_down",
            "key" to keyName(volumeUp),
            "bindings" to bindings.summary(),
        )

        // 雙擊視窗內的第二次按下：這是雙擊，不是又一次單擊。
        if (gesture.pendingSingle != null) {
            gesture.pendingSingle?.cancel()
            gesture.pendingSingle = null
            gesture.doubleCandidate = true
            Diagnostics.debug(trace, "double_candidate")
        } else {
            gesture.doubleCandidate = false
        }

        val long = bindings.long(volumeUp)
        if (long.enabled) {
            Diagnostics.debug(
                trace,
                "gesture_arm",
                "long" to long.action.name,
                "delay_ms" to KeyBindings.LONG_PRESS_MILLIS,
            )
            gesture.longJob = scope.launch {
                delay(KeyBindings.LONG_PRESS_MILLIS.toLong())
                if (gesture.pressToken != token) return@launch
                gesture.longFired = true
                Diagnostics.event(
                    trace,
                    "gesture_fire",
                    "gesture" to "long",
                    "action" to long.action.name,
                )
                // 按鍵還按著時就觸發；震動告訴使用者可以放開。
                dispatch(trace, long.action, gesture.gestureStartedAt)
            }
        }
    }

    private fun handleUp(volumeUp: Boolean, bindings: KeyBindings) {
        val gesture = gestureFor(keyCodeOf(volumeUp))
        val gestureStartedAt = gesture.gestureStartedAt
        val heldMs = if (gesture.downAt > 0L) {
            SystemClock.uptimeMillis() - gesture.downAt
        } else {
            -1L
        }
        Diagnostics.debug(
            gesture.trace,
            "key_up",
            "key" to keyName(volumeUp),
            "held_ms" to heldMs,
            "long_fired" to gesture.longFired,
            "double" to gesture.doubleCandidate,
        )
        gesture.downAt = 0L
        gesture.longJob?.cancel()
        gesture.longJob = null

        // 長按動作已經執行了；這次放開不能再算成短按。
        if (gesture.longFired) {
            gesture.longFired = false
            gesture.doubleCandidate = false
            Diagnostics.debug(gesture.trace, "gesture_skip", "reason" to "long_already_fired")
            return
        }

        val short = bindings.short(volumeUp)
        val double = bindings.double(volumeUp)

        // 雙擊的第二次按下：在放開時觸發。
        if (gesture.doubleCandidate) {
            gesture.doubleCandidate = false
            if (double.enabled) {
                Diagnostics.event(
                    gesture.trace,
                    "gesture_fire",
                    "gesture" to "double",
                    "action" to double.action.name,
                )
                dispatch(gesture.trace, double.action, gestureStartedAt)
            } else {
                Diagnostics.debug(gesture.trace, "gesture_skip", "reason" to "double_off")
            }
            return
        }

        if (double.enabled) {
            // 等完視窗才確定是「單擊」。只有這條路徑會增加延遲。
            val token = gesture.pressToken
            Diagnostics.debug(
                gesture.trace,
                "pending_single",
                "wait_ms" to bindings.doublePressMillis,
            )
            gesture.pendingSingle = scope.launch {
                delay(bindings.doublePressMillis.toLong())
                if (gesture.pressToken != token) {
                    Diagnostics.debug(gesture.trace, "pending_cancelled")
                    return@launch
                }
                gesture.pendingSingle = null
                if (short.enabled) {
                    Diagnostics.event(
                        gesture.trace,
                        "gesture_fire",
                        "gesture" to "short",
                        "action" to short.action.name,
                    )
                    dispatch(gesture.trace, short.action, gestureStartedAt)
                } else {
                    Diagnostics.debug(gesture.trace, "gesture_skip", "reason" to "short_off")
                }
            }
        } else if (short.enabled) {
            Diagnostics.event(
                gesture.trace,
                "gesture_fire",
                "gesture" to "short",
                "action" to short.action.name,
            )
            dispatch(gesture.trace, short.action, gestureStartedAt)
        } else {
            Diagnostics.debug(gesture.trace, "gesture_skip", "reason" to "short_off")
        }
    }

    private fun dispatch(trace: Long, action: KeyAction, gestureStartedAt: Long) {
        Diagnostics.debug(trace, "dispatch", "action" to action.name)
        when (action) {
            KeyAction.NONE -> Diagnostics.event(trace, "action_none")
            KeyAction.XML -> request(trace, KeyAction.XML, gestureStartedAt) { run ->
                askFromText(trace, run)
            }
            KeyAction.SCREENSHOT -> request(
                trace,
                KeyAction.SCREENSHOT,
                gestureStartedAt,
            ) { run ->
                askFromScreenshot(trace, run)
            }
        }
    }

    /**
     * 一次最多執行一個請求。震動在這裡發生，也就是動作真正被接受的那一刻：
     * 因為已有請求在跑而被丟棄的按鍵，不能讓使用者覺得有反應。
     *
     * 同一個 run 物件會收集 UI 需要的資料（輸入、答案、各階段耗時），並在 `finally`
     * 發佈到 [AskSessionStore]，所以失敗的請求仍然可以檢視。
     */
    private fun request(
        trace: Long,
        mode: KeyAction,
        gestureStartedAt: Long,
        block: suspend (AskRun) -> Unit,
    ) {
        scope.launch {
            if (!busy.tryLock()) {
                Diagnostics.warn(trace, "request_skip", "reason" to "busy")
                return@launch
            }

            val modeName = if (mode == KeyAction.SCREENSHOT) "IMAGE" else "XML"
            val run = AskRun(
                mode = mode,
                createdAt = System.currentTimeMillis(),
            )
            val requestStartedAt = SystemClock.uptimeMillis()
            run.gestureMs = if (gestureStartedAt > 0L) {
                requestStartedAt - gestureStartedAt
            } else {
                0L
            }
            Diagnostics.event(trace, "request_start", "mode" to modeName)
            try {
                SettingsStore.vibration.let { vibration ->
                    if (vibration.onTrigger) {
                        Diagnostics.debug(
                            trace,
                            "vibrate",
                            "trigger_ms" to vibration.triggerMillis,
                        )
                        Haptics.tick(this@CapAskAccessibilityService, vibration.triggerMillis.toLong())
                    }
                }
                block(run)
            } catch (t: Throwable) {
                if (run.error == null) {
                    run.error = t.message ?: t.javaClass.simpleName
                }
                Diagnostics.error(trace, "request_error", t, "mode" to modeName)
                notifyUser(
                    trace,
                    AppResources.string(R.string.notify_error_title),
                    t.message ?: t.javaClass.simpleName,
                )
            } finally {
                val finishedAt = SystemClock.uptimeMillis()
                val totalMs = if (gestureStartedAt > 0L) {
                    finishedAt - gestureStartedAt
                } else {
                    finishedAt - requestStartedAt
                }
                val record = run.toRecord(totalMs)
                AskSessionStore.publish(record)
                AskHistoryStore.saveAsync(record)
                busy.unlock()
            }
        }
    }

    /** 一次請求的可變欄位；完成後變成不可變的 [AskRecord]。 */
    private class AskRun(
        val mode: KeyAction,
        val createdAt: Long,
    ) {
        var inputText: String? = null
        var imageJpeg: ByteArray? = null
        var imageWidth = 0
        var imageHeight = 0
        var imageBytes = 0
        var answer: String? = null
        var error: String? = null
        var gestureMs = 0L
        var captureMs = 0L
        var aiMs = 0L
    }

    private fun AskRun.toRecord(totalMs: Long): AskRecord = AskRecord(
        id = System.currentTimeMillis(),
        createdAt = createdAt,
        mode = mode,
        inputText = inputText,
        imageJpeg = imageJpeg,
        imageWidth = imageWidth,
        imageHeight = imageHeight,
        imageBytes = imageBytes,
        answer = answer,
        error = error,
        model = AppConfig.model,
        host = hostOf(AppConfig.baseUrl),
        gestureMs = gestureMs,
        captureMs = captureMs,
        aiMs = aiMs,
        totalMs = totalMs,
        inputChars = inputText?.length ?: 0,
        answerChars = answer?.length ?: 0,
    )

    private suspend fun askFromText(trace: Long, run: AskRun) {
        val captureStarted = SystemClock.uptimeMillis()
        val text = TextExtractor.extract(this)
        run.inputText = text
        run.captureMs = SystemClock.uptimeMillis() - captureStarted
        Diagnostics.event(
            trace,
            "capture_text",
            "chars" to text.length,
            "elapsed_ms" to run.captureMs,
        )

        if (text.isBlank()) {
            val noText = AppResources.string(R.string.error_no_screen_text)
            run.error = noText
            Diagnostics.warn(
                trace,
                "capture_empty",
                "reason" to "no_accessible_text",
                "chars" to 0,
            )
            notifyUser(trace, "CapAsk", noText)
            return
        }

        val aiStarted = SystemClock.uptimeMillis()
        Diagnostics.event(
            trace,
            "ai_start",
            "mode" to "XML",
            "model" to AppConfig.model,
            "host" to hostOf(AppConfig.baseUrl),
        )
        val answer = try {
            ai.ask(text)
        } catch (t: Throwable) {
            run.aiMs = SystemClock.uptimeMillis() - aiStarted
            Diagnostics.error(trace, "ai_error", t, "mode" to "XML")
            throw t
        }
        run.aiMs = SystemClock.uptimeMillis() - aiStarted
        run.answer = answer
        Diagnostics.event(
            trace,
            "ai_done",
            "mode" to "XML",
            "elapsed_ms" to run.aiMs,
            "answer_chars" to answer.length,
        )
        notifyUser(trace, AppResources.string(R.string.logs_ai_reply), answer)
    }

    private suspend fun askFromScreenshot(trace: Long, run: AskRun) {
        val captureStarted = SystemClock.uptimeMillis()
        val capture = try {
            ScreenshotCapturer.capture(this)
        } catch (t: Throwable) {
            Diagnostics.error(trace, "capture_error", t, "mode" to "IMAGE")
            throw t
        }
        run.imageJpeg = capture.jpeg
        run.imageWidth = capture.width
        run.imageHeight = capture.height
        run.imageBytes = capture.bytes
        run.captureMs = SystemClock.uptimeMillis() - captureStarted
        Diagnostics.event(
            trace,
            "capture_image",
            "width" to capture.width,
            "height" to capture.height,
            "bytes" to capture.bytes,
            "elapsed_ms" to run.captureMs,
        )

        val aiStarted = SystemClock.uptimeMillis()
        Diagnostics.event(
            trace,
            "ai_start",
            "mode" to "IMAGE",
            "model" to AppConfig.model,
            "host" to hostOf(AppConfig.baseUrl),
        )
        val answer = try {
            ai.askImage(capture.jpeg)
        } catch (t: Throwable) {
            run.aiMs = SystemClock.uptimeMillis() - aiStarted
            Diagnostics.error(trace, "ai_error", t, "mode" to "IMAGE")
            throw t
        }
        run.aiMs = SystemClock.uptimeMillis() - aiStarted
        run.answer = answer
        Diagnostics.event(
            trace,
            "ai_done",
            "mode" to "IMAGE",
            "elapsed_ms" to run.aiMs,
            "answer_chars" to answer.length,
        )
        notifyUser(trace, AppResources.string(R.string.logs_ai_reply), answer)
    }

    /**
     * 記錄通知已送出。實際是否看得到取決於權限／頻道／勿擾狀態，
     * 那些由 [Notifier] 另外處理。
     */
    private fun notifyUser(trace: Long, title: String, message: String) {
        Diagnostics.event(
            trace,
            "notify",
            "title" to title,
            "message_chars" to message.length,
        )
        Notifier.notify(this, title, message)
    }

    private fun keyCodeOf(volumeUp: Boolean): Int =
        if (volumeUp) KeyEvent.KEYCODE_VOLUME_UP else KeyEvent.KEYCODE_VOLUME_DOWN

    private fun keyName(volumeUp: Boolean): String =
        if (volumeUp) "VOLUME_UP" else "VOLUME_DOWN"

    /** 只記主機，不記完整端點（路徑可能辨識出私人代理）。 */
    private fun hostOf(baseUrl: String): String = runCatching {
        URI(baseUrl).host ?: "unknown"
    }.getOrDefault("unknown")

    /** 精簡的 `bindings=` 欄位，讓一行就能看出服務會攔截哪些手勢。 */
    private fun KeyBindings.summary(): String =
        "up:[short=${shortUp.summary()},long=${longUp.summary()},double=${doubleUp.summary()}]" +
            " down:[short=${shortDown.summary()},long=${longDown.summary()},double=${doubleDown.summary()}]"

    private fun KeyBinding.summary(): String = if (enabled) action.name else "off"

    override fun onDestroy() {
        Diagnostics.event("service_destroyed")
        scope.cancel()
        super.onDestroy()
    }
}
