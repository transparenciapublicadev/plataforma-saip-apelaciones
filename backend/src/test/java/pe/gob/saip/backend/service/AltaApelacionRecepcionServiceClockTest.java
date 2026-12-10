package pe.gob.saip.backend.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import pe.gob.saip.backend.config.ClockConfig;
import pe.gob.saip.backend.config.StorageProperties;
import pe.gob.saip.backend.model.dto.DocumentoAltaApelacionRequest;
import pe.gob.saip.backend.model.dto.RegistrarAltaApelacionRequest;
import pe.gob.saip.backend.model.entity.AmpliacionPlazoSolicitud;
import pe.gob.saip.backend.model.entity.Ciudadano;
import pe.gob.saip.backend.model.entity.Solicitud;
import pe.gob.saip.backend.model.entity.Usuario;
import pe.gob.saip.backend.repository.AltaApelacionRecepcionRepository;
import pe.gob.saip.backend.repository.CiudadanoRepository;

class AltaApelacionRecepcionServiceClockTest {

    private static final class PasoValidacionPlazo extends RuntimeException {}

    @Test
    void aceptaVentanaDeAmpliacionSegunRelojInyectadoAunqueElRelojDelSistemaYaVencio() {
        // Reloj fijo dentro de la ventana de 15 días hábiles tras 2020-06-15.
        // Si el servicio usara LocalDate.now(ZONA_LIMA), en cualquier año >= 2021 la ventana estaría cerrada
        // (con fechaLimite en 2099) y lanzaría IllegalArgumentException antes de guardar la apelación.
        Clock reloj = Clock.fixed(
                LocalDate.of(2020, 6, 16).atTime(12, 0).atZone(ClockConfig.ZONA_LIMA).toInstant(),
                ClockConfig.ZONA_LIMA);
        Escenario escenario = prepararEscenario(reloj, LocalDate.of(2020, 6, 15), LocalDate.of(2099, 12, 31));

        assertThatThrownBy(() -> escenario.service().registrar(escenario.request(), escenario.archivos()))
                .isInstanceOf(PasoValidacionPlazo.class);
        verify(escenario.apelaciones()).save(any());
    }

    @Test
    void rechazaAntesDeLaVentanaSegunRelojInyectadoAunqueElRelojDelSistemaYaSuperoLaFechaLimite() {
        // Reloj fijo antes del vencimiento ordinario (2020-06-15) y de la fecha límite ampliada (2020-07-31).
        // Si el servicio usara LocalDate.now(ZONA_LIMA), hoy > 2020-07-31 abriría el plazo y llegaría a save().
        Clock reloj = Clock.fixed(
                LocalDate.of(2020, 6, 10).atTime(12, 0).atZone(ClockConfig.ZONA_LIMA).toInstant(),
                ClockConfig.ZONA_LIMA);
        Escenario escenario = prepararEscenario(reloj, LocalDate.of(2020, 6, 15), LocalDate.of(2020, 7, 31));

        assertThatThrownBy(() -> escenario.service().registrar(escenario.request(), escenario.archivos()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("plazo para apelar el cronograma no está abierto");
        verify(escenario.apelaciones(), never()).save(any());
    }

    @Test
    void evaluaLaFechaEnZonaLimaAunqueElClockInyectadoEsteEnUtc() {
        // 2020-06-16T03:00:00Z es 2020-06-16 en UTC (ventana abierta), pero aún 2020-06-15 22:00 en Lima (cerrada).
        Clock relojUtc = Clock.fixed(Instant.parse("2020-06-16T03:00:00Z"), ZoneOffset.UTC);
        Escenario escenario = prepararEscenario(relojUtc, LocalDate.of(2020, 6, 15), LocalDate.of(2020, 7, 31));

        assertThatThrownBy(() -> escenario.service().registrar(escenario.request(), escenario.archivos()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("plazo para apelar el cronograma no está abierto");
        verify(escenario.apelaciones(), never()).save(any());
    }

    private Escenario prepararEscenario(Clock clock, LocalDate limiteOriginal, LocalDate limiteAmpliado) {
        AltaApelacionRecepcionRepository recepciones = mock(AltaApelacionRecepcionRepository.class);
        ApelacionService apelaciones = mock(ApelacionService.class);
        SolicitudService solicitudes = mock(SolicitudService.class);
        ElevacionApelacionTtaipService elevaciones = mock(ElevacionApelacionTtaipService.class);
        ExpedienteTtaipService expedientes = mock(ExpedienteTtaipService.class);
        AutorizacionRecursosService autorizacion = mock(AutorizacionRecursosService.class);
        DocumentoService documentos = mock(DocumentoService.class);
        CiudadanoRepository ciudadanos = mock(CiudadanoRepository.class);
        EntityManager em = mock(EntityManager.class);
        Validator validator = mock(Validator.class);

        StorageProperties properties = new StorageProperties();
        properties.setMaxFileSize(10 * 1024 * 1024L);

        Ciudadano actor = new Ciudadano();
        actor.setIdUsuario(10L);
        actor.setTipoUsuario(Usuario.TipoUsuario.CIUDADANO);

        Solicitud solicitud = new Solicitud();
        solicitud.setIdSolicitud(77L);
        solicitud.setCiudadano(actor);
        solicitud.setEstado(Solicitud.EstadoSolicitud.EN_REVISION);
        solicitud.setFechaLimite(limiteAmpliado);

        AmpliacionPlazoSolicitud ampliacion = new AmpliacionPlazoSolicitud();
        ampliacion.setSolicitud(solicitud);
        ampliacion.setEstadoAmpliacion(AmpliacionPlazoSolicitud.EstadoAmpliacion.REGISTRADA);
        ampliacion.setFechaLimiteOriginal(limiteOriginal);
        ampliacion.setFechaLimiteAmpliada(limiteAmpliado);
        ampliacion.setCronograma(List.of());
        solicitud.setAmpliacionesPlazo(List.of(ampliacion));

        when(autorizacion.obtenerUsuarioActual()).thenReturn(actor);
        when(recepciones.findByClaveOperacion(anyString())).thenReturn(Optional.empty());
        when(solicitudes.bloquearSolicitud(77L)).thenReturn(solicitud);
        when(ciudadanos.findById(10L)).thenReturn(Optional.of(actor));
        when(apelaciones.save(any())).thenThrow(new PasoValidacionPlazo());

        RegistrarAltaApelacionRequest request = new RegistrarAltaApelacionRequest(
                UUID.randomUUID(),
                "DIRECTA_TTAIP",
                77L,
                "Fundamento de apelación por ampliación",
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                List.of(new DocumentoAltaApelacionRequest("SOLICITUD_ORIGINAL", null, null)));

        MockMultipartFile archivo = new MockMultipartFile(
                "archivos", "saip.txt", "text/plain", "copia saip".getBytes(StandardCharsets.UTF_8));

        AltaApelacionRecepcionService service = new AltaApelacionRecepcionService(
                recepciones, apelaciones, solicitudes, elevaciones, expedientes,
                autorizacion, documentos, ciudadanos, em, validator, properties, clock);

        return new Escenario(service, apelaciones, request, List.of(archivo));
    }

    private record Escenario(
            AltaApelacionRecepcionService service,
            ApelacionService apelaciones,
            RegistrarAltaApelacionRequest request,
            List<org.springframework.web.multipart.MultipartFile> archivos) {}
}
