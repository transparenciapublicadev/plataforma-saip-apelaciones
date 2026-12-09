package pe.gob.saip.backend.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.mock.env.MockEnvironment;

class E2eProfileGuardTest {

    @Test
    void aceptaLaBaseDesechableConToken() {
        assertThatCode(() -> new E2eProfileGuard(
                entorno("e2e"),
                "jdbc:postgresql://127.0.0.1:55434/yaiku_e2e_local",
                "token-de-corrida-e2e"))
                .doesNotThrowAnyException();
    }

    @Test
    void rechazaLaBaseDeTrabajoYUnTokenCorto() {
        assertThatThrownBy(() -> new E2eProfileGuard(
                entorno("e2e"),
                "jdbc:postgresql://localhost:5432/saip_db",
                "token-de-corrida-e2e"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("base de trabajo");

        assertThatThrownBy(() -> new E2eProfileGuard(
                entorno("e2e"),
                "jdbc:postgresql://127.0.0.1:55434/yaiku_e2e_local",
                "corto"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("token");
    }

    @Test
    void rechazaE2eJuntoConProdOStaging() {
        assertThatThrownBy(() -> new E2eProfileGuard(
                entorno("e2e", "prod"),
                "jdbc:postgresql://127.0.0.1:55434/yaiku_e2e_local",
                "token-de-corrida-e2e"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prod o staging");

        assertThatThrownBy(() -> new E2eProfileGuard(
                entorno("e2e", "staging"),
                "jdbc:postgresql://127.0.0.1:55434/yaiku_e2e_local",
                "token-de-corrida-e2e"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prod o staging");
    }

    private static Environment entorno(String... perfiles) {
        MockEnvironment ambiente = new MockEnvironment();
        ambiente.setActiveProfiles(perfiles);
        return ambiente;
    }
}
