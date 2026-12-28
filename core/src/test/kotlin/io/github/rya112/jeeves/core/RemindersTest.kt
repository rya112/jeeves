package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.YearMonth

class RemindersTest {
    private val on = ReminderSettings(enabled = true)
    private val home = Calendar("c", "Casa", "#1565c0", true)

    private val firstMorning = ReminderTime(ReminderKind.MORNING, TODAY.atTime(7, 0))
    private val firstEvening = ReminderTime(ReminderKind.EVENING, TODAY.atTime(21, 30))

    private fun stored(
        tasks: List<Task> = emptyList(),
        events: List<CalendarEvent> = emptyList(),
        eventsUntil: String = "2027-01-05",
    ): StoredGoogle {
        val readAt = LocalDateTime.parse("2026-12-09T05:59").atZone(SAO_PAULO).toInstant()
        return StoredGoogle(GoogleData(tasks, listOf(home), events, day(eventsUntil)), readAt)
    }

    private fun times(
        reminders: ReminderSettings = on,
        now: String = "2026-12-09T06:00",
    ): List<ReminderTime> = reminderTimes(Settings(reminders), stored(), Finances(), LocalDateTime.parse(now), SAO_PAULO)

    private fun compose(
        time: ReminderTime,
        google: StoredGoogle?,
        choices: CalendarChoices = emptyMap(),
        fresh: Boolean = true,
        finances: Finances = Finances(),
    ): Reminder? = composeReminder(time, Settings(on, choices), google, finances, fresh, SAO_PAULO)

    private fun morning(
        google: StoredGoogle,
        choices: CalendarChoices = emptyMap(),
    ): Reminder = compose(firstMorning, google, choices)!!

    @Test
    fun `off, not linked or without a read yet - no reminders`() {
        val now = TODAY.atTime(6, 0)
        assertEquals(emptyList<ReminderTime>(), times(ReminderSettings()))
        assertEquals(emptyList<ReminderTime>(), reminderTimes(Settings(on), null, Finances(), now, SAO_PAULO))
        assertEquals(emptyList<ReminderTime>(), reminderTimes(Settings(on), StoredGoogle(), Finances(), now, SAO_PAULO))
    }

    @Test
    fun `two a day for two weeks after the last read, whatever was open in it`() {
        val expected = (0L..13L).flatMap { listOf(TODAY.plusDays(it).atTime(7, 0), TODAY.plusDays(it).atTime(21, 30)) }
        assertEquals(expected, times().map { it.at })
        assertEquals(emptyList<ReminderTime>(), times(now = "2026-12-22T21:30"))
    }

    @Test
    fun `skips what is already past and the vacation days`() {
        val reminders = on.copy(vacation = Vacation(day("2026-12-10"), day("2026-12-21")))
        assertEquals(
            listOf("2026-12-09T21:30", "2026-12-22T07:00", "2026-12-22T21:30"),
            times(reminders, now = "2026-12-09T07:00").map { it.at.toString() },
        )
    }

    @Test
    fun `respects a reminder that is turned off, and the order when the times are swapped`() {
        assertTrue(times(on.copy(morning = null)).all { it.kind == ReminderKind.EVENING })
        val swapped = times(on.copy(morning = time("22:00"), evening = time("20:00")))
        assertEquals(listOf(ReminderKind.EVENING, ReminderKind.MORNING), swapped.take(2).map { it.kind })
    }

    @Test
    fun `the check-in only goes out if something is open on that day`() {
        val google = stored(listOf(task("a", "2026-12-10")))
        assertNull(compose(firstEvening, google))
        assertEquals("1 em aberto: a", compose(firstEvening.copy(at = firstEvening.at.plusDays(1)), google)?.body)
    }

    @Test
    fun `without a new read, says how old the data is`() {
        val google = stored(listOf(task("a", "2026-12-09")))
        val age = "Sem leitura nova: dados de 09/12 às 05:59."
        val evening = compose(firstEvening, google, fresh = false)!!
        assertEquals("1 em aberto: a $age", evening.body)
        assertEquals(listOf("1 em aberto:", "• a", age), evening.lines)
        assertNull(compose(firstEvening, stored(), fresh = false))
    }

