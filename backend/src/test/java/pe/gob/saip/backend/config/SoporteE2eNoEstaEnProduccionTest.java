package pe.gob.saip.backend.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pe.gob.saip.backend.SaipBackendApplication;
import pe.gob.saip.backend.controller.RelojE2eController;

/**
 * Los perfiles de Azure no cargan el reloj de prueba. La base y el almacenamiento
 * de estos contextos son locales: no abren la base de trabajo ni un servicio de Azure.
 */
class SoporteE2eNoEstaEnProduccionTest {

    @Nested
    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
    @ActiveProfiles("prod")
    @AutoConfigureMockMvc
    class PerfilProd {

        @DynamicPropertySource
        static void datosLocales(DynamicPropertyRegistry registro) {
            registro.add("spring.datasource.url",
                    () -> "jdbc:h2:mem:perfil_prod_sin_e2e;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
            registro.add("app.storage.local.base-path",
                    () -> System.getProperty("java.io.tmpdir") + "/yaiku-perfil-prod-sin-e2e");
            datosSinAzure(registro);
        }

        @Autowired
        private MockMvc mvc;

        @Autowired
        private ApplicationContext contexto;

        @Autowired
        private Environment entorno;

        @Test
        void putRelojResponde403O404YNoHayBeans() throws Exception {
            assertThat(entorno.getActiveProfiles()).contains("prod").doesNotContain("e2e");
            comprobarRelojCerrado(mvc, contexto);
        }

        @Test
        void elRelojEsElDelSistemaEnLima() {
            comprobarRelojDeSistema(contexto);
        }

        @Test
        void enProdLasTareasProgramadasSiguenActivas() {
            assertThat(contexto.getBeansOfType(ScheduledAnnotationBeanPostProcessor.class)).isNotEmpty();
        }
    }

    @Nested
    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
    @ActiveProfiles("staging")
    @AutoConfigureMockMvc
    class PerfilStaging {

        @DynamicPropertySource
        static void datosLocales(DynamicPropertyRegistry registro) {
            registro.add("spring.datasource.url",
                    () -> "jdbc:h2:mem:perfil_staging_sin_e2e;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
            registro.add("app.storage.local.base-path",
                    () -> System.getProperty("java.io.tmpdir") + "/yaiku-perfil-staging-sin-e2e");
            datosSinAzure(registro);
        }

        @Autowired
        private MockMvc mvc;

        @Autowired
        private ApplicationContext contexto;

        @Autowired
        private Environment entorno;

        @Test
        void putRelojResponde403O404YNoHayBeans() throws Exception {
            assertThat(entorno.getActiveProfiles()).contains("staging").doesNotContain("e2e");
            comprobarRelojCerrado(mvc, contexto);
        }

        @Test
        void elRelojEsElDelSistemaEnLima() {
            comprobarRelojDeSistema(contexto);
        }

        @Test
        void enStagingLasTareasProgramadasSiguenActivas() {
            assertThat(contexto.getBeansOfType(ScheduledAnnotationBeanPostProcessor.class)).isNotEmpty();
        }
    }

    @Test
    void sinE2eElRelojEsElDelSistemaYNoHayRelojAjustable() {
        new ApplicationContextRunner()
                .withUserConfiguration(ClockConfig.class)
                .run(contexto -> {
                    assertThat(contexto).hasSingleBean(Clock.class);
                    assertThat(contexto).doesNotHaveBean(RelojAjustable.class);
                    Clock reloj = contexto.getBean(Clock.class);
                    assertThat(reloj).isNotInstanceOf(RelojAjustable.class);
                    assertThat(reloj.getZone()).isEqualTo(ZoneId.of("America/Lima"));
                });
    }

    @Test
    void conE2eHayUnSoloRelojYEsAjustable() {
        new ApplicationContextRunner()
                .withInitializer(contexto -> contexto.getEnvironment().setActiveProfiles("e2e"))
                .withUserConfiguration(ClockConfig.class)
                .run(contexto -> {
                    assertThat(contexto).hasSingleBean(Clock.class);
                    assertThat(contexto.getBean(Clock.class)).isInstanceOf(RelojAjustable.class);
                });
    }

    @Test
    void fueraDeE2eEnPerfilPorDefectoLasTareasProgramadasEstanActivas() {
        new ApplicationContextRunner()
                .withUserConfiguration(SchedulingConfig.class)
                .run(contexto -> assertThat(contexto).hasSingleBean(ScheduledAnnotationBeanPostProcessor.class));
    }

    @Test
    void enE2eLasTareasProgramadasQuedanDesactivadasPorConfiguracion() {
        new ApplicationContextRunner()
                .withInitializer(contexto -> contexto.getEnvironment().setActiveProfiles("e2e"))
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withUserConfiguration(SchedulingConfig.class)
                .run(contexto -> {
                    assertThat(contexto.getEnvironment().getProperty("app.scheduling.enabled")).isEqualTo("false");
                    assertThat(contexto).doesNotHaveBean(ScheduledAnnotationBeanPostProcessor.class);
                });
    }

    @Test
    void e2eJuntoConProdNoArranca() {
        exigeQueElGuardiaDetenga("e2e", "prod");
    }

    @Test
    void e2eJuntoConStagingNoArranca() {
        exigeQueElGuardiaDetenga("e2e", "staging");
    }

