package com.example

import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.example.ui.MasroofiApp
import com.example.ui.viewmodel.MasroofiViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {
    private val viewModel: MasroofiViewModel by viewModels {
        MasroofiViewModel.Factory(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        val splashStartTimeMs = SystemClock.uptimeMillis()
        splashScreen.setKeepOnScreenCondition {
            val elapsed = SystemClock.uptimeMillis() - splashStartTimeMs
            (viewModel.themeState.value == null || !viewModel.uiState.value.isLoaded) &&
                elapsed < SPLASH_MAX_WAIT_MS
        }
        enableEdgeToEdge()
        setContent {
            LaunchedEffect(viewModel) {
                viewModel.uiState
                    .map { it.preferences.hideBalances }
                    .distinctUntilChanged()
                    .collect { hideBalances ->
                        if (hideBalances) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                    }
            }
            MasroofiApp(viewModel = viewModel)
        }
    }

    private companion object {
        const val SPLASH_MAX_WAIT_MS = 2500L
    }
}
