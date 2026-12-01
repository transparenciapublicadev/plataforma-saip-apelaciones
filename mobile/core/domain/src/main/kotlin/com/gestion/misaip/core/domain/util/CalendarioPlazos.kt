package com.gestion.misaip.core.domain.util

import java.time.Clock
import java.time.LocalDate
import java.time.MonthDay
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException

/**
 * Plazos en días hábiles con la misma regla que DiasHabilesUtil.diasHabilesVigentes
 * y la zona America/Lima. El saldo ya calculado debería venir del backend;
 * este calendario solo cubre la segunda calificación mientras eso no exista.
 */
object CalendarioPlazos {
    val ZONA: ZoneId = ZoneId.of("America/Lima")
    const val DIAS_SEGUNDA_CALIFICACION = 10
    const val MARCA_SUBSANACION = "\n\n--- SUBSANACIÓN ---\n"

    private val FERIADOS_FIJOS = setOf(
        MonthDay.of(1, 1),
        MonthDay.of(5, 1),
        MonthDay.of(6, 7),
        MonthDay.of(6, 29),
        MonthDay.of(7, 23),
        MonthDay.of(7, 28),
        MonthDay.of(7, 29),
        MonthDay.of(8, 6),
        MonthDay.of(8, 30),
        MonthDay.of(10, 8),
        MonthDay.of(11, 1),
        MonthDay.of(12, 8),
        MonthDay.of(12, 9),
        MonthDay.of(12, 25)
    )

    fun hoy(reloj: Clock = Clock.system(ZONA)): LocalDate = LocalDate.now(reloj.withZone(ZONA))

    fun esDiaHabil(fecha: LocalDate): Boolean {
        val dia = fecha.dayOfWeek
        if (dia == java.time.DayOfWeek.SATURDAY || dia == java.time.DayOfWeek.SUNDAY) return false
        return !esInhabil(fecha)
    }

    /** Feriado, jueves o viernes santo, o día no laborable del sector público ya fijado. */
    fun esInhabil(fecha: LocalDate): Boolean {
        if (MonthDay.from(fecha) in FERIADOS_FIJOS) return true
        val pascua = domingoPascua(fecha.year)
        if (fecha == pascua.minusDays(3) || fecha == pascua.minusDays(2)) return true
        return fecha == LocalDate.of(2026, 1, 2) || fecha == LocalDate.of(2026, 7, 27)
    }

    fun domingoPascua(anio: Int): LocalDate {
        val a = anio % 19
        val b = anio / 100
        val c = anio % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val mes = (h + l - 7 * m + 114) / 31
        val dia = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(anio, mes, dia)
    }

    fun recepcionEfectiva(fecha: LocalDate): LocalDate {
        var dia = fecha
        var guardia = 0
        while (!esDiaHabil(dia) && guardia < 400) {
            dia = dia.plusDays(1)
            guardia++
        }
        return dia
    }

    fun sumarHabiles(inicio: LocalDate, dias: Int): LocalDate {
        var dia = inicio
        var contados = 0
        var guardia = 0
        while (contados < dias && guardia < 2000) {
            dia = dia.plusDays(1)
            if (esDiaHabil(dia)) contados++
            guardia++
        }
        return dia
    }

    fun diasHabilesVigentes(ancla: LocalDate, limite: LocalDate, hoy: LocalDate): Int {
        if (hoy.isAfter(limite)) return -contarDiasHabiles(limite, hoy)
        val desde = if (!hoy.isAfter(ancla)) ancla.plusDays(1) else hoy
        if (desde.isAfter(limite)) return 0
        return contarDiasHabiles(desde, limite)
    }

    fun contarDiasHabiles(desde: LocalDate, hasta: LocalDate): Int {
        if (desde.isAfter(hasta)) return -contarDiasHabiles(hasta, desde)
        var contador = 0
        var fecha = desde
        while (!fecha.isAfter(hasta)) {
            if (esDiaHabil(fecha)) contador++
            fecha = fecha.plusDays(1)
        }
        return contador
    }

    /**
     * Saldo de segunda calificación desde la recepción consultada.
     * Sin fecha de recepción no hay número. No usa la duración guardada de la subsanación.
     */
    fun saldoSegundaCalificacion(recepcion: String?, hoy: LocalDate): SaldoPlazo? {
        val fecha = parseFecha(recepcion) ?: return null
        val inicio = recepcionEfectiva(fecha)
        val limite = sumarHabiles(inicio, DIAS_SEGUNDA_CALIFICACION)
        return SaldoPlazo(
            restantes = diasHabilesVigentes(inicio, limite, hoy),
            limite = limite
        )
    }

    fun parseFecha(iso: String?): LocalDate? {
        val texto = iso?.trim().orEmpty()
        if (texto.length < 10 || texto[4] != '-' || texto[7] != '-') return null
        return try {
            val tieneOffset = texto.endsWith("Z") || texto.lastIndexOf('+') > 10 || texto.lastIndexOf('-') > 7
            if (tieneOffset) OffsetDateTime.parse(texto).atZoneSameInstant(ZONA).toLocalDate()
            else LocalDate.parse(texto.take(10))
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun inhabilesDelAnio(anio: Int): Set<LocalDate> {
        val inicio = LocalDate.of(anio, 1, 1)
        val fin = LocalDate.of(anio, 12, 31)
        val fechas = mutableSetOf<LocalDate>()
        var dia = inicio
        while (!dia.isAfter(fin)) {
            if (esInhabil(dia)) fechas += dia
            dia = dia.plusDays(1)
        }
        return fechas
    }
}

data class SaldoPlazo(val restantes: Int, val limite: LocalDate)

fun fundamentoSinBloqueSubsanacion(fundamentos: String, recepcionMostrada: String?): String {
    val recepcion = recepcionMostrada?.trim().orEmpty()
    if (recepcion.isEmpty()) return fundamentos
    val sufijo = CalendarioPlazos.MARCA_SUBSANACION + recepcion
    return if (fundamentos.endsWith(sufijo)) fundamentos.removeSuffix(sufijo).trimEnd() else fundamentos
}
