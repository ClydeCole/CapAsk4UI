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
 * Turns volume-key gestures into an AI request.
 *
 * 短按 / 長按 / 雙擊 are read from [SettingsStore.keyBindings] on **every** event, so a change on
 * the settings screen applies on the next press without restarting the service.
 *
 * Gesture rules (see [handleDown] / [handleUp]):
 * - Holding for [KeyBindings.LONG_PRESS_MILLIS] fires the long-press binding **while the finger
 *   is still down** and buzzes, which is the user's signal that they can let go.
 * - Releasing earlier is a short press. It fires on release — except when 雙擊 is bound, where it
 *   has to wait [KeyBindings.doublePressMillis] to make sure no second tap follows.
 * - A second press inside that window cancels the pending single and runs the double binding.
 *
 * Every decision is also written to [Diagnostics]. That log is metadata only: key names, action
 * names, durations and lengths. It must never contain screen text, answers or the API key.
 */
class CapAskAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val busy = Mutex()
    private val ai = AiClient()

    /** One state machine per physical key, so the two volume keys cannot interfere. */
    private val gestures = HashMap<Int, Gesture>()

    private fun gestureFor(keyCode: Int): Gesture = gestures.getOrPut(keyCode) { Gesture() }

    private class Gesture {
        /**
         * Incremented on every press. A timer only fires for the press it was started for, so a
         * stale long-press / pending-single job can never act on a newer gesture.
         */
        var pressToken = 0L

        /** Correlates every log line of one press; a double press reuses the first press's id. */
        var trace = 0L

        /** Uptime of the first key-down of this trace, for the user-facing total duration. */
        var gestureStartedAt = 0L

        /** Uptime of the last key-down, used for the `held_ms` field. */
        var downAt = 0L

        var longFired = false
        var longJob: Job? = null

        /** Set while a finished short press waits out the double-press window. */
        var pendingSingle: Job? = null

        /** True while the second press of a double press is in progress. */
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

        // Nothing bound -> let the system handle it (volume still works). Log only the first
        // down: repeats and the matching up would otherwise flood the log file.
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

        // Swallow every event of a bound key, including repeats and the final up, so the OS
        // never also changes the volume.
        return true
    }

    private fun handleDown(volumeUp: Boolean, bindings: KeyBindings) {
        val gesture = gestureFor(keyCodeOf(volumeUp))
        val now = SystemClock.uptimeMillis()
        // A second press inside the double window is the second half of the same gesture, so it
        // keeps the first press's trace id and start time.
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

        // A second press inside the double window: this is a double press, not another single.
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
                // Fires while the key is still held; the buzz tells the user to let go.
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

        // The long-press action already ran; this release must not also count as a short press.
        if (gesture.longFired) {
            gesture.longFired = false
            gesture.doubleCandidate = false
            Diagnostics.debug(gesture.trace, "gesture_skip", "reason" to "long_already_fired")
            return
        }

        val short = bindings.short(volumeUp)
        val double = bindings.double(volumeUp)

        // Second press of a double press: fire on its release.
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
            // Wait out the window before committing to "single". Only this path adds latency.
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
     * Runs at most one request at a time. The buzz happens here, at the moment the action is
     * actually accepted: a press that is dropped because a request is already running must not
     * feel like it did something.
     *
     * The same run object collects what the UI needs (input, answer, stage durations) and is
     * published to [AskSessionStore] in `finally`, so a failed request is still inspectable.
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

    /** Mutable fields for one request; becomes an immutable [AskRecord] when it finishes. */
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
     * Logs that a notification was submitted. Whether it is actually visible depends on the
     * permission / channel / DND state, which [Notifier] handles separately.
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

    /** Only the host, never the full endpoint (paths can identify a private proxy). */
    private fun hostOf(baseUrl: String): String = runCatching {
        URI(baseUrl).host ?: "unknown"
    }.getOrDefault("unknown")

    /** Compact `bindings=` field so one line says which gestures the service will intercept. */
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
