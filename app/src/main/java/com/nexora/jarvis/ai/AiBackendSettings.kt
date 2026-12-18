package com.nexora.jarvis.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.net.URI

/** Stores the user's Worker token encrypted with a non-exportable Android Keystore key. */
class AiBackendSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("jarvis_ai_settings", Context.MODE_PRIVATE)

    fun endpoint(): String = prefs.getString(KEY_ENDPOINT, "").orEmpty()

    fun token(): String {
        val encoded = prefs.getString(KEY_TOKEN, "").orEmpty()
        if (encoded.isBlank()) return ""
        return try {
            val parts = encoded.split(":")
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherText = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    fun save(endpoint: String, token: String) {
        val cleanEndpoint = endpoint.trim().trimEnd('/')
        val uri = runCatching { URI(cleanEndpoint) }.getOrNull()
        require(uri != null && uri.scheme.equals("https", ignoreCase = true) &&
            !uri.host.isNullOrBlank() && uri.userInfo == null && uri.query == null &&
            uri.fragment == null && uri.port <= 65535) {
            "Enter a valid HTTPS Worker base URL without credentials, query or fragment."
        }
        require(cleanEndpoint.length <= 512) { "The backend URL is too long." }
        require(token.isNotBlank() && token.length >= 32 && token.length <= 512 && !token.any(Char::isWhitespace)) {
            "Enter the 32–512 character access token generated for your Worker."
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        val stored = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
        prefs.edit().putString(KEY_ENDPOINT, cleanEndpoint).putString(KEY_TOKEN, stored).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_ENDPOINT).remove(KEY_TOKEN).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        private const val KEY_ALIAS = "jarvis_ai_backend_token_v1"
        private const val KEY_ENDPOINT = "endpoint"
        private const val KEY_TOKEN = "encrypted_token"
    }
}
