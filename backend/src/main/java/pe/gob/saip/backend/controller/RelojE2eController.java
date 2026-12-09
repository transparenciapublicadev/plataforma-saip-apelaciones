package pe.gob.saip.backend.controller;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import pe.gob.saip.backend.config.ClockConfig;
import pe.gob.saip.backend.config.RelojAjustable;
import pe.gob.saip.backend.scheduler.PlazoAlertaScheduler;
import pe.gob.saip.backend.service.CumplimientoDocumentalTtaipService;

@Profile("e2e")
@RestController
@RequestMapping("/api/e2e/reloj")
public class RelojE2eController {

    static final String ENCABEZADO = "X-Yaiku-E2e";

    private final RelojAjustable reloj;
    private final String token;
    private final PlazoAlertaScheduler plazoAlertaScheduler;
    private final CumplimientoDocumentalTtaipService cumplimientoDocumentalTtaipService;

    RelojE2eController(Clock clock, String token) {
        this(clock, token, null, null);
    }

    @Autowired
    public RelojE2eController(Clock clock,
                              @Value("${app.e2e.token}") String token,
                              PlazoAlertaScheduler plazoAlertaScheduler,
                              CumplimientoDocumentalTtaipService cumplimientoDocumentalTtaipService) {
        if (!(clock instanceof RelojAjustable ajustable)) {
            throw new IllegalStateException("El perfil e2e requiere RelojAjustable");
        }
        this.reloj = ajustable;
        this.token = token;
        this.plazoAlertaScheduler = plazoAlertaScheduler;
        this.cumplimientoDocumentalTtaipService = cumplimientoDocumentalTtaipService;
    }

    @GetMapping
    public Map<String, Object> consultar(@RequestHeader(ENCABEZADO) String presentado) {
        exigir(presentado);
        return estado();
    }

    @PutMapping
    public Map<String, Object> fijar(@RequestHeader(ENCABEZADO) String presentado,
                                     @RequestBody FechaRelojRequest cuerpo) {
        exigir(presentado);
        if (cuerpo == null || cuerpo.fecha() == null || cuerpo.fecha().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha es obligatoria");
        }
        try {
            LocalTime hora = cuerpo.hora() == null || cuerpo.hora().isBlank()
                    ? LocalTime.NOON
                    : LocalTime.parse(cuerpo.hora());
            reloj.fijar(LocalDate.parse(cuerpo.fecha()), hora);
        } catch (DateTimeParseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha u hora no es válida");
        }
        return estado();
    }

    @DeleteMapping
    public Map<String, Object> soltar(@RequestHeader(ENCABEZADO) String presentado) {
        exigir(presentado);
        reloj.soltar();
        return estado();
    }

    @PostMapping("/vencimientos")
    public Map<String, Object> ejecutarVencimientos(@RequestHeader(ENCABEZADO) String presentado,
                                                    @RequestBody(required = false) VencimientosRequest cuerpo) {
        exigir(presentado);
        String proceso = cuerpo == null || cuerpo.proceso() == null ? "" : cuerpo.proceso().trim();
        if (proceso.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El proceso de vencimiento es obligatorio");
        }
        LocalDate fecha = LocalDate.now(reloj);
        return switch (proceso) {
            case "auditoria_plazos_saip" -> {
                if (plazoAlertaScheduler == null) {
                    throw new IllegalStateException("PlazoAlertaScheduler no disponible");
                }
                plazoAlertaScheduler.procesarAuditoriaDePlazos();
                yield Map.of(
                        "proceso", proceso,
                        "fecha", fecha.toString(),
                        "zona", ClockConfig.ZONA_LIMA.getId());
            }
            case "subsanaciones_vencidas" -> {
                if (plazoAlertaScheduler == null) {
                    throw new IllegalStateException("PlazoAlertaScheduler no disponible");
                }
                plazoAlertaScheduler.procesarSubsanacionesVencidasDiarias();
                yield Map.of(
                        "proceso", proceso,
                        "fecha", fecha.toString(),
                        "zona", ClockConfig.ZONA_LIMA.getId());
            }
            case "cumplimiento_documental" -> {
                if (cumplimientoDocumentalTtaipService == null) {
                    throw new IllegalStateException("CumplimientoDocumentalTtaipService no disponible");
                }
                int vencidos = cumplimientoDocumentalTtaipService.procesarVencidos();
                yield Map.of(
                        "proceso", proceso,
                        "vencidos", vencidos,
                        "fecha", fecha.toString(),
                        "zona", ClockConfig.ZONA_LIMA.getId());
            }
            default -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Proceso de vencimiento no permitido: " + proceso);
        };
    }

    private Map<String, Object> estado() {
        return Map.of(
                "fijado", reloj.estaFijado(),
                "fecha", LocalDate.now(reloj).toString(),
                "zona", ClockConfig.ZONA_LIMA.getId());
    }

    private void exigir(String presentado) {
        byte[] esperado = token.getBytes(StandardCharsets.UTF_8);
        byte[] recibido = presentado == null ? new byte[0] : presentado.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(esperado, recibido)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token de reloj no válido");
        }
    }

    public record FechaRelojRequest(String fecha, String hora) {
    }

    public record VencimientosRequest(String proceso) {
    }
}
