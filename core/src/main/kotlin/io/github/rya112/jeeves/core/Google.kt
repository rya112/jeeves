package io.github.rya112.jeeves.core

import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneOffset

enum class FailureReason(
    val message: String,
) {
    CANCELLED("O vínculo não foi concluído."),
    PARTIAL("Faltou uma permissão. Vincule de novo e deixe marcadas a agenda e as tarefas."),
    RECONNECT("O Google pediu para vincular a conta de novo."),
    OFFLINE("Sem conexão com o Google agora."),
    NOT_REGISTERED("O Google não reconheceu este app. Confira o cadastro no Google Cloud (nome do pacote e SHA-1)."),
    API_DISABLED(
        "O Google recusou a leitura. Confira se a Google Calendar API e a Google Tasks API estão ativadas no Google Cloud.",
    ),
    FAILED("Não foi possível ler a agenda e as tarefas do Google agora."),
}

class GoogleError(
    val reason: FailureReason,
    /** What Google answered (code and text), to find the cause; never the token. */
    val detail: String? = null,
) : Exception(reason.message)

class GoogleResponse(
    val status: Int,
    val body: String,
)

/** What one read of the Google account brings. */
data class GoogleData(
    val tasks: List<Task> = emptyList(),
    val calendars: List<Calendar> = emptyList(),
    /** The events of the visible calendars. */
    val events: List<CalendarEvent> = emptyList(),
    /** The last day the events cover; `null` if there was no read yet. */
    val eventsUntil: LocalDate? = null,
) {
    /** Without the events of calendars turned off after the read. */
    fun visibleEvents(choices: CalendarChoices): List<CalendarEvent> {
        val visible = calendars.filter { it.isVisible(choices) }.map { it.id }.toSet()
        return events.filter { it.calendarId in visible }
    }
}

/**
 * How many days the app reads, today included. Twice the two weeks of reminders: they still know
 * the calendar if the app is not opened for a while.
 */
const val CALENDAR_DAYS = 28L

/** Guards against a response that never ends: 50 pages are 5,000 tasks in one list. */
const val MAX_PAGES = 50

/** Everything the app reads comes from these two addresses. */
private const val CALENDAR_API = "https://www.googleapis.com/calendar/v3"
private const val TASKS_API = "https://tasks.googleapis.com/tasks/v1"

/** Only what the app shows: no description, location, links or guests' addresses. */
private const val EVENT_FIELDS = "nextPageToken,items(id,status,summary,eventType,start,end,attendees(self,responseStatus))"
private const val CALENDAR_FIELDS = "nextPageToken,items(id,summary,summaryOverride,backgroundColor,selected,deleted)"
private const val TASK_FIELDS = "nextPageToken,items(id,title,status,due,deleted)"

/** Reads the calendar and the tasks. `get` does the request, with the account's token. */
class GoogleReader(
    private val get: (url: String) -> GoogleResponse,
) {
    /** The open tasks and the events of the visible calendars, from `day` on. Throws [GoogleError]. */
    fun read(
        day: LocalDate,
        choices: CalendarChoices,
    ): GoogleData {
        val calendars =
            readAllPages(
                address(
                    "$CALENDAR_API/users/me/calendarList",
                    "maxResults" to "250",
                    "minAccessRole" to "reader",
                    "fields" to CALENDAR_FIELDS,
                ),
                ::parseCalendarsPage,
            )
        val events = calendars.filter { it.isVisible(choices) }.flatMap { readEvents(it.id, day) }
        val lists =
            readAllPages(
                address("$TASKS_API/users/@me/lists", "maxResults" to "100", "fields" to "nextPageToken,items(id)"),
                ::parseTaskListsPage,
            )
        return GoogleData(lists.flatMap(::readTasks), calendars, events, day.plusDays(CALENDAR_DAYS - 1))
    }

    private fun readEvents(
        calendarId: String,
        day: LocalDate,
    ): List<CalendarEvent> {
        val url =
            address(
                "$CALENDAR_API/calendars/${encode(calendarId)}/events",
                // A day to spare on each side, for the time zones.
                "timeMin" to midnightUtc(day.minusDays(1)),
                "timeMax" to midnightUtc(day.plusDays(CALENDAR_DAYS + 1)),
                // Recurring events come as one item per occurrence.
                "singleEvents" to "true",
                // Of the guests, only the person: tells whether they declined.
                "maxAttendees" to "1",
                "maxResults" to "250",
                "fields" to EVENT_FIELDS,
            )
        // A subscribed calendar that no longer exists must not keep the others from being read.
        return readAllPages(url, ignoreMissing = true) { parseEventsPage(it, calendarId) }
    }

    private fun readTasks(listId: String): List<Task> {
        val url =
            address(
                "$TASKS_API/lists/${encode(listId)}/tasks",
                "maxResults" to "100",
                "showCompleted" to "false",
                // Those assigned to the person in Docs and Chat, which Google's app also shows.
                "showAssigned" to "true",
                "fields" to TASK_FIELDS,
            )
        return readAllPages(url, ::parseTasksPage)
    }

    private fun <T> readAllPages(
        url: String,
        parse: (String) -> Page<T>,
    ): List<T> = readAllPages(url, ignoreMissing = false, parse)

    private fun <T> readAllPages(
        url: String,
        ignoreMissing: Boolean,
        parse: (String) -> Page<T>,
    ): List<T> {
        val items = mutableListOf<T>()
        var pageToken: String? = null
        repeat(MAX_PAGES) {
            val response = get(if (pageToken == null) url else "$url&pageToken=${encode(pageToken)}")
            if (ignoreMissing && response.status in MISSING) return items
            val page =
                try {
                    parse(bodyOrThrow(response))
                } catch (_: IllegalArgumentException) {
                    throw GoogleError(FailureReason.FAILED, "invalid response")
                }
            items += page.items
            pageToken = page.nextPageToken ?: return items
        }
        // Half a list would look complete: better to say it failed.
        throw GoogleError(FailureReason.FAILED, "too many pages")
    }
}

private val MISSING = setOf(404, 410)
private val TOO_MANY_REQUESTS = Regex("rateLimitExceeded|quotaExceeded", RegexOption.IGNORE_CASE)
private const val MAX_DETAIL_LENGTH = 200

private fun bodyOrThrow(response: GoogleResponse): String {
    val reason =
        when (response.status) {
            200 -> return response.body

            401 -> FailureReason.RECONNECT

            // 403 is also used for too many requests, which goes away by itself.
            403 -> if (TOO_MANY_REQUESTS.containsMatchIn(response.body)) FailureReason.FAILED else FailureReason.API_DISABLED

            else -> FailureReason.FAILED
        }
    throw GoogleError(reason, describeResponse(response))
}

/** "HTTP 403: Google Tasks API has not been used in project…", from an error response. */
private fun describeResponse(response: GoogleResponse): String {
    val message = parseStoredObject(response.body)?.get("error").asObject().text("message")
    return "HTTP ${response.status}" + if (message == null) "" else ": ${message.take(MAX_DETAIL_LENGTH)}"
}

private fun midnightUtc(day: LocalDate): String = day.atStartOfDay(ZoneOffset.UTC).toInstant().toString()

private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

private fun address(
    url: String,
    vararg query: Pair<String, String>,
): String = url + query.joinToString("&", prefix = "?") { (name, value) -> "$name=${encode(value)}" }
