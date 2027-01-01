package com.clydecole.capask4ui.config

import kotlin.math.abs

/**
 * What a bound volume-key gesture does.
 *
 * [NONE] still **consumes** the key (the system volume does not change) but runs nothing, which
 * is how a key can be disabled on purpose without letting it fall through to the system.
 */
enum class KeyAction {
    XML,
    SCREENSHOT,
    NONE;

    companion object {
        /** Reads a stored ordinal, falling back when the pref was written by a newer build. */
        fun fromOrdinal(value: Int, fallback: KeyAction): KeyAction =
            KeyAction.entries.getOrElse(value) { fallback }
    }
}

/** One gesture, e.g. 長按音量−, and what it is bound to. */
data class KeyBinding(
    val enabled: Boolean = false,
    val action: KeyAction = KeyAction.XML,
)

/**
 * The six volume-key gestures the accessibility service intercepts.
 *
 * Defaults come from [DefaultSettings] (i.e. `local.properties` at build time); without any
 * overrides they reproduce the pre-binding behaviour (短按音量+ = XML 文字識別, 長按音量+ =
 * 截圖, 音量− untouched, 雙擊 off).
 *
 * 雙擊 is the only gesture that costs latency: with it enabled, a single press must wait
 * [doublePressMillis] to be sure no second tap follows. That is inherent to double-press
 * detection, so the settings screen says so instead of hiding it.
 */
data class KeyBindings(
    val shortUp: KeyBinding = DefaultSettings.shortUp,
    val shortDown: KeyBinding = DefaultSettings.shortDown,
    val longUp: KeyBinding = DefaultSettings.longUp,
    val longDown: KeyBinding = DefaultSettings.longDown,
    val doubleUp: KeyBinding = DefaultSettings.doubleUp,
    val doubleDown: KeyBinding = DefaultSettings.doubleDown,
    val doublePressMillis: Int = DefaultSettings.doublePressMillis,
) {
    fun short(volumeUp: Boolean): KeyBinding = if (volumeUp) shortUp else shortDown

    fun long(volumeUp: Boolean): KeyBinding = if (volumeUp) longUp else longDown

    fun double(volumeUp: Boolean): KeyBinding = if (volumeUp) doubleUp else doubleDown

    /** True when at least one gesture of this key is bound, i.e. the key must be consumed. */
    fun intercepts(volumeUp: Boolean): Boolean =
        short(volumeUp).enabled || long(volumeUp).enabled || double(volumeUp).enabled

    companion object {
        /** Holding this long fires the long-press binding — while the finger is still down. */
        const val LONG_PRESS_MILLIS = 500

        const val DEFAULT_DOUBLE_PRESS_MILLIS = 300

        /** Values offered by the 雙擊間隔 selector; a stored value snaps to the nearest one. */
        val DOUBLE_PRESS_OPTIONS = listOf(200, 250, 300, 400)

        fun sanitizeDoublePressMillis(value: Int): Int =
            DOUBLE_PRESS_OPTIONS.minByOrNull { abs(it - value) } ?: DEFAULT_DOUBLE_PRESS_MILLIS
    }
}
