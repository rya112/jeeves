package io.github.rya112.jeeves

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.rya112.jeeves.core.Backup
import io.github.rya112.jeeves.core.BackupError
import io.github.rya112.jeeves.core.BackupProblem
import io.github.rya112.jeeves.core.openBackup
import io.github.rya112.jeeves.core.readBackup
import io.github.rya112.jeeves.core.sealBackup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

/** Where a backup being made or restored is. */
sealed interface BackupStep {
    data object Idle : BackupStep

    /** Encrypting, decrypting, or going through the file. */
    data object Working : BackupStep

    /** Encrypted: the screen must ask where to save it. */
    class Sealed(
        val file: ByteArray,
        val created: LocalDate,
        /** Android's file picker is already open. */
        val picking: Boolean = false,
    ) : BackupStep

    /** Chosen to be restored, waiting for the password. */
    class Locked(
        val file: ByteArray,
    ) : BackupStep

    /** Decrypted, waiting for the person to confirm. */
    class Opened(
        val backup: Backup,
    ) : BackupStep
}

/**
 * Makes and restores backups. It outlives the screen, which Android may recreate while its file
 * picker is open. The password only passes through: it is not kept here nor anywhere.
 */
class BackupModel(
    private val files: ContentResolver,
    private val scope: CoroutineScope,
    private val onSaved: (created: LocalDate) -> Unit,
) {
    var step by mutableStateOf<BackupStep>(BackupStep.Idle)
        private set

    var problem by mutableStateOf<BackupProblem?>(null)
        private set

    /** A backup was just saved. */
    var saved by mutableStateOf(false)
        private set

    fun seal(
        backup: Backup,
        password: String,
    ) = work(BackupStep.Idle) { BackupStep.Sealed(sealBackup(backup, password), backup.created) }

    /** The file picker opened: it must not open again if the screen is recreated. */
    fun picking() {
        (step as? BackupStep.Sealed)?.let { step = BackupStep.Sealed(it.file, it.created, picking = true) }
    }

    /** `null` if the person gave up. */
    fun save(place: Uri?) {
        val sealed = step as? BackupStep.Sealed
        if (place == null) {
            cancel()
        } else if (sealed == null) {
            // Android closed the app while the picker was open: the file was created, and is empty.
            problem = BackupProblem.NOT_WRITTEN
        } else {
            work(BackupStep.Idle, failure = BackupProblem.NOT_WRITTEN) {
                // "wt": if the person chose an existing file, nothing of it stays at the end.
                val output = files.openOutputStream(place, "wt") ?: throw IOException("no output")
                output.use { it.write(sealed.file) }
                withContext(Dispatchers.Main) {
                    saved = true
                    onSaved(sealed.created)
                }
                BackupStep.Idle
            }
        }
    }

    /** `null` if the person gave up. */
    fun choose(place: Uri?) {
        if (place == null) return
        work(BackupStep.Idle) {
            val input = files.openInputStream(place) ?: throw IOException("no input")
            BackupStep.Locked(input.use(::readBackup))
        }
    }

    /** With the wrong password, the person can try again. */
    fun open(password: String) {
        val locked = step as? BackupStep.Locked ?: return
        work(locked) { BackupStep.Opened(openBackup(locked.file, password)) }
    }

    fun cancel() {
        step = BackupStep.Idle
        problem = null
    }

    private fun work(
        ifItFails: BackupStep,
        failure: BackupProblem = BackupProblem.NOT_READ,
        action: suspend () -> BackupStep,
    ) {
        step = BackupStep.Working
        problem = null
        saved = false
        scope.launch {
            step =
                try {
                    withContext(Dispatchers.IO) { action() }
                } catch (e: BackupError) {
                    problem = e.problem
                    ifItFails
                } catch (_: IOException) {
                    problem = failure
                    ifItFails
                } catch (_: SecurityException) {
                    // The app that keeps the file took the access back.
                    problem = failure
                    ifItFails
                }
        }
    }
}
