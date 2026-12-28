package io.github.rya112.jeeves.core

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

// The backup of the money records: one file, encrypted with a password only the person knows, that
// can be kept anywhere.
//
//   "JEEVESBK" | format (1 byte) | iterations (4 bytes) | salt (16) | nonce (12) | AES-256-GCM
//
// The key comes from the password with PBKDF2-HMAC-SHA256. Everything before the encrypted part is
// authenticated with it, so no byte of the file can change without being noticed.

private val MAGIC = "JEEVESBK".encodeToByteArray()
private const val BACKUP_FORMAT: Byte = 1
private const val SALT_SIZE = 16
private const val NONCE_SIZE = 12
private const val TAG_BITS = 128
private const val KEY_BITS = 256
private val HEADER_SIZE = MAGIC.size + 1 + Int.SIZE_BYTES + SALT_SIZE + NONCE_SIZE

/** What OWASP recommends for PBKDF2-HMAC-SHA256: slow for who guesses, some seconds on a phone. */
private const val ITERATIONS = 600_000

/** A file asking for more is not ours, and would keep the phone busy. */
private const val MAX_ITERATIONS = 10_000_000

/** Hundreds of thousands of entries. */
private const val MAX_BACKUP_BYTES = 50_000_000

/** The file may end up in other hands, where the password can be guessed without a limit of attempts. */
const val MIN_PASSWORD = 10

enum class BackupProblem(
    val message: String,
) {
    NOT_A_BACKUP("Este arquivo não é um backup do Jeeves."),
    NEWER_VERSION("Este backup é de uma versão mais nova do Jeeves. Atualize o app para usá-lo."),
    WRONG_PASSWORD("A senha não confere, ou o arquivo foi alterado. Nada mudou neste celular."),
    DAMAGED("O backup abriu, mas o conteúdo está danificado. Nada mudou neste celular."),
    NOT_READ("Não foi possível ler o arquivo. Nada mudou neste celular."),
    NOT_WRITTEN("Não foi possível salvar o backup. O arquivo pode ter ficado incompleto: não conte com ele e tente de novo."),
}

class BackupError(
    val problem: BackupProblem,
    cause: Throwable? = null,
) : Exception(problem.message, cause)

data class Backup(
    val created: LocalDate,
    val finances: Finances,
)

/** Takes some seconds, on purpose. */
fun sealBackup(
    backup: Backup,
    password: String,
    iterations: Int = ITERATIONS,
): ByteArray {
    val random = SecureRandom()
    val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
    val nonce = ByteArray(NONCE_SIZE).also(random::nextBytes)
    val header =
        ByteBuffer
            .allocate(HEADER_SIZE)
            .put(MAGIC)
            .put(BACKUP_FORMAT)
            .putInt(iterations)
            .put(salt)
            .put(nonce)
            .array()
    val content =
        buildJsonObject {
            put("created", backup.created.toString())
            put("finances", financesToJson(backup.finances))
        }
    return header + cipher(Cipher.ENCRYPT_MODE, password, header).doFinal(content.toString().encodeToByteArray())
}

/** Takes some seconds, on purpose. Throws [BackupError]. */
fun openBackup(
    file: ByteArray,
    password: String,
): Backup {
    checkBackup(file)
    val header = file.copyOf(HEADER_SIZE)
    val content =
        try {
            cipher(Cipher.DECRYPT_MODE, password, header).doFinal(file, HEADER_SIZE, file.size - HEADER_SIZE)
        } catch (e: GeneralSecurityException) {
            throw BackupError(BackupProblem.WRONG_PASSWORD, e)
        }
    val stored = parseStoredObject(content.decodeToString())
    val created = stored?.date("created") ?: throw BackupError(BackupProblem.DAMAGED)
    return when (val finances = parseFinances(stored["finances"].asObject())) {
        is StoredFinances.Loaded -> Backup(created, finances.finances)
        StoredFinances.Refused(FinanceProblem.NEWER_VERSION) -> throw BackupError(BackupProblem.NEWER_VERSION)
        else -> throw BackupError(BackupProblem.DAMAGED)
    }
}

