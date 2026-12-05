package com.gestion.misaip.core.domain.util

import com.gestion.misaip.core.domain.model.AccionesExpedienteTtaip
import com.gestion.misaip.core.domain.model.Apelacion
import com.gestion.misaip.core.domain.model.Apelante
import com.gestion.misaip.core.domain.model.ConsultaRecepcionSubsanacion
import com.gestion.misaip.core.domain.model.DescargoEntidadTtaip
import com.gestion.misaip.core.domain.model.EstadoApelacion
import com.gestion.misaip.core.domain.model.ExpedienteTtaip
import com.gestion.misaip.core.domain.model.NotificacionTtaip
import com.gestion.misaip.core.domain.model.SuspensionPlazoTtaip
import com.gestion.misaip.core.domain.model.TipoUsuario
import com.gestion.misaip.core.domain.model.efectoRecepcionSegunda
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class CalendarioPlazosTest {
    private val inhabiles2026 = setOf(
        "2026-01-01", "2026-01-02", "2026-04-02", "2026-04-03", "2026-05-01", "2026-06-07",
        "2026-06-29", "2026-07-23", "2026-07-27", "2026-07-28", "2026-07-29", "2026-08-06",
        "2026-08-30", "2026-10-08", "2026-11-01", "2026-12-08", "2026-12-09", "2026-12-25"
    )

    @Test
    fun calendario2026CoincideConElBackend() {
        val calculados = CalendarioPlazos.inhabilesDelAnio(2026).map { it.toString() }.toSet()
        assertEquals(inhabiles2026, calculados)
        assertEquals(inhabiles2026, DiasHabilesUtil.feriadosRegistrados().filter { it.startsWith("2026-") }.toSet())
        assertFalse(CalendarioPlazos.esDiaHabil(LocalDate.of(2026, 7, 27)))
        assertFalse(CalendarioPlazos.esDiaHabil(LocalDate.of(2026, 1, 2)))
        assertTrue(CalendarioPlazos.esDiaHabil(LocalDate.of(2026, 7, 24)))
    }

    @Test
    fun sabado5DeDiciembreEsEfectivoEl7YElDia1EsEl10() {
        val presentada = LocalDate.of(2026, 12, 5)
        val efectiva = CalendarioPlazos.recepcionEfectiva(presentada)
        assertEquals(LocalDate.of(2026, 12, 7), efectiva)
        assertEquals(LocalDate.of(2026, 12, 10), CalendarioPlazos.sumarHabiles(efectiva, 1))
        val saldo = CalendarioPlazos.saldoSegundaCalificacion("2026-12-05", presentada)
        assertEquals(7, saldo?.restantes)
        assertEquals(LocalDate.of(2026, 12, 18), saldo?.limite)
    }

    @Test
    fun sabadoPrimeroDeSegundaCalificacionQuedan7YLimite11DeDiciembre() {
        val saldo = CalendarioPlazos.saldoSegundaCalificacion("2026-11-28", LocalDate.of(2026, 11, 28))
        assertEquals(7, saldo?.restantes)
        assertEquals(LocalDate.of(2026, 12, 11), saldo?.limite)
    }

    @Test
    fun feriado23DeJulioConservaElPlazoCompletoHastaEl10DeAgosto() {
        val saldo = CalendarioPlazos.saldoSegundaCalificacion("2026-07-23", LocalDate.of(2026, 7, 23))
        assertEquals(7, saldo?.restantes)
        assertEquals(LocalDate.of(2026, 8, 10), saldo?.limite)
    }

    @Test
    fun noLaborable27DeJulioConservaElPlazoCompletoHastaEl11DeAgosto() {
        val saldo = CalendarioPlazos.saldoSegundaCalificacion("2026-07-27", LocalDate.of(2026, 7, 27))
        assertEquals(7, saldo?.restantes)
        assertEquals(LocalDate.of(2026, 8, 11), saldo?.limite)
    }

    @Test
    fun ultimoDiaDeSegundaCalificacionQuedaUnHabil() {
        val saldo = CalendarioPlazos.saldoSegundaCalificacion("2026-11-28", LocalDate.of(2026, 12, 11))
        assertEquals(1, saldo?.restantes)
        assertEquals(LocalDate.of(2026, 12, 11), saldo?.limite)
    }

    @Test
    fun vencidoCuentaLosHabilesEnNegativo() {
        val saldo = CalendarioPlazos.saldoSegundaCalificacion("2026-11-28", LocalDate.of(2026, 12, 14))
        assertEquals(-2, saldo?.restantes)
    }

    @Test
    fun sinRecepcionNoHayNumero() {
        assertNull(CalendarioPlazos.saldoSegundaCalificacion(null, LocalDate.of(2026, 11, 28)))
        assertNull(CalendarioPlazos.saldoSegundaCalificacion("  ", LocalDate.of(2026, 11, 28)))
    }

    @Test
    fun elRelojUsaAmericaLima() {
        val antesDeMedianoche = Clock.fixed(Instant.parse("2026-12-12T04:30:00Z"), ZoneOffset.UTC)
        val despues = Clock.fixed(Instant.parse("2026-12-12T05:30:00Z"), ZoneOffset.UTC)
        val enLima = CalendarioPlazos.saldoSegundaCalificacion("2026-11-28", CalendarioPlazos.hoy(antesDeMedianoche))
        val yaVencido = CalendarioPlazos.saldoSegundaCalificacion("2026-11-28", CalendarioPlazos.hoy(despues))
        assertEquals(LocalDate.of(2026, 12, 11), CalendarioPlazos.hoy(antesDeMedianoche))
        assertEquals(1, enLima?.restantes)
        assertEquals(LocalDate.of(2026, 12, 12), CalendarioPlazos.hoy(despues))
        assertEquals(-1, yaVencido?.restantes)
    }
}

