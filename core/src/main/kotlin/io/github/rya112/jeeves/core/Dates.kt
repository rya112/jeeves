package io.github.rya112.jeeves.core

import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val WEEKDAYS = listOf("seg", "ter", "qua", "qui", "sex", "sáb", "dom")
private val LONG_WEEKDAYS = listOf("Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo")
private val MONTHS =
    listOf(
        "janeiro",
        "fevereiro",
        "março",
        "abril",
        "maio",
        "junho",
        "julho",
        "agosto",
        "setembro",
        "outubro",
        "novembro",
        "dezembro",
    )
private val DAY_AND_MONTH = DateTimeFormatter.ofPattern("dd/MM")
private val FULL_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val HOUR_AND_MINUTE = DateTimeFormatter.ofPattern("HH:mm")

/** "ter 08/12", for short messages. */
fun shortDay(day: LocalDate): String = "${WEEKDAYS[day.dayOfWeek.ordinal]} ${dayAndMonth(day)}"

/** "ter 8", where the month is already said. */
fun dayOfMonth(day: LocalDate): String = "${WEEKDAYS[day.dayOfWeek.ordinal]} ${day.dayOfMonth}"

/** "Terça, 22 de dezembro", for headings. */
fun longDay(day: LocalDate): String = "${LONG_WEEKDAYS[day.dayOfWeek.ordinal]}, ${day.dayOfMonth} de ${MONTHS[day.monthValue - 1]}"

/** "Dezembro". */
fun monthName(month: YearMonth): String = MONTHS[month.monthValue - 1].replaceFirstChar(Char::uppercase)

/** "Dezembro de 2026". */
fun monthLabel(month: YearMonth): String = "${monthName(month)} de ${month.year}"

/** "08/12". */
fun dayAndMonth(day: LocalDate): String = day.format(DAY_AND_MONTH)

/** "08/12/2026". */
fun fullDate(day: LocalDate): String = day.format(FULL_DATE)

/** "07:05". */
fun clock(time: LocalTime): String = time.format(HOUR_AND_MINUTE)

/** "ontem", "hoje", "amanhã", "ter 08/12". */
fun dateLabel(
    due: LocalDate,
    today: LocalDate,
): String =
    when (due) {
        today -> "hoje"
        today.minusDays(1) -> "ontem"
        today.plusDays(1) -> "amanhã"
        else -> shortDay(due)
    }
