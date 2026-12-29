package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.time.YearMonth

class LimitsTest {
    private val november = YearMonth.of(2026, 11)
    private val december = YearMonth.of(2026, 12)
    private val january = YearMonth.of(2027, 1)

    private fun spent(
        cents: Long,
        category: String = "groceries",
        day: String = "2026-12-02",
        kind: EntryKind = EntryKind.EXPENSE,
    ) = Entry("$category$cents$day", day(day), cents, kind, category)

    private fun use(
        cents: Long,
        limit: Long = 10_000,
    ) = LimitUse("Mercado", limit, cents)

    @Test
    fun `a limit is a positive amount`() {
        for (cents in listOf(0L, -1L, MAX_CENTS + 1)) {
            assertThrows(IllegalArgumentException::class.java) { Limit("home", cents, december) }
        }
    }

    @Test
    fun `is valid from its month on, until it is changed`() {
        val first = Finances().withLimit("home", 100, november)
        assertNull(first.limitOf("home", YearMonth.of(2026, 10)))
        assertEquals(100L, first.limitOf("home", YearMonth.of(2028, 2)))
        val raised = first.withLimit("home", 200, january)
        assertEquals(listOf(100L, 100L, 200L), listOf(november, december, january).map { raised.limitOf("home", it) })
        assertNull(raised.limitOf("groceries", january))
    }

    @Test
    fun `removing keeps the months before, and leaves nothing behind when there were none`() {
        val removed = Finances().withLimit("home", 100, november).withLimit("home", null, january)
        assertEquals(listOf(100L, null), listOf(removed.limitOf("home", december), removed.limitOf("home", january)))
        assertEquals(300L, removed.withLimit("home", 300, january).limitOf("home", january))
        assertEquals(Finances(), Finances().withLimit("home", 100, november).withLimit("home", null, november))
        assertEquals(Finances(), Finances().withLimit("home", null, november))
        // Changed and changed back in the same month: only the first one is needed.
        val same = Finances().withLimit("home", 100, november)
        assertEquals(same, same.withLimit("home", 200, january).withLimit("home", 100, january))
    }

    @Test
    fun `says in words when it is close, reached and over`() {
        val space = "\u00A0"
        assertEquals(LimitState.WITHIN to "Resta R$${space}20,01", use(7_999).let { it.state to it.text(false) })
        assertEquals(LimitState.NEAR to "Perto do limite: resta R$${space}20,00", use(8_000).let { it.state to it.text(false) })
        assertEquals(LimitState.REACHED to "Chegou ao limite", use(10_000).let { it.state to it.text(false) })
        assertEquals(LimitState.OVER to "Passou R$${space}0,01 do limite", use(10_001).let { it.state to it.text(false) })
        assertEquals(LimitState.OVER, use(MAX_CENTS, 1).state)
        val hidden = listOf(0L, 8_000L, 10_000L, 10_001L).map { use(it).text(hidden = true) }
        assertEquals(listOf("Dentro do limite", "Perto do limite", "Chegou ao limite", "Passou do limite"), hidden)
    }

    @Test
    fun `counts only what was spent in the category and month, the most used first`() {
        val finances =
            Finances(
                listOf(
                    spent(300),
                    spent(200),
                    spent(5_000, day = "2026-11-30"),
                    spent(900, "home"),
                    spent(700, "leisure"),
                    spent(100, "salary", kind = EntryKind.INCOME),
                ),
            ).withLimit("groceries", 1_000, november).withLimit("home", 1_000, november)
        assertEquals(listOf(LimitUse("Casa", 1_000, 900), LimitUse("Mercado", 1_000, 500)), limitsOfMonth(finances, december))
        assertEquals(LimitUse("Mercado", 1_000, 5_000), limitsOfMonth(finances, november).first())
        assertEquals(emptyList<LimitUse>(), limitsOfMonth(finances, YearMonth.of(2026, 10)))
    }
}
