package io.github.rya112.jeeves.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter

// Reads the statement a bank exports as OFX: version 1 (SGML, where values have no closing tag) and
// version 2 (XML). The file can be anything the person chose, so nothing in it is trusted.

private const val MAX_TAG = 40

/** Where the statement starts in the text, or -1 if it is not one. */
internal fun ofxStart(text: String): Int = text.indexOf("<OFX", ignoreCase = true)

internal fun parseOfx(
    text: String,
    start: Int,
): Statement {
    val found = mutableListOf<Movement>()
    var bank = ""
    var account = ""
    var card = false
    var open: MutableMap<String, String>? = null

    fun close() {
        open?.let { found += Movement(bank, account, card, it) }
        open = null
        if (found.size > MAX_MOVEMENTS) throw StatementError(StatementProblem.TOO_BIG)
    }
    forEachTag(text, start) { tag, value ->
        val fields = open
        when {
            tag == "STMTTRN" -> {
                close()
                open = mutableMapOf()
            }

            tag == "/STMTTRN" || tag == "/BANKTRANLIST" -> {
                close()
            }

            // The first one counts: the other account of a transfer comes later, with the same tags.
            fields != null -> {
                if (value.isNotEmpty()) fields.putIfAbsent(tag, value)
            }

            // A file can have more than one account.
            tag == "BANKACCTFROM" || tag == "CCACCTFROM" -> {
                bank = ""
                account = ""
                card = tag == "CCACCTFROM"
            }

            tag == "BANKID" -> {
                bank = value
            }

            tag == "ACCTID" -> {
                account = value
            }

            tag == "CURDEF" && !value.equals("BRL", ignoreCase = true) -> {
                throw StatementError(StatementProblem.OTHER_CURRENCY)
            }
        }
    }
    close()
    if (found.isEmpty()) throw StatementError(StatementProblem.EMPTY)

    val repeated = HashMap<String, Int>()
    var unreadable = 0
    val lines =
        found.mapNotNull { movement ->
            val day = movement.day
            val amount = movement.amount
            when {
                day == null || amount == null -> {
                    unreadable++
                    null
                }

                amount == 0L -> {
                    null
                }

                else -> {
                    val key = movement.key(day, amount)
                    val times = repeated.merge(key, 1, Int::plus)
                    StatementLine(
                        id = OFX_ID + sha256("$key|$times").take(32),
                        day = day,
                        cents = if (amount < 0) -amount else amount,
                        kind = if (amount < 0) EntryKind.EXPENSE else EntryKind.INCOME,
                        description = movement.description,
                        card = movement.card,
                    )
                }
            }
        }
    if (lines.isEmpty()) throw StatementError(if (unreadable > 0) StatementProblem.NOT_KNOWN else StatementProblem.EMPTY)
    return Statement(lines, unreadable)
}

private class Movement(
    private val bank: String,
    private val account: String,
    val card: Boolean,
    private val fields: Map<String, String>,
) {
    /** The day as the bank wrote it, whatever the time zone after it. */
    val day: LocalDate? = parseOrNull(fields["DTPOSTED"]?.take(8)) { LocalDate.parse(it, DateTimeFormatter.BASIC_ISO_DATE) }

    /** Below zero for money that went out; some banks leave that only to the type. */
    val amount: Long? =
        fields["TRNAMT"]?.let(::centsOf)?.let { if (it > 0 && fields["TRNTYPE"].equals("DEBIT", ignoreCase = true)) -it else it }

    /** Never with the number of the account. */
    private val text: String =
        listOfNotNull(fields["NAME"], fields["MEMO"])
            .map { if (account.length >= 4) it.replace(account, "") else it }
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
            .let { texts -> texts.filterIndexed { i, one -> texts.withIndex().none { (j, other) -> j != i && other.covers(one, j < i) } } }
            .joinToString(" ")

    val description: String = text.take(MAX_DESCRIPTION).trim()

    /**
     * What tells this movement from the others: its content, and not the bank's id (FITID), because some
     * banks, such as C6, make new ones in every export. Of the account there are only 16 bits, enough to
     * tell a person's few accounts apart, and too few to find out its number.
     */
    fun key(
        day: LocalDate,
        amount: Long,
    ): String = listOf(sha256("$bank|$account").take(4), day, amount, comparable(text)).joinToString("|")

    /** Whether the other text says nothing more; of two equal ones, only the first stays. */
    private fun String.covers(
        other: String,
        isFirst: Boolean,
    ): Boolean = contains(other, ignoreCase = true) && (length > other.length || isFirst)
}

/** Each tag, in capitals, with the text right after it. A "<" that starts no tag is text. */
private fun forEachTag(
    text: String,
    from: Int,
    action: (tag: String, value: String) -> Unit,
) {
    var tag: String? = null
    var valueFrom = from
    var at = text.indexOf('<', from)
    while (at >= 0) {
        val end = tagEnd(text, at)
        if (end != null) {
            tag?.let { action(it, unescape(text.substring(valueFrom, at)).trim()) }
            tag = text.substring(at + 1, end).uppercase()
            valueFrom = end + 1
        }
        at = text.indexOf('<', (end ?: at) + 1)
    }
    tag?.let { action(it, unescape(text.substring(valueFrom)).trim()) }
}

private fun tagEnd(
    text: String,
    at: Int,
): Int? {
    var i = at + 1
    if (i < text.length && text[i] == '/') i++
    val name = i
    while (i < text.length && i - name <= MAX_TAG &&
        (text[i] in 'A'..'Z' || text[i] in 'a'..'z' || text[i] in '0'..'9' || text[i] in "._")
    ) {
        i++
    }
    return i.takeIf { it > name && it < text.length && text[it] == '>' }
}

private fun unescape(text: String): String =
    if ('&' !in text) {
        text
    } else {
        text
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
    }

/** "-1234.56", as the format says, and also "-1.234,56". `null` if it is not clear what it is. */
internal fun centsOf(text: String): Long? {
    val match = Regex("([+-]?)([0-9.,]*?)(?:[.,]([0-9]{1,2}))?").matchEntire(text.trim()) ?: return null
    val (sign, whole, decimals) = match.destructured
    val groups = whole.split('.', ',')
    // "1.234" alone could be one real or a thousand.
    val clear = groups.size == 1 || (decimals.isNotEmpty() && groups.first().length in 1..3 && groups.drop(1).all { it.length == 3 })
    if (!clear || (whole.isEmpty() && decimals.isEmpty())) return null
    val cents = (groups.joinToString("") + decimals.padEnd(2, '0')).toLongOrNull()?.takeIf { it <= MAX_CENTS } ?: return null
    return if (sign == "-") -cents else cents
}
