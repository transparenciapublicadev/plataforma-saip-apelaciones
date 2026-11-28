package com.gestion.misaip.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Preferencias cuyo valor queda cifrado con una clave AES del Android Keystore.
 * Si un valor no se puede descifrar, se borran el archivo y la clave y el
 * almacenamiento queda vacío para que la app siga en el acceso.
 */
internal class KeystoreCredentialPreferences private constructor(
    private val appContext: Context,
    private val prefs: SharedPreferences,
    private var cipher: AesGcmValues,
    private val onDiscarded: () -> Unit
) {
    private val discarded = AtomicBoolean(false)

    fun getString(key: String, defaultValue: String?): String? {
        if (discarded.get()) return defaultValue
        val stored = prefs.getString(key, null) ?: return defaultValue
        val plain = cipher.decrypt(key, stored)
        if (plain == null) {
            discardBrokenStore()
            return defaultValue
        }
        return plain
    }

    fun getBoolean(key: String, defaultValue: Boolean): Boolean {
        return when (getString(key, null)) {
            null -> defaultValue
            "true" -> true
            "false" -> false
            else -> defaultValue
        }
    }

    fun getLong(key: String, defaultValue: Long): Long {
        return getString(key, null)?.toLongOrNull() ?: defaultValue
    }

    fun edit(): Editor = Editor(prefs.edit())

    inner class Editor(
        private val editor: SharedPreferences.Editor
    ) {
        fun putString(key: String, value: String?): Editor {
            if (discarded.get()) return this
            try {
                if (value == null) {
                    editor.remove(key)
                } else {
                    editor.putString(key, cipher.encrypt(key, value))
                }
            } catch (error: Exception) {
                Log.e(TAG, "No se pudo guardar un valor cifrado", error)
                discardBrokenStore()
            }
            return this
        }

        fun putBoolean(key: String, value: Boolean): Editor = putString(key, value.toString())

        fun putLong(key: String, value: Long): Editor = putString(key, value.toString())

        fun remove(key: String): Editor {
            if (!discarded.get()) {
                editor.remove(key)
            }
            return this
        }

        fun apply() {
            if (!discarded.get()) {
                editor.apply()
            }
        }

        fun commit(): Boolean {
            if (discarded.get()) return true
            return editor.commit()
        }
    }

    private fun discardBrokenStore() {
        if (!discarded.compareAndSet(false, true)) return
        Log.e(TAG, "No se pudo descifrar el almacenamiento. Se descarta la sesión local.")
        val cleared = runCatching { prefs.edit().clear().commit() }.getOrDefault(false)
        runCatching { appContext.deleteSharedPreferences(FILE_NAME) }
        runCatching { deleteKey(KEY_ALIAS) }
        runCatching { onDiscarded() }
        val replaced = runCatching { cipher = AesGcmValues(generateKey()) }.isSuccess
        if (cleared && replaced) {
            discarded.set(false)
        } else {
            Log.e(TAG, "El almacenamiento queda vacío. El acceso sigue sin sesión guardada.")
        }
    }

    companion object {
        private const val TAG = "KeystoreCredentials"
        const val FILE_NAME = "misaip_credentials_v2"
        private const val KEY_ALIAS = "misaip_credentials_aes"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val LEGACY_MASTER_KEY_ALIAS = "_androidx_security_master_key_"

        fun create(context: Context, onDiscarded: () -> Unit = {}): KeystoreCredentialPreferences {
            val appContext = context.applicationContext
            val loaded = loadOrCreateKey(appContext)
            val prefs = appContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
            if (loaded.replacedBrokenKey) {
                runCatching { onDiscarded() }
            }
            return KeystoreCredentialPreferences(appContext, prefs, AesGcmValues(loaded.key), onDiscarded)
        }

        fun deleteLegacyMasterKey() {
            runCatching { deleteKey(LEGACY_MASTER_KEY_ALIAS) }
        }

        private fun loadOrCreateKey(context: Context): LoadedKey {
            val keyStore = keyStore()
            try {
                (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return LoadedKey(it, replacedBrokenKey = false) }
            } catch (error: Exception) {
                Log.e(TAG, "La clave del almacenamiento quedó inutilizable. Se descarta.", error)
                runCatching { keyStore.deleteEntry(KEY_ALIAS) }
                context.deleteSharedPreferences(FILE_NAME)
                return LoadedKey(generateKey(), replacedBrokenKey = true)
            }
            return LoadedKey(generateKey(), replacedBrokenKey = false)
        }

        private data class LoadedKey(val key: SecretKey, val replacedBrokenKey: Boolean)

        private fun generateKey(): SecretKey {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            generator.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            return generator.generateKey()
        }

        private fun deleteKey(alias: String) {
            val keyStore = keyStore()
            if (keyStore.containsAlias(alias)) {
                keyStore.deleteEntry(alias)
            }
        }

        private fun keyStore(): KeyStore {
            return KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        }
    }
}

internal class AesGcmValues(private val key: SecretKey) {
    fun encrypt(associatedKey: String, plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        check(iv.size == IV_BYTES) { "IV GCM inesperado" }
        cipher.updateAAD(associatedKey.toByteArray(Charsets.UTF_8))
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decrypt(associatedKey: String, stored: String): String? {
        return try {
            val combined = Base64.decode(stored, Base64.NO_WRAP)
            if (combined.size <= IV_BYTES) return null
            val iv = combined.copyOfRange(0, IV_BYTES)
            val encrypted = combined.copyOfRange(IV_BYTES, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(associatedKey.toByteArray(Charsets.UTF_8))
            cipher.doFinal(encrypted).toString(Charsets.UTF_8)
        } catch (error: Exception) {
            Log.e(TAG, "No se pudo leer un valor cifrado", error)
            null
        }
    }

    private companion object {
        const val TAG = "KeystoreCredentials"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
