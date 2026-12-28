package io.github.rya112.jeeves

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How long Android's file picker may stay open without asking again when it closes. */
private const val PICKER_LIMIT_MS = 2 * 60_000L

/**
 * Keeps the Finances tab closed until the person confirms, with biometrics or the phone's own PIN,
 * pattern or password. Android asks and checks; the app only gets the answer. It closes again when
 * the person leaves the app. It guards the screen: the file has no other encryption than Android's.
 */
class FinanceLock(
    context: Context,
    private val isOn: () -> Boolean,
) {
    private val keyguard = context.getSystemService(KeyguardManager::class.java)
    private var open by mutableStateOf(false)
    private var pickerOpenedAt: Long? = null
    private var onConfirmed: (() -> Unit)? = null

    /** Whether the phone has a screen lock; without one there is nothing to ask. */
    var deviceSecure by mutableStateOf(keyguard.isDeviceSecure)
        private set

    val closed: Boolean
        get() = isOn() && deviceSecure && !open

    /** Android's screen to confirm before the action, or `null` if there is nothing to confirm. */
    fun request(action: () -> Unit): Intent? {
        if (!isOn()) return null
        // Deprecated for androidx.biometric, which needs two permissions and does the same here: since
        // Android 10 this screen also takes biometrics.
        @Suppress("DEPRECATION")
        val screen = keyguard.createConfirmDeviceCredentialIntent("Finanças do Jeeves", "Confirme que é você.") ?: return null
        onConfirmed = action
        return screen
    }

    fun answer(confirmed: Boolean) {
        val action = onConfirmed
        onConfirmed = null
        if (!confirmed) return
        open = true
        action?.invoke()
    }

    /** Choosing a file, to back up or to import, is not leaving the app, unless it takes too long. */
    fun pickerOpened() {
        pickerOpenedAt = SystemClock.elapsedRealtime()
    }

    fun appShown() {
        deviceSecure = keyguard.isDeviceSecure
        pickerOpenedAt?.let { if (SystemClock.elapsedRealtime() - it > PICKER_LIMIT_MS) open = false }
        pickerOpenedAt = null
    }

    fun appHidden() {
        if (pickerOpenedAt == null) open = false
    }
}
