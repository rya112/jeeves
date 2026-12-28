package io.github.rya112.jeeves.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.core.Entry
import io.github.rya112.jeeves.core.EntryKind
import io.github.rya112.jeeves.core.categoriesOf
import io.github.rya112.jeeves.core.centsFromTyping
import io.github.rya112.jeeves.core.dateLabel
import io.github.rya112.jeeves.core.formatCents
import java.time.LocalDate

private const val MAX_DESCRIPTION = 60

/** Adds an entry, or changes the stored one with this id. `close` gets the day whose month to show. */
@Composable
fun EntryScreen(
    model: AppModel,
    id: String,
    close: (LocalDate?) -> Unit,
) {
    val today = model.now.toLocalDate()
    val stored = remember(id) { model.entries.find { it.id == id } }
    var kind by rememberSaveable { mutableStateOf(stored?.kind ?: EntryKind.EXPENSE) }
    var cents by rememberSaveable { mutableStateOf(stored?.cents ?: 0L) }
    var category by rememberSaveable { mutableStateOf(stored?.category) }
    var day by rememberSaveable { mutableStateOf(stored?.day ?: today) }
    var description by rememberSaveable { mutableStateOf(stored?.description.orEmpty()) }
    var failed by rememberSaveable { mutableStateOf(false) }

    LinkText("← Finanças", color = MaterialTheme.colorScheme.onSurfaceVariant) { close(null) }
    Title(if (stored == null) "Novo lançamento" else "Editar lançamento")
    Choices(EntryKind.entries, kind, { if (it == EntryKind.EXPENSE) "Gasto" else "Receita" }) {
        if (it != kind) category = null
        kind = it
    }
    AmountField(cents, focus = stored == null) { cents = it }
    Section("Categoria") {
        val categories = categoriesOf(kind)
        Choices(categories, categories.find { it.id == category }, { it.label }) { category = it.id }
    }
    val context = LocalContext.current
    Section("Data") {
        SecondaryButton(dateLabel(day, today).replaceFirstChar(Char::uppercase), Modifier.fillMaxWidth()) {
            pickDay(context, day) { day = it }
        }
    }
    OutlinedTextField(
        value = description,
        onValueChange = { description = it.take(MAX_DESCRIPTION) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Descrição (opcional)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
    )

    val chosen = category
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryButton("Salvar", enabled = cents > 0 && chosen != null) {
            if (chosen != null) {
                val entry = Entry(id, day, cents, kind, chosen, description.trim().ifEmpty { null })
                failed = !model.saveEntry(entry)
                if (!failed) close(day)
            }
        }
        if (cents == 0L || chosen == null) Hint("Para salvar, informe o valor e a categoria.")
        if (stored != null) {
            DeleteButton {
                failed = !model.deleteEntry(id)
                if (!failed) close(null)
            }
        }
    }
    if (failed) model.financeProblem?.let { Problem(it.message) }
}

/** Fills from the cents, so there is no comma to type; the cursor stays at the end. */
@Composable
private fun AmountField(
    cents: Long,
    focus: Boolean,
    onChange: (Long) -> Unit,
) {
    val requester = remember { FocusRequester() }
    val text = formatCents(cents)
    OutlinedTextField(
        value = TextFieldValue(text, TextRange(text.length)),
        onValueChange = { typed -> centsFromTyping(typed.text)?.let(onChange) },
        modifier = Modifier.fillMaxWidth().focusRequester(requester),
        textStyle = Type.focus,
        label = { Text("Valor") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
    )
    if (focus) LaunchedEffect(Unit) { requester.requestFocus() }
}

/** One option out of a few, all in sight. */
@Composable
private fun <T> Choices(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) = FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    for (option in options) {
        FilterChip(
            selected = option == selected,
            onClick = { onSelect(option) },
            label = { Text(label(option), style = Type.hint) },
            modifier = Modifier.semantics { role = Role.RadioButton },
        )
    }
}

@Composable
private fun DeleteButton(delete: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    SecondaryButton("Apagar", Modifier.fillMaxWidth()) { asking = true }
    if (!asking) return
    AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Apagar este lançamento?", style = Type.section) },
        text = { Text("Não dá para desfazer.") },
        confirmButton = {
            TextButton(
                onClick = {
                    asking = false
                    delete()
                },
            ) { Text("Apagar lançamento", color = MaterialTheme.colorScheme.error, style = Type.strong) }
        },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancelar", style = Type.strong) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        textContentColor = MaterialTheme.colorScheme.onSurface,
    )
}
