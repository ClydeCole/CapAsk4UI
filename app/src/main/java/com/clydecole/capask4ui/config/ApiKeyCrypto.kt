package com.clydecole.capask4ui.config

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Seals the API key with a non-exportable AES-256-GCM key held by Android Keystore.
 *
 * The ciphertext and its IV are stored in SharedPreferences; the key itself never leaves the
 * Keystore. Losing the Keystore key (factory reset, restore onto another device, key
 * invalidation) simply makes [decrypt] return null, and the user must enter the key again.
 */
internal object ApiKeyCrypto {
    private const val TAG = "ApiKeyCrypto"
    private const val KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "capask_api_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val TAG_BITS = 128
    private const val PREFIX = "v1:"

    @Volatile
    private var cachedKey: SecretKey? = null

    /** Returns `v1:<iv>:<ciphertext>`, or null when the Keystore is unavailable. */
    fun encrypt(plain: String): String? {
        val first = runCatching { encryptWith(key(), plain) }
        if (first.isSuccess) return first.getOrNull()

        // A key can become unusable (for example if the user removed a lock screen on a device
        // that bound it to authentication). Drop it and try once with a fresh one.
        Log.w(TAG, "encrypt failed, regenerating key", first.exceptionOrNull())
        cachedKey = null
        runCatching { deleteKey() }
        return runCatching { encryptWith(key(), plain) }
            .onFailure { Log.e(TAG, "encrypt failed", it) }
            .getOrNull()
    }

    /** Returns the plaintext, or null when the payload is absent, corrupt or unreadable. */
    fun decrypt(payload: String): String? {
        if (!payload.startsWith(PREFIX)) return null
        return runCatching {
            val parts = payload.removePrefix(PREFIX).split(':', limit = 2)
            require(parts.size == 2) { "malformed payload" }
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        }.onFailure { Log.w(TAG, "decrypt failed", it) }.getOrNull()
    }

    private fun encryptWith(key: SecretKey, plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return PREFIX +
            Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(data, Base64.NO_WRAP)
    }

    private fun key(): SecretKey {
        cachedKey?.let { return it }
        return synchronized(this) {
            cachedKey?.let { return it }

            val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
            val existing = (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
            if (existing != null) {
                cachedKey = existing
                return@synchronized existing
            }

            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
            generator.init(
                KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            generator.generateKey().also { cachedKey = it }
        }
    }

    private fun deleteKey() {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        if (store.containsAlias(ALIAS)) store.deleteEntry(ALIAS)
        cachedKey = null
    }
}