/** Tells a file that is not a backup before asking for the password. Throws [BackupError]. */
fun checkBackup(file: ByteArray) {
    val header = ByteBuffer.wrap(file)
    if (file.size < HEADER_SIZE + TAG_BITS / 8 || !file.copyOf(MAGIC.size).contentEquals(MAGIC)) {
        throw BackupError(BackupProblem.NOT_A_BACKUP)
    }
    if (header.get(MAGIC.size) > BACKUP_FORMAT) throw BackupError(BackupProblem.NEWER_VERSION)
    if (header.get(MAGIC.size) != BACKUP_FORMAT || header.getInt(MAGIC.size + 1) !in 1..MAX_ITERATIONS) {
        throw BackupError(BackupProblem.NOT_A_BACKUP)
    }
}

private fun cipher(
    mode: Int,
    password: String,
    header: ByteArray,
): Cipher {
    val iterations = ByteBuffer.wrap(header).getInt(MAGIC.size + 1)
    val saltStart = HEADER_SIZE - NONCE_SIZE - SALT_SIZE
    val salt = header.copyOfRange(saltStart, saltStart + SALT_SIZE)
    // The same accent can be typed as one or two characters, depending on the keyboard.
    val typed = Normalizer.normalize(password, Normalizer.Form.NFC).toCharArray()
    val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(typed, salt, iterations, KEY_BITS))
    return Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(key.encoded, "AES"), GCMParameterSpec(TAG_BITS, header, HEADER_SIZE - NONCE_SIZE, NONCE_SIZE))
        updateAAD(header)
    }
}

/** Reads the file the person chose, which can be anything of any size. Throws [BackupError]. */
fun readBackup(input: InputStream): ByteArray {
    val file = readUpTo(input, MAX_BACKUP_BYTES) ?: throw BackupError(BackupProblem.NOT_A_BACKUP)
    return file.also(::checkBackup)
}

/** `null` if there is more than that. */
internal fun readUpTo(
    input: InputStream,
    maxBytes: Int,
): ByteArray? {
    val file = ByteArrayOutputStream()
    val part = ByteArray(64 * 1024)
    while (true) {
        val size = input.read(part)
        if (size < 0) break
        file.write(part, 0, size)
        if (file.size() > maxBytes) return null
    }
    return file.toByteArray()
}

/** "Backup de 28/12/2026, com 34 lançamentos, de 01/11/2026 a 28/12/2026." */
fun Backup.summary(): String {
    val entries = finances.entries
    val count = if (entries.size == 1) "1 lançamento" else "${entries.size} lançamentos"
    val period = if (entries.isEmpty()) "" else ", de ${fullDate(entries.minOf { it.day })} a ${fullDate(entries.maxOf { it.day })}"
    val plan =
        when {
            finances.recurring.isEmpty() && finances.limits.isEmpty() -> ""
            finances.limits.isEmpty() -> " Inclui a renda e as contas fixas."
            finances.recurring.isEmpty() -> " Inclui os limites."
            else -> " Inclui a renda, as contas fixas e os limites."
        }
    return "Backup de ${fullDate(created)}, com $count$period.$plan"
}

/** What the app remembers about the backups; the files themselves are the person's. */
data class BackupRecord(
    val last: LocalDate? = null,
    /** The day of the first change that is in no backup. */
    val changedSince: LocalDate? = null,
) {
    fun changed(today: LocalDate): BackupRecord = copy(changedSince = changedSince ?: today)
}

data class BackupStatus(
    val text: String,
    /** Time to make one. */
    val overdue: Boolean,
)

private const val DAYS_WITHOUT_BACKUP = 7L

fun backupStatus(
    record: BackupRecord,
    hasRecords: Boolean,
    today: LocalDate,
): BackupStatus {
    val last = record.last
    val changed = record.changedSince
    // Entries from before the app kept this record: there is no telling since when.
    val since = changed ?: if (last == null) LocalDate.MIN else today
    val nothingToKeep = last == null && !hasRecords
    val overdue = !nothingToKeep && ChronoUnit.DAYS.between(since, today) >= DAYS_WITHOUT_BACKUP
    val text =
        when {
            last == null -> if (hasRecords) "Ainda não há backup." else "Nada para guardar ainda."
            changed == null -> "Último backup: ${fullDate(last)}. Está em dia."
            else -> "Último backup: ${fullDate(last)}. Há mudanças depois dele."
        }
    return BackupStatus(text, overdue)
}
