package io.github.rya112.jeeves.core

import java.time.LocalDate
import java.time.YearMonth

/** A fixed bill, or income, that comes back every month. */
data class Recurring(
    val id: String,
    val name: String,
    /** The usual amount; what was really paid is in each month's entry. */
    val cents: Long,
    /** 1 to 31; in a shorter month, its last day. */
    val day: Int,
    val kind: EntryKind,
    val category: String,
    /** The first month it counts in. */
    val from: YearMonth,
) {
    init {
        require(id.isNotEmpty() && '@' !in id) { "no id, or one of an entry" }
        require(name.isNotBlank()) { "no name" }
        require(cents in 1..MAX_CENTS) { "amount out of range" }
        require(day in 1..31) { "day out of range" }
    }

    fun dueIn(month: YearMonth): LocalDate = month.atDay(minOf(day, month.lengthOfMonth()))

    /**
     * The id of the entry that settles it in that month. Always the same, so that it cannot be
     * settled twice, and changing or removing the bill leaves the settled months as they are.
     */
    fun entryId(month: YearMonth): String = "$id@$month"
}

/** "Pago R$ 1.500,00 de Aluguel, todo dia 31."; "…" in the place of what is missing. */
fun recurringSentence(
    kind: EntryKind,
    cents: Long,
    name: String,
    day: Int?,
): List<SentencePart> =
    listOf(
        SentencePart(if (kind == EntryKind.EXPENSE) "Pago " else "Recebo "),
        SentencePart(formatCents(cents), chosen = true),
        SentencePart(" de "),
        SentencePart(name.trim().ifEmpty { "…" }, chosen = true),
        SentencePart(", todo dia "),
        SentencePart(day?.toString() ?: "…", chosen = true),
        SentencePart("."),
    )

/** One recurring item in one month. */
data class MonthItem(
    val recurring: Recurring,
    val due: LocalDate,
    /** What was paid or received; `null` while it was not. */
    val settledBy: Entry?,
) {
    val cents: Long
        get() = settledBy?.cents ?: recurring.cents
}

/** "Vence amanhã", "Venceu ontem", "Paga"; for income, "Prevista para hoje", "Recebida". */
fun MonthItem.status(today: LocalDate): String {
    val label = dateLabel(due, today)
    return when (recurring.kind) {
        EntryKind.EXPENSE -> {
            if (settledBy != null) {
                "Paga"
            } else if (due < today) {
                "Venceu $label"
            } else {
                "Vence $label"
            }
        }

        EntryKind.INCOME -> {
            if (settledBy != null) "Recebida" else "Prevista para $label"
        }
    }
}

data class MonthSummary(
    /** Fixed bills first due first, then income. */
    val bills: List<MonthItem>,
    val income: List<MonthItem>,
    val toPay: Long,
    val toReceive: Long,
    /** What is left after everything; `null` without any income, as there is nothing to compare with. */
    val left: Long?,
    /** Spent in each category, less its refunds, the largest first. */
    val byCategory: List<Pair<String, Long>>,
)

/** Whether it was made by settling a bill or income: its kind then cannot change. */
val Entry.settlesRecurring: Boolean
    get() = '@' in id

fun monthSummary(
    finances: Finances,
    month: YearMonth,
): MonthSummary {
    val ofMonth = entriesOfMonth(finances.entries, month)
    val settled = finances.entries.associateBy { it.id }
    val (bills, income) =
        finances.recurring
            .filter { it.from <= month }
            .map { MonthItem(it, it.dueIn(month), settled[it.entryId(month)]) }
            .sortedBy { it.due }
            .partition { it.recurring.kind == EntryKind.EXPENSE }

    fun open(items: List<MonthItem>) = items.filter { it.settledBy == null }.sumOf { it.cents }
    val toPay = open(bills)
    val toReceive = open(income)
    val comesIn = ofMonth.received + toReceive
    return MonthSummary(
        bills = bills,
        income = income,
        toPay = toPay,
        toReceive = toReceive,
        left = if (comesIn == 0L) null else comesIn - ofMonth.spent - toPay,
        byCategory =
            ofMonth.entries
                .filter { it.type != EntryType.INCOME }
                .groupBy { it.categoryLabel }
                .map { (label, entries) -> label to entries.spent() }
                .filter { it.second != 0L }
                .sortedByDescending { it.second },
    )
}