    @Test
    fun `morning summary - the calendar first, then the overdue ones, the count and the undated`() {
        val tasks =
            listOf(task("Estudar", "2026-12-09"), task("Pagar luz", "2026-12-07"), task("Ler"), task("Dentista", "2026-12-12"))
        val morning = morning(stored(tasks, listOf(event("Reunião", "2026-12-09T09:00", "2026-12-09T10:00"))))
        assertEquals("☀️ Bom dia · qua 09/12", morning.title)
        assertEquals("2 tarefas para hoje, 1 atrasada: Pagar luz, Estudar 📅 09:00–10:00 Reunião", morning.body)
        assertEquals(
            listOf("📅 09:00–10:00 Reunião", "2 tarefas para hoje, 1 atrasada:", "• Pagar luz (atrasada)", "• Estudar", "Sem data: 1"),
            morning.lines,
        )
    }

    @Test
    fun `an empty day, a day past the read and a calendar turned off`() {
        assertEquals("📅 Nenhum compromisso. Nenhuma tarefa vence hoje.", morning(stored()).body)
        assertEquals("Nenhuma tarefa vence hoje.", morning(stored(eventsUntil = "2026-12-08")).body)
        val meeting = listOf(event("Reunião", "2026-12-09T09:00", "2026-12-09T10:00"))
        assertEquals("📅 Nenhum compromisso.", morning(stored(events = meeting), mapOf("c" to false)).lines.first())
    }

    @Test
    fun `evening check-in and long lists`() {
        val open = compose(firstEvening, stored(listOf(task("A", "2026-12-09"), task("B", "2026-12-09"))))!!
        assertEquals("🌙 Check-in da noite" to "2 em aberto: A, B", open.title to open.body)
        val long =
            morning(
                stored((0..8).map { task("T$it", "2026-12-09") }, (10..17).map { event("E", "2026-12-09T$it:00", "2026-12-09T$it:30") }),
            )
        assertEquals(9, long.lines.size)
        assertEquals("+3 no app", long.lines.last())
        assertTrue(
            long
                .lines
                .first()
                .endsWith(" +2"),
        )
    }

    private val rent = Recurring("rent", "Aluguel", 150_000, 9, EntryKind.EXPENSE, "home", YearMonth.of(2026, 12))
    private val power = Recurring("power", "Luz", 20_000, 7, EntryKind.EXPENSE, "home", YearMonth.of(2026, 12))
    private val salary = Recurring("salary", "Salário", 500_000, 9, EntryKind.INCOME, "salary", YearMonth.of(2026, 12))
    private val bills = Finances(recurring = listOf(rent, power, salary))

    private fun billTimes(
        finances: Finances,
        google: StoredGoogle? = null,
        now: String = "2026-12-09T06:00",
        reminders: ReminderSettings = on,
    ) = reminderTimes(Settings(reminders), google, finances, LocalDateTime.parse(now), SAO_PAULO).map { it.at }

    @Test
    fun `counts the open bills of any month, without names or amounts`() {
        assertEquals("1 conta vence hoje, 1 atrasada", openBills(bills, TODAY).text)
        assertEquals("2 contas atrasadas", openBills(bills, TODAY.plusDays(1)).text)
        assertEquals("1 conta atrasada", openBills(bills, day("2026-12-08")).text)
        assertEquals(OpenBills(0, 0, null), openBills(bills, day("2026-12-06")))
        assertNull(openBills(bills, day("2026-12-06")).text)
        assertEquals(OpenBills(1, 3, YearMonth.of(2026, 12)), openBills(bills, day("2027-01-09")))
        val paid = bills.settle(rent, YearMonth.of(2026, 12), TODAY).settle(power, YearMonth.of(2026, 12), TODAY)
        assertNull(openBills(paid, TODAY).text)
        assertEquals("2 contas vencem hoje", openBills(Finances(recurring = listOf(rent, power.copy(day = 9))), TODAY).text)
    }

