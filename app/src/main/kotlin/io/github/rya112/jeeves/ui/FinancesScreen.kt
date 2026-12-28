package io.github.rya112.jeeves.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.core.Entry
import io.github.rya112.jeeves.core.EntryKind
import io.github.rya112.jeeves.core.LimitState
import io.github.rya112.jeeves.core.LimitUse
import io.github.rya112.jeeves.core.MonthItem
import io.github.rya112.jeeves.core.backupStatus
import io.github.rya112.jeeves.core.categoryLabel
import io.github.rya112.jeeves.core.dateLabel
import io.github.rya112.jeeves.core.entriesOfMonth
import io.github.rya112.jeeves.core.formatCents
import io.github.rya112.jeeves.core.limitsOfMonth
import io.github.rya112.jeeves.core.monthLabel
import io.github.rya112.jeeves.core.monthSummary
import io.github.rya112.jeeves.core.status
import java.time.LocalDate
import java.time.YearMonth

/** The entries of one month. Does not depend on Google. */
@Composable
fun FinancesScreen(
    model: AppModel,
    month: YearMonth,
    showMonth: (YearMonth) -> Unit,
    add: () -> Unit,
    edit: (Entry) -> Unit,
    openRecurring: () -> Unit,
    openImport: () -> Unit,
    openBackup: () -> Unit,
) {
    val settings = model.settings.finances
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Title("Finanças") }
        IconButton(onClick = { model.changeFinanceSettings(settings.copy(hideAmounts = !settings.hideAmounts)) }) {
            Icon(
                if (settings.hideAmounts) Icons.Hidden else Icons.Shown,
                if (settings.hideAmounts) "Mostrar valores" else "Esconder valores",
            )
        }
    }
    if (settings.protect && !model.lock.deviceSecure) {
        Hint("Este celular não tem bloqueio de tela: quem o pegar pode abrir esta aba. Crie uma senha nas Configurações do Android.")
    }
    if (model.financesRefused) {
        model.financeProblem?.let { Problem(it.message) }
        SecondaryButton("Tentar de novo", Modifier.fillMaxWidth(), onClick = model::loadFinances)
        SecondaryButton("Restaurar um backup ou apagar", Modifier.fillMaxWidth(), onClick = openBackup)
        return
    }
    PrimaryButton("+ Novo lançamento", onClick = add)
    val shown = remember(model.finances, month) { entriesOfMonth(model.finances.entries, month) }
    val summary = remember(model.finances, month) { monthSummary(model.finances, month) }
    val today = model.now.toLocalDate()
    val hidden = settings.hideAmounts
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MonthPicker(month, showMonth)
        summary.left?.let { Left(it, past = month < YearMonth.from(today), hidden) }
        Total("Gastos", shown.spent, hidden)
        if (summary.toPay > 0) Total("Contas a pagar", summary.toPay, hidden)
        Total("Receitas", shown.received, hidden)
        if (summary.toReceive > 0) Total("A receber", summary.toReceive, hidden)
        if (summary.byCategory.isNotEmpty()) {
            Collapsible("Gastos por categoria") {
                for ((label, cents) in summary.byCategory) Total(label, cents, hidden)
            }
        }
        LinkText(
            PLAN_TITLE,
            Modifier.fillMaxWidth(),
            onClick = openRecurring,
        )
    }
    var failed by remember { mutableStateOf(false) }
    if (failed) model.financeProblem?.let { Problem(it.message) }
    val settle = { item: MonthItem, settled: Boolean -> failed = !model.settle(item.recurring, month, settled) }
    val limits = remember(model.finances, month) { limitsOfMonth(model.finances, month) }
    if (limits.isNotEmpty()) {
        Section("Limites") {
            for (limit in limits) LimitRow(limit, hidden)
        }
    }
    if (summary.bills.isNotEmpty()) {
        Section("Contas fixas") {
            for (item in summary.bills) MonthItemRow(item, today, hidden) { settle(item, it) }
        }
    }
    if (summary.income.isNotEmpty()) {
        Section("Renda") {
            for (item in summary.income) MonthItemRow(item, today, hidden) { settle(item, it) }
        }
    }
    Section("Lançamentos") {
        if (shown.entries.isEmpty()) Hint("Nenhum lançamento neste mês.")
        for (entry in shown.entries) EntryRow(entry, today, hidden) { edit(entry) }
        LinkText("Importar extrato ou fatura", Modifier.fillMaxWidth(), onClick = openImport)
    }
    val backup = backupStatus(model.settings.backup, !model.finances.isEmpty, today)
    Section("Backup") {
        if (backup.overdue) {
            Problem("${backup.text} Os dados ficam só neste celular: perdê-lo ou desinstalar o app apaga tudo.")
        } else {
            Hint(backup.text)
        }
        LinkText("Fazer ou restaurar backup", Modifier.fillMaxWidth(), onClick = openBackup)
    }
}

@Composable
private fun MonthPicker(
    month: YearMonth,
    show: (YearMonth) -> Unit,
) = Row(verticalAlignment = Alignment.CenterVertically) {
    IconButton(onClick = { show(month.minusMonths(1)) }) { Icon(Icons.Previous, "Mês anterior") }
    Text(
        monthLabel(month),
        Modifier.weight(1f).semantics { heading() },
        textAlign = TextAlign.Center,
        style = Type.section,
    )
    IconButton(onClick = { show(month.plusMonths(1)) }) { Icon(Icons.Next, "Próximo mês") }
}

/** What the month still allows, or allowed, to spend. */
@Composable
private fun Left(
    cents: Long,
    past: Boolean,
    hidden: Boolean,
) = Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
    Text(if (past) "Restou" else "Resta", color = MaterialTheme.colorScheme.onSurfaceVariant)
    // The sign, and not only the colour, tells that it is below zero; hidden, neither does.
    val color = if (cents < 0 && !hidden) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground
    Amount(cents, hidden, color = color, style = Type.title)
    Hint("O que entra no mês, menos os gastos e as contas a pagar.")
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

/** A bill or income of the month; ticked once it was paid or received. */
@Composable
private fun MonthItemRow(
    item: MonthItem,
    today: LocalDate,
    hidden: Boolean,
    settle: (Boolean) -> Unit,
) {
    val settled = item.settledBy != null
    ListRow(Modifier.toggleable(settled, role = Role.Checkbox, onValueChange = settle)) {
        Checkbox(settled, onCheckedChange = null)
        Column(Modifier.weight(1f)) {
            Text(item.recurring.name)
            Hint(item.status(today))
        }
        Amount(item.cents, hidden)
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

@Composable
private fun EntryRow(
    entry: Entry,
    today: LocalDate,
    hidden: Boolean,
    edit: () -> Unit,
) = ListRow(Modifier.clickable(onClickLabel = "Editar", role = Role.Button, onClick = edit)) {
    val description = entry.description
    val date = dateLabel(entry.day, today)
    Column(Modifier.weight(1f)) {
        Text(description ?: entry.categoryLabel)
        Hint(if (description == null) date else "${entry.categoryLabel}, $date")
    }
    // The sign, and not only the colour, tells money received from money spent.
    Amount(entry.cents, hidden, received = entry.kind == EntryKind.INCOME)
}
