package pe.gob.saip.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pe.gob.saip.backend.model.dto.AdmitirElevacionExcepcionalRequest;
import pe.gob.saip.backend.model.dto.ComunicarOmisionElevacionRequest;
import pe.gob.saip.backend.model.dto.CrearApelacionAnteEntidadRequest;
import pe.gob.saip.backend.model.dto.ElevarApelacionTtaipRequest;
import pe.gob.saip.backend.model.entity.Apelacion;
import pe.gob.saip.backend.model.entity.Ciudadano;
import pe.gob.saip.backend.model.entity.ElevacionApelacionTtaip;
import pe.gob.saip.backend.model.entity.Entidad;
import pe.gob.saip.backend.model.entity.Solicitud;
import pe.gob.saip.backend.repository.ElevacionApelacionTtaipRepository;
import pe.gob.saip.backend.util.DiasHabilesUtil;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ElevacionApelacionTtaipServiceTest {

    @Mock
    ElevacionApelacionTtaipRepository elevacionRepository;

    @Mock
    ApelacionService apelacionService;

    @Mock
    SolicitudService solicitudService;

    @Mock
    CiudadanoService ciudadanoService;

    @Mock
    ExpedienteTtaipService expedienteTtaipService;

    @Mock
    PlazoCalculadorService plazoCalculadorService;

    @InjectMocks
    ElevacionApelacionTtaipService service;

    @BeforeEach
    void fechaEfectivaNacional() {
        lenient().when(plazoCalculadorService.recepcionEfectiva(any(LocalDate.class), nullable(Long.class)))
                .thenAnswer(inv -> DiasHabilesUtil.recepcionEfectiva(inv.getArgument(0)));
    }

    @Test
    void listarPendientesPorEntidad_incluyeLaVencidaDeEsaEntidadYNoLaDeOtra() {
        ElevacionApelacionTtaip vencida = crearElevacion(
                ElevacionApelacionTtaip.EstadoElevacion.VENCIDA_NO_ELEVADA,
                LocalDate.now().minusDays(3));
        List<ElevacionApelacionTtaip.EstadoElevacion> remitibles = List.of(
                ElevacionApelacionTtaip.EstadoElevacion.PENDIENTE,
                ElevacionApelacionTtaip.EstadoElevacion.VENCIDA_NO_ELEVADA);
        when(elevacionRepository.findByEntidadOrigen_IdEntidadAndEstadoElevacionInOrderByFechaLimiteElevacionAsc(
                eq(7L), eq(remitibles))).thenReturn(List.of(vencida));

        assertThat(service.listarPendientesPorEntidad(7L)).containsExactly(vencida);
        assertThat(service.listarPendientesPorEntidad(8L)).isEmpty();
        verify(elevacionRepository).findByEntidadOrigen_IdEntidadAndEstadoElevacionInOrderByFechaLimiteElevacionAsc(
                eq(8L), eq(remitibles));
    }

    @Test
    void registrarPresentacionAnteEntidad_debeReservarApelacionYCalcularDosDiasHabiles() {
        Solicitud solicitud = crearSolicitud();
        Ciudadano ciudadano = solicitud.getCiudadano();
        LocalDate fechaPresentacion = LocalDate.now();
        when(solicitudService.findById(15L)).thenReturn(Optional.of(solicitud));
        when(ciudadanoService.findById(10L)).thenReturn(Optional.of(ciudadano));
        when(apelacionService.save(any(Apelacion.class))).thenAnswer(invocation -> {
            Apelacion apelacion = invocation.getArgument(0);
            apelacion.setIdApelacion(30L);
            apelacion.setExpediente("00030-2026-JUS/TTAIP");
            return apelacion;
        });
        when(elevacionRepository.save(any(ElevacionApelacionTtaip.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Apelacion apelacion = service.registrarPresentacionAnteEntidad(new CrearApelacionAnteEntidadRequest(
                15L,
                10L,
                "Fundamentos suficientes para presentar la apelación ante la entidad pública.",
                fechaPresentacion,
                "cargo-entidad-001.pdf",
                null));

        assertThat(apelacion.getEstado()).isEqualTo(Apelacion.EstadoApelacion.PENDIENTE_ELEVACION);
        assertThat(apelacion.getExpedienteTtaip()).isNull();
        assertThat(apelacion.getElevacion().getFechaLimiteElevacion())
                .isEqualTo(DiasHabilesUtil.sumarDiasHabiles(DiasHabilesUtil.recepcionEfectiva(fechaPresentacion), 2));
        assertThat(apelacion.getElevacion().getEstadoElevacion())
                .isEqualTo(ElevacionApelacionTtaip.EstadoElevacion.PENDIENTE);
    }

    @ParameterizedTest
    @CsvSource({
            "2026-11-27, 2026-12-01",
            "2026-11-28, 2026-12-02",
            "2026-12-05, 2026-12-11"
    })
    void elevacionUsaLaMismaFechaEfectivaQueLaColaDelTribunal(LocalDate presentada, LocalDate limite) {
        Solicitud solicitud = crearSolicitud();
        when(solicitudService.findById(15L)).thenReturn(Optional.of(solicitud));
        when(ciudadanoService.findById(10L)).thenReturn(Optional.of(solicitud.getCiudadano()));
        when(apelacionService.save(any(Apelacion.class))).thenAnswer(invocation -> {
            Apelacion apelacion = invocation.getArgument(0);
            apelacion.setIdApelacion(30L);
            return apelacion;
        });
        when(elevacionRepository.save(any(ElevacionApelacionTtaip.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Apelacion apelacion = service.registrarPresentacionAnteEntidad(new CrearApelacionAnteEntidadRequest(
                15L, 10L, "Fundamentos suficientes para presentar la apelación ante la entidad pública.",
                presentada, "cargo-entidad-001.pdf", null));

        assertThat(apelacion.getElevacion().getFechaLimiteElevacion()).isEqualTo(limite);
    }

    @Test
    void elevar_dentroDelPlazo_debeAbrirExpedienteEnPrimeraCalificacion() {
        ElevacionApelacionTtaip elevacion = crearElevacion(
                ElevacionApelacionTtaip.EstadoElevacion.PENDIENTE,
                DiasHabilesUtil.sumarDiasHabiles(LocalDate.now(), 2));
        when(elevacionRepository.findByApelacion_IdApelacion(30L)).thenReturn(Optional.of(elevacion));
        when(elevacionRepository.save(elevacion)).thenReturn(elevacion);
        when(apelacionService.save(elevacion.getApelacion())).thenReturn(elevacion.getApelacion());

        Apelacion apelacion = service.elevar(30L, new ElevarApelacionTtaipRequest(
                "Funcionario de Transparencia",
                "expediente-elevado-030.pdf",
                null));

        assertThat(apelacion.getEstado()).isEqualTo(Apelacion.EstadoApelacion.EN_CALIFICACION_1);
        assertThat(elevacion.getEstadoElevacion()).isEqualTo(ElevacionApelacionTtaip.EstadoElevacion.ELEVADA);
        assertThat(elevacion.getFechaElevacionTtaip()).isNotNull();
        verify(expedienteTtaipService).obtenerOCrearParaApelacion(apelacion);
    }

    @Test
    void elevar_despuesDelLimite_abreExpedienteSinBorrarElLimite() {
        LocalDate limite = LocalDate.now().minusDays(3);
        ElevacionApelacionTtaip elevacion = crearElevacion(
                ElevacionApelacionTtaip.EstadoElevacion.PENDIENTE, limite);
        when(elevacionRepository.findByApelacion_IdApelacion(30L)).thenReturn(Optional.of(elevacion));
        when(elevacionRepository.save(elevacion)).thenReturn(elevacion);
        when(apelacionService.save(elevacion.getApelacion())).thenReturn(elevacion.getApelacion());

        Apelacion apelacion = service.elevar(30L, new ElevarApelacionTtaipRequest(
                "Funcionario de Transparencia", "expediente-elevado-030.pdf", null));

        assertThat(apelacion.getEstado()).isEqualTo(Apelacion.EstadoApelacion.EN_CALIFICACION_1);
        assertThat(elevacion.getEstadoElevacion()).isEqualTo(ElevacionApelacionTtaip.EstadoElevacion.ELEVADA);
        assertThat(elevacion.getFechaLimiteElevacion()).isEqualTo(limite);
        assertThat(elevacion.getTrazabilidad()).contains("después del límite " + limite);
        verify(expedienteTtaipService).obtenerOCrearParaApelacion(apelacion);
    }

    @Test
    void elevar_desdeVencidaNoElevada_abreExpediente() {
        ElevacionApelacionTtaip elevacion = crearElevacion(
                ElevacionApelacionTtaip.EstadoElevacion.VENCIDA_NO_ELEVADA, LocalDate.now().minusDays(1));
        when(elevacionRepository.findByApelacion_IdApelacion(30L)).thenReturn(Optional.of(elevacion));
        when(elevacionRepository.save(elevacion)).thenReturn(elevacion);
        when(apelacionService.save(elevacion.getApelacion())).thenReturn(elevacion.getApelacion());

        service.elevar(30L, new ElevarApelacionTtaipRequest(
                "Funcionario de Transparencia", "expediente-elevado-030.pdf", null));

        assertThat(elevacion.getEstadoElevacion()).isEqualTo(ElevacionApelacionTtaip.EstadoElevacion.ELEVADA);
        verify(expedienteTtaipService).obtenerOCrearParaApelacion(elevacion.getApelacion());
    }

    @Test
    void elevar_conComunicacionOAdmisionExcepcional_rechazaSinAbrirExpediente() {
        ElevacionApelacionTtaip elevacion = crearElevacion(
                ElevacionApelacionTtaip.EstadoElevacion.COMUNICADA_POR_CIUDADANO, LocalDate.now().minusDays(1));
        elevacion.setFechaComunicacionCiudadano(java.time.LocalDateTime.now().minusDays(1));
        when(elevacionRepository.findByApelacion_IdApelacion(30L)).thenReturn(Optional.of(elevacion));

        assertThatThrownBy(() -> service.elevar(30L, new ElevarApelacionTtaipRequest(
                "Funcionario de Transparencia", "expediente-elevado-030.pdf", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("vía excepcional");
        verify(expedienteTtaipService, never()).obtenerOCrearParaApelacion(any());
    }

    @Test
    void elevar_conExpedienteExistente_rechazaSinAbrirOtro() {
        ElevacionApelacionTtaip elevacion = crearElevacion(
                ElevacionApelacionTtaip.EstadoElevacion.PENDIENTE, LocalDate.now().plusDays(1));
        when(elevacionRepository.findByApelacion_IdApelacion(30L)).thenReturn(Optional.of(elevacion));
        when(expedienteTtaipService.existeParaApelacion(30L)).thenReturn(true);

        assertThatThrownBy(() -> service.elevar(30L, new ElevarApelacionTtaipRequest(
                "Funcionario de Transparencia", "expediente-elevado-030.pdf", null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("expediente");
        verify(expedienteTtaipService, never()).obtenerOCrearParaApelacion(any());
    }

    @Test
    void admitirExcepcionalmente_conOmisionComunicada_debeAbrirExpediente() {
        ElevacionApelacionTtaip elevacion = crearElevacion(
                ElevacionApelacionTtaip.EstadoElevacion.VENCIDA_NO_ELEVADA,
                LocalDate.now().minusDays(1));
        when(elevacionRepository.findByApelacion_IdApelacion(30L)).thenReturn(Optional.of(elevacion));
        when(elevacionRepository.save(elevacion)).thenReturn(elevacion);

        service.comunicarOmision(30L, new ComunicarOmisionElevacionRequest(
                "cargo-y-captura-omision.pdf",
                "La entidad no elevó el recurso dentro del plazo."));
        when(apelacionService.save(elevacion.getApelacion())).thenReturn(elevacion.getApelacion());

        Apelacion apelacion = service.admitirExcepcionalmente(30L, new AdmitirElevacionExcepcionalRequest(
                "Secretaría Técnica TTAIP",
                "Se admite excepcionalmente por omisión acreditada."));

        assertThat(apelacion.getEstado()).isEqualTo(Apelacion.EstadoApelacion.EN_CALIFICACION_1);
        assertThat(elevacion.getEstadoElevacion())
                .isEqualTo(ElevacionApelacionTtaip.EstadoElevacion.ADMITIDA_EXCEPCIONALMENTE);
        assertThat(elevacion.getReferenciaPruebaOmision()).isEqualTo("cargo-y-captura-omision.pdf");
        verify(expedienteTtaipService).obtenerOCrearParaApelacion(apelacion);
    }

    private Solicitud crearSolicitud() {
        Ciudadano ciudadano = new Ciudadano();
        ciudadano.setIdUsuario(10L);
        Entidad entidad = new Entidad();
        entidad.setIdEntidad(5L);
        entidad.setNombre("Entidad Pública");
        entidad.setActiva(true);
        Solicitud solicitud = new Solicitud();
        solicitud.setIdSolicitud(15L);
        solicitud.setCiudadano(ciudadano);
        solicitud.setEntidad(entidad);
        return solicitud;
    }

    private ElevacionApelacionTtaip crearElevacion(ElevacionApelacionTtaip.EstadoElevacion estado,
                                                    LocalDate fechaLimite) {
        Solicitud solicitud = crearSolicitud();
        Apelacion apelacion = new Apelacion();
        apelacion.setIdApelacion(30L);
        apelacion.setExpediente("00030-2026-JUS/TTAIP");
        apelacion.setSolicitud(solicitud);
        apelacion.setCiudadano(solicitud.getCiudadano());
        apelacion.setEstado(Apelacion.EstadoApelacion.PENDIENTE_ELEVACION);

        ElevacionApelacionTtaip elevacion = new ElevacionApelacionTtaip();
        elevacion.setIdElevacion(20L);
        elevacion.setApelacion(apelacion);
        elevacion.setEntidadOrigen(solicitud.getEntidad());
        elevacion.setFechaPresentacionAnteEntidad(LocalDate.now().minusDays(4));
        elevacion.setFechaLimiteElevacion(fechaLimite);
        elevacion.setReferenciaCargoPresentacion("cargo-entidad.pdf");
        elevacion.setEstadoElevacion(estado);
        apelacion.setElevacion(elevacion);
        return elevacion;
    }
}
