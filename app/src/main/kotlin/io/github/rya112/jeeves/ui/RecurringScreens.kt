package io.github.rya112.jeeves.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.core.Category
import io.github.rya112.jeeves.core.EntryKind
import io.github.rya112.jeeves.core.Recurring
import io.github.rya112.jeeves.core.categoriesOf
import io.github.rya112.jeeves.core.formatCents
import io.github.rya112.jeeves.core.limitOf
import io.github.rya112.jeeves.core.monthLabel
import java.time.YearMonth

const val PLAN_TITLE = "Renda, contas fixas e limites"
private const val MAX_NAME = 40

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
    LinkText("← $PLAN_TITLE", color = MaterialTheme.colorScheme.onSurfaceVariant, onClick = close)
    Title("Limite: ${category.label}")
    AmountField(cents, focus = stored == null) { cents = it }
    Hint("Vale deste mês em diante, até você mudar. Os meses anteriores ficam como estavam.")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryButton("Salvar", enabled = cents > 0) { save(cents) }
        if (stored != null) SecondaryButton("Tirar o limite", Modifier.fillMaxWidth()) { save(null) }
    }
    if (failed) model.financeProblem?.let { Problem(it.message) }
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
    var day by rememberSaveable { mutableStateOf(stored?.day?.toString().orEmpty()) }
    var category by rememberSaveable { mutableStateOf(stored?.category ?: if (income) Category.SALARY.id else Category.HOME.id) }
    var from by rememberSaveable { mutableStateOf(stored?.from ?: thisMonth) }
    var failed by rememberSaveable { mutableStateOf(false) }

    LinkText("← $PLAN_TITLE", color = MaterialTheme.colorScheme.onSurfaceVariant, onClick = close)
    Title(if (income) "Renda" else "Conta fixa")
    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(MAX_NAME) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Nome") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
    )
    AmountField(cents, focus = false) { cents = it }
    OutlinedTextField(
        value = day,
        onValueChange = { typed -> day = typed.filter { it in '0'..'9' }.take(2) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(if (income) "Dia em que entra (1 a 31)" else "Dia do vencimento (1 a 31)") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
    )
    val validDay = day.toIntOrNull()?.takeIf { it in 1..31 }
    if (validDay != null && validDay > 28) Hint("Nos meses mais curtos, vale o último dia.")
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryButton("Salvar", enabled = name.isNotBlank() && cents > 0 && validDay != null) {
            if (validDay != null) {
                failed = !model.saveRecurring(Recurring(id, name.trim(), cents, validDay, kind, category, from))
                if (!failed) close()
            }
        }
        if (name.isBlank() || cents == 0L || validDay == null) Hint("Para salvar, informe o nome, o valor e o dia.")
        if (stored != null) {
            DeleteButton(
                if (income) "Apagar esta renda?" else "Apagar esta conta fixa?",
                "Ela deixa de aparecer em todos os meses. O que já foi ${if (income) "recebido" else "pago"} continua nos lançamentos.",
                if (income) "Apagar renda" else "Apagar conta",
            ) {
                failed = !model.deleteRecurring(id)
                if (!failed) close()
            }
        }
    }
    if (failed) model.financeProblem?.let { Problem(it.message) }
}
