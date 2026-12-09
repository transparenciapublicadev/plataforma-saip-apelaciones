package pe.gob.saip.backend.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import pe.gob.saip.backend.config.RelojAjustable;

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
}
