package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class FinanceTest {
    @TempDir
    lateinit var folder: File

    private val file get() = File(folder, "finances.json")
    private val store get() = FinanceStore(file)

    private val lunch = Entry("1", day("2026-12-09"), 3_290, EntryKind.EXPENSE, "food", "Almoço \"da casa\" 🍝")
    private val salary = Entry("2", day("2026-12-05"), MAX_CENTS, EntryKind.INCOME, "salary")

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
        val both = emptyList<Entry>().with(lunch).with(salary)
        assertEquals(listOf(lunch, salary), both)
        assertEquals(listOf(lunch.copy(cents = 1), salary), both.with(lunch.copy(cents = 1)))
        assertEquals(listOf(salary), both.without("1"))
    }

    @Test
    fun `reads back what was stored`() {
        assertEquals(StoredFinances.Missing, store.load())
        assertEquals(listOf(lunch), store.update { it.with(lunch) })
        assertEquals(listOf(lunch, salary), store.update { it.with(salary) })
        assertEquals(StoredFinances.Loaded(listOf(lunch, salary)), store.load())
        store.update { emptyList() }
        assertEquals(StoredFinances.Loaded(emptyList()), store.load())
        assertEquals(listOf(file.name), folder.list()?.toList())
    }

    /** The files on the phones: if this fails, the format changed and needs a new version. */
    @Test
    fun `the first version of the format stays readable`() {
        val text =
            """{"version":1,"entries":[{"id":"1","day":"2026-12-09","cents":3290,"kind":"EXPENSE","category":"food","description":null}]}"""
        assertEquals(StoredFinances.Loaded(listOf(lunch.copy(description = null))), parseFinances(text))
        assertEquals(text, financesToJson(listOf(lunch.copy(description = null))).toString())
    }

    @Test
    fun `a file that was not fully understood is refused and never written over`() {
        val good = financesToJson(listOf(lunch, salary)).toString()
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
                """{"version":1,"entries":[],"budgets":[]}""",
                good.dropLast(1),
                good.replace("3290", "32.90"),
                good.replace("3290", "-3290"),
                good.replace("3290", "\"3290\""),
                good.replace("2026-12-09", "2026-02-30"),
                good.replace("EXPENSE", "LOAN"),
                good.replace("\"category\":\"food\",", ""),
                good.replace("\"description\":null", "\"description\":7"),
                good.replace("\"id\":\"2\"", "\"id\":\"1\""),
                good.replace("\"id\":\"2\"", "\"id\":\"2\",\"account\":\"x\""),
            )
        for (text in damaged) assertRefused(text.encodeToByteArray(), FinanceProblem.UNREADABLE)
        // Cut in the middle of a character.
        assertRefused(good.encodeToByteArray() + 0xC3.toByte(), FinanceProblem.UNREADABLE)
        assertRefused("""{"version":2,"entries":"other"}""".encodeToByteArray(), FinanceProblem.NEWER_VERSION)
    }

    private fun assertRefused(
        content: ByteArray,
        problem: FinanceProblem,
    ) {
        val text = content.decodeToString()
        file.writeBytes(content)
        assertEquals(StoredFinances.Refused(problem), store.load(), text)
        assertEquals(problem, problemOf { store.update { listOf(lunch) } }, text)
        assertTrue(content.contentEquals(file.readBytes()), text)
    }

    @Test
    fun `a refused file only goes away when the person asks`() {
        file.writeText("damaged")
        store.replace(listOf(lunch))
        assertEquals(StoredFinances.Loaded(listOf(lunch)), store.load())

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
        store.update { listOf(lunch) }
        // A folder where the second file would go.
        val obstacle = File(folder, "${file.name}.new")
        File(obstacle, "x").mkdirs()
        assertEquals(FinanceProblem.NOT_SAVED, problemOf { store.update { it.with(salary) } })
        assertEquals(StoredFinances.Loaded(listOf(lunch)), store.load())

        obstacle.deleteRecursively()
        assertEquals(listOf(lunch, salary), store.update { it.with(salary) })
    }

    @Test
    fun `something that is there but cannot be read is not a missing file`() {
        file.mkdirs()
        assertEquals(StoredFinances.Refused(FinanceProblem.UNREADABLE), store.load())
        assertEquals(FinanceProblem.UNREADABLE, problemOf { store.update { listOf(lunch) } })
    }

    @Test
    fun `what an interrupted write left behind is ignored`() {
        store.update { listOf(lunch) }
        val leftover = File(folder, "${file.name}.new")
        leftover.writeText("{\"version\":1,\"ent")
        assertEquals(StoredFinances.Loaded(listOf(lunch)), store.load())
        store.update { it.with(salary) }
        assertEquals(StoredFinances.Loaded(listOf(lunch, salary)), store.load())
        assertFalse(leftover.exists())
    }
}
