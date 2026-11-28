package com.gestion.misaip.core.data.cache

import com.gestion.misaip.core.database.SaipDatabase

/**
 * Vacía la caché SQLDelight. La API sigue siendo la fuente de los expedientes.
 */
class LocalCacheCleaner(
    private val database: SaipDatabase
) {
    fun limpiar() {
        database.transaction {
            database.solicitudQueries.limpiarSolicitudes()
            database.apelacionQueries.limpiarApelaciones()
            database.apelacionQueries.limpiarSyncLogs()
            database.apelacionQueries.limpiarContadores()
            database.notificacionQueries.limpiarNotificaciones()
            database.usuarioQueries.limpiarEntidades()
            database.usuarioQueries.limpiarUsuarios()
            database.usuarioQueries.eliminarSesion()
        }
    }
}
