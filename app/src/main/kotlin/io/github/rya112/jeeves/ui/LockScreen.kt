package io.github.rya112.jeeves.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed

/** In the place of any screen of the Finances tab, while it is closed. Asks as soon as it is in sight. */
@Composable
fun LockScreen(ask: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) {
        // The tab closes when the app is hidden, and from there Android does not let it ask.
        lifecycle.withResumed { ask() }
    }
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
