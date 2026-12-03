package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MasroofiApp
import com.example.ui.viewmodel.MasroofiViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MasroofiViewModel = viewModel(
                factory = MasroofiViewModel.Factory(applicationContext)
            )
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
}
