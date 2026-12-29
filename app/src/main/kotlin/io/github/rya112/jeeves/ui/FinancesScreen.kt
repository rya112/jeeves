package io.github.rya112.jeeves.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.core.Entry
import io.github.rya112.jeeves.core.EntryKind
import io.github.rya112.jeeves.core.LimitState
import io.github.rya112.jeeves.core.LimitUse
import io.github.rya112.jeeves.core.MonthDay
import io.github.rya112.jeeves.core.MonthItem
import io.github.rya112.jeeves.core.MonthRow
import io.github.rya112.jeeves.core.backupStatus
import io.github.rya112.jeeves.core.categoryLabel
import io.github.rya112.jeeves.core.dayOfMonth
import io.github.rya112.jeeves.core.entriesOfMonth
import io.github.rya112.jeeves.core.formatCents
import io.github.rya112.jeeves.core.limitsOfMonth
import io.github.rya112.jeeves.core.monthLabel
import io.github.rya112.jeeves.core.monthLine
import io.github.rya112.jeeves.core.monthName
import io.github.rya112.jeeves.core.monthSummary
import io.github.rya112.jeeves.core.status
import java.time.LocalDate
import java.time.YearMonth

/** From this many lines on, the rest of the month starts closed. */
private const val MANY_ROWS = 20

