package com.gestion.misaip.core.common.util

import org.junit.Assert.assertEquals
import org.junit.Test

class DateUtilsCalendarioTest {
    @Test
    fun feriados2026IncluyenLosNoLaborablesDelBackend() {
        val esperados = setOf(
            "2026-01-01", "2026-01-02", "2026-04-02", "2026-04-03", "2026-05-01", "2026-06-07",
            "2026-06-29", "2026-07-23", "2026-07-27", "2026-07-28", "2026-07-29", "2026-08-06",
            "2026-08-30", "2026-10-08", "2026-11-01", "2026-12-08", "2026-12-09", "2026-12-25"
        )
        assertEquals(esperados, DateUtils.feriadosRegistrados().filter { it.startsWith("2026-") }.toSet())
    }
}
