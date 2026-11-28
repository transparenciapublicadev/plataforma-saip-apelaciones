package com.gestion.misaip.data

import android.content.Context
import android.util.Log
import com.gestion.misaip.core.network.datasource.TokenStorage
import java.io.File

/**
 * Almacenamiento cifrado de credenciales.
 * Permite guardar accesos para ciudadano y funcionario por separado.
 * Implementa TokenStorage para JWT tokens del backend REST.
 */
class CredentialStorage(
    context: Context,
    private val onStoreDiscarded: () -> Unit = {}
) : TokenStorage {

    private val appContext = context.applicationContext

    private val prefs: KeystoreCredentialPreferences = openStore()

    companion object {
        private const val TAG = "CredentialStorage"
        private const val PREFS_FILE_NAME = "misaip_credentials"

        // Ciudadano
        private const val KEY_CIUDADANO_DNI = "ciudadano_dni"
        private const val KEY_CIUDADANO_PASS = "ciudadano_pass"
        private const val KEY_CIUDADANO_SAVED = "ciudadano_saved"
        // Funcionario
        private const val KEY_FUNCIONARIO_USER = "funcionario_user"
        private const val KEY_FUNCIONARIO_PASS = "funcionario_pass"
        private const val KEY_FUNCIONARIO_SAVED = "funcionario_saved"
        // JWT Token (REST API)
        private const val KEY_JWT_TOKEN = "jwt_token"
        private const val KEY_USER_ID = "rest_user_id"
        private const val KEY_TIPO_USUARIO = "rest_tipo_usuario"
        private const val KEY_ENTIDAD_ID = "rest_entidad_id"

        // FCM Cache
        private const val KEY_CACHED_FCM_TOKEN = "cached_fcm_token"
        private const val KEY_LEGACY_MIGRATED = "legacy_migrated"
        private const val LEGACY_KEYSET_FILE = "_androidx_security_crypto_encrypted_prefs_keyset__"
        private val PASSWORD_KEYS = setOf(KEY_CIUDADANO_PASS, KEY_FUNCIONARIO_PASS)
    }

    private fun openStore(): KeystoreCredentialPreferences {
        return try {
            val store = KeystoreCredentialPreferences.create(appContext, onStoreDiscarded)
            migrateLegacyPreferences(store)
            store
        } catch (error: Exception) {
            Log.e(TAG, "No se pudo inicializar el almacenamiento cifrado", error)
            throw IllegalStateException(
                "No se pudo inicializar el almacenamiento cifrado de credenciales",
                error
            )
        }
    }

    private fun migrateLegacyPreferences(store: KeystoreCredentialPreferences) {
        if (store.getBoolean(KEY_LEGACY_MIGRATED, false)) {
            deleteLegacyFiles()
            return
        }
        if (!legacyFileExists()) {
            store.edit().putBoolean(KEY_LEGACY_MIGRATED, true).commit()
            return
        }
        try {
            val editor = store.edit()
            copyLegacyValues(editor)
            editor.putBoolean(KEY_LEGACY_MIGRATED, true)
            if (!editor.commit()) {
                Log.e(TAG, "No se pudo conservar el almacenamiento cifrado anterior")
                return
            }
            deleteLegacyFiles()
        } catch (error: Exception) {
            Log.e(TAG, "No se pudo leer el almacenamiento cifrado anterior. Se inicia vacío.", error)
            deleteLegacyFiles()
            store.edit().putBoolean(KEY_LEGACY_MIGRATED, true).commit()
        }
    }

    @Suppress("DEPRECATION")
    private fun copyLegacyValues(editor: KeystoreCredentialPreferences.Editor) {
        val legacy = androidx.security.crypto.EncryptedSharedPreferences.create(
            appContext,
            PREFS_FILE_NAME,
            androidx.security.crypto.MasterKey.Builder(appContext)
                .setKeyScheme(androidx.security.crypto.MasterKey.KeyScheme.AES256_GCM)
                .build(),
            androidx.security.crypto.EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            androidx.security.crypto.EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
        legacy.all.forEach { (key, value) ->
            if (key in PASSWORD_KEYS) return@forEach
            when (value) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Long -> editor.putLong(key, value)
                is Int -> editor.putLong(key, value.toLong())
            }
        }
    }

    private fun legacyFileExists(): Boolean {
        val file = File(appContext.applicationInfo.dataDir, "shared_prefs/$PREFS_FILE_NAME.xml")
        return file.exists()
    }

    private fun deleteLegacyFiles() {
        appContext.deleteSharedPreferences(PREFS_FILE_NAME)
        appContext.deleteSharedPreferences(LEGACY_KEYSET_FILE)
        KeystoreCredentialPreferences.deleteLegacyMasterKey()
    }

    init {
        prefs.edit()
            .remove(KEY_CIUDADANO_PASS)
            .remove(KEY_FUNCIONARIO_PASS)
            .commit()
    }

    // ═══════════════════════════════════════════
    // Ciudadano
    // ═══════════════════════════════════════════

    fun guardarCiudadano(identificador: String) {
        prefs.edit()
            .putString(KEY_CIUDADANO_DNI, identificador)
            .remove(KEY_CIUDADANO_PASS)
            .putBoolean(KEY_CIUDADANO_SAVED, true)
            .apply()
    }

    fun obtenerCiudadano(): String? {
        if (!prefs.getBoolean(KEY_CIUDADANO_SAVED, false)) return null
        return prefs.getString(KEY_CIUDADANO_DNI, "")?.takeIf { it.isNotBlank() }
    }

    fun tieneCiudadanoGuardado(): Boolean = prefs.getBoolean(KEY_CIUDADANO_SAVED, false)

    fun borrarCiudadano() {
        prefs.edit()
            .remove(KEY_CIUDADANO_DNI)
            .remove(KEY_CIUDADANO_PASS)
            .putBoolean(KEY_CIUDADANO_SAVED, false)
            .apply()
    }

    // ═══════════════════════════════════════════
    // Funcionario / Entidad / TTAIP / Admin
    // ═══════════════════════════════════════════

    fun guardarFuncionario(identificador: String) {
        prefs.edit()
            .putString(KEY_FUNCIONARIO_USER, identificador)
            .remove(KEY_FUNCIONARIO_PASS)
            .putBoolean(KEY_FUNCIONARIO_SAVED, true)
            .apply()
    }

    fun obtenerFuncionario(): String? {
        if (!prefs.getBoolean(KEY_FUNCIONARIO_SAVED, false)) return null
        return prefs.getString(KEY_FUNCIONARIO_USER, "")?.takeIf { it.isNotBlank() }
    }

    fun tieneFuncionarioGuardado(): Boolean = prefs.getBoolean(KEY_FUNCIONARIO_SAVED, false)

    fun borrarFuncionario() {
        prefs.edit()
            .remove(KEY_FUNCIONARIO_USER)
            .remove(KEY_FUNCIONARIO_PASS)
            .putBoolean(KEY_FUNCIONARIO_SAVED, false)
            .apply()
    }

    // ═══════════════════════════════════════════
    // TokenStorage — JWT para REST API
    // ═══════════════════════════════════════════

    override fun saveToken(token: String) {
        prefs.edit().putString(KEY_JWT_TOKEN, token).apply()
    }

    override fun getToken(): String? {
        return prefs.getString(KEY_JWT_TOKEN, null)
    }

    override fun clearToken() {
        prefs.edit()
            .remove(KEY_JWT_TOKEN)
            .remove(KEY_USER_ID)
            .remove(KEY_TIPO_USUARIO)
            .remove(KEY_ENTIDAD_ID)
            .apply()
    }

    override fun saveUserId(id: Long) {
        prefs.edit().putLong(KEY_USER_ID, id).apply()
    }

    override fun getUserId(): Long? {
        val id = prefs.getLong(KEY_USER_ID, -1L)
        return if (id != -1L) id else null
    }

    override fun saveTipoUsuario(tipoUsuario: String?) {
        prefs.edit().putString(KEY_TIPO_USUARIO, tipoUsuario).apply()
    }

    override fun getTipoUsuario(): String? {
        return prefs.getString(KEY_TIPO_USUARIO, null)
    }

    override fun saveEntidadId(entidadId: Long?) {
        if (entidadId == null) {
            prefs.edit().remove(KEY_ENTIDAD_ID).apply()
            return
        }
        prefs.edit().putLong(KEY_ENTIDAD_ID, entidadId).apply()
    }

    override fun getEntidadId(): Long? {
        val id = prefs.getLong(KEY_ENTIDAD_ID, -1L)
        return if (id != -1L) id else null
    }

    // ═══════════════════════════════════════════
    // Caché local para token FCM cuando no está autenticado
    // ═══════════════════════════════════════════

    fun saveCachedFcmToken(token: String) {
        prefs.edit().putString(KEY_CACHED_FCM_TOKEN, token).apply()
    }

    fun getCachedFcmToken(): String? {
        return prefs.getString(KEY_CACHED_FCM_TOKEN, null)
    }

    fun clearCachedFcmToken() {
        prefs.edit().remove(KEY_CACHED_FCM_TOKEN).apply()
    }
}
