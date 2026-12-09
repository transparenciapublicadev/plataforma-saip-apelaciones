package pe.gob.saip.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import pe.gob.saip.backend.config.RelojAjustable;
import pe.gob.saip.backend.scheduler.PlazoAlertaScheduler;
import pe.gob.saip.backend.service.CumplimientoDocumentalTtaipService;

class RelojE2eControllerTest {

    private static final String TOKEN = "token-de-prueba-e2e";

    @Test
    void fijaConsultaYSueltaSoloConElTokenDeLaCorrida() {
        RelojAjustable reloj = new RelojAjustable(Clock.fixed(Instant.parse("2026-03-02T15:00:00Z"), java.time.ZoneOffset.UTC));
        RelojE2eController controlador = new RelojE2eController(reloj, TOKEN);

        Map<String, Object> fijado = controlador.fijar(TOKEN, new RelojE2eController.FechaRelojRequest("2026-12-18", null));

        assertThat(fijado).containsEntry("fijado", true).containsEntry("fecha", "2026-12-18");
        assertThat(LocalDate.now(reloj)).isEqualTo(LocalDate.of(2026, 12, 18));
        assertThat(controlador.consultar(TOKEN)).containsEntry("fecha", "2026-12-18");

        assertThat(controlador.soltar(TOKEN)).containsEntry("fijado", false).containsEntry("fecha", "2026-03-02");
    }

    @Test
    void unTokenAjenoNoMueveElReloj() {
        RelojAjustable reloj = new RelojAjustable(Clock.systemUTC());
        RelojE2eController controlador = new RelojE2eController(reloj, TOKEN);

        assertThatThrownBy(() -> controlador.fijar("otro-token", new RelojE2eController.FechaRelojRequest("2026-12-18", null)))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(reloj.estaFijado()).isFalse();
    }

    @Test
    void unaFechaIlegibleNoFijaElReloj() {
        RelojAjustable reloj = new RelojAjustable(Clock.systemUTC());
        RelojE2eController controlador = new RelojE2eController(reloj, TOKEN);

        assertThatThrownBy(() -> controlador.fijar(TOKEN, new RelojE2eController.FechaRelojRequest("18-12-2026", null)))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(reloj.estaFijado()).isFalse();
    }

    @Test
    void ejecutaLosTresProcesosDeLaListaBlancaConTokenValido() {
        RelojAjustable reloj = new RelojAjustable(Clock.systemUTC());
        reloj.fijar(LocalDate.of(2026, 12, 18));
        PlazoAlertaScheduler scheduler = mock(PlazoAlertaScheduler.class);
        CumplimientoDocumentalTtaipService cumplimiento = mock(CumplimientoDocumentalTtaipService.class);
        when(cumplimiento.procesarVencidos()).thenReturn(3);

        RelojE2eController controlador = new RelojE2eController(reloj, TOKEN, scheduler, cumplimiento);

        assertThat(controlador.ejecutarVencimientos(TOKEN,
                new RelojE2eController.VencimientosRequest("auditoria_plazos_saip")))
                .containsEntry("proceso", "auditoria_plazos_saip")
                .containsEntry("fecha", "2026-12-18")
                .containsEntry("zona", "America/Lima");
        verify(scheduler).procesarAuditoriaDePlazos();

        assertThat(controlador.ejecutarVencimientos(TOKEN,
                new RelojE2eController.VencimientosRequest("subsanaciones_vencidas")))
                .containsEntry("proceso", "subsanaciones_vencidas")
                .containsEntry("fecha", "2026-12-18");
        verify(scheduler).procesarSubsanacionesVencidasDiarias();

        assertThat(controlador.ejecutarVencimientos(TOKEN,
                new RelojE2eController.VencimientosRequest("cumplimiento_documental")))
                .containsEntry("proceso", "cumplimiento_documental")
                .containsEntry("vencidos", 3)
                .containsEntry("fecha", "2026-12-18");
        verify(cumplimiento).procesarVencidos();
    }

    @Test
    void rechazaVencimientosConTokenAjenoOProcesoFueraDeListaBlanca() {
        RelojAjustable reloj = new RelojAjustable(Clock.systemUTC());
        PlazoAlertaScheduler scheduler = mock(PlazoAlertaScheduler.class);
        CumplimientoDocumentalTtaipService cumplimiento = mock(CumplimientoDocumentalTtaipService.class);
        RelojE2eController controlador = new RelojE2eController(reloj, TOKEN, scheduler, cumplimiento);

        assertThatThrownBy(() -> controlador.ejecutarVencimientos("otro-token",
                new RelojE2eController.VencimientosRequest("auditoria_plazos_saip")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));

        for (String invalido : new String[] { "", "   ", "todos", "liquidaciones_saip" }) {
            assertThatThrownBy(() -> controlador.ejecutarVencimientos(TOKEN,
                    new RelojE2eController.VencimientosRequest(invalido)))
                    .isInstanceOfSatisfying(ResponseStatusException.class,
                            ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        }

        assertThatThrownBy(() -> controlador.ejecutarVencimientos(TOKEN, null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));

        verifyNoInteractions(scheduler, cumplimiento);
    }
}
