package io.github.rya112.jeeves.core

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

// The words of the Day screen: greeting, time until the next event, time of the read.

fun greeting(time: LocalTime): String =
    when (time.hour) {
        in 5..11 -> "Bom dia."
        in 12..17 -> "Boa tarde."
        else -> "Boa noite."
    }

/** "em 25 minutos", "em 2 h 10 min"; both times on the same day. */
fun timeUntil(
    from: LocalTime,
    to: LocalTime,
): String {
    val total = Duration.between(from, to).toMinutes()
    if (total < 60) return "em $total ${if (total == 1L) "minuto" else "minutos"}"
    val rest = total % 60
    return "em ${total / 60} h${if (rest > 0) " $rest min" else ""}"
}

/** "22/12 às 07:05". */
fun formatReadAt(
    readAt: Instant,
    zone: ZoneId,
): String = readAt.atZone(zone).let { "${dayAndMonth(it.toLocalDate())} às ${clock(it.toLocalTime())}" }
