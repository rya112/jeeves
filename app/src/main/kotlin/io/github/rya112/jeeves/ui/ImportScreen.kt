package io.github.rya112.jeeves.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.core.EntryKind
import io.github.rya112.jeeves.core.EntryType
import io.github.rya112.jeeves.core.LineStatus
import io.github.rya112.jeeves.core.PreviewLine
import io.github.rya112.jeeves.core.Statement
import io.github.rya112.jeeves.core.categoryLabel
import io.github.rya112.jeeves.core.dateLabel
import io.github.rya112.jeeves.core.fullDate
import io.github.rya112.jeeves.core.paymentOf
import io.github.rya112.jeeves.core.previewOf
import java.time.LocalDate

/** Rows shown at a time: a long statement would take too long to draw at once. */
private const val PAGE = 50

/** Opens Android's file picker; it outlives the Import screen, which may be locked when it answers. */
@Composable
fun rememberStatementPicker(model: AppModel): () -> Unit {
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), model.imports::choose)
    return {
        model.lock.pickerOpened()
        // Few apps know what kind of file an OFX or a CSV is.
        choose.launch(arrayOf("*/*"))
    }
}

/** Brings the movements of a bank statement, after showing them. */
@Composable
fun ImportScreen(
    model: AppModel,
    choose: () -> Unit,
    close: () -> Unit,
) {
    val imports = model.imports
    var failed by rememberSaveable { mutableStateOf(false) }
    var done by rememberSaveable { mutableStateOf<String?>(null) }
    LinkText("← Finanças", color = MaterialTheme.colorScheme.onSurfaceVariant) {
        imports.cancel()
        close()
    }
    Title("Importar")
    done?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong) }
    imports.problem?.let { Problem(it.message) }
    if (failed) model.financeProblem?.let { Problem(it.message) }

    val statement = imports.statement
    if (imports.reading) {
        Text("Lendo o arquivo…", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    } else if (statement == null) {
        Card {
            Text(
                "Escolha o extrato da conta em OFX ou a fatura do cartão C6 em CSV. Nada é gravado antes de você conferir.",
            )
            Hint("O Jeeves não pede a senha do banco, não envia o arquivo e não guarda o número da conta nem os dados do cartão.")
            PrimaryButton("Escolher arquivo") {
                done = null
                choose()
            }
        }
        LastImport(model) { undone ->
            failed = !undone
            if (undone) done = "Importação desfeita."
        }
    } else {
        Preview(model, statement) { chosen, saved ->
            failed = !saved
            if (saved) {
                imports.cancel()
                done = if (chosen == 0) "Nada foi importado." else "${lines(chosen)} no app."
            }
        }
    }
}

@Composable
private fun LastImport(
    model: AppModel,
    onUndo: (Boolean) -> Unit,
) {
    val last = model.finances.imports.lastOrNull() ?: return
    Card {
        SectionTitle("Última importação")
        Text("${lines(last.added.size)}, ${dateLabel(last.day, model.now.toLocalDate())}.")
        DeleteButton(
            "Desfazer esta importação?",
            "Os lançamentos que ela trouxe serão apagados, também os que você mudou depois. O resto fica como está.",
            "Desfazer importação",
            label = "Desfazer",
        ) { onUndo(model.undoImport()) }
    }
}

@Composable
private fun Preview(
    model: AppModel,
    statement: Statement,
    onDone: (chosen: Int, saved: Boolean) -> Unit,
) {
    val imports = model.imports
    val preview = remember(statement, model.finances) { previewOf(statement, model.finances) }
    val rows = preview.filter { it.status != LineStatus.STORED }
    val stored = preview.size - rows.size
    val chosen = rows.filter(imports::isChosen)
    val hidden = model.settings.finances.hideAmounts
    var shown by rememberSaveable(statement) { mutableStateOf(PAGE) }

    if (stored > 0) Text(if (stored == 1) "1 movimento já está no app." else "$stored movimentos já estão no app.")
    if (statement.unreadable >
        0
    ) {
        Problem("Movimentos que não puderam ser lidos: ${statement.unreadable}. Confira no banco e lance à mão.")
    }
    if (rows.isEmpty()) {
        Text("Nada novo neste arquivo.", style = Type.strong)
        SecondaryButton("Fechar", Modifier.fillMaxWidth()) { onDone(0, true) }
        return
    }
    remember(statement, model.finances) { paymentOf(statement, model.finances) }?.let {
        val entry = "“${it.description ?: it.categoryLabel}”, de ${fullDate(it.day)},"
        Problem("$entry já está no app e pode ser o pagamento desta fatura. Se for, apague-o para não contar duas vezes.")
    }
    Card {
        Total("Gastos marcados", chosen.sum(EntryType.EXPENSE) - chosen.sum(EntryType.REFUND), hidden)
        Total("Receitas marcadas", chosen.sum(EntryType.INCOME), hidden)
        PrimaryButton(if (chosen.isEmpty()) "Não importar nenhum" else "Importar ${lines(chosen.size)}") {
            onDone(chosen.size, model.importLines(preview, chosen.map { it.line.id }.toSet()))
        }
        SecondaryButton("Cancelar", Modifier.fillMaxWidth(), onClick = imports::cancel)
    }
    Section("Confira") {
        Hint(
            "Desmarque o que não é gasto nem receita, como uma transferência entre contas suas. A categoria repete a que você usou " +
                "antes para a mesma descrição, e dá para mudar depois, em cada lançamento.",
        )
        val today = model.now.toLocalDate()
        for (row in rows.take(shown)) LineRow(row, imports.isChosen(row), today, hidden) { imports.change(row, it) }
        if (rows.size > shown) LinkText("Mostrar mais (faltam ${rows.size - shown})", Modifier.fillMaxWidth()) { shown += PAGE }
    }
}

@Composable
private fun LineRow(
    row: PreviewLine,
    chosen: Boolean,
    today: LocalDate,
    hidden: Boolean,
    change: (Boolean) -> Unit,
) = ListRow(Modifier.toggleable(chosen, role = Role.Checkbox, onValueChange = change)) {
    Checkbox(chosen, onCheckedChange = null)
    Column(Modifier.weight(1f)) {
        Text(row.line.description.ifEmpty { "Sem descrição" })
        Hint("${row.categoryLabel}, ${dateLabel(row.line.day, today)}")
        row.note?.let { Text(it, style = Type.small) }
    }
    Amount(row.line.cents, hidden, received = row.line.kind == EntryKind.INCOME)
}

private fun List<PreviewLine>.sum(type: EntryType): Long = filter { it.type == type }.sumOf { it.line.cents }

private fun lines(count: Int): String = if (count == 1) "1 lançamento" else "$count lançamentos"
