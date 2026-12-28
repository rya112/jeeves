package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDateTime

class StoredTest {
    @Test
    fun `reads back what was stored`() {
        val stored =
            StoredGoogle(
                GoogleData(
                    tasks = listOf(task("A \"1\"", "2026-12-22"), task("B")),
                    calendars = listOf(Calendar("c", "Casa", "#1565c0", true)),
                    events = listOf(event("Reunião", "2026-12-09T09:00", "2026-12-09T10:00"), allDay("Férias", "2026-12-20", "2026-12-23")),
                    eventsUntil = day("2027-01-05"),
                ),
                readAt = Instant.parse("2026-12-09T10:00:00Z"),
                needsReconnect = true,
            )
        assertEquals(stored, StoredGoogle.fromJson(stored.toJson()))
        assertEquals(StoredGoogle(), StoredGoogle.fromJson(StoredGoogle().toJson()))

        val settings =
            Settings(
                ReminderSettings(true, time("06:30"), null, Vacation(day("2026-12-20"), day("2027-01-05"))),
                mapOf("a@x" to false, "b" to true),
                FinanceSettings(protect = false, hideAmounts = true),
                BackupRecord(day("2026-12-01"), day("2026-12-05")),
                LocalDateTime.parse("2026-12-09T07:00"),
            )
        assertEquals(settings, Settings.fromJson(settings.toJson()))
        assertEquals(Settings(), Settings.fromJson(Settings().toJson()))
    }

    @Test
    fun `whatever is corrupted is left out, without crashing`() {
        for (text in listOf("", "{", "7", "null", "[]")) {
            assertNull(StoredGoogle.fromJson(text))
            assertEquals(Settings(), Settings.fromJson(text))
        }
        assertEquals(
            StoredGoogle(GoogleData(tasks = listOf(task("A")))),
            StoredGoogle.fromJson(
                """{"readAt":"x","eventsUntil":7,"events":[null,{"id":"1","title":"x","start":"0","end":1}],
                "calendars":[{"name":"x"}],"tasks":[{"id":"A","title":"A","due":"2026-02-30"},{"id":2}]}""",
            ),
        )
        assertEquals(
            Settings(ReminderSettings(evening = null), mapOf("a" to true)),
            Settings.fromJson(
                """{"calendars":{"a":true,"b":"x"},"reminders":{"enabled":"yes","morning":"25:00","evening":null,
                "vacation":{"from":"2026-12-20","to":"2026-12-01"}}}""",
            ),
        )
    }

    @Test
    fun `the money records stay protected unless the settings clearly say otherwise`() {
        for (finances in listOf("null", "{}", """{"protect":"false"}""", """{"protect":null}""", """{"protect":0}""")) {
            assertEquals(FinanceSettings(protect = true), Settings.fromJson("""{"finances":$finances}""").finances)
        }
        assertEquals(FinanceSettings(protect = false), Settings.fromJson("""{"finances":{"protect":false}}""").finances)
    }

    @Test
    fun `events of a calendar turned off after the read are left out`() {
        val events = listOf("home", "work").map { event("E", "2026-12-09T09:00", "2026-12-09T10:00", it) }
        val data = GoogleData(calendars = listOf("home", "work").map { Calendar(it, it, "#000000", true) }, events = events)
        assertEquals(events, data.visibleEvents(emptyMap()))
        assertEquals(listOf("home/E"), data.visibleEvents(mapOf("work" to false)).map { it.id })
    }
}
