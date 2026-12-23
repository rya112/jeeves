package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class TasksTest {
    @Test
    fun `lists - the ids and the next page`() {
        val page = parseTaskListsPage("""{"items":[{"id":"a","title":"My tasks"},{"title":"no id"}],"nextPageToken":"p2"}""")
        assertEquals(listOf("a") to "p2", page.items to page.nextPageToken)
        assertEquals(emptyList<Task>(), parseTasksPage("""{"kind":"tasks#tasks"}""").items)
        assertThrows(IllegalArgumentException::class.java) { parseTasksPage("<html>") }
    }

    @Test
    fun `the day is the one written, with no time zone conversion`() {
        val page =
            parseTasksPage(
                """{"items":[
                {"id":"1","title":" Pagar luz ","status":"needsAction","due":"2026-12-22T00:00:00.000Z"},
                {"id":"2","title":"","status":"needsAction"},
                {"id":"3","title":"Done","status":"completed"},
                {"id":"4","title":"Deleted","deleted":true},
                {"id":"5","title":"Odd date","due":"2026-02-30T00:00:00.000Z"}]}""",
            )
        assertEquals(
            listOf(Task("1", "Pagar luz", day("2026-12-22")), Task("2", "(sem título)", null), Task("5", "Odd date", null)),
            page.items,
        )
    }

    @Test
    fun `groups by date, oldest to newest`() {
        val tasks =
            listOf(
                task("e", "2027-01-02"),
                task("d", "2026-12-10"),
                task("n"),
                task("h", "2026-12-09"),
                task("b", "2026-12-08"),
                task("a", "2026-11-30"),
            )
        val groups = groupTasksByDate(tasks, TODAY)
        assertEquals(
            listOf("ab", "h", "de", "n"),
            listOf(groups.overdue, groups.today, groups.upcoming, groups.undated).map { g -> g.joinToString("") { it.title } },
        )
    }
}
