package com.clydecole.capask4ui.config

import com.clydecole.capask4ui.BuildConfig
import java.util.Base64

/**
 * The API key baked into the APK by `app/build.gradle.kts`.
 *
 * `BuildConfig.AI_KEY_ENCODED` holds `Base64(key XOR AI_KEY_PAD)`, never the key itself, so
 * `strings classes*.dex` and a one-click jadx conversion no longer show `sk-...`.
 *
 * This is obfuscation, not protection: the padding lives in this file and ships inside the
 * APK, so anyone who reads this decode path can recover the key in minutes. It only raises the
 * cost of a casual static look. [PAD] must stay byte-for-byte identical to `AI_KEY_PAD` in
 * `app/build.gradle.kts`; a mismatch silently produces a garbage key and HTTP 401.
 */
internal object BuildSecrets {

    /** KEEP IN SYNC with `AI_KEY_PAD` in app/build.gradle.kts. */
    private const val PAD = "capask4ui-v1-obfuscation-pad"

    /** Empty when this build embedded no key (normal release builds). */
    val apiKey: String by lazy { decode(BuildConfig.AI_KEY_ENCODED) }

    private fun decode(encoded: String): String {
        if (encoded.isEmpty()) return ""
        val bytes = Base64.getDecoder().decode(encoded)
        val pad = PAD.toByteArray(Charsets.UTF_8)
        return String(
            ByteArray(bytes.size) { i ->
                (bytes[i].toInt() xor pad[i % pad.size].toInt()).toByte()
            },
            Charsets.UTF_8,
        )
    }
}
