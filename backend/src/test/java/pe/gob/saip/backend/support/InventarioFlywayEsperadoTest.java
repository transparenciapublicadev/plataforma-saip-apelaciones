package pe.gob.saip.backend.support;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class InventarioFlywayEsperadoTest {

    @Test
    void elInventarioSaleDeLasCarpetasYLasSemillasNoEstanEnLaMigracion() {
        var migracion = InventarioFlywayEsperado.versiones("db/migration");
        var completo = InventarioFlywayEsperado.versiones("db/migration", "db/seed");

        assertThat(migracion).doesNotContain("2", "19", "20", "28");
        assertThat(completo).contains("1", "2", "19", "20", "27", "28");
        assertThat(completo).containsAll(migracion);
        assertThat(completo).doesNotHaveDuplicates();
        assertThat(completo).isSortedAccordingTo(java.util.Comparator.comparingInt(Integer::parseInt));
    }
}
