package io.github.rya112.jeeves.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.R
import io.github.rya112.jeeves.core.DayEvent
import io.github.rya112.jeeves.core.DayLine
import io.github.rya112.jeeves.core.OpenBills
import io.github.rya112.jeeves.core.ReminderKind
import io.github.rya112.jeeves.core.Task
import io.github.rya112.jeeves.core.clock
import io.github.rya112.jeeves.core.dateLabel
import io.github.rya112.jeeves.core.dayLine
import io.github.rya112.jeeves.core.eventsOnDay
import io.github.rya112.jeeves.core.formatReadAt
import io.github.rya112.jeeves.core.greeting
import io.github.rya112.jeeves.core.groupTasksByDate
import io.github.rya112.jeeves.core.isOverdue
import io.github.rya112.jeeves.core.longDay
import io.github.rya112.jeeves.core.openBills
import io.github.rya112.jeeves.core.timeUntil
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

/** Google not linked yet: what the app is, and the one thing to do. */
@Composable
fun WelcomeScreen(
    model: AppModel,
    link: () -> Unit,
) {
    Banner()
    Column(
        Modifier.widthIn(max = 640.dp).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Title("Às suas ordens.")
            Lead("O Jeeves reúne a agenda e as tarefas do Google num lugar só. Ele só lê o Google, nunca muda nada lá.")
        }
        LinkGoogle("Vincular Google", model.linking, model.linkError, link)
        Hint(
            "O login é o do Android: o app não vê a sua senha. Na tela do Google, deixe marcadas a agenda e as tarefas. " +
                "Os dados ficam neste celular.",
        )
    }
}

/** The name and the butler side by side, also on narrow screens and with large text. */
@Composable
private fun Banner() =
    BoxWithConstraints(Modifier.fillMaxWidth().background(Brand)) {
        val nameSize = with(LocalDensity.current) { (maxWidth * 0.14f).coerceAtMost(56.dp).toSp() }
        val logoSize = (maxWidth * 0.38f).coerceAtMost(150.dp)
        Row(
            Modifier.fillMaxWidth().height(200.dp).padding(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                "Jeeves",
                color = Color.White,
                style = Type.title.copy(fontSize = nameSize, lineHeight = 1.em, letterSpacing = (-0.03).em),
            )
            Image(painterResource(R.drawable.logo), contentDescription = null, Modifier.size(logoSize))
        }
    }

@Composable
private fun Lead(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = Type.lead)

/** The day as one line, with the butler at the current time. The calendar and the tasks are read-only. */
@Composable
fun TodayScreen(
    model: AppModel,
    link: () -> Unit,
    go: (Screen) -> Unit,
    showBills: (YearMonth) -> Unit,
) {
    val google = model.google
    val today = model.now.toLocalDate()
    val time = model.now.toLocalTime()
    val zone = ZoneId.systemDefault()
    val readAt = google?.readAt
    val covered = google?.data?.eventsUntil?.let { today <= it } == true
    val events = if (google != null && covered) eventsOnDay(google.data.visibleEvents(model.settings.calendars), today, zone) else null
    val tasks = groupTasksByDate(google?.data?.tasks.orEmpty(), today)
    val bills = remember(model.finances, today) { openBills(model.finances, today) }
    val line = dayLine(events.orEmpty(), time, model.checkInToday())

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Title(greeting(time))
            Text(longDay(today), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (google != null) RefreshButton(model.loading, model::refresh)
    }
    model.readError?.let { error ->
        val showing = if (readAt != null) " Mostrando a leitura de ${formatReadAt(readAt, zone)}." else ""
        Row(
            Modifier.clickable(onClickLabel = "Ver conta Google", role = Role.Button) { go(Screen.GOOGLE) }.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) { Hint(error.reason.message + showing) }
            Icon(Icons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (line.allDay.isNotEmpty()) {
        Section("O dia todo") {
            for (event in line.allDay) Text(event.title)
        }
    }
    DayStops(line, time) {
        // Without a read, it cannot tell whether the time is free.
        val title = if (events != null) line.text else "Para hoje"
        ToDo(title, tasks.overdue + tasks.today, today, bills, tasksRead = readAt != null, alone = line.ongoing.isEmpty(), showBills)
    }
    val more = tasks.upcoming.size + tasks.undated.size
    if (more > 0) {
        Collapsible(if (more == 1) "Mais 1 tarefa" else "Mais $more tarefas") {
            if (tasks.upcoming.isNotEmpty()) Section("Próximas") { TaskList(tasks.upcoming, today) }
            if (tasks.undated.isNotEmpty()) Section("Sem data") { TaskList(tasks.undated, today) }
        }
    }
    if (readAt != null && model.readError == null) Hint("Lido do Google em ${formatReadAt(readAt, zone)}.")
    if (google == null) {
        Card {
            Text("Vincule o Google para ver também a agenda e as tarefas. O Jeeves só lê, nunca muda nada lá.")
            LinkGoogle("Vincular Google", model.linking, model.linkError, link)
        }
    }
}

/** From this many on, the events that are over start closed: now must stay in sight. */
private const val MANY_EARLIER = 3

@Composable
private fun DayStops(
    line: DayLine,
    time: LocalTime,
    toDo: @Composable () -> Unit,
) = Column {
    val earlier =
        line.earlier.map { event ->
            Stop(event.startTime?.let(::clock).orEmpty(), StopTime.OVER) { Event(event, over = true) }
        }
    val closed = earlier.size >= MANY_EARLIER
    if (closed) Collapsible("Mais cedo (${earlier.size})") { Line(earlier) }
    val before = if (closed) emptyList() else earlier
    val now =
        Stop("Agora", StopTime.NOW) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (event in line.ongoing) Focus(event, until = null)
                toDo()
            }
        }
    val ahead =
        line.ahead.map { (at, event) ->
            when {
                event == null -> Stop(clock(at), StopTime.AHEAD, { CheckInMark() }) { CheckIn() }
                event == line.next && line.ongoing.isEmpty() -> Stop(clock(at), StopTime.AHEAD) { Focus(event, timeUntil(time, at)) }
                else -> Stop(clock(at), StopTime.AHEAD) { Event(event) }
            }
        }
    Line(before + now + ahead)
}

