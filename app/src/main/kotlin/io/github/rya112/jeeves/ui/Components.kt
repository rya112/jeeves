package io.github.rya112.jeeves.ui

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.rya112.jeeves.core.DayEvent
import io.github.rya112.jeeves.core.GoogleError
import io.github.rya112.jeeves.core.Task
import io.github.rya112.jeeves.core.clock
import io.github.rya112.jeeves.core.dateLabel
import io.github.rya112.jeeves.core.isOverdue
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Composable
fun Title(text: String) = Text(text, Modifier.semantics { heading() }, style = Type.title)

@Composable
fun SectionTitle(
    text: String,
    color: Color = Color.Unspecified,
) = Text(text, Modifier.semantics { heading() }, color = color, style = Type.section)

@Composable
fun Hint(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = Type.hint)

@Composable
fun Section(
    title: String,
    color: Color = Color.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    SectionTitle(title, color)
    content()
}

@Composable
fun Card(content: @Composable ColumnScope.() -> Unit) =
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, CardShape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )

@Composable
fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) = Button(onClick, modifier.fillMaxWidth().heightIn(min = 48.dp), enabled) { Text(text, style = Type.strong) }

@Composable
fun SecondaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) = OutlinedButton(
    onClick,
    modifier.heightIn(min = 48.dp),
    enabled,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    contentPadding = PaddingValues(horizontal = 20.dp),
) {
    Text(text, color = if (enabled) MaterialTheme.colorScheme.onBackground else Color.Unspecified, style = Type.strong)
}

/** Asks before something that cannot be undone. */
@Composable
fun Confirm(
    question: String,
    consequence: String,
    action: String,
    close: () -> Unit,
    onConfirm: () -> Unit,
) = AlertDialog(
    onDismissRequest = close,
    title = { Text(question, style = Type.section) },
    text = { Text(consequence) },
    confirmButton = {
        TextButton(
            onClick = {
                close()
                onConfirm()
            },
        ) { Text(action, color = MaterialTheme.colorScheme.error, style = Type.strong) }
    },
    dismissButton = { TextButton(onClick = close) { Text("Cancelar", style = Type.strong) } },
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    textContentColor = MaterialTheme.colorScheme.onSurface,
)

/** Text that is a link: opens another screen or the browser. */
@Composable
fun LinkText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) = Row(
    modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(text, color = color, style = Type.strong)
}

/** A problem to solve, read aloud by the screen reader; `detail` is what Google answered. */
@Composable
fun Problem(
    text: String,
    detail: String? = null,
) = Column(
    Modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(10.dp))
        .padding(horizontal = 12.dp, vertical = 10.dp)
        .semantics { liveRegion = LiveRegionMode.Polite },
    verticalArrangement = Arrangement.spacedBy(6.dp),
) {
    Text(text, color = MaterialTheme.colorScheme.error, style = Type.small)
    if (detail != null) Text("Resposta do Google: $detail", color = MaterialTheme.colorScheme.onSurfaceVariant, style = Type.small)
}

/** The button that opens Google's screen, with the failure right below it. */
@Composable
fun LinkGoogle(
    text: String,
    linking: Boolean,
    error: GoogleError?,
    link: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    PrimaryButton(if (linking) "Falando com o Google…" else text, enabled = !linking, onClick = link)
    if (error != null) Problem(error.reason.message, error.detail)
}

/** Starts closed. */
@Composable
fun Collapsible(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) = Column {
    var open by rememberSaveable { mutableStateOf(false) }
    LinkText(
        "${if (open) "▾" else "▸"} $title",
        Modifier.fillMaxWidth().semantics { stateDescription = if (open) "Aberto" else "Fechado" },
    ) { open = !open }
    if (open) Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

/** A line of a list, under a divider. */
@Composable
fun ListRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) = Column(modifier.fillMaxWidth()) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun TaskList(
    tasks: List<Task>,
    today: LocalDate,
) = Column {
    for (task in tasks) {
        ListRow {
            Text(task.title, Modifier.weight(1f))
            val due = task.due
            if (due != null) {
                val overdue = task.isOverdue(today)
                Text(
                    dateLabel(due, today),
                    color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = if (overdue) Type.small.copy(fontWeight = FontWeight.SemiBold) else Type.small,
                )
            }
        }
    }
}

@Composable
fun EventList(events: List<DayEvent>) =
    Column {
        for (event in events) {
            val end = event.endTime
            ListRow {
                Text(event.startTime?.let(::clock) ?: "00:00", Modifier.widthIn(min = 48.dp), style = Type.strong)
                Text(event.title, Modifier.weight(1f))
                if (end != null) Text("até ${clock(end)}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = Type.small)
            }
        }
    }

/** Opens Android's calendar; `min` is the first day that can be chosen. */
fun pickDay(
    context: Context,
    start: LocalDate,
    min: LocalDate? = null,
    onPick: (LocalDate) -> Unit,
) {
    val dialog =
        DatePickerDialog(
            context,
            { _, year, month, day -> onPick(LocalDate.of(year, month + 1, day)) },
            start.year,
            start.monthValue - 1,
            start.dayOfMonth,
        )
    min?.let {
        dialog.datePicker.minDate =
            it
                .atTime(LocalTime.NOON)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
    }
    dialog.show()
}

/** The rounded square behind the butler and the refresh button. */
fun Modifier.rounded(
    color: Color,
    corner: Int,
): Modifier = clip(RoundedCornerShape(corner.dp)).background(color)
