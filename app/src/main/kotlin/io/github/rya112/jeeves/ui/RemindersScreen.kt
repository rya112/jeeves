package io.github.rya112.jeeves.ui

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.canNotify
import io.github.rya112.jeeves.core.PlannedReminder
import io.github.rya112.jeeves.core.ReminderSettings
import io.github.rya112.jeeves.core.Vacation
import io.github.rya112.jeeves.core.clock
import io.github.rya112.jeeves.core.shortDay
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private const val HOW_TO_ALLOW =
    "Para ligar, abra Configurações › Apps › Jeeves › Notificações, permita, e toque em “Ligar avisos” de novo."

/** Times of the morning summary and the evening check-in, vacation, and Android's permission. */
@Composable
fun RemindersScreen(
    model: AppModel,
    go: (Screen) -> Unit,
) {
    BackToSettings(go)
    Title("Avisos")
    Text(
        "De manhã, o Jeeves avisa os compromissos e as tarefas do dia. À noite, o que ficou em aberto. O texto vale para a última vez " +
            "que o app leu a agenda e as tarefas: abra o app para atualizar.",
    )
    OnOff(model)
    ReminderForm(model)
    Collapsible("Os avisos não chegam?") {
        Hint(
            "Alguns celulares fecham apps em segundo plano para poupar bateria, e o aviso não sai. Em Configurações › Apps › Jeeves › " +
                "Bateria, escolha Sem restrições. Na Xiaomi e na POCO, ligue também o Início automático. Na Samsung, tire o Jeeves " +
                "dos apps em suspensão.",
        )
        Hint("Sem a permissão de alarme exato, o Android pode atrasar o aviso. Isso é normal.")
    }
}

@Composable
private fun OnOff(model: AppModel) {
    val context = LocalContext.current
    val reminders = model.settings.reminders
    var refused by rememberSaveable { mutableStateOf(false) }

    fun turnOnIfAllowed() {
        refused = !canNotify(context)
        if (!refused) model.changeReminders(reminders.copy(enabled = true))
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { turnOnIfAllowed() }
    if (reminders.enabled) {
        // Also redone when the last read or the clock changes.
        val next = remember(model.settings, model.google, model.now) { model.nextReminder() }
        Card {
            Text("Avisos ligados.", style = Type.strong)
            Text(
                next?.let { "Próximo: ${describe(it, model.now.toLocalDate())}." }
                    ?: "Nenhum aviso nos próximos dias: vincule a conta Google.",
            )
            SecondaryButton("Desligar avisos", Modifier.fillMaxWidth()) { model.changeReminders(reminders.copy(enabled = false)) }
        }
        if (!canNotify(context)) {
            Problem("Os avisos estão ligados, mas o Android não deixa o Jeeves mostrar notificações. $HOW_TO_ALLOW")
        }
        return
    }
    Card {
        Text("Para avisar, o Jeeves precisa da permissão de mostrar notificações. O Android pergunta quando você ligar os avisos.")
        PrimaryButton("Ligar avisos") {
            // Before Android 13, there is nothing to ask.
            if (canNotify(context) || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                turnOnIfAllowed()
            } else {
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    if (refused) Problem("O Android não deixou o Jeeves mostrar notificações. $HOW_TO_ALLOW")
}

private fun describe(
    reminder: PlannedReminder,
    today: LocalDate,
): String {
    val day = reminder.at.toLocalDate()
    return "${reminder.kind.label}, ${if (day == today) "hoje" else shortDay(day)} às ${clock(reminder.at.toLocalTime())}"
}

/** Each change is valid right away: there is nothing to save. */
@Composable
private fun ReminderForm(model: AppModel) {
    val reminders = model.settings.reminders
    val standard = ReminderSettings()
    Section("Horários") {
        TimeField("Resumo da manhã", reminders.morning, standard.morning) { model.changeReminders(reminders.copy(morning = it)) }
        TimeField("Check-in da noite", reminders.evening, standard.evening) { model.changeReminders(reminders.copy(evening = it)) }
        Hint("O check-in só sai se ficou algo em aberto.")
    }
    Section("Férias") {
        Hint("Nesse período nenhum aviso sai.")
        VacationFields(reminders.vacation, model.now.toLocalDate()) { model.changeReminders(reminders.copy(vacation = it)) }
    }
}

@Composable
private fun TimeField(
    label: String,
    time: LocalTime?,
    standard: LocalTime?,
    onChange: (LocalTime?) -> Unit,
) {
    val context = LocalContext.current
    Field(label, time?.let(::clock) ?: "Não mandar", clear = "Não mandar", canClear = time != null, onClear = { onChange(null) }) {
        val start = time ?: standard ?: LocalTime.NOON
        TimePickerDialog(context, { _, hour, minute -> onChange(LocalTime.of(hour, minute)) }, start.hour, start.minute, true).show()
    }
}

@Composable
private fun VacationFields(
    vacation: Vacation?,
    today: LocalDate,
    onChange: (Vacation?) -> Unit,
) {
    val context = LocalContext.current

    fun pick(
        start: LocalDate,
        min: LocalDate?,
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
        // The end never comes before the start.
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
    Field("De", vacation?.let { shortDay(it.from) } ?: "Sem férias", "Sem férias", vacation != null, { onChange(null) }) {
        pick(vacation?.from ?: today, min = null) { from -> onChange(Vacation(from, maxOf(from, vacation?.to ?: from))) }
    }
    if (vacation != null) {
        Field("Até", shortDay(vacation.to), clear = null, canClear = false, onClear = {}) {
            pick(vacation.to, min = vacation.from) { to -> onChange(Vacation(vacation.from, maxOf(vacation.from, to))) }
        }
    }
}

/** The value is a button that opens Android's picker; the other one, if there is one, clears it. */
@Composable
private fun Field(
    label: String,
    value: String,
    clear: String?,
    canClear: Boolean,
    onClear: () -> Unit,
    onPick: () -> Unit,
) = Column {
    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = Type.label)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryButton(value, Modifier.weight(1f), onClick = onPick)
        if (clear != null && canClear) SecondaryButton(clear, onClick = onClear)
    }
}
