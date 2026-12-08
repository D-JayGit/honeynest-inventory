package com.example.data.api

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class BackendCredentials(val username: String, val password: String)

/** Keeps the backend Basic Auth credentials encrypted with a key held in Android Keystore. */
class BackendCredentialStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("backend_auth", Context.MODE_PRIVATE)
    @Volatile private var cachedCredentials: BackendCredentials? = null

    fun hasCredentials(): Boolean = getCredentials() != null

    @Synchronized
    fun save(username: String, password: String) {
        val payload = JSONObject().put("username", username).put("password", password).toString()
            .toByteArray(StandardCharsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        preferences.edit()
            .putString(KEY_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(KEY_VALUE, Base64.encodeToString(cipher.doFinal(payload), Base64.NO_WRAP))
            .apply()
        cachedCredentials = BackendCredentials(username, password)
    }

    @Synchronized
    fun getCredentials(): BackendCredentials? {
        cachedCredentials?.let { return it }
        val iv = preferences.getString(KEY_IV, null) ?: return null
        val value = preferences.getString(KEY_VALUE, null) ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateKey(),
                GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP))
            )
            val json = JSONObject(String(Base64.decode(value, Base64.NO_WRAP), StandardCharsets.UTF_8))
            BackendCredentials(json.getString("username"), json.getString("password"))
                .also { cachedCredentials = it }
        } catch (_: Exception) {
            clear()
            null
        }
    }

    @Synchronized
    fun clear() {
        preferences.edit().remove(KEY_IV).remove(KEY_VALUE).apply()
        cachedCredentials = null
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val KEY_ALIAS = "honeynest-backend-auth"
        const val KEY_IV = "iv"
        const val KEY_VALUE = "encrypted_credentials"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
