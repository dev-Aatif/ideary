package com.ideary.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ideary.app.core.model.ThemeMode
import com.ideary.app.presentation.MainScreen
import com.ideary.app.presentation.MainViewModel
import com.ideary.app.presentation.state.MainUiIntent
import com.ideary.app.presentation.theme.IdearyTheme

/**
 * MainActivity is the sole entry point activity for Ideary.
 * Directly launches into the main UI stream without intermediate splash or onboarding screens.
 * Dynamically binds [IdearyTheme] and edge-to-edge system bar contrast to user theme selection.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.provideFactory(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            // Observe only preferences at the root so keystrokes in inputText do not recompose IdearyTheme.
            val preferences by viewModel.preferencesState.collectAsStateWithLifecycle()

            val darkTheme = when (preferences.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            IdearyTheme(
                darkTheme = darkTheme,
                dynamicColor = preferences.dynamicColor
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen(viewModel = viewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("text/plain", ignoreCase = true) == true) {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                    if (!sharedText.isNullOrEmpty()) {
                        viewModel.onIntent(MainUiIntent.SetArchiveView(false))
                        viewModel.onIntent(MainUiIntent.UpdateInput(sharedText))
                    }
                }
            }
            ACTION_NEW_TASK -> {
                viewModel.onIntent(MainUiIntent.SetArchiveView(false))
                viewModel.onIntent(MainUiIntent.SetInputMode(isTask = true))
            }
            ACTION_NEW_IDEA -> {
                viewModel.onIntent(MainUiIntent.SetArchiveView(false))
                viewModel.onIntent(MainUiIntent.SetInputMode(isTask = false))
            }
        }
    }

    companion object {
        const val ACTION_NEW_IDEA = "com.ideary.app.ACTION_NEW_IDEA"
        const val ACTION_NEW_TASK = "com.ideary.app.ACTION_NEW_TASK"
    }
}
