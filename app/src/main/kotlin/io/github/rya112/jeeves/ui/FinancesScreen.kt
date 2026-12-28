package io.github.rya112.jeeves.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.core.Entry
import io.github.rya112.jeeves.core.EntryKind
import io.github.rya112.jeeves.core.FinanceProblem
import io.github.rya112.jeeves.core.categoryLabel
import io.github.rya112.jeeves.core.dateLabel
import io.github.rya112.jeeves.core.entriesOfMonth
import io.github.rya112.jeeves.core.formatCents
import io.github.rya112.jeeves.core.monthLabel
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
) {
    Title("Finanças")
    val problem = model.financeProblem
    if (problem != null && problem != FinanceProblem.NOT_SAVED) {
        // Nothing can be added: the file must stay as it is.
        Problem(problem.message)
        SecondaryButton("Tentar de novo", Modifier.fillMaxWidth(), onClick = model::loadFinances)
        return
    }
    PrimaryButton("+ Novo lançamento", onClick = add)
    val shown = remember(model.entries, month) { entriesOfMonth(model.entries, month) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MonthPicker(month, showMonth)
        Total("Gastos", shown.spent)
        Total("Receitas", shown.received)
    }
    Section("Lançamentos") {
        if (shown.entries.isEmpty()) Hint("Nenhum lançamento neste mês.")
        for (entry in shown.entries) EntryRow(entry, model.now.toLocalDate()) { edit(entry) }
    }
    Hint("Os lançamentos ficam só neste celular. Ainda não há backup: desinstalar o app apaga tudo.")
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

@Composable
private fun Total(
    label: String,
    cents: Long,
) = Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(formatCents(cents), style = Type.strong)
}

@Composable
private fun EntryRow(
    entry: Entry,
    today: LocalDate,
    edit: () -> Unit,
) = ListRow(Modifier.clickable(onClickLabel = "Editar", role = Role.Button, onClick = edit)) {
    val description = entry.description
    val date = dateLabel(entry.day, today)
    Column(Modifier.weight(1f)) {
        Text(description ?: entry.categoryLabel)
        Hint(if (description == null) date else "${entry.categoryLabel}, $date")
    }
    // The sign, and not only the colour, tells money received from money spent.
    val received = entry.kind == EntryKind.INCOME
    Text(
        (if (received) "+" else "") + formatCents(entry.cents),
        color = if (received) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
        style = Type.strong,
    )
}
