package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.time.YearMonth

class FinanceTest {
    @TempDir
    lateinit var folder: File

    private val file get() = File(folder, "finances.json")
    private val store get() = FinanceStore(file)

    private val lunch = Entry("1", day("2026-12-09"), 3_290, EntryKind.EXPENSE, "food", "Almoço \"da casa\" 🍝")
    private val salary = Entry("2", day("2026-12-05"), MAX_CENTS, EntryKind.INCOME, "salary")

    private val rent = Recurring("3", "Aluguel", 150_000, 31, EntryKind.EXPENSE, "home", YearMonth.of(2026, 12))

    private fun loaded(vararg entries: Entry) = StoredFinances.Loaded(Finances(entries.toList()))

    private fun problemOf(action: () -> Unit): FinanceProblem = assertThrows(FinanceError::class.java, action).problem

    @Test
    fun `an amount is a positive number of cents`() {
        for (cents in listOf(0, -1, MAX_CENTS + 1, Long.MIN_VALUE)) {
            assertThrows(IllegalArgumentException::class.java) { lunch.copy(cents = cents) }
        }
        assertEquals(1, lunch.copy(cents = 1).cents)
    }

    @Test
    fun `adds, replaces in place and removes`() {
        val both = Finances().with(lunch).with(salary)
        assertEquals(listOf(lunch, salary), both.entries)
        assertEquals(listOf(lunch.copy(cents = 1), salary), both.with(lunch.copy(cents = 1)).entries)
        assertEquals(listOf(salary), both.withoutEntry("1").entries)
        val all = both.with(rent).with(rent.copy(id = "4"))
        assertEquals(both.copy(recurring = listOf(rent.copy(day = 1), rent.copy(id = "4"))), all.with(rent.copy(day = 1)))
        assertEquals(both.copy(recurring = listOf(rent)), all.withoutRecurring("4"))
    }

    @Test
    fun `reads back what was stored`() {
        assertEquals(StoredFinances.Missing, store.load())
        assertEquals(Finances(listOf(lunch)), store.update { it.with(lunch) })
        assertEquals(Finances(listOf(lunch, salary)), store.update { it.with(salary) })
        assertEquals(loaded(lunch, salary), store.load())
        store.update { Finances() }
        assertEquals(loaded(), store.load())
        assertEquals(listOf(file.name), folder.list()?.toList())
    }

    /** The files on the phones: if this fails, the format changed and needs a new version. */
    @Test
    fun `every version of the format stays readable`() {
        val entry =
            """{"id":"1","day":"2026-12-09","cents":3290,"kind":"EXPENSE","category":"food","description":null}"""
        val finances = Finances(listOf(lunch.copy(description = null)))
        assertEquals(StoredFinances.Loaded(finances), parseFinances("""{"version":1,"entries":[$entry]}"""))

        val second =
            """{"version":2,"entries":[$entry],"recurring":[{"id":"3","name":"Aluguel","cents":150000,"day":31,""" +
                """"kind":"EXPENSE","category":"home","from":"2026-12"}]}"""
        assertEquals(StoredFinances.Loaded(finances.with(rent)), parseFinances(second))
        assertEquals(second, financesToJson(finances.with(rent), version = 2).toString())

        val third =
            second.replace("2,\"entries", "3,\"entries").dropLast(1) + ""","limits":[""" +
                """{"category":"food","cents":5000,"from":"2026-12"},{"category":"food","cents":null,"from":"2027-01"}]}"""
        val month = YearMonth.of(2026, 12)
        val limited = finances.with(rent).withLimit("food", 5_000, month).withLimit("food", null, month.plusMonths(1))
        assertEquals(StoredFinances.Loaded(limited), parseFinances(third))
        assertEquals(third, financesToJson(limited, version = 3).toString())

        val fourth =
            third.replace("3,\"entries", "4,\"entries").dropLast(1) +
                ""","imports":[{"day":"2026-12-28","added":["1"],"skipped":["x","y"]}]}"""
        val imported = limited.copy(imports = listOf(StatementImport(day("2026-12-28"), listOf("1"), listOf("x", "y"))))
        assertEquals(StoredFinances.Loaded(imported), parseFinances(fourth))
        assertEquals(fourth, financesToJson(imported).toString())
    }

    @Test
    fun `the first change to an older file keeps what it had`() {
        file.writeText(financesToJson(Finances(listOf(lunch, salary)), version = 1).toString())
        store.update { it.with(rent) }
        assertEquals(StoredFinances.Loaded(Finances(listOf(lunch, salary), listOf(rent))), store.load())
    }

