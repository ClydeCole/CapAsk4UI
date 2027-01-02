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
 * 用 Android Keystore 保管、不可匯出的 AES-256-GCM 金鑰封裝 API key。
 *
 * 密文與 IV 存在 SharedPreferences；金鑰本身永遠不離開 Keystore。Keystore 金鑰遺失
 * （恢復原廠、還原到其他裝置、金鑰失效）時，[decrypt] 只會回傳 null，
 * 使用者必須重新輸入 key。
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

    /** 回傳 `v1:<iv>:<ciphertext>`，Keystore 無法使用時回傳 null。 */
    fun encrypt(plain: String): String? {
        val first = runCatching { encryptWith(key(), plain) }
        if (first.isSuccess) return first.getOrNull()

        // 金鑰可能變得無法使用（例如使用者移除了裝置鎖定畫面，而該金鑰綁定了驗證）。
        // 丟掉它並用新金鑰重試一次。
        Log.w(TAG, "encrypt failed, regenerating key", first.exceptionOrNull())
        cachedKey = null
        runCatching { deleteKey() }
        return runCatching { encryptWith(key(), plain) }
            .onFailure { Log.e(TAG, "encrypt failed", it) }
            .getOrNull()
    }

    /** 回傳明文；資料不存在、損毀或無法讀取時回傳 null。 */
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
