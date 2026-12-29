package io.github.rya112.jeeves.core

import java.time.LocalDate
import java.time.YearMonth

/** The ready-made categories. An entry stores the `id`, which therefore never changes. */
enum class Category(
    val id: String,
    val label: String,
    val kind: EntryKind,
) {
    GROCERIES("groceries", "Mercado", EntryKind.EXPENSE),
    EATING_OUT("eating_out", "Comer fora", EntryKind.EXPENSE),
    HOME("home", "Casa", EntryKind.EXPENSE),
    TRANSPORT("transport", "Transporte", EntryKind.EXPENSE),
    HEALTH("health", "Saúde", EntryKind.EXPENSE),
    LEISURE("leisure", "Lazer", EntryKind.EXPENSE),
    SHOPPING("shopping", "Compras", EntryKind.EXPENSE),
    OTHER_EXPENSE("other_expense", "Outros gastos", EntryKind.EXPENSE),
    SALARY("salary", "Salário", EntryKind.INCOME),
    OTHER_INCOME("other_income", "Outras receitas", EntryKind.INCOME),
}

fun categoriesOf(kind: EntryKind): List<Category> = Category.entries.filter { it.kind == kind }

/** A category this version does not know still shows up, as "other". */
val Entry.categoryLabel: String
    get() = labelOf(category, kind)

internal fun labelOf(
    category: String,
    kind: EntryKind,
): String =
    Category.entries.find { it.id == category }?.label
        ?: if (kind == EntryKind.EXPENSE) Category.OTHER_EXPENSE.label else Category.OTHER_INCOME.label

/** What an entry is for the person. */
enum class EntryType(
    val label: String,
    val kind: EntryKind,
    /** Whose categories it has. */
    val categories: EntryKind,
) {
    EXPENSE("Gasto", EntryKind.EXPENSE, EntryKind.EXPENSE),
    INCOME("Receita", EntryKind.INCOME, EntryKind.INCOME),

    /** Money that came back from an expense: it takes from what was spent in the category, and is not income. */
    REFUND("Estorno", EntryKind.INCOME, EntryKind.EXPENSE),
}

/** A refund is stored as money received in a category of expenses. */
internal fun typeOf(
    category: String,
    kind: EntryKind,
): EntryType =
    when {
        kind == EntryKind.EXPENSE -> EntryType.EXPENSE
        categoriesOf(EntryKind.EXPENSE).any { it.id == category } -> EntryType.REFUND
        else -> EntryType.INCOME
    }

val Entry.type: EntryType
    get() = typeOf(category, kind)

/** The category, saying so when it is a refund. */
val Entry.typeLabel: String
    get() = typeLabelOf(category, kind)

internal fun typeLabelOf(
    category: String,
    kind: EntryKind,
): String = (if (typeOf(category, kind) == EntryType.REFUND) "Estorno: " else "") + labelOf(category, kind)

/** What these entries took from the pocket: the expenses, less the refunds. Below zero if more came back. */
internal fun List<Entry>.spent(): Long =
    sumOf {
        when (it.type) {
            EntryType.EXPENSE -> it.cents
            EntryType.REFUND -> -it.cents
            EntryType.INCOME -> 0
        }
    }

/** What one month shows. */
data class MonthEntries(
    /** Latest day first; within a day, the last one added first. */
    val entries: List<Entry>,
    /** Less the refunds. */
    val spent: Long,
    /** Without the refunds. */
    val received: Long,
)

fun entriesOfMonth(
    entries: List<Entry>,
    month: YearMonth,
): MonthEntries {
    val ofMonth = entries.filter { YearMonth.from(it.day) == month }
    val received = ofMonth.filter { it.type == EntryType.INCOME }.sumOf { it.cents }
    return MonthEntries(ofMonth.reversed().sortedByDescending { it.day }, ofMonth.spent(), received)
}

/** "R$ 1.234,56", with a space that does not break the line; "-R$ 1,00" below zero. */
fun formatCents(cents: Long): String {
    if (cents < 0) return "-" + formatCents(-cents)
    val reais = (cents / 100).toString()
    val grouped =
        reais
            .reversed()
            .chunked(3)
            .joinToString(".")
            .reversed()
    return "R$\u00A0$grouped,${(cents % 100).toString().padStart(2, '0')}"
}

/**
 * The amount in a field that fills from the cents, as in the banks' apps: typing 1, 2, 3 gives 0,01,
 * 0,12, 1,23. `null` if it is too much.
 */
fun centsFromTyping(text: String): Long? {
    val digits = text.filter { it in '0'..'9' }.trimStart('0')
    if (digits.isEmpty()) return 0
    return digits.toLongOrNull()?.takeIf { it <= MAX_CENTS }
}

/** The amount after one more key of the app's own keypad ("7" or "00"); the same if it would be too much. */
fun centsWithKey(
    cents: Long,
    key: String,
): Long = centsFromTyping("$cents$key") ?: cents

/** "Gastei R$ 18,00 em Comer fora, hoje."; "…" in the place of the category until there is one. */
fun entrySentence(
    type: EntryType,
    cents: Long,
    category: String?,
    day: LocalDate,
    today: LocalDate,
): List<SentencePart> {
    val (verb, link) =
        when (type) {
            EntryType.EXPENSE -> "Gastei " to " em "
            EntryType.INCOME -> "Recebi " to " de "
            EntryType.REFUND -> "Recebi de volta " to " de "
        }
    return listOf(
        SentencePart(verb),
        SentencePart(formatCents(cents), chosen = true),
        SentencePart(link),
        SentencePart(category ?: "…", chosen = true),
        SentencePart(", "),
        SentencePart(dateLabel(day, today), chosen = true),
        SentencePart("."),
    )
}

data class SentencePart(
    val text: String,
    /** What the person chooses, to stand out. */
    val chosen: Boolean = false,
)
