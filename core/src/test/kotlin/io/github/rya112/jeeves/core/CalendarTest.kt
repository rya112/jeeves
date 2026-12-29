package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId

class CalendarTest {
    private fun described(
        events: List<CalendarEvent>,
        day: LocalDate = TODAY,
        zone: ZoneId = SAO_PAULO,
    ) = eventsOnDay(events, day, zone).map(::describeEvent)

    @Test
    fun `all-day first, then by time, other days left out`() {
        val events =
            listOf(
                event("Dentista", "2026-12-09T14:00", "2026-12-09T15:00"),
                event("Reunião", "2026-12-09T09:00", "2026-12-09T10:30"),
                allDay("Aniversário da Ana", "2026-12-09", "2026-12-10"),
                event("Amanhã", "2026-12-10T09:00", "2026-12-10T10:00"),
            )
        assertEquals(listOf("Dia todo: Aniversário da Ana", "09:00–10:30 Reunião", "14:00–15:00 Dentista"), described(events))
    }

    @Test
    fun `all-day uses the calendar day in any time zone, and the end is exclusive`() {
        val vacation = listOf(allDay("Férias", "2026-12-20", "2026-12-23"))
        for (zone in listOf(SAO_PAULO, ZoneId.of("Asia/Tokyo"))) {
            val covered = (19..23).filter { described(vacation, day("2026-12-$it"), zone).isNotEmpty() }
            assertEquals(listOf(20, 21, 22), covered)
        }
    }

    @Test
    fun `an event across midnight shows on both days, one ending at midnight only on the first`() {
        val shift = listOf(event("Plantão", "2026-12-09T22:00", "2026-12-10T06:00"))
        assertEquals(listOf("22:00 Plantão"), described(shift))
        assertEquals(listOf("até 06:00 Plantão"), described(shift, day("2026-12-10")))
        val party = listOf(event("Festa", "2026-12-09T20:00", "2026-12-10T00:00"))
        assertEquals(emptyList<String>(), described(party, day("2026-12-10")))
        val trip = listOf(event("Viagem", "2026-12-08T20:00", "2026-12-10T10:00"))
        assertEquals(listOf("Viagem (o dia todo)"), described(trip))
        assertEquals(listOf("08:00 (sem título)"), described(listOf(event("  ", "2026-12-09T08:00", "2026-12-09T08:00"))))
    }

    @Test
    fun `calendars - the person's own name for it, the color and whether it is showing`() {
        val page =
            parseCalendarsPage(
                """{"nextPageToken":"p2","items":[
                {"id":"a@x","summary":"Original","summaryOverride":"Meu","backgroundColor":"#16a765","selected":true},
                {"id":"b@x","summary":"Feriados","backgroundColor":"url(x)"},
                {"id":"c@x","deleted":true},{"summary":"no id"},null]}""",
            )
        assertEquals("p2", page.nextPageToken)
        assertEquals(
            listOf(Calendar("a@x", "Meu", "#16a765", true), Calendar("b@x", "Feriados", "#8e8e93", false)),
            page.items,
        )
    }

    @Test
    fun `events - the instant with its offset, and all-day on the day written`() {
        val page =
            parseEventsPage(
                """{"items":[
                {"id":"1","summary":"Reunião","start":{"dateTime":"2026-12-09T09:00:00-03:00"},"end":{"dateTime":"2026-12-09T10:00:00-03:00"}},
                {"id":"2","summary":"Feriado","start":{"date":"2026-12-09"},"end":{"date":"2026-12-10"}},
                {"id":"3","start":{"dateTime":"2026-12-09T15:00:00Z"},"end":{"dateTime":"2026-12-09T16:00:00.000Z"}}]}""",
                "cal",
            )
        assertNull(page.nextPageToken)
        assertEquals("cal/1", page.items.first().id)
        assertEquals(listOf("Dia todo: Feriado", "09:00–10:00 Reunião", "12:00–13:00 (sem título)"), described(page.items))
    }

    @Test
    fun `left out - cancelled, declined by the person, working location and without a time`() {
        val on = """"start":{"date":"2026-12-09"},"end":{"date":"2026-12-10"}"""
        val page =
            parseEventsPage(
                """{"items":[
                {"id":"cancelled","status":"cancelled",$on},
                {"id":"declined","attendees":[{"self":true,"responseStatus":"declined"}],$on},
                {"id":"office","eventType":"workingLocation",$on},
                {"id":"odd","start":{},"end":{}},{"id":"wrong","start":{"dateTime":"x"},"end":{"dateTime":"y"}},
                {"id":"other","attendees":[{"self":false,"responseStatus":"declined"}],$on}]}""",
                "cal",
            )
        assertEquals(listOf("cal/other"), page.items.map { it.id })
    }

    @Test
    fun `the person's choice wins, and without one it follows Google Calendar`() {
        fun calendar(
            id: String,
            selected: Boolean,
        ) = Calendar(id, id, "#000000", selected)
        val choices = mapOf("off" to false, "on" to true)
        assertFalse(calendar("off", true).isVisible(choices))
        assertTrue(calendar("on", false).isVisible(choices))
        assertTrue(calendar("new", true).isVisible(choices))
        assertFalse(calendar("new", false).isVisible(choices))
    }

    @Test
    fun `the day split around the current time`() {
        fun on(
            title: String,
            from: String?,
            to: String?,
        ) = DayEvent(title, title, from?.let(::time), to?.let(::time), allDay = false)
        val birthday = DayEvent("birthday", "birthday", null, null, allDay = true)
        val events = listOf(birthday, on("meeting", "09:00", "10:00"), on("lunch", "12:00", "13:00"), on("gym", "18:00", "19:00"))

        val before = dayLine(events, time("08:35"), checkIn = time("18:30"))
        assertEquals(listOf(birthday), before.allDay)
        assertEquals(listOf("meeting", "lunch", "gym", null), before.ahead.sortedBy { it.event == null }.map { it.event?.title })
        assertEquals(listOf("09:00", "12:00", "18:00", "18:30"), before.ahead.map { clock(it.at) })
        assertEquals("Livre até 09:00", before.text)

        val during = dayLine(events, time("12:00"), checkIn = null)
        assertEquals(listOf("meeting"), during.earlier.map { it.title })
        assertEquals(listOf("lunch"), during.ongoing.map { it.title })
        assertEquals("gym" to "Para hoje", during.next?.title to during.text)

        val after = dayLine(events, time("19:00"), checkIn = time("18:30"))
        assertEquals(3, after.earlier.size)
        assertEquals(emptyList<DayStop>(), after.ahead)
        assertEquals("Nada mais com hora marcada", after.text)

        assertEquals("Nada marcado para hoje", dayLine(emptyList(), time("08:00"), checkIn = time("21:30")).text)
    }

    @Test
    fun `events without a known start or end on the day's line`() {
        val shift = DayEvent("shift", "shift", time("07:00"), null, allDay = false)
        val night = DayEvent("night", "night", null, time("09:00"), allDay = false)
        val trip = DayEvent("trip", "trip", null, null, allDay = false)
        val line = dayLine(listOf(night, trip, shift), time("08:00"), checkIn = null)
        // Without a known end, it is not said to be happening.
        assertEquals(listOf(shift), line.earlier)
        assertEquals(listOf(night), line.ongoing)
        assertEquals(listOf(trip), line.allDay)
    }
}
