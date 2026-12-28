package io.github.rya112.jeeves.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.rya112.jeeves.AppModel
import io.github.rya112.jeeves.BackupStep
import io.github.rya112.jeeves.core.Backup
import io.github.rya112.jeeves.core.MIN_PASSWORD
import io.github.rya112.jeeves.core.backupStatus
import io.github.rya112.jeeves.core.summary

private const val ANY_FILE = "application/octet-stream"

/**
 * Android's file pickers, which outlive the Backup screen: it may be locked when they answer.
 * Returns what opens the one to choose a backup.
 */
@Composable
fun rememberBackupPickers(model: AppModel): () -> Unit {
    val backups = model.backups
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ANY_FILE), backups::save)
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), backups::choose)
    val step = backups.step
    LaunchedEffect(step) {
        if (step is BackupStep.Sealed && !step.picking) {
            backups.picking()
            model.lock.pickerOpened()
            save.launch("jeeves-financas-${step.created}.backup")
        }
    }
    return {
        model.lock.pickerOpened()
        // Some apps that keep files do not know what kind this one is.
        choose.launch(arrayOf("*/*"))
    }
}

/** Makes a backup, restores one, and deletes everything. */
@Composable
fun BackupScreen(
    model: AppModel,
    ask: (() -> Unit) -> Unit,
    choose: () -> Unit,
    close: () -> Unit,
) {
    val backups = model.backups
    val today = model.now.toLocalDate()
    LinkText("← Finanças", color = MaterialTheme.colorScheme.onSurfaceVariant, onClick = close)
    Title("Backup")
    // What is on the screen before this one says why, if the records cannot be read.
    if (!model.financesRefused) Text(backupStatus(model.settings.backup, !model.finances.isEmpty, today).text)
    if (backups.saved) Text("Backup salvo.", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.strong)
    backups.problem?.let { Problem(it.message) }
    var failed by rememberSaveable { mutableStateOf(false) }
    if (failed) model.financeProblem?.let { Problem(it.message) }

    when (val step = backups.step) {
        BackupStep.Idle -> {
            if (!model.financesRefused && !model.finances.isEmpty) {
                MakeBackup { password -> ask { backups.seal(Backup(today, model.finances), password) } }
            }
            Card {
                SectionTitle("Restaurar")
                Text("Escolha o arquivo do backup. Antes de mudar algo, o Jeeves mostra o que há nele.")
                SecondaryButton("Escolher arquivo", Modifier.fillMaxWidth(), onClick = choose)
            }
            if (model.financesRefused || !model.finances.isEmpty) DeleteAll { failed = !model.deleteFinances() }
        }

        BackupStep.Working, is BackupStep.Sealed -> {
            Text("Um momento. Isso pode levar alguns segundos.", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }

        is BackupStep.Locked -> {
            OpenBackup(backups::open, backups::cancel)
        }

        is BackupStep.Opened -> {
            Card {
                SectionTitle("Restaurar este backup?")
                Text(step.backup.summary())
                if (model.financesRefused) {
                    Text("Ele entra no lugar do arquivo que não pôde ser lido.")
                } else if (!model.finances.isEmpty) {
                    Text(
                        "Os dados que estão neste celular (lançamentos: ${model.finances.entries.size}) serão substituídos. Não dá para desfazer.",
                    )
                }
                PrimaryButton("Restaurar") {
                    failed = !model.restore(step.backup)
                    if (!failed) {
                        backups.cancel()
                        close()
                    }
                }
                SecondaryButton("Cancelar", Modifier.fillMaxWidth(), onClick = backups::cancel)
            }
        }
    }
}

@Composable
private fun MakeBackup(make: (String) -> Unit) =
    Card {
        // Not saveable: Android would write the password to its own files.
        val password = remember { TextFieldState() }
        val again = remember { TextFieldState() }
        var visible by remember { mutableStateOf(false) }
        SectionTitle("Fazer backup")
        Text("O Jeeves cifra os dados com uma senha, e você escolhe onde guardar o arquivo, no Google Drive por exemplo.")
        Text("Sem a senha, ninguém abre o backup, nem o Jeeves. Se você a esquecer, não há como recuperar.", style = Type.strong)
        PasswordField("Senha do backup", password, visible)
        PasswordField("Repita a senha", again, visible)
        LinkText(if (visible) "Ocultar senha" else "Mostrar senha") { visible = !visible }
        val missing =
            when {
                password.text.length < MIN_PASSWORD -> "Use pelo menos $MIN_PASSWORD caracteres. Uma frase é mais fácil de lembrar."
                password.text.toString() != again.text.toString() -> "Repita a mesma senha."
                else -> null
            }
        PrimaryButton("Escolher onde salvar", enabled = missing == null) { make(password.text.toString()) }
        if (missing != null) Hint(missing)
    }

@Composable
private fun OpenBackup(
    open: (String) -> Unit,
    cancel: () -> Unit,
) = Card {
    val password = remember { TextFieldState() }
    var visible by remember { mutableStateOf(false) }
    SectionTitle("Senha do backup")
    PasswordField("Senha", password, visible)
    LinkText(if (visible) "Ocultar senha" else "Mostrar senha") { visible = !visible }
    PrimaryButton("Abrir backup", enabled = password.text.isNotEmpty()) { open(password.text.toString()) }
    SecondaryButton("Cancelar", Modifier.fillMaxWidth(), onClick = cancel)
}

/** The keyboard does not learn what is typed here, and it cannot be copied. */
@Composable
private fun PasswordField(
    label: String,
    password: TextFieldState,
    visible: Boolean,
) = OutlinedSecureTextField(
    state = password,
    modifier = Modifier.fillMaxWidth(),
    label = { Text(label) },
    textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
)

@Composable
private fun DeleteAll(delete: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    Section("Apagar tudo") {
        Hint("Apaga deste celular todos os dados de finanças. Os arquivos de backup que você guardou continuam onde estão.")
        SecondaryButton("Apagar dados de finanças", Modifier.fillMaxWidth()) { asking = true }
    }
    if (asking) {
        Confirm("Apagar todos os dados de finanças?", "Sem um backup, não dá para desfazer.", "Apagar tudo", { asking = false }, delete)
    }
}
