package io.github.rya112.jeeves.core

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

// The words of the Today screen: greeting, the day in one sentence, time until the next event.

fun greeting(time: LocalTime): String =
    when (time.hour) {
        in 5..11 -> "Bom dia."
        in 12..17 -> "Boa tarde."
        else -> "Boa noite."
    }

/** "Hoje há 3 compromissos e 2 tarefas, uma delas atrasada." `tasks` includes the overdue ones. */
fun daySummary(
    events: Int,
    tasks: Int,
    overdue: Int,
): String {
    val allOverdue = overdue > 0 && overdue == tasks
    val parts =
        listOfNotNull(
            if (events > 0) (if (events == 1) "1 compromisso" else "$events compromissos") else null,
            when {
                tasks == 0 -> null
                tasks == 1 -> if (allOverdue) "1 tarefa atrasada" else "1 tarefa"
                else -> if (allOverdue) "$tasks tarefas atrasadas" else "$tasks tarefas"
            },
        )
    if (parts.isEmpty()) return "Nada marcado para hoje."
    val someOverdue =
        when {
            overdue == 0 || allOverdue -> ""
            overdue == 1 -> ", uma delas atrasada"
            else -> ", $overdue delas atrasadas"
        }
    return "Hoje há ${parts.joinToString(" e ")}$someOverdue."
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
