package io.github.rya112.jeeves.core

import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

/** An open task. Google only exposes the day it is due, not the time. */
data class Task(
    val id: String,
    val title: String,
    val due: LocalDate?,
)

/** The ids of the account's task lists (tasklists.list response). */
fun parseTaskListsPage(body: String): Page<String> = parsePage(body) { it.text("id")?.ifEmpty { null } }

/** The open tasks of one list (tasks.list response); completed and deleted ones are left out. */
fun parseTasksPage(body: String): Page<Task> =
    parsePage(body) { t ->
        val id = t.text("id")
        if (id == null || t.text("status") == "completed" || t.isTrue("deleted")) {
            null
        } else {
            // "2026-12-22T00:00:00.000Z": the day counts as written, with no time zone conversion.
            val due = parseOrNull(t.text("due")?.take("2026-12-22".length), LocalDate::parse)
            Task(
                id,
                t
                    .text("title")
                    ?.trim()
                    .orEmpty()
                    .ifEmpty { UNTITLED },
                due,
            )
        }
    }

internal fun parseStoredTask(t: JsonObject): Task? {
    return Task(t.text("id") ?: return null, t.text("title") ?: return null, t.date("due"))
}

data class TasksByDate(
    val overdue: List<Task>,
    val today: List<Task>,
    val upcoming: List<Task>,
    val undated: List<Task>,
)

/** Groups by date relative to `day`; within each group, oldest first. */
fun groupTasksByDate(
    tasks: List<Task>,
    day: LocalDate,
): TasksByDate {
    val (undated, dated) = tasks.partition { it.due == null }
    val sorted = dated.sortedBy { it.due }
    return TasksByDate(
        overdue = sorted.filter { it.isOverdue(day) },
        today = sorted.filter { it.due == day },
        upcoming = sorted.filter { it.due?.isAfter(day) == true },
        undated = undated,
    )
}

fun Task.isOverdue(day: LocalDate): Boolean = due?.isBefore(day) == true
