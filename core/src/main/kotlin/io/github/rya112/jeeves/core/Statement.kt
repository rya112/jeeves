package io.github.rya112.jeeves.core

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.security.MessageDigest
import java.text.Normalizer
import java.time.LocalDate

// What a file from the bank becomes, whatever its format. The file can be anything the person chose,
// so nothing in it is trusted.

private const val MAX_STATEMENT_BYTES = 5_000_000
internal const val MAX_MOVEMENTS = 5_000
internal const val MAX_DESCRIPTION = 60

/** How the id of every movement starts, by the format it came from. */
internal const val OFX_ID = "ofx-"
internal const val CARD_BILL_ID = "csv-"

enum class StatementProblem(
    val message: String,
) {
    NOT_READ("Não foi possível ler o arquivo. Tente de novo ou escolha outro."),
    NOT_KNOWN("Este arquivo não é um extrato em OFX nem a fatura do C6 em CSV. Confira o formato escolhido ao exportar."),
    TOO_BIG("O arquivo é grande demais. Exporte um período menor."),
    EMPTY("Não há movimentos neste arquivo."),
    OTHER_CURRENCY("Este extrato não está em reais."),
}

class StatementError(
    val problem: StatementProblem,
) : Exception(problem.message)

/** One movement of an account or a card. */
data class StatementLine(
    /** The same each time this movement is read, also from another file; the id of its entry. */
    val id: String,
    val day: LocalDate,
    val cents: Long,
    val kind: EntryKind,
    val description: String,
    /** From a card, and not from an account. */
    val card: Boolean = false,
    /** The id of the category the bank gives it, if it is surely one of ours. */
    val category: String? = null,
    /** What the bank says that matters when deciding. */
    val note: String? = null,
)

data class Statement(
    val lines: List<StatementLine>,
    /** Movements whose date or amount could not be understood. */
    val unreadable: Int,
)

/** Reads the file the person chose, which can be anything of any size. Throws [StatementError]. */
fun readStatement(input: InputStream): Statement =
    parseStatement(readUpTo(input, MAX_STATEMENT_BYTES) ?: throw StatementError(StatementProblem.TOO_BIG))

internal fun parseStatement(file: ByteArray): Statement {
    val text = decode(file)
    val ofx = ofxStart(text)
    if (ofx >= 0) return parseOfx(text, ofx)
    return parseCardBill(text) ?: throw StatementError(StatementProblem.NOT_KNOWN)
}

/** To compare texts: in capitals, without accents or repeated spaces. */
internal fun comparable(text: String): String =
    Normalizer
        .normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .uppercase()
        .replace(Regex("\\s+"), " ")
        .trim()

/** UTF-8 or, if it is not that, Windows-1252: what the header says is often wrong. */
private fun decode(file: ByteArray): String =
    try {
        Charsets.UTF_8
            .newDecoder()
            .decode(ByteBuffer.wrap(file))
            .toString()
    } catch (_: CharacterCodingException) {
        String(file, Charset.forName("windows-1252"))
    }

internal fun sha256(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).joinToString("") { "%02x".format(it) }
