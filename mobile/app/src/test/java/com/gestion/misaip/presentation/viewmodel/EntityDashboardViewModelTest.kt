package com.gestion.misaip.presentation.viewmodel

import com.gestion.misaip.core.domain.model.ElevacionApelacion
import com.gestion.misaip.core.domain.model.EstadoElevacionApelacion
import com.gestion.misaip.core.domain.model.Pagina
import com.gestion.misaip.core.domain.model.Solicitud
import com.gestion.misaip.core.domain.model.TipoUsuario
import com.gestion.misaip.core.domain.model.Usuario
import com.gestion.misaip.core.domain.usecase.apelacion.ElevarApelacionUseCase
import com.gestion.misaip.core.domain.usecase.apelacion.GetPendientesElevacionEntidadUseCase
import com.gestion.misaip.core.domain.usecase.auth.GetUsuarioActualUseCase
import com.gestion.misaip.core.domain.usecase.solicitud.CargarSolicitudesEntidadPaginaUseCase
import com.gestion.misaip.core.domain.usecase.solicitud.IniciarRevisionUseCase
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EntityDashboardViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val usuario = mockk<GetUsuarioActualUseCase>()
    private val solicitudes = mockk<CargarSolicitudesEntidadPaginaUseCase>()
    private val revision = mockk<IniciarRevisionUseCase>(relaxed = true)
    private val pendientes = mockk<GetPendientesElevacionEntidadUseCase>()
    private val elevar = mockk<ElevarApelacionUseCase>(relaxed = true)
    private val hoy = LocalDate.of(2026, 12, 18)
    private lateinit var viewModel: EntityDashboardViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(dispatcher)
        every { usuario() } returns flowOf(
            Usuario(
                id = "1",
                tipo = TipoUsuario.FUNCIONARIO,
                nombre = "Funcionario sintético",
                entidad = "Entidad sintética",
                entidadId = "9",
                cargo = "Analista",
                fechaRegistro = 0L
            )
        )
        coEvery { solicitudes(any(), any(), any()) } returns Pagina(
            contenido = emptyList<Solicitud>(),
            pagina = 0,
            tamano = 20,
            totalElementos = 0,
            totalPaginas = 1,
            ultima = true
        )
        viewModel = EntityDashboardViewModel(
            getUsuarioActualUseCase = usuario,
            cargarSolicitudesEntidadPaginaUseCase = solicitudes,
            iniciarRevisionUseCase = revision,
            getPendientesElevacionEntidadUseCase = pendientes,
            elevarApelacionUseCase = elevar,
            hoy = { hoy }
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `muestra elevar para pendiente y vencida y marca fuera de plazo`() = runTest(dispatcher) {
        coEvery { pendientes(any()) } returns listOf(
            elevacion("al-dia", EstadoElevacionApelacion.PENDIENTE, "2026-12-21"),
            elevacion("pendiente-tarde", EstadoElevacionApelacion.PENDIENTE, "2026-12-11"),
            elevacion("en-el-limite", EstadoElevacionApelacion.PENDIENTE, "2026-12-18"),
            elevacion("vencida", EstadoElevacionApelacion.VENCIDA_NO_ELEVADA, "2026-12-11"),
            elevacion("ya-elevada", EstadoElevacionApelacion.ELEVADA, "2026-12-11"),
            elevacion("excepcional", EstadoElevacionApelacion.COMUNICADA_POR_CIUDADANO, "2026-12-11")
        )

        viewModel.cargarDatos()
        advanceUntilIdle()

        val items = viewModel.uiState.value.elevacionesPendientes
        assertEquals(listOf("al-dia", "pendiente-tarde", "en-el-limite", "vencida"), items.map { it.elevacion.id })
        assertFalse(items[0].fueraDePlazo)
        assertTrue(items[1].fueraDePlazo)
        assertFalse(items[2].fueraDePlazo)
        assertTrue(items[3].fueraDePlazo)
    }

    private fun elevacion(
        id: String,
        estado: EstadoElevacionApelacion,
        limite: String
    ) = ElevacionApelacion(
        id = id,
        apelacionId = id,
        expedienteReservado = "000$id-2026-JUS/TTAIP",
        entidadOrigenId = "9",
        entidadOrigenNombre = "Entidad sintética",
        fechaPresentacionAnteEntidad = "2026-12-05",
        fechaLimiteElevacion = limite,
        estado = estado,
        referenciaCargoPresentacion = "Cargo sintético"
    )
}
