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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.core.Category
import io.github.rya112.jeeves.core.EntryKind
import io.github.rya112.jeeves.core.Recurring
import io.github.rya112.jeeves.core.categoriesOf
import io.github.rya112.jeeves.core.categoryLabel
import io.github.rya112.jeeves.core.formatCents
import io.github.rya112.jeeves.core.limitOf
import io.github.rya112.jeeves.core.limitSentence
import io.github.rya112.jeeves.core.limitsOfMonth
import io.github.rya112.jeeves.core.monthLabel
import java.time.YearMonth

const val PLAN_TITLE = "Renda, contas fixas e limites"
private const val MAX_NAME = 40
private const val DAYS_IN_ROW = 5

enum class PlanTab(
    val label: String,
) {
    INCOME("Renda"),
    BILLS("Contas"),
    LIMITS("Limites"),
}

/** The income, the bills that come back every month and the limits, one at a time. All of it is optional. */
@Composable
fun RecurringScreen(
    model: AppModel,
    tab: PlanTab,
    showTab: (PlanTab) -> Unit,
    add: (EntryKind) -> Unit,
    edit: (Recurring) -> Unit,
    editLimit: (Category) -> Unit,
    close: () -> Unit,
) {
    LinkText("← Finanças", color = MaterialTheme.colorScheme.onSurfaceVariant, onClick = close)
    PlanTabs(tab, showTab)
    val hidden = model.settings.finances.hideAmounts
    when (tab) {
        PlanTab.INCOME -> RecurringList(model, EntryKind.INCOME, hidden, add, edit)
        PlanTab.BILLS -> RecurringList(model, EntryKind.EXPENSE, hidden, add, edit)
        PlanTab.LIMITS -> LimitList(model, hidden, editLimit)
    }
}

@Composable
private fun PlanTabs(
    selected: PlanTab,
    show: (PlanTab) -> Unit,
) = Row(
    Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
        .padding(4.dp)
        .selectableGroup(),
) {
    for (tab in PlanTab.entries) {
        val chosen = tab == selected
        Box(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .background(if (chosen) MaterialTheme.colorScheme.background else Color.Transparent)
                .selectable(chosen, role = Role.Tab) { show(tab) }
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                tab.label,
                color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                // With large text, smaller rather than cut.
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = Type.strong.fontSize, stepSize = 0.5.sp),
                maxLines = 1,
                style = Type.strong,
            )
        }
    }
}

@Composable
private fun RecurringList(
    model: AppModel,
    kind: EntryKind,
    hidden: Boolean,
    add: (EntryKind) -> Unit,
    edit: (Recurring) -> Unit,
) {
    val income = kind == EntryKind.INCOME
    val items =
        model.finances.recurring
            .filter { it.kind == kind }
            .sortedBy { it.day }
    if (items.isEmpty()) {
        Text(
            if (income) {
                "Com a renda, o Jeeves mostra quanto resta no mês. É opcional."
            } else {
                "Com as contas de todo mês, o Jeeves avisa do vencimento e já desconta o que falta pagar. É opcional."
            },
        )
    } else {
        val note = if (income) "O número é o dia em que entra." else "O número é o dia do vencimento."
        PlanTotal(if (income) "Entra por mês" else "Sai por mês", items.sumOf { it.cents }, note, hidden)
        Column {
            for (item in items) {
                PlanRow("${item.day}", "Dia ${item.day}", item.name, item.categoryLabel, item.cents, hidden) { edit(item) }
            }
        }
    }
    PrimaryButton(if (income) "+ Nova renda" else "+ Nova conta fixa") { add(kind) }
}

@Composable
private fun LimitList(
    model: AppModel,
    hidden: Boolean,
    edit: (Category) -> Unit,
) {
    val month = YearMonth.from(model.now)
    val limits = limitsOfMonth(model.finances, month)
    val (limited, free) = categoriesOf(EntryKind.EXPENSE).partition { model.finances.limitOf(it.id, month) != null }
    var choosing by rememberSaveable { mutableStateOf(false) }
    if (limited.isEmpty()) {
        Text("Escolha o máximo para gastar por mês em uma categoria, e o Jeeves avisa quando chegar perto. É opcional.")
    } else {
        PlanTotal("Limites somados", limits.sumOf { it.limit }, "O número é quanto do limite já foi usado.", hidden)
        Column {
            for (category in limited) {
                val use = limits.first { it.label == category.label }
                val percent = "${maxOf(0, use.used * 100 / use.limit)}%"
                PlanRow(percent, "$percent usado", category.label, use.text(hidden), use.limit, hidden) { edit(category) }
            }
        }
    }
    if (free.isNotEmpty()) PrimaryButton("+ Novo limite") { choosing = true }
    if (choosing) {
        FieldSheet("Limite em qual categoria?", close = { choosing = false }) {
            Choices(free, null, { it.label }) {
                choosing = false
                edit(it)
            }
        }
    }
}

