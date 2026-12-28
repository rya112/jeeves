package io.github.rya112.jeeves

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.rya112.jeeves.ui.JeevesScreens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

class MainActivity : ComponentActivity() {
    private val model get() = (application as JeevesApp).model

    private val googleScreen =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { model.onGoogleScreenResult(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JeevesScreens(model, link = ::link)
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // The calendar and the tasks change outside the app: reads when opening and coming back.
                model.refresh()
                while (true) {
                    delay(15.seconds)
                    model.tick()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        model.lock.appShown()
    }

    override fun onStop() {
        super.onStop()
        // Turning the phone is not leaving.
        if (!isChangingConfigurations) model.lock.appHidden()
    }

    private fun link() {
        model.link(this) { googleScreen.launch(IntentSenderRequest.Builder(it).build()) }
    }
}
