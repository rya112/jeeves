package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.YearMonth

class ImportTest {
    private val today = day("2026-12-28")

    private fun line(
        id: String,
        cents: Long,
        day: String = "2026-12-05",
        description: String = id,
        kind: EntryKind = EntryKind.EXPENSE,
    ) = StatementLine(id, day(day), cents, kind, description)

    private fun preview(
        finances: Finances,
        vararg lines: StatementLine,
    ) = previewOf(Statement(lines.toList(), 0), finances)

    private fun Finances.importing(
        vararg lines: StatementLine,
        leaveOut: Set<String> = emptySet(),
    ): Finances {
        val preview = preview(this, *lines)
        return withImport(preview, preview.filter { it.chosen }.map { it.line.id }.toSet() - leaveOut, today)
    }

    private fun byHand(
        cents: Long,
        day: String,
        description: String? = "Feira",
        category: String = "groceries",
    ) = Entry("hand$cents$day", day(day), cents, EntryKind.EXPENSE, category, description)

    private val a = line("a", 4_590)
    private val b = line("b", 1_000, "2026-12-07")

    @Test
    fun `the same statement twice adds nothing the second time`() {
        val once = Finances().importing(a, b)
        assertEquals(listOf("a", "b"), once.entries.map { it.id })
        assertEquals(StatementImport(today, listOf("a", "b"), emptyList()), once.imports.single())
        assertEquals(listOf(LineStatus.STORED, LineStatus.STORED), preview(once, a, b).map { it.status })
        assertEquals(once, once.importing(a, b))
        assertEquals(listOf("a", "b", "c"), once.importing(b, line("c", 5)).entries.map { it.id })
    }

    @Test
    fun `remembers what was left out or deleted, and still lets it be chosen`() {
        val without = Finances().importing(a, b, leaveOut = setOf("b"))
        assertEquals(listOf("a"), without.entries.map { it.id })
        val again = preview(without.withoutEntry("a"), a, b)
        assertEquals(setOf(LineStatus.LEFT_OUT), again.map { it.status }.toSet())
        assertTrue(again.none { it.chosen })
        assertEquals(without, without.importing(a, b))
        assertEquals(listOf("a", "b"), without.withImport(preview(without, a, b), setOf("b"), today).entries.map { it.id })
    }

    @Test
    fun `undoes only the last import, also with changed entries`() {
        val manual = Finances(listOf(byHand(1, "2026-12-01")))
        val first = manual.importing(a)
        val second = first.importing(a, b)
        val changed = second.with(second.entries.last().copy(category = "home"))
        assertEquals(first, changed.withoutLastImport())
        assertEquals(manual, first.withoutLastImport())
        assertEquals(manual, manual.withoutLastImport())
        assertEquals(LineStatus.NEW, preview(first, b).single().status)
    }

    @Test
    fun `points out what may already be there, once for each entry`() {
        val finances = Finances(listOf(byHand(4_590, "2026-12-08")))
        val lines = preview(finances, a, line("a2", 4_590, "2026-12-04"))
        assertEquals(listOf(LineStatus.SIMILAR, LineStatus.NEW), lines.map { it.status })
        assertEquals("Pode ser “Feira”, de 08/12/2026, que já está no app.", lines.first().note)
        assertTrue(!lines.first().chosen)
        for (other in listOf(byHand(4_590, "2026-12-09"), byHand(4_591, "2026-12-05"))) {
            assertEquals(LineStatus.NEW, preview(Finances(listOf(other)), a).single().status)
        }
        assertEquals(LineStatus.NEW, preview(finances, a.copy(kind = EntryKind.INCOME)).single().status)
        // What this statement already brought is not taken for something entered by hand.
        assertEquals(LineStatus.NEW, preview(Finances().importing(a), a, line("a2", 4_590)).last().status)
    }

