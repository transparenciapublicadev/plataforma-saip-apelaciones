package com.gestion.misaip.core.network.datasource

import com.gestion.misaip.core.domain.model.TipoUsuario
import com.gestion.misaip.core.domain.model.Usuario
import com.gestion.misaip.core.domain.repository.AuthException
import com.gestion.misaip.core.network.api.AuthApiService
import com.gestion.misaip.core.network.dto.rest.AuthResponse
import com.gestion.misaip.core.network.dto.rest.LoginRequest
import com.gestion.misaip.core.network.dto.rest.PerfilSesionResponse
import com.gestion.misaip.core.network.dto.rest.RegistroRequest
import com.gestion.misaip.core.network.dto.rest.extraerMensajeProblemDetails
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException

/**
 * Implementación REST del datasource de usuarios.
 * Usa el backend Spring Boot + JWT como fuente de autenticacion y perfil.
 */
class UsuarioRestDataSource(
    private val authApi: AuthApiService,
    private val tokenStorage: TokenStorage,
    private val rolAdmitido: String,
    private val logDiagnostics: Boolean = false
) : UsuarioRemoteDataSource {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun autenticar(identificador: String, password: String): Usuario {
        try {
            if (logDiagnostics) {
                android.util.Log.d("Yaiku", "Intentando login REST")
            }
            val response = authApi.login(LoginRequest(identificador, password))
            if (logDiagnostics) {
                android.util.Log.d("Yaiku", "Login REST exitoso → tipo=${response.tipoUsuario}")
            }
            val token = response.token ?: throw AuthException("La sesión no incluye credencial")
            val usuarioId = response.usuarioId ?: throw AuthException("La sesión no incluye usuario")
            tokenStorage.saveToken(token)
            tokenStorage.saveUserId(usuarioId)
            tokenStorage.saveTipoUsuario(response.tipoUsuario)
            tokenStorage.saveEntidadId(response.entidadId)
            return try {
                val perfil = exigirPerfil(authApi.me(usuarioId))
                tokenStorage.saveTipoUsuario(perfil.tipoUsuario)
                response.toDomain().copy(
                    id = perfil.usuarioId?.toString() ?: usuarioId.toString(),
                    tipo = TipoUsuario.fromString(perfil.tipoUsuario.orEmpty()),
                    email = perfil.email ?: response.email
                )
            } catch (error: AuthException) {
                tokenStorage.clearToken()
                throw error
            } catch (error: HttpException) {
                tokenStorage.clearToken()
                val mensaje = extraerMensajeError(error) ?: "No se pudo confirmar la sesión"
                throw AuthException(mensaje)
            } catch (error: IOException) {
                tokenStorage.clearToken()
                throw error
            }
        } catch (e: HttpException) {
            if (logDiagnostics) {
                android.util.Log.w("Yaiku", "Login REST rechazado → HTTP ${e.code()}")
            }
            val mensaje = extraerMensajeError(e) ?: "Error de autenticación (${e.code()})"
            throw AuthException(mensaje)
        } catch (e: IOException) {
            if (logDiagnostics) {
                android.util.Log.e("Yaiku", "Login REST sin conexión → ${e.javaClass.simpleName}")
            }
            throw e // Propagar para que el repositorio maneje el fallback local
        }
    }

    override suspend fun registrarConEmail(email: String, password: String, usuario: Usuario): Usuario {
        try {
            val http = authApi.registro(
                RegistroRequest(
                    email = email,
                    password = password,
                    dni = usuario.dni ?: "",
                    nombreCompleto = usuario.nombre,
                    telefono = usuario.telefono,
                    direccion = usuario.direccion
                )
            )
            if (http.code() != 201) {
                val mensaje = http.errorBody()?.string()?.let { json.extraerMensajeProblemDetails(it) }
                    ?: "No se pudo crear la cuenta"
                throw AuthException(mensaje)
            }
            val body = http.body()
            return Usuario(
                id = body?.ciudadanoId?.toString().orEmpty(),
                tipo = TipoUsuario.CIUDADANO,
                nombre = usuario.nombre,
                dni = usuario.dni,
                email = body?.email ?: email,
                telefono = usuario.telefono,
                direccion = usuario.direccion,
                fechaRegistro = System.currentTimeMillis()
            )
        } catch (e: HttpException) {
            val mensaje = extraerMensajeError(e) ?: "Error al registrar usuario (${e.code()})"
            throw AuthException(mensaje)
        } catch (e: IOException) {
            throw AuthException("No se pudo conectar. Revisa tu conexión e inténtalo de nuevo.")
        }
    }

    override suspend fun cerrarSesion() {
        try {
            if (tokenStorage.getToken() != null) {
                authApi.logout()
            }
        } catch (_: Exception) {
            // La copia local se descarta aunque la revocación remota no responda.
        } finally {
            tokenStorage.clearToken()
        }
    }

    override suspend fun getUsuarioPorId(id: String): Usuario? {
        val perfil = try {
            authApi.me(id.toLong())
        } catch (e: AuthException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        return exigirPerfil(perfil).toDomain()
    }

    private fun exigirPerfil(perfil: PerfilSesionResponse): PerfilSesionResponse {
        val tipo = perfil.tipoUsuario?.trim().orEmpty()
        val rolValido = tipo.equals(rolAdmitido, ignoreCase = true)
        if (perfil.activo == false || !rolValido) {
            tokenStorage.clearToken()
            val mensaje = if (perfil.activo == false) {
                "La cuenta no está activa"
            } else {
                "Esta aplicación no admite este acceso"
            }
            throw AuthException(mensaje)
        }
        return perfil
    }

    override suspend fun actualizarUsuario(usuario: Usuario) {
        // El backend no tiene endpoint PUT para actualizar usuario
    }

    override suspend fun haySesionActiva(): Boolean {
        return tokenStorage.getToken() != null
    }

    /**
     * Extrae el mensaje de error del body de la respuesta HTTP.
     * Prioriza RFC 9457 Problem Details y conserva compatibilidad con respuestas legacy.
     */
    private fun extraerMensajeError(e: HttpException): String? {
        val errorBody = e.response()?.errorBody()?.string() ?: return null
        return json.extraerMensajeProblemDetails(errorBody) ?: try {
            json.decodeFromString<AuthResponse>(errorBody).mensaje
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Interfaz para almacenar el token JWT.
 */
interface TokenStorage {
    fun saveToken(token: String)
    fun getToken(): String?
    fun clearToken()
    fun saveUserId(id: Long)
    fun getUserId(): Long?
    fun saveTipoUsuario(tipoUsuario: String?)
    fun getTipoUsuario(): String?
    fun saveEntidadId(entidadId: Long?)
    fun getEntidadId(): Long?
}