/** One month: what is left and, day by day, the bills, the income and the entries. Does not depend on Google. */
@Composable
fun FinancesScreen(
    model: AppModel,
    month: YearMonth,
    showMonth: (YearMonth) -> Unit,
    edit: (Entry) -> Unit,
    openRecurring: () -> Unit,
    openImport: () -> Unit,
    openBackup: () -> Unit,
) {
    val settings = model.settings.finances
    if (settings.protect && !model.lock.deviceSecure) {
        Hint("Este celular não tem bloqueio de tela: quem o pegar pode abrir esta aba. Crie uma senha nas Configurações do Android.")
    }
    if (model.financesRefused) {
        Title("Finanças")
        model.financeProblem?.let { Problem(it.message) }
        SecondaryButton("Tentar de novo", Modifier.fillMaxWidth(), onClick = model::loadFinances)
        SecondaryButton("Restaurar um backup ou apagar", Modifier.fillMaxWidth(), onClick = openBackup)
        return
    }
    val today = model.now.toLocalDate()
    val hidden = settings.hideAmounts
    val shown = remember(model.finances, month) { entriesOfMonth(model.finances.entries, month) }
    val summary = remember(model.finances, month) { monthSummary(model.finances, month) }
    val limits = remember(model.finances, month) { limitsOfMonth(model.finances, month) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { MonthPicker(month, today.year, showMonth) }
        IconButton(onClick = { model.changeFinanceSettings(settings.copy(hideAmounts = !hidden)) }) {
            Icon(if (hidden) Icons.Hidden else Icons.Shown, if (hidden) "Mostrar valores" else "Esconder valores")
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MainAmount(summary.left, shown.spent, past = month < YearMonth.from(today), hidden)
        for (limit in limits) if (limit.state != LimitState.WITHIN) LimitAlert(limit, hidden)
        Collapsible("Totais, categorias e limites") {
            if (summary.left != null) Hint("Resta o que entra no mês, menos os gastos e as contas a pagar.")
            Total("Gastos", shown.spent, hidden)
            if (summary.toPay > 0) Total("Contas a pagar", summary.toPay, hidden)
            Total("Receitas", shown.received, hidden)
            if (summary.toReceive > 0) Total("A receber", summary.toReceive, hidden)
            if (summary.byCategory.isNotEmpty()) {
                SectionTitle("Gastos por categoria")
                for ((label, cents) in summary.byCategory) Total(label, cents, hidden)
            }
            if (limits.isNotEmpty()) {
                Section("Limites") {
                    for (limit in limits) LimitRow(limit, hidden)
                }
            }
        }
    }
    var failed by remember { mutableStateOf(false) }
    if (failed) model.financeProblem?.let { Problem(it.message) }
    val settle = { item: MonthItem, settled: Boolean -> failed = !model.settle(item.recurring, month, settled) }
    MonthStops(remember(model.finances, month, today) { monthLine(model.finances, month, today) }, month, today) { row ->
        val item = row.item
        val entry = row.entry
        when {
            item != null && entry == null -> OpenItem(item, today, hidden) { settle(item, true) }
            item != null && entry != null -> SettledItem(item, entry, today, hidden, undo = { settle(item, false) }) { edit(entry) }
            entry != null -> EntryRow(entry, hidden) { edit(entry) }
        }
    }
    Column {
        val backup = backupStatus(model.settings.backup, !model.finances.isEmpty, today)
        if (backup.overdue) {
            Problem("${backup.text} Os dados ficam só neste celular: perdê-lo ou desinstalar o app apaga tudo.")
            Spacer(Modifier.height(12.dp))
        }
        Destination(PLAN_TITLE, "O que entra e sai todo mês, e o máximo por categoria", openRecurring)
        Destination("Importar extrato ou fatura", "Arquivo OFX do banco ou CSV do cartão C6", openImport)
        Destination("Fazer ou restaurar backup", backup.text.takeIf { !backup.overdue }, openBackup)
    }
}

@Composable
private fun Destination(
    title: String,
    status: String?,
    open: () -> Unit,
) = ListRow(Modifier.clickable(role = Role.Button, onClick = open)) {
    Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
        Text(title, style = Type.strong)
        if (status != null) Hint(status)
    }
    Icon(Icons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The days of the month, the last one first; today is always there in the current month. */
@Composable
private fun MonthStops(
    line: List<MonthDay>,
    month: YearMonth,
    today: LocalDate,
    content: @Composable (MonthRow) -> Unit,
) {
    val empty = "Nenhum lançamento neste mês. Toque em + para fazer um."
    if (line.isEmpty() && YearMonth.from(today) != month) {
        Hint(empty)
        return
    }
    val days =
        if (YearMonth.from(today) != month || line.any { it.day == today }) {
            line
        } else {
            (line + MonthDay(today, emptyList())).sortedByDescending { it.day }
        }
    val stops =
        days.flatMap { (day, rows) ->
            val time =
                when {
                    day == today -> StopTime.NOW
                    day < today -> StopTime.OVER
                    else -> StopTime.AHEAD
                }
            val label = if (day == today) "Hoje" else dayOfMonth(day)
            if (rows.isEmpty()) {
                listOf(Stop(label, time) { Hint(if (line.isEmpty()) empty else "Nada lançado hoje.") })
            } else {
                // The day and its mark once, beside its first line.
                rows.mapIndexed { i, row ->
                    if (i == 0) Stop(label, time) { content(row) } else Stop("", time, mark = {}) { content(row) }
                }
            }
        }
    var whole by rememberSaveable(month) { mutableStateOf(false) }
    // What is ahead and today always show.
    val always = stops.count { it.time != StopTime.OVER }
    val first = maxOf(MANY_ROWS, always)
    Column {
        // A single line more is not worth a button.
        if (whole || stops.size <= first + 1) {
            Line(stops)
        } else {
            Line(stops.take(first))
            LinkText("Ver o mês inteiro (mais ${stops.size - first})", Modifier.fillMaxWidth()) { whole = true }
        }
    }
}

@Composable
private fun MonthPicker(
    month: YearMonth,
    thisYear: Int,
    show: (YearMonth) -> Unit,
) = Row(verticalAlignment = Alignment.CenterVertically) {
    IconButton(onClick = { show(month.minusMonths(1)) }) { Icon(Icons.Previous, "Mês anterior") }
    Text(
        if (month.year == thisYear) monthName(month) else monthLabel(month),
        Modifier.weight(1f).semantics { heading() },
        textAlign = TextAlign.Center,
        // With large text, smaller rather than cut.
        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = Type.section.fontSize, stepSize = 0.5.sp),
        maxLines = 1,
        style = Type.section,
    )
    IconButton(onClick = { show(month.plusMonths(1)) }) { Icon(Icons.Next, "Próximo mês") }
}

/** What the month still allows, or allowed, to spend; without any income, what was spent. */
@Composable
private fun MainAmount(
    left: Long?,
    spent: Long,
    past: Boolean,
    hidden: Boolean,
) = Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
    val label =
        when {
            left == null -> "Gastos no mês"
            past -> "Restou no mês"
            else -> "Resta no mês"
        }
    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
    // The sign, and not only the colour, tells that it is below zero; hidden, neither does.
    val color = if (left != null && left < 0 && !hidden) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground
    Amount(left ?: spent, hidden, color = color, style = Type.amount)
}

