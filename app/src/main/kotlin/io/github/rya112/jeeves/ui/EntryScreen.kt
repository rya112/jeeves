package io.github.rya112.jeeves.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.core.Entry
import io.github.rya112.jeeves.core.EntryType
import io.github.rya112.jeeves.core.categoriesOf
import io.github.rya112.jeeves.core.categoryLabel
import io.github.rya112.jeeves.core.entrySentence
import io.github.rya112.jeeves.core.settlesRecurring
import io.github.rya112.jeeves.core.type
import java.time.LocalDate

private const val MAX_DESCRIPTION = 60

/**
 * Adds an entry, or changes the stored one with this id, as a sentence that is filled in. `close` gets
 * the day whose month to show.
 */
@Composable
fun EntryScreen(
    model: AppModel,
    id: String,
    close: (LocalDate?) -> Unit,
) {
    val today = model.now.toLocalDate()
    val stored = remember(id) { model.finances.entries.find { it.id == id } }
    var type by rememberSaveable { mutableStateOf(stored?.type ?: EntryType.EXPENSE) }
    var cents by rememberSaveable { mutableStateOf(stored?.cents ?: 0L) }
    var category by rememberSaveable { mutableStateOf(stored?.category) }
    var day by rememberSaveable { mutableStateOf(stored?.day ?: today) }
    var description by rememberSaveable { mutableStateOf(stored?.description) }
    var failed by rememberSaveable { mutableStateOf(false) }

    val categories = categoriesOf(type.categories)
    // One this version does not know shows as "other", and is only changed if the person chooses.
    val chosen = category
    val label = chosen?.let { id -> categories.find { it.id == id }?.label ?: stored?.categoryLabel }
    val save: () -> Unit = {
        if (chosen != null) {
            failed = !model.saveEntry(Entry(id, day, cents, type.kind, chosen, description?.trim()?.ifEmpty { null }))
            if (!failed) close(day)
        }
    }
    val saveLabel =
        when {
            cents == 0L -> "Digite o valor"
            chosen == null -> "Escolha a categoria"
            else -> "Salvar"
        }
    val context = LocalContext.current
    KeypadForm(
        title = if (stored == null) "Novo lançamento" else "Editar lançamento",
        close = { close(null) },
        sentence = entrySentence(type, cents, label, day, today),
        cents = cents,
        changeCents = { cents = it },
        problem = if (failed) model.financeProblem?.message else null,
        saveLabel = saveLabel,
        canSave = cents > 0 && chosen != null,
        save = save,
    ) {
        if (stored?.settlesRecurring != true) {
            Choices(EntryType.entries, type, { it.label }) {
                if (it.categories != type.categories) category = null
                type = it
            }
        }
        Section("Categoria") {
            Choices(categories, categories.find { it.id == category }, { it.label }) { category = it.id }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("Mudar a data") { pickDay(context, day) { day = it } }
            if (description == null) SecondaryButton("+ Descrição") { description = "" }
            if (stored != null) {
                DeleteButton("Apagar este lançamento?", "Não dá para desfazer.", "Apagar lançamento", wide = false) {
                    failed = !model.deleteEntry(id)
                    if (!failed) close(null)
                }
            }
        }
        description?.let { text ->
            // Asked for just now: ready to type.
            val requester = remember { FocusRequester() }
            OutlinedTextField(
                value = text,
                onValueChange = { description = it.take(MAX_DESCRIPTION) },
                modifier = Modifier.fillMaxWidth().focusRequester(requester),
                label = { Text("Descrição (opcional)") },
                singleLine = true,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
            )
            if (stored?.description == null) LaunchedEffect(Unit) { if (text.isEmpty()) requester.requestFocus() }
        }
    }
}
