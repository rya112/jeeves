package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class DatesAndBriefingTest {
    private val today = LocalDate.parse("2026-12-09")

    @Test
    fun `writes the days`() {
        assertEquals("ter 08/12", shortDay(LocalDate.parse("2026-12-08")))
        assertEquals("sex 01/01", shortDay(LocalDate.parse("2027-01-01")))
        assertEquals("Terça, 22 de dezembro", longDay(LocalDate.parse("2026-12-22")))
        assertEquals("Domingo, 7 de março", longDay(LocalDate.parse("2027-03-07")))
        assertEquals(
            listOf("seg 07/12", "ontem", "hoje", "amanhã", "sex 11/12"),
            (-2L..2L).map { dateLabel(today.plusDays(it), today) },
        )
    }

    @Test
    fun `greets by the time of day`() {
        assertEquals(
            listOf("Boa noite.", "Bom dia.", "Bom dia.", "Boa tarde.", "Boa tarde.", "Boa noite.", "Boa noite."),
            listOf("04:59", "05:00", "11:59", "12:00", "17:59", "18:00", "00:00").map { greeting(LocalTime.parse(it)) },
        )
    }

    @Test
    fun `sums up the day`() {
        assertEquals("Nada marcado para hoje.", daySummary(0, 0, 0))
        assertEquals("Hoje há 1 compromisso.", daySummary(1, 0, 0))
        assertEquals("Hoje há 3 compromissos e 2 tarefas, uma delas atrasada.", daySummary(3, 2, 1))
        assertEquals("Hoje há 5 tarefas, 2 delas atrasadas.", daySummary(0, 5, 2))
        assertEquals("Hoje há 1 tarefa atrasada.", daySummary(0, 1, 1))
        assertEquals("Hoje há 2 compromissos e 2 tarefas atrasadas.", daySummary(2, 2, 2))
    }

    @Test
    fun `time until the next event and time of the read`() {
        fun until(
            from: String,
            to: String,
        ) = timeUntil(LocalTime.parse(from), LocalTime.parse(to))
        assertEquals("em 25 minutos", until("09:05", "09:30"))
        assertEquals("em 1 minuto", until("09:29", "09:30"))
        assertEquals("em 1 h", until("09:30", "10:30"))
        assertEquals("em 2 h 10 min", until("09:50", "12:00"))
        assertEquals("22/12 às 07:05", formatReadAt(Instant.parse("2026-12-22T10:05:00Z"), SAO_PAULO))
    }
}