    private static void datosSinAzure(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.username", () -> "sa");
        registro.add("spring.datasource.password", () -> "");
        registro.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registro.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.H2Dialect");
        registro.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registro.add("spring.flyway.enabled", () -> "false");
        registro.add("app.notifications.mode", () -> "SMTP");
        registro.add("spring.mail.host", () -> "127.0.0.1");
        registro.add("spring.mail.port", () -> "2525");
        registro.add("app.notifications.mail.from", () -> "no-reply@example.test");
        registro.add("spring.mail.properties.mail.smtp.auth", () -> "false");
        registro.add("app.cors.allowed-origin-patterns", () -> "http://127.0.0.1:4200");
        registro.add("app.storage.provider", () -> "local");
        registro.add("app.notifications.push.enabled", () -> "false");
        registro.add("SUPABASE_S3_ENDPOINT", () -> "http://127.0.0.1:9");
        registro.add("SUPABASE_S3_BUCKET_NAME", () -> "bloqueado");
        registro.add("SUPABASE_S3_ACCESS_KEY", () -> "local");
        registro.add("SUPABASE_S3_SECRET_KEY", () -> "local");
        registro.add("pe.gob.saip.storage.provider", () -> "local");
        registro.add("pe.gob.saip.storage.s3.endpoint", () -> "http://127.0.0.1:9");
        registro.add("pe.gob.saip.storage.s3.region", () -> "us-east-1");
        registro.add("pe.gob.saip.storage.s3.bucket-name", () -> "bloqueado");
        registro.add("pe.gob.saip.storage.s3.access-key", () -> "local");
        registro.add("pe.gob.saip.storage.s3.secret-key", () -> "local");
    }

    private static void comprobarRelojCerrado(MockMvc mvc, ApplicationContext contexto) throws Exception {
        MvcResult resultado = mvc.perform(put("/api/e2e/reloj")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fecha\":\"2026-12-18\"}"))
                .andReturn();

        MvcResult vencimientos = mvc.perform(post("/api/e2e/reloj/vencimientos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"proceso\":\"auditoria_plazos_saip\"}"))
                .andReturn();

        assertThat(resultado.getResponse().getStatus()).isEqualTo(403);
        assertThat(vencimientos.getResponse().getStatus()).isEqualTo(403);
        assertThat(contexto.getBeansOfType(RelojE2eController.class)).isEmpty();
        assertThat(contexto.getBeansOfType(RelojAjustable.class)).isEmpty();
    }

    private static void comprobarRelojDeSistema(ApplicationContext contexto) {
        Clock reloj = contexto.getBean(Clock.class);
        ZoneId lima = ZoneId.of("America/Lima");
        Instant sistema = Clock.system(lima).instant();

        assertThat(reloj).isNotInstanceOf(RelojAjustable.class);
        assertThat(reloj.getZone()).isEqualTo(lima);
        assertThat(reloj.instant()).isBetween(sistema.minusSeconds(5), sistema.plusSeconds(5));
    }

    private static void exigeQueElGuardiaDetenga(String... perfiles) {
        SpringApplication aplicacion = new SpringApplication(SaipBackendApplication.class);
        aplicacion.setAdditionalProfiles(perfiles);
        aplicacion.setRegisterShutdownHook(false);
        ConfigurableApplicationContext contexto = null;
        try {
            contexto = aplicacion.run(argumentosLocales());
            fail("La aplicación arrancó con los perfiles " + String.join(",", perfiles));
        } catch (Throwable error) {
            assertThat(textos(error))
                    .as(String.valueOf(error))
                    .anyMatch(texto -> texto.contains(
                            "El perfil e2e no puede activarse junto con prod o staging"));
        } finally {
            if (contexto != null) {
                contexto.close();
            }
        }
    }

    private static String[] argumentosLocales() {
        String base = System.getProperty("java.io.tmpdir") + "/yaiku-e2e-no-arranca";
        return new String[] {
                "--server.port=0",
                "--spring.datasource.url=jdbc:h2:mem:e2e_no_arranca;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
                "--spring.datasource.username=sa",
                "--spring.datasource.password=",
                "--spring.datasource.driver-class-name=org.h2.Driver",
                "--spring.jpa.hibernate.ddl-auto=create-drop",
                "--spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
                "--spring.flyway.enabled=false",
                "--app.notifications.mode=SMTP",
                "--spring.mail.host=127.0.0.1",
                "--spring.mail.port=2525",
                "--app.notifications.mail.from=no-reply@example.test",
                "--spring.mail.properties.mail.smtp.auth=false",
                "--app.cors.allowed-origin-patterns=http://127.0.0.1:4200",
                "--app.storage.provider=local",
                "--app.storage.local.base-path=" + base,
                "--app.notifications.push.enabled=false",
                "--app.e2e.token=token-de-corrida-e2e",
                "--SUPABASE_S3_ENDPOINT=http://127.0.0.1:9",
                "--SUPABASE_S3_BUCKET_NAME=bloqueado",
                "--SUPABASE_S3_ACCESS_KEY=local",
                "--SUPABASE_S3_SECRET_KEY=local"
        };
    }

    private static List<String> textos(Throwable error) {
        List<String> textos = new ArrayList<>();
        Set<Throwable> vistos = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        recoger(error, textos, vistos);
        return textos;
    }

    private static void recoger(Throwable error, List<String> textos, Set<Throwable> vistos) {
        if (error == null || !vistos.add(error)) {
            return;
        }
        if (error.getMessage() != null) {
            textos.add(error.getMessage());
        }
        for (Throwable suprimido : error.getSuppressed()) {
            recoger(suprimido, textos, vistos);
        }
        recoger(error.getCause(), textos, vistos);
    }
}
