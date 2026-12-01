package com.gestion.misaip.presentation.viewmodel

import com.gestion.misaip.core.domain.model.Apelacion
import com.gestion.misaip.core.domain.model.Apelante
import com.gestion.misaip.core.domain.model.EstadoApelacion
import com.gestion.misaip.core.domain.model.ExpedienteTtaip
import com.gestion.misaip.core.domain.model.IntentoNotificacionTtaip
import com.gestion.misaip.core.domain.model.NotificacionTtaip
import com.gestion.misaip.core.domain.repository.ExpedienteTtaipRepository
import com.gestion.misaip.core.domain.usecase.apelacion.GestionarExpedienteTtaipUseCase
import com.gestion.misaip.core.domain.usecase.apelacion.GetExpedienteTtaipUseCase
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TTAIPExpedienteViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<ExpedienteTtaipRepository>()
    private lateinit var viewModel: TTAIPExpedienteViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(dispatcher)
        coEvery { repository.obtenerPorNumero(any()) } returns (apelacion() to expediente())
        viewModel = TTAIPExpedienteViewModel(
            GetExpedienteTtaipUseCase(repository),
            GestionarExpedienteTtaipUseCase(repository)
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `lista vacia queda visible como consulta recibida`() = runTest(dispatcher) {
        coEvery { repository.listarIntentosNotificacion("5", "11") } returns emptyList()
        viewModel.cargar("00005-2026-JUS/TTAIP")
        advanceUntilIdle()

        viewModel.consultarIntentos("11")
        assertTrue(viewModel.uiState.value.consultasIntentos["11"] is ConsultaIntentosNotificacion.Cargando)

        advanceUntilIdle()
        val consulta = viewModel.uiState.value.consultasIntentos["11"]
        assertEquals(ConsultaIntentosNotificacion.Lista(emptyList()), consulta)
        assertEquals(TextosConsultaIntentos.VACIA, "Sin intentos registrados")
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun `lista con intentos conserva cada registro`() = runTest(dispatcher) {
        val intento = intento("3", "ENTREGADO")
        coEvery { repository.listarIntentosNotificacion("5", "11") } returns listOf(intento)
        viewModel.cargar("00005-2026-JUS/TTAIP")
        advanceUntilIdle()

        viewModel.consultarIntentos("11")
        advanceUntilIdle()

        assertEquals(
            ConsultaIntentosNotificacion.Lista(listOf(intento)),
            viewModel.uiState.value.consultasIntentos["11"]
        )
    }

    @Test
    fun `el fallo queda en la cedula y no en el aviso general`() = runTest(dispatcher) {
        coEvery { repository.listarIntentosNotificacion("5", "11") } throws IllegalStateException("Consulta rechazada")
        viewModel.cargar("00005-2026-JUS/TTAIP")
        advanceUntilIdle()

        viewModel.consultarIntentos("11")
        advanceUntilIdle()

        assertEquals(
            ConsultaIntentosNotificacion.Error("Consulta rechazada"),
            viewModel.uiState.value.consultasIntentos["11"]
        )
        assertNull(viewModel.uiState.value.errorMessage)
    }

    private fun apelacion() = Apelacion(
        id = "15",
        expediente = "00005-2026-JUS/TTAIP",
        expedienteSAIP = "SAIP-2026-10009",
        usuarioId = "1",
        apelante = Apelante("Ana", "", ""),
        entidad = "JUS",
        entidadId = "1",
        asunto = "Asunto",
        fundamentoLegal = "Fundamento",
        exposicionHechos = "",
        pretension = "",
        fechaPresentacion = 0L,
        estado = EstadoApelacion.EN_CALIFICACION_2
    )

    private fun expediente() = ExpedienteTtaip(
        id = "5",
        numeroExpediente = "00005-2026-JUS/TTAIP",
        estado = EstadoApelacion.EN_CALIFICACION_2.name,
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
        notificaciones = listOf(notificacion()),
        historial = emptyList(),
        reprocesos = emptyList(),
        descargos = emptyList(),
        suspensiones = emptyList(),
        cumplimientos = emptyList()
    )

    private fun notificacion() = NotificacionTtaip(
        id = "11",
        cedulaId = "4",
        numeroCedula = "CED-1",
        destinatario = "CIUDADANO",
        destinatarioNombre = null,
        destinatarioEmail = null,
        fechaNotificacion = null,
        medio = null,
        medioNotificacion = null,
        estado = "VALIDADA",
        detalle = null,
        fechaEnvio = null,
        codigoEnvio = null,
        codigoConstancia = null,
        constanciaEnvio = null,
        acuseAutomatico = null,
        fechaAcuse = null,
        estadoAcuse = "PENDIENTE",
        resultadoNotificacion = "VALIDADA_MANUALMENTE",
        evidenciaUrl = null,
        referenciaEvidencia = null,
        validadaManualmente = true,
        fechaValidacionManual = null,
        responsableValidacion = null,
        observacionValidacion = null,
        trazabilidad = null
    )

    private fun intento(id: String, estado: String) = IntentoNotificacionTtaip(
        id = id,
        estado = estado,
        canal = "CORREO_ELECTRONICO",
        proveedor = "MOCK",
        codigoCorrelacion = null,
        codigoConstancia = null,
        estadoAcuse = null,
        mensajeTecnicoSanitizado = null,
        fechaIntento = "2026-11-28T10:00",
        fechaRespuesta = null,
        trazabilidad = null
    )
}
