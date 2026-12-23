package io.github.rya112.jeeves.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.core.formatReadAt
import io.github.rya112.jeeves.core.groupTasksByDate
import java.time.ZoneId

/** All open tasks, grouped by date. Read-only. */
@Composable
fun TasksScreen(
    model: AppModel,
    go: (Screen) -> Unit,
) {
    val google = model.google
    if (google == null) {
        Title("Tarefas")
        Text("Com a conta Google vinculada, as suas tarefas abertas aparecem aqui.")
        PrimaryButton("Vincular Google") { go(Screen.GOOGLE) }
        return
    }
    val today = model.now.toLocalDate()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Title("Tarefas")
        Hint(google.readAt?.let { "Lidas do Google em ${formatReadAt(it, ZoneId.systemDefault())}" } ?: "Ainda sem leitura.")
    }
    model.readError?.let { error ->
        Column {
            Hint(error.reason.message)
            LinkText("Ver conta Google") { go(Screen.GOOGLE) }
        }
    }
    if (google.readAt != null && google.data.tasks.isEmpty()) Text("Nenhuma tarefa em aberto.")
    val groups = groupTasksByDate(google.data.tasks, today)
    for ((title, tasks) in listOf(
        "Atrasadas" to groups.overdue,
        "Hoje" to groups.today,
        "Próximas" to groups.upcoming,
        "Sem data" to groups.undated,
    )) {
        if (tasks.isEmpty()) continue
        val color = if (tasks === groups.overdue) MaterialTheme.colorScheme.error else Color.Unspecified
        Section(title, color) { TaskList(tasks, today) }
    }
}