@Composable
private fun PlanTotal(
    label: String,
    cents: Long,
    note: String,
    hidden: Boolean,
) = Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Amount(cents, hidden, style = Type.amount)
    Hint(note)
}

/** The number that matters in a square, then what it is and how much. */
@Composable
private fun PlanRow(
    number: String,
    spoken: String,
    name: String,
    status: String,
    cents: Long,
    hidden: Boolean,
    edit: () -> Unit,
) = ListRow(Modifier.clickable(onClickLabel = "Editar", role = Role.Button, onClick = edit)) {
    Box(
        Modifier
            .rounded(MaterialTheme.colorScheme.primaryContainer, 16)
            .sizeIn(minWidth = 46.dp, minHeight = 46.dp)
            .padding(horizontal = 6.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) { Text(number, color = MaterialTheme.colorScheme.primary, style = Type.strong) }
    // The amount goes to its own line when the text is large or the name is long.
    FlowRow(Modifier.weight(1f), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.padding(end = 10.dp)) {
            Text(name)
            Hint(status)
        }
        Amount(cents, hidden)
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
    var open by rememberSaveable { mutableStateOf<Field?>(null) }

    val chosenDay = day
    val missing = listOfNotNull("valor".takeIf { cents == 0L }, "nome".takeIf { name.isBlank() }, "dia".takeIf { chosenDay == null })
    val categories = categoriesOf(kind)
    PinnedForm(
        title = (if (stored == null) "Nova " else "Editar ") + if (income) "renda" else "conta fixa",
        close = close,
        controls = {
            if (failed) model.financeProblem?.let { Problem(it.message) }
            PrimaryButton(if (missing.isEmpty()) "Salvar" else "Falta: ${missing.joinToString(", ")}", enabled = missing.isEmpty()) {
                if (chosenDay != null) {
                    failed = !model.saveRecurring(Recurring(id, name.trim(), cents, chosenDay, kind, category, from))
                    if (!failed) close()
                }
            }
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(onClickLabel = "Mudar", role = Role.Button) { open = Field.AMOUNT }
                .padding(16.dp),
        ) {
            Text("Valor por mês", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatCents(cents), style = Type.title)
        }
        Column {
            FieldRow("Nome", name.trim().ifEmpty { null }) { open = Field.NAME }
            FieldRow(if (income) "Entra todo dia" else "Vence todo dia", chosenDay?.toString()) { open = Field.DAY }
            // One this version does not know shows as "other", and is only changed if the person chooses.
            FieldRow("Categoria", categories.find { it.id == category }?.label ?: stored?.categoryLabel) { open = Field.CATEGORY }
            if (stored == null) FieldRow("Começa em", monthLabel(from)) { open = Field.START }
        }
        if (chosenDay != null && chosenDay > 28) Hint("Nos meses mais curtos, vale o último dia.")
        if (stored != null) {
            Hint("Os meses já ${if (income) "recebidos" else "pagos"} não mudam.")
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
    val shut = { open = null }
    when (open) {
        Field.AMOUNT -> {
            FieldSheet("Valor por mês", shut) { hide ->
                Text(formatCents(cents), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.title)
                Keypad(cents) { cents = it }
                PrimaryButton("Pronto", onClick = hide)
            }
        }

        Field.NAME -> {
            FieldSheet(if (income) "Nome da renda" else "Nome da conta", shut) { hide ->
                val requester = remember { FocusRequester() }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_NAME) },
                    modifier = Modifier.fillMaxWidth().focusRequester(requester),
                    label = { Text(if (income) "Salário, por exemplo" else "Aluguel, por exemplo") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { hide() }),
                )
                LaunchedEffect(Unit) { requester.requestFocus() }
                PrimaryButton("Pronto", onClick = hide)
            }
        }

        Field.DAY -> {
            DayDialog(if (income) "Dia em que entra" else "Dia do vencimento", chosenDay, shut) { day = it }
        }

        Field.CATEGORY -> {
            FieldSheet("Categoria", shut) { hide ->
                Choices(categories, categories.find { it.id == category }, { it.label }) {
                    category = it.id
                    hide()
                }
            }
        }

        Field.START -> {
            FieldSheet("Começa em", shut) { hide ->
                Hint("Se você já lançou ${if (income) "a renda" else "a conta"} deste mês, comece no próximo para não contar duas vezes.")
                Choices(listOf(thisMonth, thisMonth.plusMonths(1)), from, ::monthLabel) {
                    from = it
                    hide()
                }
            }
        }

        null -> {}
    }
}

/** What is being filled in, over the form. */
private enum class Field {
    AMOUNT,
    NAME,
    DAY,
    CATEGORY,
    START,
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