class ActuacionesTtaipTest {
    @Test
    fun cargaOEstadoDesconocidoOcultaLasAcciones() {
        val apelacion = apelacion(EstadoApelacion.EN_RESOLUCION)
        val expediente = expediente(EstadoApelacion.EN_RESOLUCION)
        assertFalse(AccionesExpedienteTtaip.evaluar(true, apelacion, expediente).requerirDescargo)
        assertFalse(AccionesExpedienteTtaip.evaluar(false, null, expediente).informeOral)
        assertFalse(AccionesExpedienteTtaip.evaluar(false, apelacion, expediente("OTRO")).informacionComplementaria)
        assertFalse(
            AccionesExpedienteTtaip.evaluar(false, apelacion(EstadoApelacion.NO_RECONOCIDO), expediente(EstadoApelacion.NO_RECONOCIDO)).resolver
        )
    }

    @Test
    fun enSegundaCalificacionNoHayActuacionesDeResolucion() {
        val acciones = AccionesExpedienteTtaip.evaluar(
            false,
            apelacion(EstadoApelacion.EN_CALIFICACION_2),
            expediente(EstadoApelacion.EN_CALIFICACION_2, notificaciones = listOf(notificacion("VALIDADA", validada = true)))
        )
        assertFalse(acciones.requerirDescargo)
        assertFalse(acciones.informeOral)
        assertFalse(acciones.informacionComplementaria)
        assertFalse(acciones.resolver)
        val cedula = notificacion("VALIDADA", validada = true, resultado = "VALIDADA_MANUALMENTE", acuse = "PENDIENTE")
        assertTrue(acciones.consultarIntentos(cedula))
        assertFalse(acciones.enviar(cedula))
        assertFalse(acciones.registrarConstancia(cedula))
        assertFalse(acciones.registrarAcuse(cedula))
        assertFalse(acciones.validar(cedula))
        assertFalse(acciones.reprocesar(cedula))
    }

    @Test
    fun enResolucionPermiteDescargoInformeYComplementariaSiNoHayDescargoPendiente() {
        val acciones = AccionesExpedienteTtaip.evaluar(
            false,
            apelacion(EstadoApelacion.EN_RESOLUCION),
            expediente(EstadoApelacion.EN_RESOLUCION)
        )
        assertTrue(acciones.requerirDescargo)
        assertTrue(acciones.informeOral)
        assertTrue(acciones.informacionComplementaria)
        assertTrue(acciones.resolver)
    }

    @Test
    fun descargoRequeridoOcultaOtroRequerimiento() {
        val acciones = AccionesExpedienteTtaip.evaluar(
            false,
            apelacion(EstadoApelacion.EN_RESOLUCION),
            expediente(EstadoApelacion.EN_RESOLUCION, descargos = listOf(descargo("REQUERIDO")))
        )
        assertFalse(acciones.requerirDescargo)
        assertTrue(acciones.informeOral)
    }

