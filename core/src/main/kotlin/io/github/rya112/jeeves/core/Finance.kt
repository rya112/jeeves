package io.github.rya112.jeeves.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption
import java.time.LocalDate

// The person's own money records. Unlike the last read of Google, nothing here can be rebuilt:
// reading is strict, and a file that was not fully understood is only replaced if the person asks.

enum class EntryKind {
    EXPENSE,
    INCOME,
}

/** Keeps the sum of any realistic number of entries far from the limits of a `Long`. */
const val MAX_CENTS = 99_999_999_999L

/** Money spent or received. */
data class Entry(
    val id: String,
    val day: LocalDate,
    /** Always positive: `kind` tells the direction. */
    val cents: Long,
    val kind: EntryKind,
    val category: String,
    val description: String? = null,
) {
    init {
        require(id.isNotEmpty()) { "no id" }
        require(cents in 1..MAX_CENTS) { "amount out of range" }
    }
}

/** Adds the entry, or replaces the one with the same id. */
fun List<Entry>.with(entry: Entry): List<Entry> =
    if (any { it.id == entry.id }) map { if (it.id == entry.id) entry else it } else this + entry

fun List<Entry>.without(id: String): List<Entry> = filter { it.id != id }

enum class FinanceProblem(
    val message: String,
) {
    UNREADABLE("Não foi possível ler os seus dados de finanças. O arquivo foi mantido como está, e nada será gravado por cima dele."),
    NEWER_VERSION("Os seus dados de finanças são de uma versão mais nova do Jeeves. Atualize o app para usá-los."),
    NOT_SAVED("Não foi possível salvar. Confira o espaço livre no celular e tente de novo."),
    NOT_DELETED("Não foi possível apagar os dados de finanças. Tente de novo."),
}

class FinanceError(
    val problem: FinanceProblem,
    cause: Throwable? = null,
) : Exception(problem.message, cause)

sealed interface StoredFinances {
    /** Nothing was ever stored. */
    data object Missing : StoredFinances

    data class Loaded(
        val entries: List<Entry>,
    ) : StoredFinances

    /** There is a file, and it must stay as it is. */
    data class Refused(
        val problem: FinanceProblem,
    ) : StoredFinances
}

/** Any change to the format, even a new field, needs a new version: older apps then refuse the file. */
private const val FORMAT_VERSION = 1L

internal fun financesToJson(entries: List<Entry>): JsonObject =
    buildJsonObject {
        put("version", FORMAT_VERSION)
        putJsonArray("entries") {
            for (e in entries) {
                addJsonObject {
                    put("id", e.id)
                    put("day", e.day.toString())
                    put("cents", e.cents)
                    put("kind", e.kind.name)
                    put("category", e.category)
                    put("description", e.description)
                }
            }
        }
    }

internal fun parseFinances(text: String): StoredFinances =
    parseStoredObject(text)?.let(::parseFinances) ?: StoredFinances.Refused(FinanceProblem.UNREADABLE)

internal fun parseFinances(stored: JsonObject): StoredFinances {
    val unreadable = StoredFinances.Refused(FinanceProblem.UNREADABLE)
    val version = stored.number("version") ?: return unreadable
    if (version > FORMAT_VERSION) return StoredFinances.Refused(FinanceProblem.NEWER_VERSION)
    val entries = stored.objects("entries").map { parseEntry(it) ?: return unreadable }
    // Writing it again must give the same content: otherwise something in the file was not understood.
    val complete = financesToJson(entries) == stored && entries.distinctBy { it.id }.size == entries.size
    return if (complete) StoredFinances.Loaded(entries) else unreadable
}

private fun parseEntry(e: JsonObject): Entry? =
    try {
        Entry(
            id = e.text("id") ?: return null,
            day = e.date("day") ?: return null,
            cents = e.number("cents") ?: return null,
            kind = EntryKind.entries.find { it.name == e.text("kind") } ?: return null,
            category = e.text("category") ?: return null,
            description = e.text("description"),
        )
    } catch (_: IllegalArgumentException) {
        null
    }

/** The file with the money records. */
class FinanceStore(
    private val file: File,
) {
    private val newFile = File("${file.path}.new")

    fun load(): StoredFinances =
        try {
            parseFinances(Files.readAllBytes(file.toPath()).decodeToString(throwOnInvalidSequence = true))
        } catch (_: NoSuchFileException) {
            StoredFinances.Missing
        } catch (_: IOException) {
            StoredFinances.Refused(FinanceProblem.UNREADABLE)
        }

    /**
     * Changes what is in the file now, and returns it once it is safely stored. Throws [FinanceError],
     * leaving the file as it was.
     */
    fun update(change: (List<Entry>) -> List<Entry>): List<Entry> {
        val current =
            when (val stored = load()) {
                StoredFinances.Missing -> emptyList()
                is StoredFinances.Loaded -> stored.entries
                is StoredFinances.Refused -> throw FinanceError(stored.problem)
            }
        return change(current).also(::replace)
    }

    /**
     * Puts these entries in the place of whatever is there, even a file that could not be read: only
     * for when the person asks for that. Throws [FinanceError], leaving the file as it was.
     */
    fun replace(entries: List<Entry>) {
        try {
            write(financesToJson(entries).toString())
        } catch (e: IOException) {
            newFile.delete()
            throw FinanceError(FinanceProblem.NOT_SAVED, e)
        }
    }

    /** Deletes everything, also a file that could not be read. Throws [FinanceError]. */
    fun delete() {
        try {
            Files.deleteIfExists(newFile.toPath())
            Files.deleteIfExists(file.toPath())
        } catch (e: IOException) {
            throw FinanceError(FinanceProblem.NOT_DELETED, e)
        }
    }

    /**
     * Writes to a second file, which only takes the place of the first when complete. Android's
     * AtomicFile does the same, but only logs when the last steps fail.
     */
    private fun write(text: String) {
        FileOutputStream(newFile).use {
            it.write(text.encodeToByteArray())
            it.fd.sync()
        }
        Files.move(newFile.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }
}
