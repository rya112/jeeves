package io.github.rya112.jeeves

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.rya112.jeeves.core.PreviewLine
import io.github.rya112.jeeves.core.Statement
import io.github.rya112.jeeves.core.StatementError
import io.github.rya112.jeeves.core.StatementProblem
import io.github.rya112.jeeves.core.readStatement
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Reads a bank statement or a card bill and keeps what the person chose in it, until it is imported or given up. */
class ImportModel(
    private val files: ContentResolver,
    private val scope: CoroutineScope,
) {
    var reading by mutableStateOf(false)
        private set

    /** Read and waiting for the person to confirm. Only in memory. */
    var statement by mutableStateOf<Statement?>(null)
        private set

    var problem by mutableStateOf<StatementProblem?>(null)
        private set

    /** What the person ticked or unticked, by the id of the movement. */
    private var changed by mutableStateOf(emptyMap<String, Boolean>())

    /** `null` if the person gave up. */
    fun choose(place: Uri?) {
        if (place == null) return
        cancel()
        reading = true
        scope.launch {
            try {
                statement =
                    withContext(Dispatchers.IO) {
                        val input = files.openInputStream(place) ?: throw IOException("no input")
                        input.use(::readStatement)
                    }
            } catch (e: StatementError) {
                problem = e.problem
            } catch (_: IOException) {
                problem = StatementProblem.NOT_READ
            } catch (_: SecurityException) {
                // The app that keeps the file took the access back.
                problem = StatementProblem.NOT_READ
            } finally {
                reading = false
            }
        }
    }

    fun isChosen(line: PreviewLine): Boolean = changed[line.line.id] ?: line.chosen

    fun change(
        line: PreviewLine,
        chosen: Boolean,
    ) {
        changed = changed + (line.line.id to chosen)
    }

    fun cancel() {
        statement = null
        problem = null
        changed = emptyMap()
    }
}