/** A limit that is close or was passed, in sight without opening anything. */
@Composable
private fun LimitAlert(
    use: LimitUse,
    hidden: Boolean,
) = Column(
    Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceContainer, CardShape)
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .semantics(mergeDescendants = true) {},
) {
    Text(use.label, style = Type.strong)
    Text(
        use.text(hidden),
        color =
            if (use.state ==
                LimitState.NEAR
            ) {
                Color.Unspecified
            } else {
                MaterialTheme.colorScheme.error
            },
        style = Type.strong,
    )
}

/** The words, and not only the bar and the colour, tell when it is close or over. */
@Composable
private fun LimitRow(
    use: LimitUse,
    hidden: Boolean,
) = ListRow(Modifier.semantics(mergeDescendants = true) {}) {
    val alert = use.state == LimitState.REACHED || use.state == LimitState.OVER
    val color = if (alert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(use.label)
        LinearProgressIndicator(
            progress = { (use.used.toFloat() / use.limit).coerceAtMost(1f) },
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainer,
            drawStopIndicator = {},
        )
        if (!hidden) Hint("${formatCents(use.used)} de ${formatCents(use.limit)}")
        Text(
            use.text(hidden),
            color = if (alert) color else MaterialTheme.colorScheme.onBackground,
            style = if (use.state == LimitState.WITHIN) Type.hint else Type.strong,
        )
    }
}

@Composable
fun Total(
    label: String,
    cents: Long,
    hidden: Boolean,
) = Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Amount(cents, hidden)
}

@Composable
fun Amount(
    cents: Long,
    hidden: Boolean,
    received: Boolean = false,
    color: Color = if (received) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
    style: TextStyle = Type.strong,
) = Text(
    if (hidden) "R$\u00A0••••" else (if (received) "+" else "") + formatCents(cents),
    if (hidden) Modifier.semantics { contentDescription = "valor escondido" } else Modifier,
    color = color,
    style = style,
)

/** A bill or income still open: one tap says it was paid or received. */
@Composable
private fun OpenItem(
    item: MonthItem,
    today: LocalDate,
    hidden: Boolean,
    settle: () -> Unit,
) = Row(
    Modifier
        .fillMaxWidth()
        .clip(CardShape)
        .background(MaterialTheme.colorScheme.tertiaryContainer)
        .toggleable(false, role = Role.Checkbox, onValueChange = { settle() })
        .padding(horizontal = 12.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Checkbox(false, onCheckedChange = null)
    val late = item.recurring.kind == EntryKind.EXPENSE && item.due < today
    Described(item.recurring.name, item.status(today), item.cents, hidden, late = late)
}

/** Settled: the box undoes it, and the rest opens the entry, where the amount can be corrected. */
@Composable
private fun SettledItem(
    item: MonthItem,
    entry: Entry,
    today: LocalDate,
    hidden: Boolean,
    undo: () -> Unit,
    edit: () -> Unit,
) = Row(verticalAlignment = Alignment.CenterVertically) {
    val status = item.status(today)
    val name = entry.description ?: item.recurring.name
    Checkbox(true, onCheckedChange = { undo() }, Modifier.semantics { contentDescription = "$status: $name" })
    Row(Modifier.weight(1f).editable(edit), verticalAlignment = Alignment.CenterVertically) {
        Described(name, status, entry.cents, hidden, received = entry.kind == EntryKind.INCOME)
    }
}

@Composable
private fun EntryRow(
    entry: Entry,
    hidden: Boolean,
    edit: () -> Unit,
) = Row(Modifier.fillMaxWidth().editable(edit), verticalAlignment = Alignment.CenterVertically) {
    val description = entry.description
    // The sign, and not only the colour, tells money received from money spent.
    Described(
        description ?: entry.categoryLabel,
        entry.categoryLabel.takeIf { description != null },
        entry.cents,
        hidden,
        received = entry.kind == EntryKind.INCOME,
    )
}

private fun Modifier.editable(edit: () -> Unit) =
    clickable(onClickLabel = "Editar", role = Role.Button, onClick = edit).heightIn(min = 48.dp)

/** The amount goes to its own line when the text is large or the name is long. */
@Composable
private fun RowScope.Described(
    name: String,
    status: String?,
    cents: Long,
    hidden: Boolean,
    received: Boolean = false,
    late: Boolean = false,
) = FlowRow(
    Modifier.weight(1f),
    horizontalArrangement = Arrangement.SpaceBetween,
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.padding(end = 10.dp)) {
        Text(name)
        if (status != null) {
            val color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            Text(status, color = color, style = Type.hint)
        }
    }
    Amount(cents, hidden, received = received)
}
