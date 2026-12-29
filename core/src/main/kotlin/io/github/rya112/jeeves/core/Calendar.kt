package io.github.rya112.jeeves.core

import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/** One event occurrence (Google delivers recurring events already expanded). */
data class CalendarEvent(
    val id: String,
    val title: String,
    /** For all-day events, midnight UTC of the first day and of the day after the last. */
    val start: Instant,
    val end: Instant,
    val allDay: Boolean,
    val calendarId: String,
)

/** An event as it appears on one day. */
data class DayEvent(
    val id: String,
    val title: String,
    /** When it starts on this day; `null` if all-day or started on an earlier day. */
    val startTime: LocalTime?,
    /** When it ends, if it ends on this day. */
    val endTime: LocalTime?,
    val allDay: Boolean,
)

internal const val UNTITLED = "(sem título)"

/** The events that touch `day` (in the device's time zone): all-day first, then by time. */
fun eventsOnDay(
    events: List<CalendarEvent>,
    day: LocalDate,
    zone: ZoneId,
): List<DayEvent> =
    events
        .mapNotNull { onDay(it, day, zone) }
        .sortedWith(compareBy({ !it.allDay }, { it.startTime ?: LocalTime.MIN }))

private fun onDay(
    e: CalendarEvent,
    day: LocalDate,
    zone: ZoneId,
): DayEvent? {
    val title = e.title.trim().ifEmpty { UNTITLED }
    if (e.allDay) {
        // The end of an all-day event is exclusive: a one-day event ends at the next midnight.
        val covers = e.start.dayIn(ZoneOffset.UTC) <= day && day < e.end.dayIn(ZoneOffset.UTC)
        return if (covers) DayEvent(e.id, title, null, null, allDay = true) else null
    }
    val firstDay = e.start.dayIn(zone)
    val hasEnd = e.end > e.start
    // Ending exactly at midnight does not count as the next day.
    val lastDay = if (hasEnd) e.end.minusMillis(1).dayIn(zone) else firstDay
    if (day < firstDay || day > lastDay) return null
    return DayEvent(
        id = e.id,
        title = title,
        startTime = if (firstDay == day) e.start.timeIn(zone) else null,
        endTime = if (hasEnd && lastDay == day) e.end.timeIn(zone) else null,
        allDay = false,
    )
}

private fun Instant.dayIn(zone: ZoneId): LocalDate = atZone(zone).toLocalDate()

private fun Instant.timeIn(zone: ZoneId): LocalTime = atZone(zone).toLocalTime().truncatedTo(ChronoUnit.MINUTES)

/** "Dia todo: Aniversário", "09:00–10:00 Dentista", "até 08:00 Plantão". */
fun describeEvent(e: DayEvent): String {
    val start = e.startTime
    val end = e.endTime
    return when {
        e.allDay -> "Dia todo: ${e.title}"
        start == null -> if (end != null) "até ${clock(end)} ${e.title}" else "${e.title} (o dia todo)"
        else -> "${clock(start)}${if (end != null) "–${clock(end)}" else ""} ${e.title}"
    }
}

/** One of the account's calendars. */
data class Calendar(
    val id: String,
    val name: String,
    /** "#rrggbb". */
    val color: String,
    /** Whether it is showing in Google Calendar itself. */
    val selected: Boolean,
)

private const val DEFAULT_COLOR = "#8e8e93"
private val COLOR = Regex("#[0-9a-fA-F]{6}")

private fun calendar(
    id: String?,
    name: String?,
    color: String?,
    selected: Boolean,
): Calendar? {
    if (id.isNullOrEmpty()) return null
    return Calendar(id, name ?: id, color?.takeIf(COLOR::matches) ?: DEFAULT_COLOR, selected)
}

private fun JsonObject.filled(key: String): String? = text(key)?.trim()?.ifEmpty { null }

/** The account's calendars (calendarList.list response). */
fun parseCalendarsPage(body: String): Page<Calendar> =
    parsePage(body) { c ->
        if (c.isTrue("deleted")) {
            null
        } else {
            calendar(
                c.text("id"),
                c.filled("summaryOverride") ?: c.filled("summary"),
                c.text("backgroundColor"),
                c.isTrue("selected"),
            )
        }
    }