    @Test
    fun cancelarSuspensionSoloConAdmisionYSuspensionActivaAjenaADescargos() {
        val activa = suspension("ACTIVA", "INFORME_ORAL")
        val enResolucion = AccionesExpedienteTtaip.evaluar(
            false,
            apelacion(EstadoApelacion.EN_RESOLUCION),
            expediente(EstadoApelacion.EN_RESOLUCION)
        )
        val enCalificacion = AccionesExpedienteTtaip.evaluar(
            false,
            apelacion(EstadoApelacion.EN_CALIFICACION_2),
            expediente(EstadoApelacion.EN_CALIFICACION_2)
        )
        assertTrue(enResolucion.cancelarSuspension(activa))
        assertFalse(enResolucion.cancelarSuspension(suspension("ACTIVA", "DESCARGOS_ENTIDAD")))
        assertFalse(enCalificacion.cancelarSuspension(activa))
    }

    @Test
    fun notificacionPendienteSoloOfreceElEnvio() {
        val acciones = AccionesExpedienteTtaip.evaluar(
            false,
            apelacion(EstadoApelacion.EN_RESOLUCION),
            expediente(EstadoApelacion.EN_RESOLUCION)
        )
        val pendiente = notificacion("PENDIENTE", resultado = "PENDIENTE_CONSTANCIA")
        assertTrue(acciones.enviar(pendiente))
        assertFalse(acciones.registrarConstancia(pendiente))
        assertFalse(acciones.registrarAcuse(pendiente))
        assertFalse(acciones.validar(pendiente))
    }

    @Test
    fun sinRecepcionConsultadaNoHaySaldoNiCalificar() {
        val efecto = efectoRecepcionSegunda(
            apelacion(EstadoApelacion.EN_CALIFICACION_2, requerimientoId = "7"),
            TipoUsuario.TTAIP,
            consulta = null,
            hoy = LocalDate.of(2026, 11, 28)
        )
        assertNull(efecto.diasRestantes)
        assertFalse(efecto.puedeCalificar)
        assertNull(efecto.textoSubsanacion)
    }

    @Test
    fun recepcionDelSabadoMuestra7YPermiteCalificar() {
        val apelacion = apelacion(EstadoApelacion.EN_CALIFICACION_2, requerimientoId = "7")
        val efecto = efectoRecepcionSegunda(
            apelacion,
            TipoUsuario.TTAIP,
            consulta = recepcion(apelacion, "2026-11-28T18:40:00", "Texto recibido"),
            hoy = LocalDate.of(2026, 11, 28)
        )
        assertEquals(7, efecto.diasRestantes)
        assertTrue(efecto.puedeCalificar)
        assertEquals("Texto recibido", efecto.textoSubsanacion)
    }

    @Test
    fun segundaCalificacionRegistradaORecepcionAusenteNoOfreceCalificar() {
        val conSegunda = apelacion(
            EstadoApelacion.EN_CALIFICACION_2,
            requerimientoId = "7",
            segundaRegistrada = true
        )
        val recibida = efectoRecepcionSegunda(
            conSegunda,
            TipoUsuario.TTAIP,
            recepcion(conSegunda, "2026-11-28", "Texto recibido"),
            LocalDate.of(2026, 11, 28)
        )
        assertFalse(recibida.puedeCalificar)
        assertEquals(7, recibida.diasRestantes)

        val ausente = efectoRecepcionSegunda(
            apelacion(EstadoApelacion.EN_CALIFICACION_2, requerimientoId = "7"),
            TipoUsuario.TTAIP,
            recepcion(apelacion(EstadoApelacion.EN_CALIFICACION_2, requerimientoId = "7"), "2026-11-28", "Texto").copy(estado = "AUSENTE"),
            LocalDate.of(2026, 11, 28)
        )
        assertFalse(ausente.puedeCalificar)
        assertNull(ausente.diasRestantes)
    }

    @Test
    fun elBloqueConcatenadoSeQuitaSoloSiLaRecepcionSeMuestra() {
        val fundamentos = "Recurso original\n\n--- SUBSANACIÓN ---\nTexto recibido"
        assertEquals(fundamentos, fundamentoSinBloqueSubsanacion(fundamentos, null))
        assertEquals(fundamentos, fundamentoSinBloqueSubsanacion(fundamentos, "Otro texto"))
        assertEquals("Recurso original", fundamentoSinBloqueSubsanacion(fundamentos, "Texto recibido"))
    }

