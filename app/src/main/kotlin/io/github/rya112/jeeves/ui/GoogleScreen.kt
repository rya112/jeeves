package io.github.rya112.jeeves.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.core.Calendar
import io.github.rya112.jeeves.core.formatReadAt
import io.github.rya112.jeeves.core.isVisible
import java.time.ZoneId

/** Links and unlinks the Google account, and chooses which calendars show up. */
@Composable
fun GoogleScreen(
    model: AppModel,
    link: () -> Unit,
    go: (Screen) -> Unit,
) {
    val google = model.google
    BackToSettings(go)
    Title("Conta Google")
    Text("Com um único vínculo, a agenda e as tarefas aparecem no app e nos avisos.")
    Card {
        SectionTitle("O que o app faz com a conta")
        Text("• Só lê. Para criar, mudar ou concluir, use os apps do Google.")
        Text("• O login é o do próprio Android: o Jeeves não vê a sua senha.")
        Text("• A última leitura fica só neste celular. O app fala direto com o Google, sem servidor no meio.")
    }
    Card {
        if (google != null) {
            Text(if (google.needsReconnect) "O Google pediu para vincular de novo." else "Google vinculado.", style = Type.strong)
            val readAt = google.readAt
            Text(
                when {
                    model.loading -> "Lendo…"
                    readAt == null -> "Ainda sem leitura."
                    else -> "Última leitura: ${formatReadAt(readAt, ZoneId.systemDefault())}."
                },
            )
            model.readError?.let { Problem(it.reason.message, it.detail) }
        }
        if (google?.readAt == null || google.needsReconnect) {
            LinkGoogle(if (google == null) "Vincular Google" else "Vincular de novo", model.linking, model.linkError, link)
        }
        if (google != null) {
            SecondaryButton("Desvincular", Modifier.fillMaxWidth(), enabled = !model.linking, onClick = model::unlink)
        }
    }
    model.accessRemoved?.let { removed ->
        Hint(
            if (removed) {
                "Google desvinculado. A cópia da agenda e das tarefas foi apagada deste celular."
            } else {
                "A cópia da agenda e das tarefas foi apagada deste celular, mas o Google não confirmou a retirada do acesso. " +
                    "Retire em myaccount.google.com/connections."
            },
        )
    }
    val calendars = google?.data?.calendars.orEmpty()
    if (calendars.isNotEmpty()) {
        Section("Calendários") {
            for (calendar in calendars) {
                CalendarToggle(calendar, calendar.isVisible(model.settings.calendars)) { model.showCalendar(calendar.id, it) }
            }
            Hint("Os desmarcados não aparecem no app. No começo, vale o que está marcado no Google Agenda.")
        }
    }
}

@Composable
private fun CalendarToggle(
    calendar: Calendar,
    visible: Boolean,
    onChange: (Boolean) -> Unit,
) = Row(
    Modifier.fillMaxWidth().toggleable(visible, role = Role.Checkbox, onValueChange = onChange).heightIn(min = 48.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Checkbox(visible, onCheckedChange = null)
    Box(Modifier.size(12.dp).background(Color(calendar.color.toColorInt()), CircleShape))
    Text(calendar.name)
}
