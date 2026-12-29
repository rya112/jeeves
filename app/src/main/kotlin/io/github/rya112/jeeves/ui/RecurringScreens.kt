package io.github.rya112.jeeves.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.core.Category
import io.github.rya112.jeeves.core.EntryKind
import io.github.rya112.jeeves.core.Recurring
import io.github.rya112.jeeves.core.categoriesOf
import io.github.rya112.jeeves.core.limitOf
import io.github.rya112.jeeves.core.limitSentence
import io.github.rya112.jeeves.core.monthLabel
import io.github.rya112.jeeves.core.recurringSentence
import java.time.YearMonth

const val PLAN_TITLE = "Renda, contas fixas e limites"
private const val MAX_NAME = 40
private const val DAYS_IN_ROW = 5

/** The income, the bills that come back every month and the limits. All of it is optional. */
@Composable
fun RecurringScreen(
    model: AppModel,
    add: (EntryKind) -> Unit,
    edit: (Recurring) -> Unit,
    editLimit: (Category) -> Unit,
    close: () -> Unit,
) {
    LinkText("← Finanças", color = MaterialTheme.colorScheme.onSurfaceVariant, onClick = close)
    Title(PLAN_TITLE)
    Text("Tudo é opcional. Com a renda, o Jeeves mostra quanto resta no mês. Com as contas, ele já desconta o que falta pagar.")
    val hidden = model.settings.finances.hideAmounts
    for (kind in listOf(EntryKind.INCOME, EntryKind.EXPENSE)) {
        val income = kind == EntryKind.INCOME
        Section(if (income) "Renda" else "Contas fixas") {
            for (item in model.finances.recurring
                .filter { it.kind == kind }
                .sortedBy { it.day }) {
                ListRow(Modifier.clickable(onClickLabel = "Editar", role = Role.Button) { edit(item) }) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name)
                        Hint("Todo dia ${item.day}")
                    }
                    Amount(item.cents, hidden)
                }
            }
            SecondaryButton(if (income) "+ Nova renda" else "+ Nova conta fixa", Modifier.fillMaxWidth()) { add(kind) }
        }
    }
    Section("Limites por mês") {
        Hint("O Jeeves avisa na aba quando o gasto da categoria chega perto do limite ou passa dele.")
        for (category in categoriesOf(EntryKind.EXPENSE)) {
            val limit = model.finances.limitOf(category.id, YearMonth.from(model.now))
            ListRow(Modifier.clickable(onClickLabel = "Mudar limite", role = Role.Button) { editLimit(category) }) {
                Text(category.label, Modifier.weight(1f))
                if (limit == null) Hint("Sem limite") else Amount(limit, hidden)
            }
        }
    }
}

/** The most to spend a month in one category. */
@Composable
fun LimitScreen(
    model: AppModel,
    id: String,
    close: () -> Unit,
) {
    val category = Category.entries.find { it.id == id } ?: return
    val stored = remember(id) { model.finances.limitOf(id, YearMonth.from(model.now)) }
    var cents by rememberSaveable { mutableStateOf(stored ?: 0L) }
    var failed by rememberSaveable { mutableStateOf(false) }
    val save = { limit: Long? ->
        failed = !model.saveLimit(id, limit)
        if (!failed) close()
    }
    KeypadForm(
        title = "Limite: ${category.label}",
        close = close,
        sentence = limitSentence(cents, category.label),
        cents = cents,
        changeCents = { cents = it },
        problem = if (failed) model.financeProblem?.message else null,
        saveLabel = if (cents == 0L) "Digite o valor" else "Salvar",
        canSave = cents > 0,
        save = { save(cents) },
    ) {
        Hint("Vale deste mês em diante, até você mudar. Os meses anteriores ficam como estavam.")
        if (stored != null) SecondaryButton("Tirar o limite") { save(null) }
    }
}