    private fun recepcion(apelacion: Apelacion, fecha: String, texto: String) = ConsultaRecepcionSubsanacion(
        expedienteTtaipId = "5",
        apelacionId = apelacion.id,
        requerimientoId = apelacion.requerimientoSubsanacionId.orEmpty(),
        expediente = apelacion.expediente,
        estado = "RECIBIDA",
        recepcionId = "3",
        fechaRecepcion = fecha,
        fundamentosAdicionales = texto,
        tiposDocumento = listOf("SUBSANACION")
    )

    private fun apelacion(
        estado: EstadoApelacion,
        requerimientoId: String? = null,
        segundaRegistrada: Boolean = false
    ) = Apelacion(
        id = "15",
        expediente = "00005-2026-JUS/TTAIP",
        expedienteSAIP = "SAIP-2026-10009",
        usuarioId = "1",
        apelante = Apelante("Ana", "", ""),
        entidad = "JUS",
        entidadId = "1",
        asunto = "Asunto",
        fundamentoLegal = "Recurso original",
        exposicionHechos = "",
        pretension = "",
        fechaPresentacion = 0L,
        estado = estado,
        expedienteTtaip = expediente(estado),
        requerimientoSubsanacionId = requerimientoId,
        resolucionSegundaRegistrada = segundaRegistrada
    )

    private fun expediente(
        estado: EstadoApelacion,
        descargos: List<DescargoEntidadTtaip> = emptyList(),
        notificaciones: List<NotificacionTtaip> = emptyList()
    ) = ExpedienteTtaip(
        id = "5",
        numeroExpediente = "00005-2026-JUS/TTAIP",
        estado = if (estado == EstadoApelacion.NO_RECONOCIDO) "ESTADO_DESCONOCIDO" else estado.name,
        fechaApertura = null,
        fechaActualizacion = null,
        fechaPrimeraCalificacion = null,
        fechaSegundaCalificacion = null,
        fechaResolucionFinal = null,
        fechaLimiteResolucion = null,
        trazabilidadMinima = null,
        sala = null,
        miembros = emptyList(),
        resoluciones = emptyList(),
        cedulas = emptyList(),
        notificaciones = notificaciones,
        historial = emptyList(),
        reprocesos = emptyList(),
        descargos = descargos,
        suspensiones = emptyList(),
        cumplimientos = emptyList()
    )

    private fun expediente(estado: String) = expediente(EstadoApelacion.EN_RESOLUCION).copy(estado = estado)

    private fun descargo(estado: String) = DescargoEntidadTtaip(
        id = "1",
        entidadNombre = "JUS",
        fechaRequerimiento = null,
        fechaLimiteDescargo = null,
        fechaPresentacion = null,
        estado = estado,
        resumen = null,
        documento = null,
        responsableEntidad = null,
        observacion = null,
        trazabilidad = null
    )

    private fun suspension(estado: String, motivo: String) = SuspensionPlazoTtaip(
        id = "1",
        motivo = motivo,
        solicitante = null,
        motivoDetalle = null,
        fechaInicio = null,
        fechaFin = null,
        diasSuspendidos = null,
        estado = estado,
        observacion = null
    )

    private fun notificacion(
        estado: String,
        validada: Boolean = false,
        resultado: String? = null,
        acuse: String? = null
    ) = NotificacionTtaip(
        id = "8",
        cedulaId = "4",
        numeroCedula = "CED-1",
        destinatario = "CIUDADANO",
        destinatarioNombre = null,
        destinatarioEmail = null,
        fechaNotificacion = null,
        medio = null,
        medioNotificacion = null,
        estado = estado,
        detalle = null,
        fechaEnvio = null,
        codigoEnvio = null,
        codigoConstancia = null,
        constanciaEnvio = null,
        acuseAutomatico = null,
        fechaAcuse = null,
        estadoAcuse = acuse,
        resultadoNotificacion = resultado,
        evidenciaUrl = null,
        referenciaEvidencia = null,
        validadaManualmente = validada,
        fechaValidacionManual = null,
        responsableValidacion = null,
        observacionValidacion = null,
        trazabilidad = null
    )
}
