package com.loggym

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loggym.ui.LogGymApp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val openSessionRequests = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent?.getBooleanExtra(EXTRA_OPEN_SESSION, false) == true) {
            openSessionRequests.update { it + 1 }
            intent.removeExtra(EXTRA_OPEN_SESSION)
        }
        enableEdgeToEdge()
        setContent {
            val openSessionSignal by openSessionRequests.collectAsStateWithLifecycle()
            LogGymApp(
                openSessionSignal = openSessionSignal,
                onOpenSessionHandled = { openSessionRequests.value = 0 },
                onThemeApplied = { dark ->
                    val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_SESSION, false)) {
            openSessionRequests.update { it + 1 }
            intent.removeExtra(EXTRA_OPEN_SESSION)
        }
    }

    companion object {
        const val EXTRA_OPEN_SESSION = "com.loggym.extra.OPEN_SESSION"
    }
}
