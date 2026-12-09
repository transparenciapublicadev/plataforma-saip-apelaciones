package pe.gob.saip.backend.config;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

/**
 * Reloj del proceso. Sin fecha fija delega en el reloj del sistema, así que el
 * comportamiento ordinario no cambia. El perfil e2e es el único que puede fijarlo.
 */
public final class RelojAjustable extends Clock {

    private final Clock sistema;
    private volatile Clock fijo;

    public RelojAjustable(Clock sistema) {
        this.sistema = sistema;
    }

    public void fijar(LocalDate fecha) {
        fijar(fecha, LocalTime.NOON);
    }

    public void fijar(LocalDate fecha, LocalTime hora) {
        Instant instante = fecha.atTime(hora).atZone(ClockConfig.ZONA_LIMA).toInstant();
        this.fijo = Clock.fixed(instante, ClockConfig.ZONA_LIMA);
    }

    public void soltar() {
        this.fijo = null;
    }

    public boolean estaFijado() {
        return fijo != null;
    }

    private Clock activo() {
        Clock actual = fijo;
        return actual != null ? actual : sistema;
    }

    @Override
    public ZoneId getZone() {
        return ClockConfig.ZONA_LIMA;
    }

    @Override
    public Instant instant() {
        return activo().instant();
    }

    @Override
    public Clock withZone(ZoneId zone) {
        if (zone.equals(getZone())) {
            return this;
        }
        return new Clock() {
            @Override
            public ZoneId getZone() {
                return zone;
            }

            @Override
            public Instant instant() {
                return RelojAjustable.this.instant();
            }

            @Override
            public Clock withZone(ZoneId otra) {
                return RelojAjustable.this.withZone(otra);
            }
        };
    }
}