/** One line of a day: an entry, a bill or income still open, or both when the entry settled it. */
data class MonthRow(
    val item: MonthItem?,
    val entry: Entry?,
)

data class MonthDay(
    val day: LocalDate,
    /** What is still open first, then the last entry added first. */
    val rows: List<MonthRow>,
)

/**
 * The month as one line, the last day first. A bill or income is on the day it was settled or, still
 * open, on its due day; if that day of the current month is over, it is with today, as it is still to
 * be done.
 */
fun monthLine(
    finances: Finances,
    month: YearMonth,
    today: LocalDate,
): List<MonthDay> {
    val summary = monthSummary(finances, month)
    val items = summary.bills + summary.income
    val itemOf = items.mapNotNull { item -> item.settledBy?.let { it.id to item } }.toMap()
    val entries = entriesOfMonth(finances.entries, month).entries.map { it.day to MonthRow(itemOf[it.id], it) }
    val shown = entries.mapNotNullTo(HashSet()) { (_, row) -> row.entry?.id }
    val current = YearMonth.from(today) == month
    val others =
        items.filter { it.settledBy?.id !in shown }.map { item ->
            // Settled by an entry that was moved to another month, it stays on its due day.
            val late = current && item.settledBy == null && item.due < today
            (if (late) today else item.due) to MonthRow(item, item.settledBy)
        }
    return (others + entries)
        .groupBy({ it.first }, { it.second })
        .map { (day, rows) -> MonthDay(day, rows) }
        .sortedByDescending { it.day }
}

/**
 * Marks it as paid or received in that month. The entry is of today or, in another month, of the
 * due day, so that it counts in the month it settles.
 */
fun Finances.settle(
    item: Recurring,
    month: YearMonth,
    today: LocalDate,
): Finances {
    val day = if (YearMonth.from(today) == month) today else item.dueIn(month)
    if (entries.any { it.id == item.entryId(month) }) return this
    return with(Entry(item.entryId(month), day, item.cents, item.kind, item.category, item.name))
}

/** The bills not paid yet, counted by the day they were due. Never names or amounts: it shows outside the lock. */
data class OpenBills(
    val today: Int,
    val overdue: Int,
    /** The month of the oldest one, to show it in Finances. */
    val since: YearMonth?,
) {
    /** "2 contas vencem hoje, 1 atrasada"; `null` if there are none. */
    val text: String?
        get() =
            when {
                today == 0 && overdue == 0 -> {
                    null
                }

                today == 0 -> {
                    plural(overdue, "conta atrasada", "contas atrasadas")
                }

                else -> {
                    val late = if (overdue > 0) ", ${plural(overdue, "atrasada", "atrasadas")}" else ""
                    plural(today, "conta vence hoje", "contas vencem hoje") + late
                }
            }
}

fun openBills(
    finances: Finances,
    day: LocalDate,
): OpenBills = countBills(openDueDays(finances, day), day)

internal fun countBills(
    dueDays: List<LocalDate>,
    day: LocalDate,
): OpenBills =
    OpenBills(
        today = dueDays.count { it == day },
        overdue = dueDays.count { it < day },
        since = dueDays.filter { it <= day }.minOrNull()?.let(YearMonth::from),
    )

/** The due day of each bill not paid, in every month, up to `until`. */
internal fun openDueDays(
    finances: Finances,
    until: LocalDate,
): List<LocalDate> {
    val settled = finances.entries.mapTo(HashSet()) { it.id }
    return finances.recurring.filter { it.kind == EntryKind.EXPENSE }.flatMap { bill ->
        generateSequence(bill.from) { it.plusMonths(1) }
            .takeWhile { it <= YearMonth.from(until) }
            .filter { bill.entryId(it) !in settled }
            .map(bill::dueIn)
            .filter { it <= until }
            .toList()
    }
}
