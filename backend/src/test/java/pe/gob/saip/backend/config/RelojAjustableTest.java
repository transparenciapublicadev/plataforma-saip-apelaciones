package pe.gob.saip.backend.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class RelojAjustableTest {

    @Test
    void sinFijarSigueAlRelojDeSistema() {
        Clock sistema = Clock.fixed(Instant.parse("2026-03-02T15:00:00Z"), ClockConfig.ZONA_LIMA);
        RelojAjustable reloj = new RelojAjustable(sistema);

        assertThat(reloj.estaFijado()).isFalse();
        assertThat(LocalDate.now(reloj)).isEqualTo(LocalDate.of(2026, 3, 2));
    }

    @Test
    void fijarCambiaLaFechaYWithZoneSigueElAjustePosterior() {
        Clock sistema = Clock.fixed(Instant.parse("2026-03-02T15:00:00Z"), ZoneOffset.UTC);
        RelojAjustable reloj = new RelojAjustable(sistema);

        reloj.fijar(LocalDate.of(2026, 12, 18));

        assertThat(reloj.estaFijado()).isTrue();
        assertThat(LocalDate.now(reloj)).isEqualTo(LocalDate.of(2026, 12, 18));
        assertThat(LocalDate.now(reloj.withZone(ClockConfig.ZONA_LIMA))).isEqualTo(LocalDate.of(2026, 12, 18));

        reloj.fijar(LocalDate.of(2026, 12, 5));
        assertThat(LocalDate.now(reloj.withZone(ZoneOffset.UTC))).isEqualTo(LocalDate.of(2026, 12, 5));

        reloj.soltar();
        assertThat(reloj.estaFijado()).isFalse();
        assertThat(LocalDate.now(reloj)).isEqualTo(LocalDate.of(2026, 3, 2));
    }
}
