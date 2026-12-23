package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class RemindersTest {
    private val on = ReminderSettings(enabled = true)
    private val home = Calendar("c", "Casa", "#1565c0", true)

    private fun plan(
        tasks: List<Task> = emptyList(),
        events: List<CalendarEvent> = emptyList(),
        reminders: ReminderSettings = on,
        choices: CalendarChoices = emptyMap(),
        eventsUntil: String = "2027-01-05",
        now: String = "2026-12-09T06:00",
    ): List<PlannedReminder> {
        val data = GoogleData(tasks, listOf(home), events, day(eventsUntil))
        val readAt = LocalDateTime.parse("2026-12-09T05:59").atZone(SAO_PAULO).toInstant()
        return planReminders(Settings(reminders, choices), StoredGoogle(data, readAt), LocalDateTime.parse(now), SAO_PAULO)
    }

    @Test
    fun `off, not linked or without a read yet - no reminders`() {
        val now = TODAY.atTime(6, 0)
        assertEquals(emptyList<PlannedReminder>(), plan(reminders = ReminderSettings()))
        assertEquals(emptyList<PlannedReminder>(), planReminders(Settings(on), null, now, SAO_PAULO))
        assertEquals(emptyList<PlannedReminder>(), planReminders(Settings(on), StoredGoogle(), now, SAO_PAULO))
    }

    @Test
    fun `two weeks of summaries, and the check-in only when something is open`() {
        val (mornings, evenings) = plan(listOf(task("a", "2026-12-10"))).partition { it.kind == ReminderKind.MORNING }
        assertEquals((0L..13L).map { TODAY.plusDays(it).atTime(7, 0) }, mornings.map { it.at })
        // Nothing is due today; from tomorrow on, "a" is open.
        assertEquals((1L..13L).map { TODAY.plusDays(it).atTime(21, 30) }, evenings.map { it.at })
        // A read that is too old no longer reminds.
        assertEquals(emptyList<PlannedReminder>(), plan(now = "2026-12-22T07:00"))
    }

    @Test
    fun `skips what is already past and the vacation days`() {
        val reminders = on.copy(vacation = Vacation(day("2026-12-10"), day("2026-12-21")))
        assertEquals(
            listOf("2026-12-09T21:30", "2026-12-22T07:00", "2026-12-22T21:30"),
            plan(listOf(task("a", "2026-12-09")), reminders = reminders, now = "2026-12-09T07:00").map { it.at.toString() },
        )
    }

    @Test
    fun `respects a reminder that is turned off, and the order when the times are swapped`() {
        val tasks = listOf(task("a", "2026-12-09"))
        assertTrue(plan(tasks, reminders = on.copy(morning = null)).all { it.kind == ReminderKind.EVENING })
        val swapped = plan(tasks, reminders = on.copy(morning = time("22:00"), evening = time("20:00")))
        assertEquals(listOf(ReminderKind.EVENING, ReminderKind.MORNING), swapped.take(2).map { it.kind })
    }

    @Test
    fun `morning summary - the calendar first, then the overdue ones, the count and the undated`() {
        val tasks =
            listOf(task("Estudar", "2026-12-09"), task("Pagar luz", "2026-12-07"), task("Ler"), task("Dentista", "2026-12-12"))
        val morning = plan(tasks, listOf(event("Reunião", "2026-12-09T09:00", "2026-12-09T10:00"))).first()
        assertEquals("☀️ Bom dia · qua 09/12", morning.title)
        assertEquals("2 tarefas para hoje, 1 atrasada: Pagar luz, Estudar 📅 09:00–10:00 Reunião", morning.body)
        assertEquals(
            listOf("📅 09:00–10:00 Reunião", "2 tarefas para hoje, 1 atrasada:", "• Pagar luz (atrasada)", "• Estudar", "Sem data: 1"),
            morning.lines,
        )
    }

    @Test
    fun `an empty day, a day past the read and a calendar turned off`() {
        assertEquals("📅 Nenhum compromisso. Nenhuma tarefa vence hoje.", plan().first().body)
        assertEquals("Nenhuma tarefa vence hoje.", plan(eventsUntil = "2026-12-08").first().body)
        val meeting = listOf(event("Reunião", "2026-12-09T09:00", "2026-12-09T10:00"))
        assertEquals("📅 Nenhum compromisso.", plan(events = meeting, choices = mapOf("c" to false)).first().lines.first())
    }

    @Test
    fun `evening check-in and long lists`() {
        val open = plan(listOf(task("A", "2026-12-09"), task("B", "2026-12-09")))[1]
        assertEquals("🌙 Check-in da noite" to "2 em aberto: A, B", open.title to open.body)
        val long = plan((0..8).map { task("T$it", "2026-12-09") }, (10..17).map { event("E", "2026-12-09T$it:00", "2026-12-09T$it:30") })
        assertEquals(9, long.first().lines.size)
        assertEquals("+3 no app", long.first().lines.last())
        assertTrue(
            long
                .first()
                .lines
                .first()
                .endsWith(" +2"),
        )
    }
}