    @Test
    fun `a file that was not fully understood is refused and never written over`() {
        val good = financesToJson(Finances(listOf(lunch, salary), listOf(rent))).toString()
        val damaged =
            listOf(
                "",
                "{",
                "null",
                "[]",
                "{}",
                """{"version":1}""",
                """{"version":"1","entries":[]}""",
                """{"version":0,"entries":[]}""",
                """{"version":1,"entries":{}}""",
                """{"version":1,"entries":[null]}""",
                """{"version":1,"entries":[],"recurring":[]}""",
                """{"version":2,"entries":[]}""",
                """{"version":2,"entries":[],"recurring":[],"limits":[]}""",
                """{"version":3,"entries":[],"recurring":[],"limits":[],"imports":[]}""",
                """{"version":4,"entries":[],"recurring":[],"limits":[]}""",
                """{"version":4,"entries":[],"recurring":[],"limits":[],"imports":[{"day":"2026-12-28","added":[1],"skipped":[]}]}""",
                """{"version":4,"entries":[],"recurring":[],"limits":[],"imports":[{"day":"x","added":[],"skipped":[]}]}""",
                """{"version":3,"entries":[],"recurring":[]}""",
                """{"version":3,"entries":[],"recurring":[],"limits":[],"budgets":[]}""",
                """{"version":3,"entries":[],"recurring":[],"limits":[{"category":"food","cents":0,"from":"2026-12"}]}""",
                """{"version":3,"entries":[],"recurring":[],"limits":[{"category":"food","cents":"5","from":"2026-12"}]}""",
                """{"version":3,"entries":[],"recurring":[],"limits":[{"category":"food","cents":5,"from":"2026-12"},""" +
                    """{"category":"food","cents":6,"from":"2026-12"}]}""",
                good.dropLast(1),
                good.replace("3290", "32.90"),
                good.replace("3290", "-3290"),
                good.replace("3290", "\"3290\""),
                good.replace("2026-12-09", "2026-02-30"),
                good.replace("EXPENSE", "LOAN"),
                good.replace("\"category\":\"food\",", ""),
                good.replace("\"description\":null", "\"description\":7"),
                good.replace("\"day\":31", "\"day\":32"),
                good.replace("\"day\":31", "\"day\":4294967297"),
                good.replace("\"from\":\"2026-12\"", "\"from\":\"2026-13\""),
                good.replace("Aluguel", " "),
                good.replace("\"id\":\"2\"", "\"id\":\"1\""),
                good.replace("\"id\":\"2\"", "\"id\":\"2\",\"account\":\"x\""),
            )
        for (text in damaged) assertRefused(text.encodeToByteArray(), FinanceProblem.UNREADABLE)
        // Cut in the middle of a character.
        assertRefused(good.encodeToByteArray() + 0xC3.toByte(), FinanceProblem.UNREADABLE)
        assertRefused("""{"version":5,"entries":"other"}""".encodeToByteArray(), FinanceProblem.NEWER_VERSION)
    }

    private fun assertRefused(
        content: ByteArray,
        problem: FinanceProblem,
    ) {
        val text = content.decodeToString()
        file.writeBytes(content)
        assertEquals(StoredFinances.Refused(problem), store.load(), text)
        assertEquals(problem, problemOf { store.update { Finances(listOf(lunch)) } }, text)
        assertTrue(content.contentEquals(file.readBytes()), text)
    }

    @Test
    fun `a refused file only goes away when the person asks`() {
        file.writeText("damaged")
        store.replace(Finances(listOf(lunch)))
        assertEquals(loaded(lunch), store.load())

        file.writeText("damaged")
        store.delete()
        assertEquals(StoredFinances.Missing, store.load())
        store.delete()
        assertEquals(emptyList<String>(), folder.list()?.toList())
    }

    @Test
    fun `a failure to delete is reported`() {
        File(file, "x").mkdirs()
        assertEquals(FinanceProblem.NOT_DELETED, problemOf { store.delete() })
    }

    @Test
    fun `a failure to write is reported, and the previous content stays`() {
        store.update { Finances(listOf(lunch)) }
        // A folder where the second file would go.
        val obstacle = File(folder, "${file.name}.new")
        File(obstacle, "x").mkdirs()
        assertEquals(FinanceProblem.NOT_SAVED, problemOf { store.update { it.with(salary) } })
        assertEquals(loaded(lunch), store.load())

        obstacle.deleteRecursively()
        assertEquals(Finances(listOf(lunch, salary)), store.update { it.with(salary) })
    }

    @Test
    fun `something that is there but cannot be read is not a missing file`() {
        file.mkdirs()
        assertEquals(StoredFinances.Refused(FinanceProblem.UNREADABLE), store.load())
        assertEquals(FinanceProblem.UNREADABLE, problemOf { store.update { Finances(listOf(lunch)) } })
    }

    @Test
    fun `what an interrupted write left behind is ignored`() {
        store.update { Finances(listOf(lunch)) }
        val leftover = File(folder, "${file.name}.new")
        leftover.writeText("{\"version\":1,\"ent")
        assertEquals(loaded(lunch), store.load())
        store.update { it.with(salary) }
        assertEquals(loaded(lunch, salary), store.load())
        assertFalse(leftover.exists())
    }
}
