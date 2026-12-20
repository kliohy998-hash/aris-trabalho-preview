package app.aristrabalho

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object KeystoreCrypto {
    private const val ALIAS = "aris_trabalho_key_v1"
    private const val IV_SIZE = 12
    private const val TAG_BITS = 128

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + encrypted, Base64.NO_WRAP)
    }

    fun decrypt(encoded: String): String? {
        if (encoded.isBlank()) return null
        return try {
            val raw = Base64.decode(encoded, Base64.NO_WRAP)
            if (raw.size <= IV_SIZE + TAG_BITS / 8) return null
            val iv = raw.copyOfRange(0, IV_SIZE)
            val data = raw.copyOfRange(IV_SIZE, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }
}

data class ProviderSettings(
    val baseUrl: String = "https://api.openai.com/v1",
    val defaultModel: String = "",
    val apiKeyCipher: String = ""
)

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("aris_settings", Context.MODE_PRIVATE)

    fun load(): ProviderSettings = ProviderSettings(
        baseUrl = prefs.getString("base_url", "https://api.openai.com/v1")?.ifBlank { "https://api.openai.com/v1" } ?: "https://api.openai.com/v1",
        defaultModel = prefs.getString("default_model", "") ?: "",
        apiKeyCipher = prefs.getString("api_key_cipher", "") ?: ""
    )

    fun save(baseUrl: String, defaultModel: String, apiKeyCipher: String) {
        prefs.edit()
            .putString("base_url", baseUrl.trim())
            .putString("default_model", defaultModel.trim())
            .putString("api_key_cipher", apiKeyCipher)
            .apply()
    }

    fun clearKey() {
        val current = load()
        save(current.baseUrl, current.defaultModel, "")
    }
}
