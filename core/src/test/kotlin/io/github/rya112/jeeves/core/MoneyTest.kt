package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth

class MoneyTest {
    private fun entry(
        id: String,
        day: String,
        cents: Long,
        kind: EntryKind = EntryKind.EXPENSE,
    ) = Entry(id, day(day), cents, kind, "groceries")

    @Test
    fun `amounts are written the Brazilian way`() {
        val expected =
            mapOf(
                0L to "0,00",
                5L to "0,05",
                100L to "1,00",
                99_999L to "999,99",
                123_456L to "1.234,56",
                100_000_000L to "1.000.000,00",
                MAX_CENTS to "999.999.999,99",
            )
        for ((cents, text) in expected) assertEquals("R$\u00A0$text", formatCents(cents))
        assertEquals("-R$\u00A050,10", formatCents(-5_010))
    }

    @Test
    fun `typing fills the amount from the cents`() {
        assertEquals(0, centsFromTyping(""))
        assertEquals(1, centsFromTyping("R$\u00A00,001"))
        assertEquals(12, centsFromTyping("R$\u00A00,012"))
        assertEquals(123_456, centsFromTyping("R$\u00A0123,456"))
        // Erasing the last digit.
        assertEquals(123, centsFromTyping("R$\u00A012,3"))
        assertEquals(MAX_CENTS, centsFromTyping(formatCents(MAX_CENTS)))
        assertNull(centsFromTyping(formatCents(MAX_CENTS) + "0"))
        assertNull(centsFromTyping("9".repeat(40)))
    }

    @Test
    fun `a month has only its own entries, the latest first, and its totals`() {
        val a = entry("a", "2026-12-01", 100)
        val b = entry("b", "2026-12-31", 250)
        val c = entry("c", "2026-12-01", 30)
        val salary = entry("d", "2026-12-05", 500_000, EntryKind.INCOME)
        val others = listOf(entry("e", "2026-11-30", 7), entry("f", "2027-01-01", 7), entry("g", "2025-12-01", 7))
        assertEquals(
            MonthEntries(listOf(b, salary, c, a), spent = 380, received = 500_000),
            entriesOfMonth(listOf(a, b, c, salary) + others, YearMonth.of(2026, 12)),
        )
        assertEquals(MonthEntries(emptyList(), 0, 0), entriesOfMonth(others, YearMonth.of(2026, 12)))
    }

    @Test
    fun `an unknown category shows as other`() {
        val known = entry("a", "2026-12-01", 1)
        assertEquals("Mercado", known.categoryLabel)
        assertEquals("Outros gastos", known.copy(category = "pets").categoryLabel)
        assertEquals("Outras receitas", known.copy(category = "pets", kind = EntryKind.INCOME).categoryLabel)
        assertEquals(Category.entries.size, Category.entries.distinctBy { it.id }.size)
    }

    @Test
    fun `names the month`() {
        assertEquals("Dezembro de 2026", monthLabel(YearMonth.of(2026, 12)))
    }

    @Test
    fun `types on the app's keypad`() {
        assertEquals(1_800, listOf("1", "8", "00").fold(0L, ::centsWithKey))
        assertEquals(0, centsWithKey(0, "00"))
        assertEquals(MAX_CENTS, centsWithKey(MAX_CENTS, "1"))
    }

    @Test
    fun `says the entry in a sentence`() {
        val today = LocalDate.parse("2026-12-29")

        fun sentence(
            kind: EntryKind,
            category: String?,
            day: String,
        ) = entrySentence(kind, 1_800, category, LocalDate.parse(day), today).joinToString("") { it.text }.replace('\u00A0', ' ')
        assertEquals("Gastei R$ 18,00 em Comer fora, hoje.", sentence(EntryKind.EXPENSE, "Comer fora", "2026-12-29"))
        assertEquals("Recebi R$ 18,00 de Salário, sáb 05/12.", sentence(EntryKind.INCOME, "Salário", "2026-12-05"))
        assertEquals("Gastei R$ 18,00 em …, ontem.", sentence(EntryKind.EXPENSE, null, "2026-12-28"))
    }
}
