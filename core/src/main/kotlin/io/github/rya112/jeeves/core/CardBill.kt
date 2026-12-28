package io.github.rya112.jeeves.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.time.temporal.ChronoUnit

// Reads the card bill C6 exports as CSV; the bank has no OFX of it. The name and the end of the number
// on the card are in the file too, and are never read.

private const val DAY = "DATA DE COMPRA"
private const val DESCRIPTION = "DESCRICAO"
private const val AMOUNT = "VALOR (EM R$)"
private const val CATEGORY = "CATEGORIA"
private const val INSTALLMENT = "PARCELA"

private val billDay = DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT)

/** The bank's categories that are surely one of ours. */
private val categories =
    mapOf(
        "SUPERMERCADOS / MERCEARIA / PADARIAS / LOJAS DE CONVENIENCIA" to Category.GROCERIES,
        "RESTAURANTE / LANCHONETE / BAR" to Category.EATING_OUT,
        "TRANSPORTE" to Category.TRANSPORT,
        "RELACIONADOS A AUTOMOTIVO" to Category.TRANSPORT,
        "ASSISTENCIA MEDICA E ODONTOLOGICA" to Category.HEALTH,
        "TV POR ASSINATURA / SERVICOS DE RADIO" to Category.LEISURE,
        "RECREATIVO" to Category.LEISURE,
        "ENTRETENIMENTO" to Category.LEISURE,
        "ARTE / ARTESANATO / PASSATEMPO" to Category.LEISURE,
        "VESTUARIO / ROUPAS" to Category.SHOPPING,
        "ESPECIALIDADE VAREJO" to Category.SHOPPING,
        "DEPARTAMENTO / DESCONTO" to Category.SHOPPING,
        "ELETRICO" to Category.SHOPPING,
    )

private class Purchase(
    val day: LocalDate,
    /** Above zero for a purchase; below for a payment or a refund. */
    val amount: Long,
    val description: String,
    val category: String,
    /** Such as "3/10"; empty if it was paid at once. */
    val installment: String,
)

/** `null` if the text is not such a bill. */
internal fun parseCardBill(text: String): Statement? {
    val rows = csvRows(text.removePrefix("\uFEFF")).iterator()
    if (!rows.hasNext()) return null
    val header = rows.next().map(::comparable)
    if (!header.containsAll(listOf(DAY, DESCRIPTION, AMOUNT))) return null

    var unreadable = 0
    val found = mutableListOf<Purchase>()
    for (row in rows) {
        fun cell(name: String) = row.getOrNull(header.indexOf(name)).orEmpty().trim()
        val day = parseOrNull(cell(DAY)) { LocalDate.parse(it, billDay) }
        val amount = centsOf(cell(AMOUNT))
        if (day == null || amount == null) {
            unreadable++
        } else if (amount != 0L) {
            found += Purchase(day, amount, cell(DESCRIPTION).replace(Regex("\\s+"), " "), cell(CATEGORY), installmentOf(cell(INSTALLMENT)))
        }
        if (found.size + unreadable > MAX_MOVEMENTS) throw StatementError(StatementProblem.TOO_BIG)
    }
    if (found.isEmpty()) throw StatementError(if (unreadable > 0) StatementProblem.NOT_KNOWN else StatementProblem.EMPTY)

    val last = found.maxOf { it.day }
    val repeated = HashMap<String, Int>()
    val lines =
        found.map {
            // The day as the bank wrote it: the one it counts on depends on the rest of the bill.
            val key = listOf(it.day, it.amount, comparable(it.description), it.installment).joinToString("|")
            val times = repeated.merge(key, 1, Int::plus)
            val kind = if (it.amount > 0) EntryKind.EXPENSE else EntryKind.INCOME
            val day = if (it.installment.isEmpty()) it.day else dayInBill(it.day, last)
            StatementLine(
                id = CARD_BILL_ID + sha256("$key|$times").take(32),
                day = day,
                cents = if (it.amount < 0) -it.amount else it.amount,
                kind = kind,
                description = "${it.description.take(MAX_DESCRIPTION - it.installment.length - 1).trim()} ${it.installment}".trim(),
                card = true,
                category = if (kind == EntryKind.EXPENSE) categories[comparable(it.category)]?.id else null,
                note = if (day == it.day) null else "Parcela da compra de ${fullDate(it.day)}, contada no período desta fatura.",
            )
        }
    return Statement(lines, unreadable)
}

/**
 * C6 often gives an installment the day of the purchase, months before. It counts on the same day of the
 * month within the month that ends with the last purchase of the bill.
 */
private fun dayInBill(
    day: LocalDate,
    last: LocalDate,
): LocalDate = day.plusMonths(ChronoUnit.MONTHS.between(day, last))

private fun installmentOf(text: String): String {
    val (number, total) = Regex("([0-9]{1,3}) ?/ ?([0-9]{1,3})").matchEntire(text)?.destructured ?: return ""
    return if (number.toInt() in 1..total.toInt() && total.toInt() > 1) "${number.toInt()}/${total.toInt()}" else ""
}

/** The rows that are not empty, split at ";". Between quotes, everything is text, and "" is a quote. */
private fun csvRows(text: String): Sequence<List<String>> =
    sequence {
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i <= text.length) {
            val c = if (i < text.length) text[i] else null
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> {
                    cell.append('"')
                    i++
                }

                quoted && c == '"' -> {
                    quoted = false
                }

                quoted && c != null -> {
                    cell.append(c)
                }

                c == '"' && cell.isEmpty() -> {
                    quoted = true
                }

                c == ';' || c == '\n' || c == '\r' || c == null -> {
                    row += cell.toString()
                    cell.clear()
                    if (c != ';') {
                        if (row.any { it.isNotBlank() }) yield(row)
                        row = mutableListOf()
                    }
                }

                else -> {
                    cell.append(c)
                }
            }
            i++
        }
    }
