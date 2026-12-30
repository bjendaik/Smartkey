package com.bjendaik.smartkey.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Abstraction for encrypted key-value secret storage so [AuthenticationManager]
 * can be unit-tested cleanly without Android framework dependencies.
 */
interface SecretStorage {
    fun saveSecret(alias: String, plaintext: String): Boolean
    fun readSecret(alias: String): String?
    fun hasSecret(alias: String): Boolean
    fun removeSecret(alias: String)
    fun clearAll()
}

/**
 * Encrypts sensitive user credentials/session material using Android Keystore (AES/GCM/NoPadding).
 * Never stores passwords, PINs, or tokens in plaintext and never hardcodes secrets.
 */
class KeystoreCredentialStore(context: Context) : SecretStorage {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun saveSecret(alias: String, plaintext: String): Boolean {
        if (plaintext.isBlank()) {
            removeSecret(alias)
            return true
        }
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val dataB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
            prefs.edit().putString(alias, "$ivB64:$dataB64").apply()
            true
        }.getOrDefault(false)
    }

    override fun readSecret(alias: String): String? {
        val packed = prefs.getString(alias, null) ?: return null
        val parts = packed.split(":")
        if (parts.size != 2) return null
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrNull()
    }

    override fun hasSecret(alias: String): Boolean = prefs.contains(alias)

    override fun removeSecret(alias: String) {
        prefs.edit().remove(alias).apply()
    }

    override fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "my_smartkey_aes_master_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val PREFS_NAME = "my_smartkey_keystore_vault"
    }
}
