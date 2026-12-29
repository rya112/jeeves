package io.github.rya112.jeeves.core

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/** How many days apart a movement and what was entered by hand may be and still be the same. */
private const val NEAR_DAYS = 3L

/** The same for a bill, which is often paid some days before or after it is due. */
private const val NEAR_BILL_DAYS = 5L

/** A card bill is paid some days after its last purchase, which may be a while before it closes. */
private const val BILL_PAID_BEFORE = 5L
private const val BILL_PAID_AFTER = 25L

/** How far back from a payment the purchases of its bill go. */
private const val BILL_DAYS = 45L

/** What one import did, to undo it and to know what was already decided. */
data class StatementImport(
    val day: LocalDate,
    /** The ids of the entries it made. */
    val added: List<String>,
    /** The ids of the movements the person left out. */
    val skipped: List<String>,
)

enum class LineStatus {
    NEW,

    /** May be something that is already there. */
    SIMILAR,

    /** Moves money without spending or earning it. */
    TRANSFER,

    /** Left out, or deleted, after an earlier import. */
    LEFT_OUT,

    /** Already an entry. */
    STORED,
}

/** A movement of the statement before it is imported. */
data class PreviewLine(
    val line: StatementLine,
    val status: LineStatus,
    val category: String,
    /** What to know before deciding. */
    val note: String?,
) {
    /** Whether it is imported if the person does not say otherwise. */
    val chosen: Boolean
        get() = status == LineStatus.NEW

    val categoryLabel: String
        get() = typeLabelOf(category, line.kind)

    val type: EntryType
        get() = typeOf(category, line.kind)
}

/** Compares the statement with what is stored. Changes nothing. */
fun previewOf(
    statement: Statement,
    finances: Finances,
): List<PreviewLine> {
    val stored = finances.entries.mapTo(HashSet()) { it.id }
    val decided = finances.imports.flatMapTo(HashSet()) { it.added + it.skipped }
    val inFile = statement.lines.mapTo(HashSet()) { it.id }
    // Each entry can be the same as only one movement.
    val others =
        finances.entries
            .filter { it.id !in inFile }
            .groupBy { it.kind to it.cents }
            .mapValues { it.value.toMutableList() }
    val openItems = openItems(finances, statement.lines)
    val categories =
        finances.entries.filter { it.description != null }.associate {
            (it.kind to withoutInstallment(comparable(it.description.orEmpty()))) to it.category
        }
    val purchases = finances.entries.filter { it.id.startsWith(CARD_BILL_ID) && it.kind == EntryKind.EXPENSE }.map { it.day }

    return statement.lines.sortedByDescending { it.day }.map { line ->
        val text = comparable(line.description)
        val category =
            categories[line.kind to withoutInstallment(text)]
                ?: if (isRefund(line, text)) {
                    // The one of the purchase, if it is there with the same name.
                    categories[EntryKind.EXPENSE to withoutInstallment(text.replace(refundWords, ""))]
                        ?: line.category
                        ?: Category.OTHER_EXPENSE.id
                } else {
                    line.category?.takeIf { line.kind == EntryKind.EXPENSE } ?: usualCategory(line.kind, text)
                }
        if (line.id in stored) return@map PreviewLine(line, LineStatus.STORED, category, null)
        if (line.id in decided) return@map PreviewLine(line, LineStatus.LEFT_OUT, category, "Você deixou de fora ou apagou antes.")

        val same = others[line.kind to line.cents].takeNearest(line.day, { it.day }, { daysToCompare(it, line) })
        val item = if (same == null) openItems[line.kind to line.cents].takeNearest(line.day, { it.due }, { NEAR_BILL_DAYS }) else null
        when {
            same != null -> {
                val name = same.description ?: same.categoryLabel
                PreviewLine(line, LineStatus.SIMILAR, category, "Pode ser “$name”, de ${fullDate(same.day)}, que já está no app.")
            }

            item != null -> {
                val name = item.recurring.name
                val note = "Pode ser “$name”, que ainda está em aberto. Se for, marque na aba Finanças em vez de importar."
                PreviewLine(line, LineStatus.SIMILAR, category, note)
            }

            isTransfer(line, text) -> {
                val note = "Parece dinheiro que só mudou de lugar, e não gasto nem receita."
                PreviewLine(line, LineStatus.TRANSFER, category, note)
            }

            paysBill(line.kind, line.card, text) -> {
                val known = isOfCard(text) && purchases.any { it in line.day.minusDays(BILL_DAYS)..line.day }
                if (known) {
                    val note = "As compras do cartão já estão no app: importar o pagamento contaria duas vezes."
                    PreviewLine(line, LineStatus.TRANSFER, category, note)
                } else {
                    val note = "Se você já lança as compras do cartão uma a uma, desmarque para não contar duas vezes."
                    PreviewLine(line, LineStatus.NEW, category, note)
                }
            }

            else -> {
                val refund = typeOf(category, line.kind) == EntryType.REFUND
                val note = "Entra como estorno: diminui o gasto da categoria. Se for o pagamento da fatura, desmarque."
                PreviewLine(line, LineStatus.NEW, category, line.note ?: note.takeIf { refund && line.card })
            }
        }
    }
}