/** Adds a bill or income, or changes the stored one with this id. */
@Composable
fun RecurringItemScreen(
    model: AppModel,
    id: String,
    newKind: EntryKind,
    close: () -> Unit,
) {
    val thisMonth = YearMonth.from(model.now)
    val stored = remember(id) { model.finances.recurring.find { it.id == id } }
    val kind = stored?.kind ?: newKind
    val income = kind == EntryKind.INCOME
    var name by rememberSaveable { mutableStateOf(stored?.name ?: if (income) "Salário" else "") }
    var cents by rememberSaveable { mutableStateOf(stored?.cents ?: 0L) }
    var day by rememberSaveable { mutableStateOf(stored?.day) }
    var category by rememberSaveable { mutableStateOf(stored?.category ?: if (income) Category.SALARY.id else Category.HOME.id) }
    var from by rememberSaveable { mutableStateOf(stored?.from ?: thisMonth) }
    var failed by rememberSaveable { mutableStateOf(false) }
    var choosingDay by rememberSaveable { mutableStateOf(false) }

    val chosenDay = day
    val saveLabel =
        when {
            cents == 0L -> "Digite o valor"
            name.isBlank() -> "Escreva o nome"
            chosenDay == null -> "Escolha o dia"
            else -> "Salvar"
        }
    KeypadForm(
        title = (if (stored == null) "Nova " else "Editar ") + if (income) "renda" else "conta fixa",
        close = close,
        sentence = recurringSentence(kind, cents, name, chosenDay),
        cents = cents,
        changeCents = { cents = it },
        problem = if (failed) model.financeProblem?.message else null,
        saveLabel = saveLabel,
        canSave = cents > 0 && name.isNotBlank() && chosenDay != null,
        save = {
            if (chosenDay != null) {
                failed = !model.saveRecurring(Recurring(id, name.trim(), cents, chosenDay, kind, category, from))
                if (!failed) close()
            }
        },
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(MAX_NAME) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Nome") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(if (chosenDay == null) "Escolher o dia" else "Mudar o dia") { choosingDay = true }
            if (stored != null) {
                DeleteButton(
                    if (income) "Apagar esta renda?" else "Apagar esta conta fixa?",
                    "Ela deixa de aparecer em todos os meses. O que já foi ${if (income) "recebido" else "pago"} continua nos lançamentos.",
                    if (income) "Apagar renda" else "Apagar conta",
                    wide = false,
                ) {
                    failed = !model.deleteRecurring(id)
                    if (!failed) close()
                }
            }
        }
        if (chosenDay != null && chosenDay > 28) Hint("Nos meses mais curtos, vale o último dia.")
        Section("Categoria") {
            val categories = categoriesOf(kind)
            Choices(categories, categories.find { it.id == category }, { it.label }) { category = it.id }
        }
        if (stored == null) {
            Section("Começa em") {
                Choices(listOf(thisMonth, thisMonth.plusMonths(1)), from, ::monthLabel) { from = it }
                Hint("Se você já lançou ${if (income) "a renda" else "a conta"} deste mês, comece no próximo para não contar duas vezes.")
            }
        } else {
            Hint("Os meses já ${if (income) "recebidos" else "pagos"} não mudam.")
        }
    }
    if (choosingDay) {
        DayDialog(if (income) "Dia em que entra" else "Dia do vencimento", chosenDay, close = { choosingDay = false }) { day = it }
    }
}

/** The days of any month, all in sight: one tap, and nothing to type. */
@Composable
private fun DayDialog(
    title: String,
    selected: Int?,
    close: () -> Unit,
    choose: (Int) -> Unit,
) = AlertDialog(
    onDismissRequest = close,
    title = { Text(title, style = Type.section) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
            for (days in (1..31).chunked(DAYS_IN_ROW)) {
                Row {
                    for (day in days) {
                        val chosen = day == selected
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .selectable(chosen, role = Role.RadioButton) {
                                    choose(day)
                                    close()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            val color = if (chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            Text("$day", color = color, style = Type.strong)
                        }
                    }
                    // The last row keeps the width of the others.
                    if (days.size < DAYS_IN_ROW) Spacer(Modifier.weight((DAYS_IN_ROW - days.size).toFloat()))
                }
            }
        }
    },
    confirmButton = {},
    dismissButton = { TextButton(onClick = close) { Text("Cancelar", style = Type.strong) } },
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
)
