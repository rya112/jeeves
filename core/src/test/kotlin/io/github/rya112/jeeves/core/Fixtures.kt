package io.github.rya112.jeeves.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** UTC-3, no daylight saving. */
val SAO_PAULO: ZoneId = ZoneId.of("America/Sao_Paulo")
val TODAY: LocalDate = LocalDate.parse("2026-12-09") // Wednesday

fun day(text: String): LocalDate = LocalDate.parse(text)

fun time(text: String): LocalTime = LocalTime.parse(text)

/** An event on São Paulo time, from "2026-12-09T09:00" to "2026-12-09T10:00". */
fun event(
    title: String,
    from: String,
    to: String,
    calendarId: String = "c",
) = CalendarEvent(
    id = "$calendarId/$title",
    title = title,
    start = LocalDateTime.parse(from).atZone(SAO_PAULO).toInstant(),
    end = LocalDateTime.parse(to).atZone(SAO_PAULO).toInstant(),
    allDay = false,
    calendarId = calendarId,
)

/** `to` is the day after the last. */
fun allDay(
    title: String,
    from: String,
    to: String,
) = CalendarEvent(
    id = "c/$title",
    title = title,
    start = day(from).atStartOfDay(ZoneOffset.UTC).toInstant(),
    end = day(to).atStartOfDay(ZoneOffset.UTC).toInstant(),
    allDay = true,
    calendarId = "c",
)

fun task(
    title: String,
    due: String? = null,
) = Task(title, title, due?.let(LocalDate::parse))