    @Test
    fun `points out a bill that is still open`() {
        val rent = Recurring("rent", "Aluguel", 150_000, 31, EntryKind.EXPENSE, "home", YearMonth.of(2026, 12))
        val finances = Finances(recurring = listOf(rent))
        val paid = line("p", 150_000, "2027-01-04")
        val found = preview(finances, paid).single()
        assertEquals(LineStatus.SIMILAR, found.status)
        assertTrue(found.note!!.startsWith("Pode ser “Aluguel”, que ainda está em aberto."))
        assertEquals(LineStatus.NEW, preview(finances, line("p", 150_000, "2027-01-06")).single().status)
        assertEquals(LineStatus.SIMILAR, preview(finances.settle(rent, YearMonth.of(2026, 12), day("2027-01-04")), paid).single().status)
    }

    @Test
    fun `repeats the category last used for the same description`() {
        val finances =
            Finances(listOf(byHand(1, "2026-11-01", "Padaria Sol", "groceries"), byHand(2, "2026-11-02", "PADARIA SOL", "eating_out")))
        val lines = preview(finances, line("x", 700, description = "padaria sol"), line("y", 800, description = ""))
        assertEquals(listOf("eating_out", "other_expense"), lines.map { it.category })
        val entry = finances.withImport(lines, setOf("y"), today).entries.last()
        assertNull(entry.description)
        assertEquals("other_income", preview(finances, a.copy(kind = EntryKind.INCOME)).single().category)
    }

    @Test
    fun `warns about paying the card, but leaves the choice`() {
        val card = preview(Finances(), line("c", 90_000, description = "PGTO FATURA CARTAO")).single()
        assertTrue(card.chosen && card.note != null)
        assertNull(preview(Finances(), a).single().note)
    }

    @Test
    fun `the same movement with another text in a new export is pointed out, but only on its day`() {
        val imported = Finances().importing(line("ofx-1", 1_000, description = "PIX ENVIADO"))
        assertEquals(LineStatus.SIMILAR, preview(imported, line("ofx-2", 1_000, description = "ANA")).single().status)
        // A coffee every day is not one coffee.
        assertEquals(LineStatus.NEW, preview(imported, line("ofx-3", 1_000, "2026-12-06", "PIX ENVIADO")).single().status)
    }

    @Test
    fun `leaves out what only moves money, and knows a salary`() {
        val lines =
            preview(
                Finances(),
                line("a", 1, "2026-12-05", "Aplicação CDB"),
                line("b", 1, "2026-12-04", "RESGATE CDB", EntryKind.INCOME),
                line("c", 1, "2026-12-03", "PAGAMENTO RECEBIDO", EntryKind.INCOME).copy(card = true),
                line("d", 1, "2026-12-02", "PAGAMENTO RECEBIDO", EntryKind.INCOME),
                line("e", 1, "2026-12-01", "Crédito de salário", EntryKind.INCOME),
            )
        assertEquals(List(3) { LineStatus.TRANSFER } + List(2) { LineStatus.NEW }, lines.map { it.status })
        assertEquals(listOf(false, false, false, true, true), lines.map { it.chosen })
        assertEquals("salary", lines.last().category)
    }

    @Test
    fun `knows a refund, in the category of its purchase`() {
        val finances = Finances(listOf(byHand(1, "2026-11-01", "Loja Sol", "home")))
        val lines =
            preview(
                finances,
                line("a", 5, "2026-12-05", "Estorno de Loja Sol", EntryKind.INCOME),
                line("b", 6, "2026-12-04", "ESTORNO PIX", EntryKind.INCOME),
                line("c", 7, "2026-12-03", "CASHBACK", EntryKind.INCOME).copy(card = true),
                line("d", 8, "2026-12-02", "PIX RECEBIDO", EntryKind.INCOME),
            )
        assertEquals(listOf("home", "other_expense", "other_expense", "other_income"), lines.map { it.category })
        assertEquals(List(3) { EntryType.REFUND } + EntryType.INCOME, lines.map { it.type })
        assertEquals(listOf(false, false, true, false), lines.map { it.note != null })
        assertEquals("Estorno: Casa", lines.first().categoryLabel)
    }
}