@Composable
private fun CheckInMark() =
    Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
        Icon(Icons.Bell, contentDescription = null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
    }

@Composable
private fun CheckIn() =
    Column {
        Text(ReminderKind.EVENING.label)
        Hint("O Jeeves avisa se algo ficou em aberto.")
    }

@Composable
private fun Event(
    event: DayEvent,
    over: Boolean = false,
) = Column {
    Text(
        event.title,
        color = if (over) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
        style = if (over) Type.body else Type.strong,
    )
    val end = event.endTime
    if (end != null && !over) Hint("até ${clock(end)}")
}

/** The event happening now (without `until`), or the next one. */
@Composable
private fun Focus(
    event: DayEvent,
    until: String?,
) {
    val color = MaterialTheme.colorScheme.onPrimary
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary, CardShape).padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        if (until != null) Text(until, color = color, style = Type.hint)
        Text(event.title, Modifier.semantics { heading() }, color = color, style = Type.focus)
        event.endTime?.let { Text("até ${clock(it)}", color = color, style = Type.hint) }
    }
}

/**
 * The tasks and the bills of today and the overdue ones. The bills without names or amounts: this screen
 * is outside the lock of Finances.
 */
@Composable
private fun ToDo(
    title: String,
    tasks: List<Task>,
    today: LocalDate,
    bills: OpenBills,
    tasksRead: Boolean,
    alone: Boolean,
    showBills: (YearMonth) -> Unit,
) {
    val since = bills.since
    val nothing = tasks.isEmpty() && since == null
    if (nothing && !alone) return
    Column(
        Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.tertiaryContainer,
                CardShape,
            ).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        SectionTitle(title)
        if (nothing) Hint(if (tasksRead) "Nenhuma tarefa ou conta para hoje." else "Nenhuma conta para hoje.")
        for (task in tasks) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(task.title, Modifier.weight(1f))
                val color = if (task.isOverdue(today)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                task.due?.let { Text(dateLabel(it, today), color = color, style = Type.small.copy(fontWeight = FontWeight.SemiBold)) }
            }
        }
        if (since != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(
                        onClickLabel = "Ver em Finanças",
                        role = Role.Button,
                    ) { showBills(since) }
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(bills.text.orEmpty(), Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, style = Type.strong)
                Icon(Icons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun RefreshButton(
    loading: Boolean,
    onClick: () -> Unit,
) = IconButton(onClick, Modifier.rounded(MaterialTheme.colorScheme.surfaceContainer, 24), enabled = !loading) {
    // Android's "remove animations" also stops this one.
    val angle = if (loading) turning() else 0f
    Icon(Icons.Refresh, if (loading) "Lendo" else "Atualizar", Modifier.size(20.dp).rotate(angle))
}

@Composable
private fun turning(): Float {
    val angle by rememberInfiniteTransition(label = "refresh").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1000, easing = LinearEasing)),
        label = "angle",
    )
    return angle
}
