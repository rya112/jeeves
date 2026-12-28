package io.github.rya112.jeeves.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.R
import io.github.rya112.jeeves.core.DayEvent
import io.github.rya112.jeeves.core.OpenBills
import io.github.rya112.jeeves.core.clock
import io.github.rya112.jeeves.core.daySummary
import io.github.rya112.jeeves.core.eventsOnDay
import io.github.rya112.jeeves.core.formatReadAt
import io.github.rya112.jeeves.core.greeting
import io.github.rya112.jeeves.core.groupTasksByDate
import io.github.rya112.jeeves.core.longDay
import io.github.rya112.jeeves.core.openBills
import io.github.rya112.jeeves.core.splitDay
import io.github.rya112.jeeves.core.timeUntil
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

/** The day's calendar and tasks, read-only, and how many bills there are to pay. */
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
    val due = tasks.overdue + tasks.today
    val bills = remember(model.finances, today) { openBills(model.finances, today) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painterResource(R.drawable.logo),
                contentDescription = null,
                Modifier.size(40.dp).rounded(Brand, 12).padding(3.dp),
            )
            Text(longDay(today), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (google != null) RefreshButton(model.loading, model::refresh)
        }
        Title(greeting(time))
        // Only sums up the day once it was read: "nothing today" must be true, also with the bills below.
        if (readAt != null && events != null && (events.isNotEmpty() || due.isNotEmpty() || bills.text == null)) {
            Lead(daySummary(events.size, due.size, tasks.overdue.size))
        }
    }
    model.readError?.let { error ->
        Column {
            Hint(
                error.reason.message + if (readAt != null) " Mostrando a leitura de ${formatReadAt(readAt, zone)}." else "",
            )
            LinkText("Ver conta Google") { go(Screen.GOOGLE) }
        }
    }
    if (bills.text != null || google == null) Bills(bills, showBills)
    if (events != null) Agenda(events, time)
    if (readAt != null) {
        val more = tasks.upcoming.size + tasks.undated.size
        Section("Tarefas") {
            if (due.isEmpty()) Hint("Nenhuma tarefa vence hoje.") else TaskList(due, today)
            if (more > 0) {
                LinkText(if (more == 1) "Ver mais 1 tarefa" else "Ver mais $more tarefas", Modifier.fillMaxWidth()) { go(Screen.TASKS) }
            }
        }
    }
    if (google == null) {
        Card {
            Text("Vincule o Google para ver também a agenda e as tarefas. O Jeeves só lê, nunca muda nada lá.")
            LinkGoogle("Vincular Google", model.linking, model.linkError, link)
        }
    }
}

/** Without names or amounts: this screen is outside the lock of Finances. */
@Composable
private fun Bills(
    bills: OpenBills,
    show: (YearMonth) -> Unit,
) = Section("Contas") {
    val since = bills.since
    if (since == null) {
        Hint("Nenhuma conta vence hoje.")
    } else {
        Text("${bills.text}.")
        LinkText("Ver em Finanças", Modifier.fillMaxWidth()) { show(since) }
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

@Composable
private fun Agenda(
    events: List<DayEvent>,
    time: LocalTime,
) {
    val day = splitDay(events, time)
    day.focus?.let { Focus(it, day.ongoing, time) }
    if (day.allDay.isNotEmpty()) {
        Section("O dia todo") {
            for (event in day.allDay) ListRow { Text(event.title) }
        }
    }
    if (day.later.isNotEmpty()) Section(if (day.focus != null) "Depois" else "Agenda") { EventList(day.later) }
    if (day.past.isNotEmpty()) Collapsible("Mais cedo (${day.past.size})") { EventList(day.past) }
    if (events.isEmpty()) Section("Agenda") { Hint("Nenhum compromisso hoje.") }
}

/** The event happening now, or the next one. */
@Composable
private fun Focus(
    event: DayEvent,
    ongoing: Boolean,
    time: LocalTime,
) {
    val start = event.startTime ?: return
    val color = MaterialTheme.colorScheme.onPrimary
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary, CardShape).padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(if (ongoing) "Agora" else "A seguir, ${timeUntil(time, start)}", color = color)
        Text(event.title, Modifier.semantics { heading() }, color = color, style = Type.focus)
        Text(
            clock(start) + event.endTime?.let { " às ${clock(it)}" }.orEmpty(),
            color = color,
            style = Type.lead.copy(fontWeight = FontWeight.SemiBold),
        )
    }
}
