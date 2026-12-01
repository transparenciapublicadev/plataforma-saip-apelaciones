package com.gestion.misaip.core.domain.model

import com.gestion.misaip.core.domain.util.CalendarioPlazos
import java.time.LocalDate

data class ConsultaRecepcionSubsanacion(
    val expedienteTtaipId: String,
    val apelacionId: String,
    val requerimientoId: String,
    val expediente: String,
    val estado: String,
    val recepcionId: String?,
    val fechaRecepcion: String?,
    val fundamentosAdicionales: String?,
    val tiposDocumento: List<String> = emptyList()
)

data class EfectoRecepcionSegunda(
    val diasRestantes: Int?,
    val puedeCalificar: Boolean,
    val textoSubsanacion: String?
) {
    companion object {
        val OCULTA = EfectoRecepcionSegunda(null, false, null)
    }
}

fun necesitaConsultaRecepcion(apelacion: Apelacion): Boolean {
    val expediente = apelacion.expedienteTtaip
    return apelacion.estado == EstadoApelacion.EN_CALIFICACION_2 &&
        !expediente?.id.isNullOrBlank() &&
        expediente.numeroExpediente == apelacion.expediente &&
        !apelacion.requerimientoSubsanacionId.isNullOrBlank()
}

/**
 * El número y Calificar salen solo de una recepción RECIBIDA compatible.
 * Sin esa consulta, o si falla, no hay saldo ni botón.
 */
fun efectoRecepcionSegunda(
    apelacion: Apelacion,
    tipoUsuario: TipoUsuario,
    consulta: ConsultaRecepcionSubsanacion?,
    hoy: LocalDate
): EfectoRecepcionSegunda {
    val recibida = consulta?.takeIf { recepcionCompatible(apelacion, it) } ?: return EfectoRecepcionSegunda.OCULTA
    val texto = recibida.fundamentosAdicionales?.trim().orEmpty()
    if (texto.isEmpty()) return EfectoRecepcionSegunda.OCULTA
    val saldo = CalendarioPlazos.saldoSegundaCalificacion(recibida.fechaRecepcion, hoy)
    val puedeCalificar = tipoUsuario == TipoUsuario.TTAIP &&
        apelacion.estado == EstadoApelacion.EN_CALIFICACION_2 &&
        !apelacion.resolucionSegundaRegistrada &&
        saldo != null
    return EfectoRecepcionSegunda(
        diasRestantes = if (apelacion.estado == EstadoApelacion.EN_CALIFICACION_2) saldo?.restantes else null,
        puedeCalificar = puedeCalificar,
        textoSubsanacion = texto
    )
}

fun recepcionCompatible(apelacion: Apelacion, consulta: ConsultaRecepcionSubsanacion): Boolean {
    val expediente = apelacion.expedienteTtaip ?: return false
    if (consulta.estado != "RECIBIDA") return false
    if (consulta.apelacionId != apelacion.id || consulta.requerimientoId != apelacion.requerimientoSubsanacionId) return false
    if (consulta.expediente != apelacion.expediente || consulta.expedienteTtaipId != expediente.id) return false
    if (expediente.numeroExpediente != apelacion.expediente) return false
    if (consulta.recepcionId.isNullOrBlank()) return false
    if (CalendarioPlazos.parseFecha(consulta.fechaRecepcion) == null) return false
    if (consulta.fundamentosAdicionales.isNullOrBlank()) return false
    return consulta.tiposDocumento.all { it == "SUBSANACION" }
}

/**
 * Actuaciones del agregado. Con carga en curso, apelación ausente o estado
 * desconocido o distinto del expediente, no hay ninguna acción.
 */
