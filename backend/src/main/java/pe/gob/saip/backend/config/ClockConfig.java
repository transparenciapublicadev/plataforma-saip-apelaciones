package pe.gob.saip.backend.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
public class ClockConfig {

    public static final ZoneId ZONA_LIMA = ZoneId.of("America/Lima");

    @Bean
    @Profile("!e2e")
    public Clock clock() {
        return Clock.system(ZONA_LIMA);
    }

    @Bean
    @Profile("e2e")
    public Clock relojDePrueba() {
        return new RelojAjustable(Clock.system(ZONA_LIMA));
    }
}