    @Test
    fun `without Google, reminds only from the day a bill is due until it is paid`() {
        val onlyRent = Finances(recurring = listOf(rent, salary))
        assertEquals("2026-12-09T07:00", billTimes(onlyRent, now = "2026-12-01T06:00").first().toString())
        val paid = onlyRent.settle(rent, YearMonth.of(2026, 12), TODAY)
        assertEquals("2027-01-09T07:00", billTimes(paid).first().toString())
        assertEquals("2027-01-09T07:00", billTimes(paid, StoredGoogle()).first().toString())
        assertEquals(emptyList<LocalDateTime>(), billTimes(Finances(recurring = listOf(salary))))
        assertEquals(emptyList<LocalDateTime>(), billTimes(onlyRent, reminders = ReminderSettings()))
        val away = on.copy(vacation = Vacation(day("2026-12-09"), day("2026-12-20")))
        assertEquals("2026-12-21T07:00", billTimes(onlyRent, reminders = away).first().toString())
    }

    @Test
    fun `an old read of Google does not stop the reminders of the bills`() {
        val paid = Finances(recurring = listOf(rent)).settle(rent, YearMonth.of(2026, 12), TODAY)
        val times = billTimes(paid, stored())
        // Two weeks of Google, then nothing until the next bill.
        assertEquals(listOf("2026-12-22T21:30", "2027-01-09T07:00"), times.drop(27).take(2).map { it.toString() })
        val later = ReminderTime(ReminderKind.MORNING, LocalDateTime.parse("2027-01-09T07:00"))
        val text = compose(later, stored(listOf(task("a", "2026-12-09"))), fresh = false, finances = paid)!!
        assertEquals(listOf("💰 1 conta vence hoje."), text.lines)
    }

    @Test
    fun `the bills in the texts, also when they are all there is`() {
        val line = "💰 1 conta vence hoje, 1 atrasada."
        for (google in listOf(null, StoredGoogle())) {
            assertEquals(line, compose(firstMorning, google, finances = bills)?.body)
            assertEquals(line, compose(firstEvening, google, finances = bills)?.body)
            assertNull(compose(firstMorning, google))
        }
        assertEquals(line, compose(firstEvening, stored(), finances = bills)?.body)
        val google = stored(listOf(task("a", "2026-12-09")))
        assertEquals("$line 1 em aberto: a", compose(firstEvening, google, finances = bills)?.body)
        assertEquals(
            listOf(line, "📅 Nenhum compromisso.", "1 tarefa para hoje:", "• a"),
            compose(firstMorning, google, finances = bills)?.lines,
        )
        assertEquals("$line 📅 Nenhum compromisso. Nenhuma tarefa vence hoje.", compose(firstMorning, stored(), finances = bills)?.body)
    }

    private fun toSchedule(
        now: String,
        scheduled: String?,
        reminders: ReminderSettings = on,
    ): String? {
        val settings = Settings(reminders, scheduled = scheduled?.let(LocalDateTime::parse))
        return reminderToSchedule(settings, stored(), Finances(), LocalDateTime.parse(now), SAO_PAULO)?.at?.toString()
    }

    @Test
    fun `a late reminder is not lost when the app is opened before it`() {
        assertEquals("2026-12-09T07:00", toSchedule("2026-12-09T06:00", null))
        assertEquals("2026-12-09T07:00", toSchedule("2026-12-09T07:20", "2026-12-09T07:00"))
        // It went out, or was never set: only the next one.
        assertEquals("2026-12-09T21:30", toSchedule("2026-12-09T07:20", null))
    }

    @Test
    fun `a late reminder gives way to the next one, to another day and to a change`() {
        assertEquals("2026-12-10T07:00", toSchedule("2026-12-09T21:40", "2026-12-09T07:00"))
        assertEquals("2026-12-10T07:00", toSchedule("2026-12-10T00:10", "2026-12-09T21:30"))
        assertEquals("2026-12-09T21:30", toSchedule("2026-12-09T07:20", "2026-12-09T07:00", on.copy(morning = null)))
        assertEquals("2026-12-09T08:00", toSchedule("2026-12-09T07:20", "2026-12-09T07:00", on.copy(morning = time("08:00"))))
        assertNull(toSchedule("2026-12-09T07:20", "2026-12-09T07:00", ReminderSettings()))
    }
}
