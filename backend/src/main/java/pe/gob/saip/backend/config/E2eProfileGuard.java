package pe.gob.saip.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

@Component
@Profile("e2e")
public class E2eProfileGuard {

    public E2eProfileGuard(Environment environment,
                           @Value("${spring.datasource.url}") String url,
                           @Value("${app.e2e.token:}") String token) {
        if (environment.acceptsProfiles(Profiles.of("prod", "staging"))) {
            throw new IllegalStateException(
                    "El perfil e2e no puede activarse junto con prod o staging");
        }
        if (url == null || url.contains("saip_db") || url.matches("(?i).*://[^/]*:5432/.*")) {
            throw new IllegalStateException("El perfil e2e no usa la base de trabajo");
        }
        if (token == null || token.isBlank() || token.length() < 16) {
            throw new IllegalStateException("El perfil e2e requiere app.e2e.token");
        }
    }
}