class AccionesExpedienteTtaip private constructor(
    private val habilitado: Boolean,
    private val estado: EstadoApelacion?,
    private val apelacion: Apelacion?,
    private val expediente: ExpedienteTtaip?
) {
    val admitirExcepcionalmente: Boolean
        get() = habilitado && apelacion?.elevacion?.estado in ESTADOS_ELEVACION_EXCEPCIONAL

    val requerirDescargo: Boolean
        get() = estado == EstadoApelacion.EN_RESOLUCION &&
            expediente?.descargos?.none { it.estado == "REQUERIDO" } == true

    val informeOral: Boolean
        get() = estado == EstadoApelacion.EN_RESOLUCION

    val informacionComplementaria: Boolean
        get() = estado == EstadoApelacion.EN_RESOLUCION

    val resolver: Boolean
        get() = estado == EstadoApelacion.EN_RESOLUCION &&
            expediente?.resoluciones?.none { it.tipoResolucion == "RESOLUCION_FINAL" } == true

    fun cancelarSuspension(suspension: SuspensionPlazoTtaip): Boolean =
        estado == EstadoApelacion.EN_RESOLUCION &&
            suspension.estado == "ACTIVA" &&
            suspension.motivo != "DESCARGOS_ENTIDAD"

    fun consultarIntentos(notificacion: NotificacionTtaip): Boolean =
        habilitado && notificacion.id.isNotBlank() && !notificacion.estado.isNullOrBlank()

    fun enviar(notificacion: NotificacionTtaip): Boolean =
        pasoAbierto(notificacion) &&
            notificacion.fechaEnvio.isNullOrBlank() &&
            notificacion.constanciaEnvio.isNullOrBlank() &&
            notificacion.estado in ESTADOS_PENDIENTE_ENVIO

    fun registrarConstancia(notificacion: NotificacionTtaip): Boolean =
        pasoAbierto(notificacion) &&
            !notificacion.fechaEnvio.isNullOrBlank() &&
            notificacion.constanciaEnvio.isNullOrBlank()

    fun registrarAcuse(notificacion: NotificacionTtaip): Boolean =
        pasoAbierto(notificacion) &&
            !notificacion.constanciaEnvio.isNullOrBlank() &&
            notificacion.acuseAutomatico.isNullOrBlank()

    fun validar(notificacion: NotificacionTtaip): Boolean =
        pasoAbierto(notificacion) &&
            !notificacion.constanciaEnvio.isNullOrBlank() &&
            !notificacion.acuseAutomatico.isNullOrBlank()

    fun reprocesar(notificacion: NotificacionTtaip): Boolean =
        pasoAbierto(notificacion) && notificacion.permiteReproceso

    fun abrirCumplimiento(resolucion: ResolucionTtaip): Boolean {
        if (!habilitado || estado == EstadoApelacion.NOTIFICACION_RESOLUCION_FINAL) return false
        if (resolucion.tipoResolucion != "RESOLUCION_FINAL") return false
        if (resolucion.decision !in DECISIONES_CUMPLIMIENTO) return false
        return expediente?.cumplimientos?.none {
            it.resolucionId == resolucion.id && it.estado in ESTADOS_CUMPLIMIENTO_ABIERTO
        } == true
    }

    fun observarCumplimiento(cumplimiento: CumplimientoResolucionTtaip): Boolean =
        habilitado && cumplimiento.estado in ESTADOS_CUMPLIMIENTO_ABIERTO && cumplimiento.id.isNotBlank()

    fun cerrarCumplimiento(cumplimiento: CumplimientoResolucionTtaip): Boolean =
        observarCumplimiento(cumplimiento)

    private fun pasoAbierto(notificacion: NotificacionTtaip): Boolean {
        if (!habilitado || notificacion.id.isBlank() || notificacion.estado.isNullOrBlank()) return false
        if (notificacion.validadaManualmente) return false
        if (notificacion.estado in ESTADOS_NOTIFICACION_CERRADA) return false
        if (notificacion.resultadoNotificacion in RESULTADOS_NOTIFICACION_CERRADA) return false
        return true
    }

    companion object {
        private val ESTADOS_ELEVACION_EXCEPCIONAL = setOf(
            EstadoElevacionApelacion.COMUNICADA_POR_CIUDADANO,
            EstadoElevacionApelacion.VENCIDA_NO_ELEVADA
        )
        private val ESTADOS_PENDIENTE_ENVIO = setOf(
            "PENDIENTE",
            "PENDIENTE_CONSTANCIA",
            "PENDIENTE_CONSTANCIA_REPROCESO"
        )
        private val ESTADOS_NOTIFICACION_CERRADA = setOf("VALIDADA", "ENTREGADA")
        private val RESULTADOS_NOTIFICACION_CERRADA = setOf("VALIDADA_MANUALMENTE", "ENTREGADA")
        private val DECISIONES_CUMPLIMIENTO = setOf("FUNDADO", "FUNDADO_EN_PARTE")
        private val ESTADOS_CUMPLIMIENTO_ABIERTO = setOf("PENDIENTE", "OBSERVADO")

        val NINGUNA = AccionesExpedienteTtaip(false, null, null, null)

        fun evaluar(
            cargando: Boolean,
            apelacion: Apelacion?,
            expediente: ExpedienteTtaip?
        ): AccionesExpedienteTtaip {
            if (cargando || apelacion == null || expediente == null) return NINGUNA
            if (apelacion.estado == EstadoApelacion.NO_RECONOCIDO || expediente.estado.isBlank()) return NINGUNA
            val estadoExpediente = EstadoApelacion.fromString(expediente.estado)
            if (estadoExpediente == EstadoApelacion.NO_RECONOCIDO || estadoExpediente != apelacion.estado) return NINGUNA
            return AccionesExpedienteTtaip(true, apelacion.estado, apelacion, expediente)
        }
    }
}
