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

/** For how many days after the last read the reminders tell of Google: later, the text would be too old. */
const val REMINDER_DAYS = 14L

/** How far ahead to look for a bill to remind of. */
private const val BILL_DAYS = 100L

/** Lines in the expanded summary before the "+N". */
private const val MAX_LINES = 6

/** The last day whose reminders may tell what was read from Google; `null` without a read. */
private fun StoredGoogle.lastDay(zone: ZoneId): LocalDate? = readAt?.atZone(zone)?.toLocalDate()?.plusDays(REMINDER_DAYS - 1)

/**
 * The reminder times after `now`, in order, without the vacation days: all of them while the last read
 * of Google is recent, and besides that only on days with a bill to pay.
 */
fun reminderTimes(
    settings: Settings,
    google: StoredGoogle?,
    finances: Finances,
    now: LocalDateTime,
    zone: ZoneId,
): List<ReminderTime> {
    val reminders = settings.reminders
    if (!reminders.enabled) return emptyList()
    val googleUntil = google?.lastDay(zone)
    val billsUntil = now.toLocalDate().plusDays(BILL_DAYS)
    // A bill stays open from its due day on.
    val firstBill = openDueDays(finances, billsUntil).minOrNull()
    val lastDay = listOfNotNull(googleUntil, firstBill?.let { billsUntil }).maxOrNull() ?: return emptyList()
    return generateSequence(now.toLocalDate()) { it.plusDays(1) }
        .takeWhile { it <= lastDay }
        .filter { day -> (googleUntil != null && day <= googleUntil) || (firstBill != null && day >= firstBill) }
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
 * The reminder the alarm must be set for. One that is late, because Android held its alarm back, still
 * comes first: otherwise, opening the app before it would lose it. Not if the next one is due too, nor
 * on another day.
 */
fun reminderToSchedule(
    settings: Settings,
    google: StoredGoogle?,
    finances: Finances,
    now: LocalDateTime,
    zone: ZoneId,
): ReminderTime? {
    val scheduled = settings.scheduled
    if (scheduled != null && scheduled <= now && scheduled.toLocalDate() == now.toLocalDate()) {
        val due = reminderTimes(settings, google, finances, scheduled.minusNanos(1), zone).takeWhile { it.at <= now }
        // It may have been turned off or changed meanwhile.
        due.lastOrNull()?.takeIf { it.at == scheduled }?.let { return it }
    }
    return reminderTimes(settings, google, finances, now, zone).firstOrNull()
}

/**
 * What to say at that time; `null` if there is nothing to say. If Google could not be read just
 * before (`fresh`), it also says how old the data is. Of the bills, only how many there are.
 */
fun composeReminder(
    time: ReminderTime,
    settings: Settings,
    google: StoredGoogle?,
    finances: Finances,
    fresh: Boolean,
    zone: ZoneId,
): Reminder? {
    val day = time.at.toLocalDate()
    val bills = openBills(finances, day).text?.let { "💰 $it." }
    val lastDay = google?.lastDay(zone)
    if (google == null || lastDay == null || day > lastDay) {
        return bills?.let { Reminder(time.kind, titleOf(time.kind, day), it, listOf(it)) }
    }
    val data = google.data
    val reminder =
        when (time.kind) {
            ReminderKind.MORNING -> {
                // Past the last day read, does not claim there is nothing.
                val known = data.eventsUntil?.let { day <= it } == true
                morningSummary(day, bills, data.tasks, if (known) eventsOnDay(data.visibleEvents(settings.calendars), day, zone) else null)
            }

            ReminderKind.EVENING -> {
                eveningCheckIn(day, bills, data.tasks)
            }
        }
    val readAt = google.readAt
    if (reminder == null || fresh || readAt == null) return reminder
    val age = "Sem leitura nova: dados de ${formatReadAt(readAt, zone)}."
    return reminder.copy(body = "${reminder.body} $age", lines = reminder.lines + age)
}

private fun titleOf(
    kind: ReminderKind,
    day: LocalDate,
): String =
    when (kind) {
        ReminderKind.MORNING -> "☀️ Bom dia · ${shortDay(day)}"
        ReminderKind.EVENING -> "🌙 Check-in da noite"
    }

private fun morningSummary(
    day: LocalDate,
    bills: String?,
    tasks: List<Task>,
    events: List<DayEvent>?,
): Reminder {
    val calendar = listOfNotNull(events?.let(::calendarLine))
    val due = dueBy(tasks, day)
    val undatedCount = tasks.count { it.due == null }
    val undated = if (undatedCount > 0) listOf("Sem data: $undatedCount") else emptyList()
    val title = titleOf(ReminderKind.MORNING, day)
    if (due.isEmpty()) {
        val nothing = listOfNotNull(bills) + calendar + "Nenhuma tarefa vence hoje."
        return Reminder(ReminderKind.MORNING, title, nothing.joinToString(" "), nothing + undated)
    }
    val overdue = due.count { it.isOverdue(day) }
    val late = if (overdue > 0) ", ${plural(overdue, "atrasada", "atrasadas")}" else ""
    val heading = "${plural(due.size, "tarefa", "tarefas")} para hoje$late"
    return Reminder(
        kind = ReminderKind.MORNING,
        title = title,
        body = (listOfNotNull(bills, "$heading: ${due.joinToString { it.title }}") + calendar).joinToString(" "),
        lines = listOfNotNull(bills) + calendar + "$heading:" + taskLines(due, day) + undated,
    )
}

private fun eveningCheckIn(
    day: LocalDate,
    bills: String?,
    tasks: List<Task>,
): Reminder? {
    val open = dueBy(tasks, day)
    val title = titleOf(ReminderKind.EVENING, day)
    if (open.isEmpty()) return bills?.let { Reminder(ReminderKind.EVENING, title, it, listOf(it)) }
    val heading = "${open.size} em aberto"
    return Reminder(
        kind = ReminderKind.EVENING,
        title = title,
        body = listOfNotNull(bills, "$heading: ${open.joinToString { it.title }}").joinToString(" "),
        lines = listOfNotNull(bills, "$heading:") + taskLines(open, day),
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

internal fun plural(
    n: Int,
    one: String,
    many: String,
): String = "$n ${if (n == 1) one else many}"