/**
 * The events of one calendar (events.list response, with recurring events expanded). Left out:
 * cancelled ones, those the person declined, and "working location", which is not an appointment.
 */
fun parseEventsPage(
    body: String,
    calendarId: String,
): Page<CalendarEvent> =
    parsePage(body) { e ->
        val id = e.text("id")
        val declined = e.objects("attendees").any { it.isTrue("self") && it.text("responseStatus") == "declined" }
        val from = e["start"].asObject()
        val to = e["end"].asObject()
        val allDay = from.text("date") != null
        val start = if (allDay) from.midnightUtc() else from.instant()
        val end = if (allDay) to.midnightUtc() else to.instant()
        val skip = declined || e.text("status") == "cancelled" || e.text("eventType") == "workingLocation"
        if (id == null || start == null || end == null || skip) {
            null
        } else {
            // The same event may be in two calendars.
            CalendarEvent("$calendarId/$id", e.text("summary").orEmpty(), start, end, allDay, calendarId)
        }
    }

/** All-day events come as days; midnight UTC keeps them on the day written, in any time zone. */
private fun JsonObject.midnightUtc(): Instant? = date("date")?.atStartOfDay(ZoneOffset.UTC)?.toInstant()

private fun JsonObject.instant(): Instant? = parseOrNull(text("dateTime"), OffsetDateTime::parse)?.toInstant()

internal fun parseStoredCalendar(c: JsonObject): Calendar? = calendar(c.text("id"), c.text("name"), c.text("color"), c.isTrue("selected"))

internal fun parseStoredEvent(e: JsonObject): CalendarEvent? {
    return CalendarEvent(
        id = e.text("id") ?: return null,
        title = e.text("title") ?: return null,
        start = Instant.ofEpochMilli(e.number("start") ?: return null),
        end = Instant.ofEpochMilli(e.number("end") ?: return null),
        allDay = e.isTrue("allDay"),
        calendarId = e.text("calendarId") ?: return null,
    )
}

/**
 * The calendars the person turned on or off in the app, by id. The others follow Google
 * Calendar: a new calendar shows up here if it shows there.
 */
typealias CalendarChoices = Map<String, Boolean>

fun Calendar.isVisible(choices: CalendarChoices): Boolean = choices[id] ?: selected

/** What is still ahead on the day's line: an event or, without one, the evening check-in. */
data class DayStop(
    val at: LocalTime,
    val event: DayEvent?,
)

/** The day as one line, split at the current time, for the Day screen. */
data class DayLine(
    val allDay: List<DayEvent>,
    /** Over, or started without a known end. */
    val earlier: List<DayEvent>,
    val ongoing: List<DayEvent>,
    val ahead: List<DayStop>,
) {
    val next: DayEvent? get() = ahead.firstNotNullOfOrNull { it.event }

    /** What the calendar still holds from now on. */
    val text: String
        get() {
            val until = next?.startTime
            return when {
                ongoing.isNotEmpty() -> "Para hoje"
                until != null -> "Livre até ${clock(until)}"
                allDay.isEmpty() && earlier.isEmpty() -> "Nada marcado para hoje"
                else -> "Nada mais com hora marcada"
            }
        }
}

/** `events` from [eventsOnDay]; `time` is on that same day, and so is `checkIn`, if there is one today. */
fun dayLine(
    events: List<DayEvent>,
    time: LocalTime,
    checkIn: LocalTime?,
): DayLine {
    // An event that takes the whole day without being all-day has no time to show either.
    val (allDay, timed) = events.partition { it.allDay || (it.startTime == null && it.endTime == null) }
    val (ahead, started) = timed.partition { e -> e.startTime.let { it != null && it > time } }
    val (ongoing, earlier) = started.partition { e -> e.endTime.let { it != null && it > time } }
    val stops =
        ahead.mapNotNull { e -> e.startTime?.let { DayStop(it, e) } } +
            listOfNotNull(checkIn?.takeIf { it > time }?.let { DayStop(it, null) })
    return DayLine(allDay, earlier, ongoing, stops.sortedBy { it.at })
}
