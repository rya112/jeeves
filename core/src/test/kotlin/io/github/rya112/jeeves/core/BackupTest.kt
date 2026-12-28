package io.github.rya112.jeeves.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.io.InputStream
import java.time.YearMonth

private const val PASSWORD = "uma frase só minha"

/** Real files use many more, to be slow. */
private const val FEW = 10

/** Made outside the app, with Python's hashlib and cryptography: password "Senha de teste ção", 1000 iterations. */
private const val MADE_ELSEWHERE =
    "4a4545564553424b01000003e8000102030405060708090a0b0c0d0e0f6465666768696a6b6c6d6e6f5496089647268157138b7d129dccb8326f3326" +
        "7d2d9291a81ee233b7043f2e231a0f271c130b67fc80759ec321e32daee863f33b9c751d26524d5316800e3e6602d38721289cb5d232959104b9643f" +
        "685f9b6c28350126713958bf0cc112f267bd78a7198c979afb9efbdcabfc710e2e8ed052ccab1ddc03869dbd9ae00c4088790c8b137ff46e2bd74759" +
        "2a53849cfae3444510461215152272a01e68b87dc63f8213f93b6a66dd83410b32c2028c9bcebba63f2b"

class BackupTest {
    private val lunch = Entry("1", day("2026-12-09"), 3_290, EntryKind.EXPENSE, "groceries", "Pão")
    private val salary = Entry("2", day("2026-11-05"), 500_000, EntryKind.INCOME, "salary")
    private val rent = Recurring("3", "Aluguel", 150_000, 5, EntryKind.EXPENSE, "home", YearMonth.of(2026, 12))
    private val backup = Backup(day("2026-12-28"), Finances(listOf(lunch, salary), listOf(rent)))

    private fun problemOf(action: () -> Unit): BackupProblem = assertThrows(BackupError::class.java, action).problem

    @Test
    fun `opens with the password, and only with it`() {
        val file = sealBackup(backup, PASSWORD, FEW)
        assertEquals(backup, openBackup(file, PASSWORD))
        for (wrong in listOf("", "uma frase só minhA", "$PASSWORD ")) {
            assertEquals(BackupProblem.WRONG_PASSWORD, problemOf { openBackup(file, wrong) })
        }
        val empty = Backup(day("2026-12-28"), Finances())
        assertEquals(empty, openBackup(sealBackup(empty, PASSWORD, FEW), PASSWORD))
    }

    @Test
    fun `an accent typed as two characters is the same password`() {
        assertEquals(backup, openBackup(sealBackup(backup, "avó e avô", FEW), "avo\u0301 e avo\u0302"))
    }

    @Test
    fun `the real strength works, and is written in the file`() {
        val file = sealBackup(backup, PASSWORD)
        assertEquals(
            600_000,
            java.nio.ByteBuffer
                .wrap(file)
                .getInt(9),
        )
        assertEquals(backup, openBackup(file, PASSWORD))
    }

    @Test
    fun `nothing readable is left in the file, and no two files are alike`() {
        val one = sealBackup(backup, PASSWORD, FEW)
        val two = sealBackup(backup, PASSWORD, FEW)
        assertFalse(one.decodeToString().contains("groceries"))
        // Salt and nonce, and everything encrypted with them.
        assertFalse(one.copyOfRange(13, 29).contentEquals(two.copyOfRange(13, 29)))
        assertFalse(one.copyOfRange(29, 41).contentEquals(two.copyOfRange(29, 41)))
        assertFalse(one.copyOfRange(41, one.size).contentEquals(two.copyOfRange(41, two.size)))
    }

    /** The files people keep: if this fails, old backups no longer open. */
    @Test
    fun `the first version of the format stays readable`() {
        val file = MADE_ELSEWHERE.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        assertEquals(Backup(day("2026-12-28"), Finances(listOf(lunch))), openBackup(file, "Senha de teste ção"))
    }

    @Test
    fun `any changed or missing byte is noticed`() {
        val file = sealBackup(Backup(day("2026-12-28"), Finances()), PASSWORD, FEW)
        for (i in file.indices) {
            // The lowest bit, so that a changed number of iterations stays quick.
            val changed = file.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            if (i in 9..10) continue
            assertThrows(BackupError::class.java, { openBackup(changed, PASSWORD) }, "byte $i")
        }
        for (size in listOf(file.size - 1, file.size - 20)) {
            assertThrows(BackupError::class.java) { openBackup(file.copyOf(size), PASSWORD) }
        }
        assertThrows(BackupError::class.java) { openBackup(file + 0, PASSWORD) }
    }

    @Test
    fun `other files are told apart before asking for the password`() {
        val file = sealBackup(backup, PASSWORD, FEW)

        fun with(vararg changes: Pair<Int, Int>) = file.copyOf().also { for ((i, value) in changes) it[i] = value.toByte() }
        for (other in listOf(ByteArray(0), "JEEVESBK".encodeToByteArray(), ByteArray(500), with(8 to 0), with(9 to 0x7F), with(12 to 0))) {
            assertEquals(BackupProblem.NOT_A_BACKUP, problemOf { checkBackup(other) })
        }
        assertEquals(BackupProblem.NEWER_VERSION, problemOf { checkBackup(with(8 to 2)) })
        assertEquals(file.toList(), readBackup(file.inputStream()).toList())
        assertEquals(BackupProblem.NOT_A_BACKUP, problemOf { readBackup(Endless()) })
    }

    /** A file that never ends must not fill the memory. */
    private class Endless : InputStream() {
        override fun read(): Int = 0

        override fun read(
            part: ByteArray,
            start: Int,
            size: Int,
        ): Int = size
    }

    @Test
    fun `sums up what is in it`() {
        assertEquals(
            "Backup de 28/12/2026, com 2 lançamentos, de 05/11/2026 a 09/12/2026. Inclui a renda e as contas fixas.",
            backup.summary(),
        )
        assertEquals(
            "Backup de 28/12/2026, com 1 lançamento, de 09/12/2026 a 09/12/2026.",
            backup.copy(finances = Finances(listOf(lunch))).summary(),
        )
        assertEquals("Backup de 28/12/2026, com 0 lançamentos.", backup.copy(finances = Finances()).summary())
    }

    @Test
    fun `reminds after a week of changes without a backup`() {
        val none = BackupRecord()
        assertEquals(BackupStatus("Nada para guardar ainda.", false), backupStatus(none, false, TODAY))
        // Entries from a version that did not keep the record.
        assertEquals(BackupStatus("Ainda não há backup.", true), backupStatus(none, true, TODAY))

        val first = none.changed(TODAY).changed(TODAY.plusDays(3))
        assertEquals(BackupRecord(null, TODAY), first)
        assertEquals(BackupStatus("Ainda não há backup.", false), backupStatus(first, true, TODAY.plusDays(6)))
        assertEquals(BackupStatus("Ainda não há backup.", true), backupStatus(first, true, TODAY.plusDays(7)))

        val done = BackupRecord(TODAY)
        assertEquals(BackupStatus("Último backup: 09/12/2026. Está em dia.", false), backupStatus(done, true, TODAY.plusYears(1)))
        val later = done.changed(TODAY.plusDays(30))
        val text = "Último backup: 09/12/2026. Há mudanças depois dele."
        assertEquals(BackupStatus(text, false), backupStatus(later, true, TODAY.plusDays(36)))
        assertEquals(BackupStatus(text, true), backupStatus(later, true, TODAY.plusDays(37)))
    }
}
