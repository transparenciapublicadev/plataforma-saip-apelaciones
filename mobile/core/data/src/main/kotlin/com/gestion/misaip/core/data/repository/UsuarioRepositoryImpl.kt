package com.gestion.misaip.core.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.gestion.misaip.core.data.cache.LocalCacheCleaner
import com.gestion.misaip.core.data.mapper.UsuarioMapper
import com.gestion.misaip.core.database.SaipDatabase
import com.gestion.misaip.core.domain.model.*
import com.gestion.misaip.core.domain.repository.AuthException
import com.gestion.misaip.core.domain.repository.UsuarioRepository
import com.gestion.misaip.core.network.datasource.UsuarioRemoteDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Repositorio de usuarios. La sesión se abre solo contra la API.
 * SQLDelight guarda una copia y se vacía al cerrar sesión o al cambiar de cuenta.
 */
class UsuarioRepositoryImpl(
    private val database: SaipDatabase,
    private val remoteDataSource: UsuarioRemoteDataSource,
    private val cacheCleaner: LocalCacheCleaner
) : UsuarioRepository {

    private val queries = database.usuarioQueries

    override fun getUsuarioActual(): Flow<Usuario?> {
        return queries.getUsuarioActual()
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { entity -> entity?.let { UsuarioMapper.toDomain(it) } }
    }

    override fun getUsuarioPorId(id: String): Flow<Usuario?> {
        return queries.getUsuarioById(id)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { entity -> entity?.let { UsuarioMapper.toDomain(it) } }
    }

    override suspend fun autenticarCiudadano(dni: String, password: String): Usuario = withContext(Dispatchers.IO) {
        // 1. Intentar autenticación remota (REST backend)
        try {
            val usuario = remoteDataSource.autenticar(dni, password)
            limpiarCacheSiCambioContexto(usuario)
            // Éxito remoto → cachear datos localmente
            val entity = UsuarioMapper.toEntity(usuario)
            insertarUsuarioLocal(entity)
            crearSesionLocal(usuario.id)
            return@withContext usuario
        } catch (e: AuthException) {
            throw e
        } catch (_: Exception) {
            throw AuthException("No se pudo conectar. Revisa tu conexión e inténtalo de nuevo.")
        }
    }

    override suspend fun autenticarFuncionario(usuario: String, password: String): Usuario = withContext(Dispatchers.IO) {
        // 1. Intentar autenticación remota (REST backend)
        try {
            val remoteUser = remoteDataSource.autenticar(usuario, password)
            limpiarCacheSiCambioContexto(remoteUser)
            // Éxito remoto → cachear datos localmente
            val entity = UsuarioMapper.toEntity(remoteUser)
            insertarUsuarioLocal(entity)
            crearSesionLocal(remoteUser.id)
            return@withContext remoteUser
        } catch (e: AuthException) {
            throw e
        } catch (_: Exception) {
            throw AuthException("No se pudo conectar. Revisa tu conexión e inténtalo de nuevo.")
        }
    }

    override suspend fun registrarCiudadano(usuario: Usuario, password: String): Usuario = withContext(Dispatchers.IO) {
        // Registrar en el backend REST
        val email = usuario.email ?: throw AuthException("El correo electrónico es obligatorio para el registro.")
        remoteDataSource.registrarConEmail(email, password, usuario)
    }

    override suspend fun cerrarSesion() = withContext(Dispatchers.IO) {
        try { remoteDataSource.cerrarSesion() } catch (_: Exception) {}
        cacheCleaner.limpiar()
    }

    override suspend fun haySesionActiva(): Boolean = withContext(Dispatchers.IO) {
        queries.getSesionActiva().executeAsOneOrNull() != null
    }

    override fun getTodosLosUsuarios(): Flow<List<Usuario>> {
        return queries.getAllUsuarios()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { entities -> entities.map { UsuarioMapper.toDomain(it) } }
    }

    private fun crearSesionLocal(usuarioId: String) {
        queries.eliminarSesion()
        queries.insertSesion(
            usuarioId = usuarioId,
            token = UUID.randomUUID().toString(),
            fechaInicio = System.currentTimeMillis(),
            fechaExpiracion = System.currentTimeMillis() + (7 * 24 * 60 * 60 * 1000) // 7 días
        )
    }

    private fun limpiarCacheSiCambioContexto(usuarioRemoto: Usuario) {
        val sesionActiva = queries.getSesionActiva().executeAsOneOrNull() ?: return
        val usuarioPrevio = queries.getUsuarioById(sesionActiva.usuarioId).executeAsOneOrNull() ?: return

        val cambioUsuario = usuarioPrevio.id != usuarioRemoto.id
        val cambioRol = !usuarioPrevio.tipo.equals(usuarioRemoto.tipo.name, ignoreCase = true)

        if (!cambioUsuario && !cambioRol) {
            return
        }

        cacheCleaner.limpiar()
    }

    private fun insertarUsuarioLocal(entity: com.gestion.misaip.core.database.Usuario) {
        queries.insertUsuario(
            id = entity.id, tipo = entity.tipo, nombre = entity.nombre,
            dni = entity.dni, usuario = entity.usuario, email = entity.email,
            telefono = entity.telefono, direccion = entity.direccion,
            entidad = entity.entidad, entidadId = entity.entidadId,
            cargo = entity.cargo, fechaRegistro = entity.fechaRegistro,
            passwordHash = entity.passwordHash,
            estaActivo = true, sincronizado = false,
            ultimaModificacion = System.currentTimeMillis()
        )
    }
}
