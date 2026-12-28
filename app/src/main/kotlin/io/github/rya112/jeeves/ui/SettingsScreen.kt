package io.github.rya112.jeeves.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.BuildConfig
import io.github.rya112.jeeves.core.StoredGoogle
import io.github.rya112.jeeves.core.clock
import io.github.rya112.jeeves.core.isVisible

/** Page with the published versions: the app checks nothing, the browser is what opens it. */
private const val RELEASES_PAGE = "https://github.com/rya112/jeeves/releases"

/** What the app reads and when it reminds, each with its own screen. */
@Composable
fun SettingsScreen(
    model: AppModel,
    ask: (() -> Unit) -> Unit,
    go: (Screen) -> Unit,
) {
    val google = model.google
    val calendars = google?.data?.calendars.orEmpty()
    Title("Ajustes")
    Section("O que o Jeeves lê") {
        Setting(Icons.Account, "Conta Google", accountStatus(google)) { go(Screen.GOOGLE) }
        if (calendars.isNotEmpty()) {
            val visible = calendars.count { it.isVisible(model.settings.calendars) }
            val verb = if (calendars.size == 1) "aparece" else "aparecem"
            Setting(Icons.Calendar, "Calendários", "$visible de ${calendars.size} $verb no app") { go(Screen.GOOGLE) }
        }
    }
    Section("Quando ele avisa") {
        val reminders = model.settings.reminders
        val morning = reminders.morning?.takeIf { reminders.enabled }
        val evening = reminders.evening?.takeIf { reminders.enabled }
        Setting(Icons.Bell, "Resumo da manhã", morning?.let { "Todos os dias às ${clock(it)}" } ?: "Desligado") {
            go(Screen.REMINDERS)
        }
        Setting(Icons.Bell, "Check-in da noite", evening?.let { "Às ${clock(it)}, se algo ficou em aberto" } ?: "Desligado") {
            go(Screen.REMINDERS)
        }
    }
    Section("Privacidade") {
        val finances = model.settings.finances
        ProtectFinances(finances.protect) { on ->
            val change = { model.changeFinanceSettings(finances.copy(protect = on)) }
            if (on) change() else ask(change)
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer, CardShape)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SectionTitle("Só lê o Google, nunca muda nada lá")
        Text("Para criar ou concluir compromissos e tarefas, use os apps do Google. O que você lança em Finanças fica só neste celular.")
    }
    Version()
}

@Composable
private fun ProtectFinances(
    on: Boolean,
    onChange: (Boolean) -> Unit,
) = ListRow(Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange)) {
    Icon(Icons.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
        Text("Proteger Finanças", style = Type.strong)
        Hint("Pede a biometria ou a senha do celular para abrir, e impede capturas de tela.")
    }
    Switch(on, onCheckedChange = null)
}

/** The installed version; in published ones, the link to see if there is a newer one. */
@Composable
private fun Version() {
    val browser = LocalUriHandler.current
    val text = "Versão: ${BuildConfig.LABEL}"
    if (BuildConfig.LABEL.startsWith("v")) {
        LinkText("$text (ver se há uma mais nova)") { browser.openUri(RELEASES_PAGE) }
    } else {
        Hint(text)
    }
}

private fun accountStatus(google: StoredGoogle?): String =
    when {
        google == null -> "Não vinculada"
        google.needsReconnect -> "O Google pediu para vincular de novo"
        else -> "Vinculada: agenda e tarefas"
    }

@Composable
private fun Setting(
    icon: ImageVector,
    title: String,
    status: String,
    open: () -> Unit,
) = ListRow(Modifier.clickable(role = Role.Button, onClick = open)) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
        Text(title, style = Type.strong)
        Hint(status)
    }
    Icon(Icons.Next, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}
