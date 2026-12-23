package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.URI
import java.net.URLDecoder

class GoogleTest {
    private val requests = mutableListOf<URI>()

    private fun query(url: URI): Map<String, String> =
        url.rawQuery.split("&").associate { it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8") }

    private val work = """{"items":[{"id":"work","selected":true}]}"""
    private val meeting =
        """{"id":"e1","summary":"Reunião","start":{"dateTime":"2026-12-09T09:00:00-03:00"},"end":{"dateTime":"2026-12-09T10:00:00-03:00"}}"""

    /** A fake Google: `answer` gets the path and the page; `null` is the default answer. */
    private fun reader(answer: (path: String, page: String?) -> Any? = { _, _ -> null }) =
        GoogleReader { address ->
            val url = URI(address)
            requests += url
            val custom = answer(url.path, query(url)["pageToken"])
            custom as? GoogleResponse ?: GoogleResponse(
                200,
                custom as String? ?: when {
                    url.path.endsWith("/calendarList") -> work
                    url.path.endsWith("/events") -> """{"items":[$meeting]}"""
                    url.path.endsWith("/lists") -> """{"items":[{"id":"L1"}]}"""
                    else -> """{"items":[{"id":"t1","title":"A"}]}"""
                },
            )
        }

    private fun failure(answer: (path: String, page: String?) -> Any?): GoogleError =
        assertThrows(GoogleError::class.java) { reader(answer).read(TODAY, emptyMap()) }

    @Test
    fun `reads calendar and tasks, only from Google over HTTPS`() {
        val data = reader().read(TODAY, emptyMap())
        assertEquals(listOf("work/e1"), data.events.map { it.id })
        assertEquals(listOf("t1"), data.tasks.map { it.id })
        assertTrue(requests.all { it.scheme == "https" && it.host in setOf("www.googleapis.com", "tasks.googleapis.com") })
        // Asks only for the fields it shows.
        assertTrue(requests.all { "fields" in query(it) })
        assertTrue(requests.none { url -> listOf("description", "location", "email").any { it in query(url).getValue("fields") } })
    }

    @Test
    fun `only the visible calendars, from today on, all pages`() {
        val ids = """{"items":[
            {"id":"work","selected":true},{"id":"home","selected":true},{"id":"pt.br#holiday@g","selected":true},{"id":"x"}]}"""
        val data =
            reader { path, page ->
                when {
                    path.endsWith("/calendarList") -> ids
                    path.endsWith("/calendars/work/events") && page == null -> """{"items":[$meeting],"nextPageToken":"p 2&x"}"""
                    path.endsWith("/calendars/work/events") -> """{"items":[${meeting.replace("e1", page!!)}]}"""
                    path.endsWith("/events") -> "{}"
                    else -> null
                }
            }.read(TODAY, mapOf("home" to false))
        assertEquals(4, data.calendars.size)
        assertEquals(listOf("work/e1", "work/p 2&x"), data.events.map { it.id })
        val events = requests.filter { it.path.endsWith("/events") }
        // The id's special characters do not break the address.
        assertEquals(
            listOf("work", "work", "pt.br#holiday@g"),
            events.map { it.path.removeSurrounding("/calendar/v3/calendars/", "/events") },
        )
        val window = query(events.first())
        assertEquals("2026-12-08T00:00:00Z" to "2027-01-07T00:00:00Z", window["timeMin"] to window["timeMax"])
        assertEquals("true", window["singleEvents"])
        // The last day covered is complete, in any time zone.
        assertEquals(day("2027-01-05"), data.eventsUntil)
    }

    @Test
    fun `tasks - all lists and all pages`() {
        val data =
            reader { path, page ->
                when {
                    path.endsWith("/lists") -> {
                        if (page ==
                            null
                        ) {
                            """{"items":[{"id":"L1"}],"nextPageToken":"q"}"""
                        } else {
                            """{"items":[{"id":"L2"}]}"""
                        }
                    }

                    path.endsWith("/L1/tasks") && page == null -> {
                        """{"items":[{"id":"a"}],"nextPageToken":"p2"}"""
                    }

                    path.endsWith("/tasks") -> {
                        """{"items":[{"id":"${path.split("/")[4]}-$page"}]}"""
                    }

                    else -> {
                        null
                    }
                }
            }.read(TODAY, emptyMap())
        assertEquals(listOf("a", "L1-p2", "L2-null"), data.tasks.map { it.id })
    }

    @Test
    fun `a calendar that no longer exists does not keep the others from being read`() {
        val data =
            reader { path, _ ->
                when {
                    path.endsWith("/calendarList") -> """{"items":[{"id":"gone","selected":true},{"id":"work","selected":true}]}"""
                    "gone" in path -> GoogleResponse(404, "")
                    else -> null
                }
            }.read(TODAY, emptyMap())
        assertEquals(listOf("work/e1"), data.events.map { it.id })
    }

    @Test
    fun `tells the reason and what Google answered`() {
        fun answering(
            status: Int,
            body: String = "",
        ) = failure { path, _ -> if (path.endsWith("/tasks")) GoogleResponse(status, body) else null }.let { it.reason to it.detail }
        assertEquals(FailureReason.RECONNECT to "HTTP 401", answering(401))
        assertEquals(
            FailureReason.API_DISABLED to "HTTP 403: API is disabled",
            answering(403, """{"error":{"message":"API is disabled"}}"""),
        )
        assertEquals(FailureReason.FAILED, answering(403, """{"reason":"rateLimitExceeded"}""").first)
        assertEquals(FailureReason.FAILED to "HTTP 500", answering(500, "<html>"))
        assertEquals(FailureReason.FAILED to "HTTP 404", answering(404, "null"))
        assertEquals(FailureReason.FAILED to "invalid response", answering(200, "<html>"))
    }

    @Test
    fun `endless pagination fails instead of showing half of it`() {
        val error = failure { path, _ -> if (path.endsWith("/tasks")) """{"nextPageToken":"always"}""" else null }
        assertEquals(FailureReason.FAILED, error.reason)
        assertEquals(MAX_PAGES, requests.count { it.path.endsWith("/tasks") })
    }
}