/** The payment of this card bill, if it seems to be there already, as one expense. */
fun paymentOf(
    statement: Statement,
    finances: Finances,
): Entry? {
    if (statement.lines.none { it.id.startsWith(CARD_BILL_ID) }) return null
    val last = statement.lines.maxOf { it.day }
    return finances.entries.lastOrNull {
        !it.id.startsWith(CARD_BILL_ID) &&
            it.day in last.minusDays(BILL_PAID_BEFORE)..last.plusDays(BILL_PAID_AFTER) &&
            paysBill(it.kind, false, comparable(it.description.orEmpty()))
    }
}

/** Some banks write "PGTO FAT CARTAO". It can also be the bill of something else, such as a phone. */
private fun paysBill(
    kind: EntryKind,
    card: Boolean,
    text: String,
): Boolean = kind == EntryKind.EXPENSE && !card && Regex("\\bFAT(URA)?\\b").containsMatchIn(text)

private fun isOfCard(text: String): Boolean = "CARTAO" in text || Regex("\\bC6\\b").containsMatchIn(text)

/** "LOJA 4/10" is the same as "LOJA 3/10" to choose a category. */
private fun withoutInstallment(text: String): String = text.replace(Regex(" [0-9]{1,3}/[0-9]{1,3}$"), "")

private fun usualCategory(
    kind: EntryKind,
    text: String,
): String =
    when {
        kind == EntryKind.EXPENSE -> Category.OTHER_EXPENSE.id
        "SALARIO" in text -> Category.SALARY.id
        else -> Category.OTHER_INCOME.id
    }

private val refundWords = Regex("^ESTORNO( DE| DA| DO)? ")

/** What comes back to a card is a refund, unless it is its payment; to an account, only if the bank says so. */
private fun isRefund(
    line: StatementLine,
    text: String,
): Boolean = line.kind == EntryKind.INCOME && (Regex("\\bESTORNO\\b").containsMatchIn(text) || (line.card && !isTransfer(line, text)))

/** Investments, and the payment of the card seen from the card's side. */
private fun isTransfer(
    line: StatementLine,
    text: String,
): Boolean =
    when (line.kind) {
        EntryKind.EXPENSE -> listOf("CDB", "APLICACAO", "INVESTIMENTO").any { it in text }
        EntryKind.INCOME -> listOf("CDB", "RESGATE").any { it in text } || (line.card && "PAGAMENTO" in text)
    }

/**
 * An entry from another statement is only the same on the same day: some banks, such as C6, change the
 * text from one export to the next. A purchase with the card is never a movement of the account. What
 * was entered by hand can be some days off.
 */
private fun daysToCompare(
    entry: Entry,
    line: StatementLine,
): Long =
    when {
        entry.id.startsWith(OFX_ID) -> if (line.id.startsWith(CARD_BILL_ID)) -1 else 0
        entry.id.startsWith(CARD_BILL_ID) -> if (line.id.startsWith(CARD_BILL_ID)) 0 else -1
        entry.settlesRecurring -> NEAR_BILL_DAYS
        else -> NEAR_DAYS
    }

/** Bills and income not settled yet, in the months of the statement and the ones next to them. */
private fun openItems(
    finances: Finances,
    lines: List<StatementLine>,
): Map<Pair<EntryKind, Long>, MutableList<MonthItem>> {
    if (finances.recurring.isEmpty()) return emptyMap()
    return lines
        .map { YearMonth.from(it.day) }
        .flatMapTo(sortedSetOf()) { listOf(it.minusMonths(1), it, it.plusMonths(1)) }
        .flatMap { month -> monthSummary(finances, month).let { it.bills + it.income } }
        .filter { it.settledBy == null }
        .groupBy { it.recurring.kind to it.cents }
        .mapValues { it.value.toMutableList() }
}

private fun <T> MutableList<T>?.takeNearest(
    day: LocalDate,
    dayOf: (T) -> LocalDate,
    maxDays: (T) -> Long,
): T? {
    fun distance(item: T) = abs(dayOf(item).toEpochDay() - day.toEpochDay())
    val nearest = this?.filter { distance(it) <= maxDays(it) }?.minByOrNull(::distance) ?: return null
    remove(nearest)
    return nearest
}

/** Makes an entry of each chosen movement, and remembers the ones left out. */
fun Finances.withImport(
    preview: List<PreviewLine>,
    chosen: Set<String>,
    today: LocalDate,
): Finances {
    val (added, rest) = preview.filter { it.status != LineStatus.STORED }.partition { it.line.id in chosen }
    val skipped = rest.filter { it.status != LineStatus.LEFT_OUT }
    if (added.isEmpty() && skipped.isEmpty()) return this
    // The preview has the latest day first; the entries are stored in the order they happened.
    val made =
        added.reversed().map { (line, _, category) ->
            Entry(line.id, line.day, line.cents, line.kind, category, line.description.ifEmpty { null })
        }
    return copy(
        entries = entries + made,
        imports = imports + StatementImport(today, made.map { it.id }, skipped.map { it.line.id }),
    )
}

/** Takes back the entries of the last import, also those changed since, and what it remembered. */
fun Finances.withoutLastImport(): Finances {
    val last = imports.lastOrNull() ?: return this
    val added = last.added.toSet()
    return copy(entries = entries.filter { it.id !in added }, imports = imports.dropLast(1))
}
