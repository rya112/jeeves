package io.github.rya112.jeeves.core

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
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
import java.time.YearMonth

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

/** Everything the person keeps about money. */
data class Finances(
    val entries: List<Entry> = emptyList(),
    val recurring: List<Recurring> = emptyList(),
    val limits: List<Limit> = emptyList(),
    /** The statements imported, the last one at the end. */
    val imports: List<StatementImport> = emptyList(),
) {
    val isEmpty: Boolean
        get() = entries.isEmpty() && recurring.isEmpty() && limits.isEmpty() && imports.isEmpty()

    /** Adds the entry, or replaces the one with the same id. */
    fun with(entry: Entry): Finances = copy(entries = entries.with(entry) { it.id })

    fun withoutEntry(id: String): Finances = copy(entries = entries.filter { it.id != id })

    fun with(item: Recurring): Finances = copy(recurring = recurring.with(item) { it.id })

    /** The entries of the months already settled stay. */
    fun withoutRecurring(id: String): Finances = copy(recurring = recurring.filter { it.id != id })
}

private fun <T> List<T>.with(
    item: T,
    id: (T) -> String,
): List<T> = if (any { id(it) == id(item) }) map { if (id(it) == id(item)) item else it } else this + item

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
        val finances: Finances,
    ) : StoredFinances

    /** There is a file, and it must stay as it is. */
    data class Refused(
        val problem: FinanceProblem,
    ) : StoredFinances
}

/**
 * Any change to the format, even a new field, needs a new version: older apps then refuse the file.
 * 1: the entries. 2: also the recurring items. 3: also the limits. 4: also the imports.
 */
private const val FORMAT_VERSION = 4L

internal fun financesToJson(
    finances: Finances,
    version: Long = FORMAT_VERSION,
): JsonObject =
    buildJsonObject {
        put("version", version)
        putJsonArray("entries") {
            for (e in finances.entries) {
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
        if (version < 2) return@buildJsonObject
        putJsonArray("recurring") {
            for (r in finances.recurring) {
                addJsonObject {
                    put("id", r.id)
                    put("name", r.name)
                    put("cents", r.cents)
                    put("day", r.day)
                    put("kind", r.kind.name)
                    put("category", r.category)
                    put("from", r.from.toString())
                }
            }
        }
        if (version < 3) return@buildJsonObject
        putJsonArray("limits") {
            for (l in finances.limits) {
                addJsonObject {
                    put("category", l.category)
                    put("cents", l.cents)
                    put("from", l.from.toString())
                }
            }
        }
        if (version < 4) return@buildJsonObject
        putJsonArray("imports") {
            for (i in finances.imports) {
                addJsonObject {
                    put("day", i.day.toString())
                    putJsonArray("added") { i.added.forEach(::add) }
                    putJsonArray("skipped") { i.skipped.forEach(::add) }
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
    val finances =
        Finances(
            entries = stored.objects("entries").map { parseEntry(it) ?: return unreadable },
            recurring = stored.objects("recurring").map { parseRecurring(it) ?: return unreadable },
            limits = stored.objects("limits").map { parseLimit(it) ?: return unreadable },
            imports =
                stored.objects("imports").map {
                    StatementImport(it.date("day") ?: return unreadable, it.texts("added"), it.texts("skipped"))
                },
        )
    // Writing it again must give the same content: otherwise something in the file was not understood.
    val complete =
        version >= 1 &&
            financesToJson(finances, version) == stored &&
            finances.entries.distinctBy { it.id }.size == finances.entries.size &&
            finances.recurring.distinctBy { it.id }.size == finances.recurring.size &&
            finances.limits.distinctBy { it.category to it.from }.size == finances.limits.size
    return if (complete) StoredFinances.Loaded(finances) else unreadable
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

private fun parseRecurring(r: JsonObject): Recurring? =
    try {
        Recurring(
            id = r.text("id") ?: return null,
            name = r.text("name") ?: return null,
            cents = r.number("cents") ?: return null,
            day = r.number("day")?.takeIf { it in 1..31 }?.toInt() ?: return null,
            kind = EntryKind.entries.find { it.name == r.text("kind") } ?: return null,
            category = r.text("category") ?: return null,
            from = parseOrNull(r.text("from"), YearMonth::parse) ?: return null,
        )
    } catch (_: IllegalArgumentException) {
        null
    }

private fun parseLimit(l: JsonObject): Limit? =
    try {
        Limit(
            category = l.text("category") ?: return null,
            cents = l.number("cents"),
            from = parseOrNull(l.text("from"), YearMonth::parse) ?: return null,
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
    fun update(change: (Finances) -> Finances): Finances {
        val current =
            when (val stored = load()) {
                StoredFinances.Missing -> Finances()
                is StoredFinances.Loaded -> stored.finances
                is StoredFinances.Refused -> throw FinanceError(stored.problem)
            }
        return change(current).also(::replace)
    }

    /**
     * Puts these records in the place of whatever is there, even a file that could not be read: only
     * for when the person asks for that. Throws [FinanceError], leaving the file as it was.
     */
    fun replace(finances: Finances) {
        try {
            write(financesToJson(finances).toString())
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
