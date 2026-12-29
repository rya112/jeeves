package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.time.YearMonth

class RecurringTest {
    private val november = YearMonth.of(2026, 11)
    private val december = YearMonth.of(2026, 12)
    private val january = YearMonth.of(2027, 1)

    private val rent = Recurring("rent", "Aluguel", 150_000, 31, EntryKind.EXPENSE, "home", november)
    private val power = Recurring("power", "Luz", 20_000, 10, EntryKind.EXPENSE, "home", november)
    private val salary = Recurring("salary", "Salário", 500_000, 5, EntryKind.INCOME, "salary", november)
    private val finances = Finances(recurring = listOf(rent, power, salary))
    private val today = day("2026-12-09")

    private fun left(
        finances: Finances,
        month: YearMonth = december,
    ) = monthSummary(finances, month).left

    private fun spent(
        cents: Long,
        category: String,
        day: String = "2026-12-02",
    ) = Entry("$category$cents", day(day), cents, EntryKind.EXPENSE, category)

    @Test
    fun `only real days and amounts`() {
        for (wrong in listOf<() -> Unit>(
            { rent.copy(day = 0) },
            { rent.copy(day = 32) },
            { rent.copy(cents = 0) },
            { rent.copy(name = " ") },
        )) {
            assertThrows(IllegalArgumentException::class.java, wrong)
        }
    }

    @Test
    fun `day 31 is the last day of a shorter month`() {
        val due = listOf("2026-12", "2027-02", "2028-02", "2027-04").map { rent.dueIn(YearMonth.parse(it)).toString() }
        assertEquals(listOf("2026-12-31", "2027-02-28", "2028-02-29", "2027-04-30"), due)
    }

    @Test
    fun `what is left counts what is still to come`() {
        val summary = monthSummary(finances.with(spent(30_000, "groceries")), december)
        assertEquals(listOf("Luz", "Aluguel"), summary.bills.map { it.recurring.name })
        assertEquals(listOf("Salário"), summary.income.map { it.recurring.name })
        assertEquals(170_000, summary.toPay)
        assertEquals(500_000, summary.toReceive)
        assertEquals(300_000L, summary.left)
    }

    @Test
    fun `paying a bill or receiving income does not change what is left`() {
        var now = finances
        for (item in listOf(rent, power, salary)) {
            now = now.settle(item, december, today)
            assertEquals(330_000L, left(now))
        }
        val summary = monthSummary(now, december)
        assertEquals(0, summary.toPay)
        assertEquals(0, summary.toReceive)
        assertEquals(listOf("2026-12-09"), now.entries.map { it.day.toString() }.distinct())
        // Each month is settled on its own.
        assertEquals(170_000, monthSummary(now, january).toPay)
    }

    @Test
    fun `a bill is paid only once a month, and can be undone`() {
        val paid = finances.settle(rent, december, today)
        assertEquals(1, paid.entries.size)
        assertEquals(true, paid.entries.single().settlesRecurring)
        assertEquals(paid, paid.settle(rent, december, today.plusDays(1)))
        // What was really paid may differ, and paying again does not undo that.
        val corrected = paid.with(paid.entries.single().copy(cents = 155_000))
        assertEquals(corrected, corrected.settle(rent, december, today))
        assertEquals(325_000L, left(corrected))
        assertEquals(finances, paid.withoutEntry(rent.entryId(december)))
    }

    @Test
    fun `another month is settled on its due day`() {
        assertEquals(
            day("2026-11-30"),
            finances
                .settle(rent, november, today)
                .entries
                .single()
                .day,
        )
        assertEquals(
            day("2027-01-31"),
            finances
                .settle(rent, january, today)
                .entries
                .single()
                .day,
        )
    }

    /** "10: Luz, 02: groceries30000=" with "=" for an entry and "!" for what is open. */
    private fun line(
        finances: Finances,
        month: YearMonth = december,
        on: String = "2026-12-09",
    ) = monthLine(finances, month, day(on)).map { (day, rows) ->
        "${day.dayOfMonth}: " + rows.joinToString { (it.item?.recurring?.name ?: it.entry?.id) + if (it.entry == null) "!" else "=" }
    }

