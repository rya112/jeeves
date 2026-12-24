package io.github.rya112.jeeves.core

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** A period, inclusive at both ends, in which no reminder is sent. */
data class Vacation(
    val from: LocalDate,
    val to: LocalDate,
) {
    operator fun contains(day: LocalDate): Boolean = day in from..to
}

private val DEFAULT_MORNING: LocalTime = LocalTime.of(7, 0)
private val DEFAULT_EVENING: LocalTime = LocalTime.of(21, 30)

data class ReminderSettings(
    /** Off until the person turns them on (that is when the app asks for the permission). */
    val enabled: Boolean = false,
    /** `null` to not send it. */
    val morning: LocalTime? = DEFAULT_MORNING,
    val evening: LocalTime? = DEFAULT_EVENING,
    val vacation: Vacation? = null,
)

/** Anything missing or nonsensical falls back to the default, field by field. */
internal fun parseReminderSettings(stored: JsonObject): ReminderSettings {
    fun time(
        key: String,
        default: LocalTime,
    ): LocalTime? = if (stored[key] is JsonNull) null else stored.time(key) ?: default

    val vacation = stored["vacation"].asObject()
    val from = vacation.date("from")
    val to = vacation.date("to")
    return ReminderSettings(
        enabled = stored.isTrue("enabled"),
        morning = time("morning", DEFAULT_MORNING),
        evening = time("evening", DEFAULT_EVENING),
        vacation = if (from != null && to != null && from <= to) Vacation(from, to) else null,
    )
}

enum class ReminderKind(
    val label: String,
) {
    MORNING("Resumo da manhã"),
    EVENING("Check-in da noite"),
}

/** When a reminder may go out; what it says is only known at that time. */
data class ReminderTime(
    val kind: ReminderKind,
    val at: LocalDateTime,
)

data class Reminder(
    val kind: ReminderKind,
    val title: String,
    /** One line, for the collapsed notification. */
    val body: String,
    /** The expanded notification. */
    val lines: List<String>,
)

/** For how many days after the last read the reminders go on: later, the text would be too old. */
const val REMINDER_DAYS = 14L

/** Lines in the expanded summary before the "+N". */
private const val MAX_LINES = 6

/** The reminder times after `now`, in order, without the vacation days. Without a read, there are none. */
fun reminderTimes(
    settings: Settings,
    google: StoredGoogle?,
    now: LocalDateTime,
    zone: ZoneId,
): List<ReminderTime> {
    val reminders = settings.reminders
    val readAt = google?.readAt
    if (!reminders.enabled || readAt == null) return emptyList()
    val lastDay = readAt.atZone(zone).toLocalDate().plusDays(REMINDER_DAYS - 1)
    return generateSequence(now.toLocalDate()) { it.plusDays(1) }
        .takeWhile { it <= lastDay }
        .filter { reminders.vacation?.contains(it) != true }
        .flatMap { day ->
            listOfNotNull(
                reminders.morning?.let { ReminderTime(ReminderKind.MORNING, day.atTime(it)) },
                reminders.evening?.let { ReminderTime(ReminderKind.EVENING, day.atTime(it)) },
            )
        }.filter { it.at > now }
        .sortedBy { it.at }
        .toList()
}

/**
 * What to say at that time; `null` for a check-in with nothing open. If Google could not be read
 * just before (`fresh`), it also says how old the data is.
 */
fun composeReminder(
    time: ReminderTime,
    settings: Settings,
    google: StoredGoogle,
    fresh: Boolean,
    zone: ZoneId,
): Reminder? {
    val day = time.at.toLocalDate()
    val data = google.data
    val reminder =
        when (time.kind) {
            ReminderKind.MORNING -> {
                // Past the last day read, does not claim there is nothing.
                val known = data.eventsUntil?.let { day <= it } == true
                morningSummary(day, data.tasks, if (known) eventsOnDay(data.visibleEvents(settings.calendars), day, zone) else null)
            }

            ReminderKind.EVENING -> {
                eveningCheckIn(day, data.tasks)
            }
        }
    val readAt = google.readAt
    if (reminder == null || fresh || readAt == null) return reminder
    val age = "Sem leitura nova: dados de ${formatReadAt(readAt, zone)}."
    return reminder.copy(body = "${reminder.body} $age", lines = reminder.lines + age)
}

private fun morningSummary(
    day: LocalDate,
    tasks: List<Task>,
    events: List<DayEvent>?,
): Reminder {
    val calendar = listOfNotNull(events?.let(::calendarLine))
    val due = dueBy(tasks, day)
    val undatedCount = tasks.count { it.due == null }
    val undated = if (undatedCount > 0) listOf("Sem data: $undatedCount") else emptyList()
    val title = "☀️ Bom dia · ${shortDay(day)}"
    if (due.isEmpty()) {
        val nothing = calendar + "Nenhuma tarefa vence hoje."
        return Reminder(ReminderKind.MORNING, title, nothing.joinToString(" "), nothing + undated)
    }
    val overdue = due.count { it.isOverdue(day) }
    val late = if (overdue > 0) ", ${plural(overdue, "atrasada", "atrasadas")}" else ""
    val heading = "${plural(due.size, "tarefa", "tarefas")} para hoje$late"
    return Reminder(
        kind = ReminderKind.MORNING,
        title = title,
        body = (listOf("$heading: ${due.joinToString { it.title }}") + calendar).joinToString(" "),
        lines = calendar + "$heading:" + taskLines(due, day) + undated,
    )
}

private fun eveningCheckIn(
    day: LocalDate,
    tasks: List<Task>,
): Reminder? {
    val open = dueBy(tasks, day)
    if (open.isEmpty()) return null
    val heading = "${open.size} em aberto"
    return Reminder(
        kind = ReminderKind.EVENING,
        title = "🌙 Check-in da noite",
        body = "$heading: ${open.joinToString { it.title }}",
        lines = listOf("$heading:") + taskLines(open, day),
    )
}

/** Those due by `day` (overdue first), as they will be on that day if nothing changes. */
private fun dueBy(
    tasks: List<Task>,
    day: LocalDate,
): List<Task> = groupTasksByDate(tasks, day).let { it.overdue + it.today }

private fun taskLines(
    tasks: List<Task>,
    day: LocalDate,
): List<String> {
    val lines = tasks.take(MAX_LINES).map { "• ${it.title}${if (it.isOverdue(day)) " (atrasada)" else ""}" }
    val rest = tasks.size - lines.size
    return if (rest > 0) lines + "+$rest no app" else lines
}

/** "📅 09:00 Reunião, 14:00 Dentista": the day's calendar in one line (the first events). */
private fun calendarLine(events: List<DayEvent>): String {
    if (events.isEmpty()) return "📅 Nenhum compromisso."
    val rest = events.size - MAX_LINES
    return "📅 ${events.take(MAX_LINES).joinToString { describeEvent(it) }}${if (rest > 0) " +$rest" else ""}"
}

private fun plural(
    n: Int,
    one: String,
    many: String,
): String = "$n ${if (n == 1) one else many}"
