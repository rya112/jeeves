package io.github.rya112.jeeves.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect

/** In the place of any screen of the Finances tab, while it is closed. Asks right away. */
@Composable
fun LockScreen(ask: () -> Unit) {
    LaunchedEffect(Unit) { ask() }
    Title("Finanças")
    Text("Para abrir, confirme com a biometria ou a senha do celular.")
    PrimaryButton("Desbloquear", onClick = ask)
}

/** No screenshots nor screen sharing, and nothing in the list of recent apps. */
@Composable
fun HideFromCaptures(on: Boolean) {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, on) {
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}
