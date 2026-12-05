package pe.gob.saip.backend.model.entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.MockedStatic;

import pe.gob.saip.backend.config.ClockConfig;
import pe.gob.saip.backend.util.DiasHabilesUtil;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

class SolicitudTest {

    /**
     * Avanza días hábiles respetando fines de semana y feriados nacionales del Perú.
     */
    private static LocalDate avanzarDiasHabiles(LocalDate desde, int diasHabiles) {
        return DiasHabilesUtil.sumarDiasHabiles(desde, diasHabiles);
    }

    private Solicitud crearSolicitud(Solicitud.EstadoSolicitud estado, LocalDate fechaLimite) {
        Solicitud s = new Solicitud();
        s.setIdSolicitud(1L);
        s.setExpediente("SAIP-2025-00001");
        s.setAsunto("Test");
        s.setDescripcion("Descripción");
        s.setEstado(estado);
        s.setFechaPresentacion(LocalDateTime.now());
        s.setFechaLimite(fechaLimite);
        return s;
    }

    @Test
    void getId_debeRetornarIdSolicitud() {
        Solicitud s = crearSolicitud(Solicitud.EstadoSolicitud.RECEPCIONADA, avanzarDiasHabiles(LocalDate.now(), 10));
        assertThat(s.getId()).isEqualTo(1L);
    }

    @Test
    void getSemaforo_conMuchosDiasRestantes_debeSerVerde() {
        // 7 días hábiles restantes → VERDE (>4)
        Solicitud s = crearSolicitud(Solicitud.EstadoSolicitud.RECEPCIONADA, avanzarDiasHabiles(LocalDate.now(), 7));
        assertThat(s.getSemaforo()).isEqualTo("VERDE");
    }

    @Test
    void getSemaforo_conPocosDiasRestantes_debeSerAmbar() {
        // 3 días hábiles restantes → AMBAR (3-4)
        Solicitud s = crearSolicitud(Solicitud.EstadoSolicitud.RECEPCIONADA, avanzarDiasHabiles(LocalDate.now(), 3));
        assertThat(s.getSemaforo()).isEqualTo("AMBAR");
    }

    @Test
    void getSemaforo_urgente_debeSerRojo() {
        // fechaLimite = hoy → contarDiasHabiles(hoy, hoy) = 1 (día hábil) o 0 (fin de semana), ambos ≤ 1 → ROJO
        Solicitud s = crearSolicitud(Solicitud.EstadoSolicitud.RECEPCIONADA, LocalDate.now());
        assertThat(s.getSemaforo()).isEqualTo("ROJO");
    }

    @Test
    void getSemaforo_vencido_debeSerNegro() {
        // Usar fecha suficientemente en el pasado para garantizar al menos 1 día hábil vencido
        Solicitud s = crearSolicitud(Solicitud.EstadoSolicitud.RECEPCIONADA, LocalDate.now().minusDays(5));
        assertThat(s.getSemaforo()).isEqualTo("NEGRO");
    }

    @Test
    void isSilencioAdministrativo_vencidaYRecepcionada_debeSerTrue() {
        Solicitud s = crearSolicitud(Solicitud.EstadoSolicitud.RECEPCIONADA, LocalDate.now().minusDays(5));
        assertThat(s.isSilencioAdministrativo()).isTrue();
    }

    @Test
    void isSilencioAdministrativo_vencidaYEnRevision_debeSerTrue() {
        Solicitud s = crearSolicitud(Solicitud.EstadoSolicitud.EN_REVISION, LocalDate.now().minusDays(5));
        assertThat(s.isSilencioAdministrativo()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = Solicitud.EstadoSolicitud.class, names = {"RESPONDIDA", "DENEGADA", "CONCLUIDA", "VENCIDA"})
    void isSilencioAdministrativo_estadosFinales_debeSerFalse(Solicitud.EstadoSolicitud estado) {
        Solicitud s = crearSolicitud(estado, LocalDate.now().minusDays(5));
        assertThat(s.isSilencioAdministrativo()).isFalse();
    }

    @Test
    void isSilencioAdministrativo_noVencida_debeSerFalse() {
        Solicitud s = crearSolicitud(Solicitud.EstadoSolicitud.RECEPCIONADA, LocalDate.now().plusDays(5));
        assertThat(s.isSilencioAdministrativo()).isFalse();
    }

    @Test
    void getDiasRestantes_sinFechaLimite_debeRetornarCero() {
        Solicitud s = crearSolicitud(Solicitud.EstadoSolicitud.RECEPCIONADA, null);
        assertThat(s.getDiasRestantes()).isZero();
    }

    @Test
    void getDiasRestantes_elDiaDeRegistro_conservaLosDiezDiasHabiles() {
        LocalDate hoy = LocalDate.now();
        LocalDate efectiva = DiasHabilesUtil.recepcionEfectiva(hoy);
        Solicitud s = crearSolicitud(Solicitud.EstadoSolicitud.RECEPCIONADA, DiasHabilesUtil.sumarDiasHabiles(efectiva, 10));
        s.setFechaPresentacion(hoy.atTime(9, 30));
        assertThat(s.getDiasRestantes()).isEqualTo(10);
    }

    @ParameterizedTest(name = "subsanación el {0}: el saldo de ese día es el plazo completo")
    @MethodSource("fechasDeSubsanacion")
    void getDiasRestantes_elDiaDeLaSubsanacionConservaElPlazoCompleto(LocalDate fecha) {
        LocalDate efectiva = DiasHabilesUtil.recepcionEfectiva(fecha);
        LocalDate limite = DiasHabilesUtil.sumarDiasHabiles(efectiva, 10);
        Solicitud s = crearSolicitud(Solicitud.EstadoSolicitud.EN_REVISION, limite);
        s.setFechaPresentacion(fecha.minusDays(20).atStartOfDay());
        ObservacionSolicitud observacion = new ObservacionSolicitud();
        observacion.setEstado(ObservacionSolicitud.EstadoObservacion.SUBSANADA);
        observacion.setFechaSubsanacion(fecha.atTime(11, 0));
        s.setObservaciones(List.of(observacion));

        try (MockedStatic<LocalDate> reloj = mockStatic(LocalDate.class, CALLS_REAL_METHODS)) {
            reloj.when(() -> LocalDate.now(ClockConfig.ZONA_LIMA)).thenReturn(fecha);
            assertThat(s.getDiasRestantes()).isEqualTo(10);
        }
    }

    static Stream<LocalDate> fechasDeSubsanacion() {
        return Stream.of(
                LocalDate.of(2026, 11, 27),
                LocalDate.of(2026, 11, 28),
                LocalDate.of(2026, 12, 5));
    }
}