    @Test
    fun `the month in one line, the last day first`() {
        val now = finances.with(spent(30_000, "groceries")).with(spent(5_000, "leisure"))
        // The salary, due on the 5th, is still to come: it is with today.
        assertEquals(listOf("31: Aluguel!", "10: Luz!", "9: Salário!", "2: leisure5000=, groceries30000="), line(now))
        assertEquals(listOf("31: Aluguel!", "11: Luz!, Salário!"), line(finances, on = "2026-12-11"))
        // Settled, it is on the day of its entry, once.
        assertEquals(listOf("31: Aluguel!", "10: Luz!", "9: Salário="), line(finances.settle(salary, december, today)))
        // In another month, on the due day.
        assertEquals(listOf("30: Aluguel!", "10: Luz!", "5: Salário!"), line(finances, november))
        assertEquals(listOf("31: Aluguel!", "10: Luz!", "5: Salário!"), line(finances, january))
        assertEquals(emptyList<String>(), line(Finances()))
    }

    @Test
    fun `a bill settled by an entry moved to another month is still in its own`() {
        val paid = finances.settle(power, december, today)
        val moved = paid.with(paid.entries.single().copy(day = day("2027-01-02")))
        assertEquals(listOf("31: Aluguel!", "10: Luz=", "9: Salário!"), line(moved))
        assertEquals(listOf("31: Aluguel!", "10: Luz!", "5: Salário!", "2: ${power.entryId(december)}="), line(moved, january))
    }

    @Test
    fun `says how each item stands`() {
        fun status(now: Finances) =
            monthSummary(now, december).let { (it.bills + it.income).map { item -> item.status(day("2026-12-10")) } }
        val open = status(finances)
        assertEquals("Vence hoje", open[0])
        assertEquals("Prevista para " + dateLabel(day("2026-12-05"), day("2026-12-10")), open[2])
        assertEquals("Venceu ontem", monthSummary(finances, december).bills[0].copy(due = today).status(day("2026-12-10")))
        assertEquals(listOf("Paga", open[1], "Recebida"), status(finances.settle(power, december, today).settle(salary, december, today)))
    }

    @Test
    fun `changing or removing a bill leaves the paid months as they are`() {
        val paid = finances.settle(rent, november, today)
        val raised = paid.with(rent.copy(cents = 200_000))
        assertEquals(left(paid, november), left(raised, november))
        assertEquals(280_000L, left(raised))
        val removed = paid.withoutRecurring("rent")
        assertEquals(left(paid, november), left(removed, november))
        assertEquals(480_000L, left(removed))
    }

    @Test
    fun `counts from its first month on, also into the next year`() {
        val before = monthSummary(finances, YearMonth.of(2026, 10))
        assertEquals(emptyList<MonthItem>(), before.bills + before.income)
        assertNull(before.left)
        assertEquals(330_000L, left(finances, january))
        assertEquals(330_000L, left(finances, YearMonth.of(2030, 2)))
    }

    @Test
    fun `without income there is nothing left to tell`() {
        val bills = Finances(listOf(spent(100, "groceries")), listOf(rent))
        assertNull(left(bills))
        // An entry of income is enough.
        val received = Entry("x", today, 200_000, EntryKind.INCOME, "other_income")
        assertEquals(49_900L, left(bills.with(received)))
        // Spending more than what comes in is said, not hidden.
        assertEquals(-50_100L, left(bills.with(received.copy(cents = 100_000))))
    }

    @Test
    fun `sums each category, the largest first`() {
        val entries =
            listOf(
                spent(100, "groceries"),
                spent(250, "groceries"),
                spent(300, "health"),
                spent(900, "home"),
                spent(5_000, "home", "2026-11-30"),
                Entry("in", today, 700, EntryKind.INCOME, "salary"),
            )
        assertEquals(listOf("Casa" to 900L, "Mercado" to 350L, "Saúde" to 300L), monthSummary(Finances(entries), december).byCategory)
    }
}
