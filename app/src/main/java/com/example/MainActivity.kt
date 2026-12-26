package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppContainer
import com.example.ui.navigation.PosePilotApp
import com.example.ui.theme.PosePilotTheme
import com.example.ui.viewmodel.AppViewModel

class MainActivity : ComponentActivity() {

    private lateinit var appContainer: AppContainer
    private lateinit var appViewModel: AppViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appContainer = AppContainer(applicationContext)
        appViewModel = AppViewModel(appContainer)

        setContent {
            val prefs by appViewModel.preferences.collectAsStateWithLifecycle()
            PosePilotTheme(
                themeOption = prefs.themeOption,
                accentOption = prefs.accentOption
            ) {
                PosePilotApp(
                    container = appContainer,
                    appViewModel = appViewModel
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::appContainer.isInitialized) {
            appContainer.dispose()
        }
    }
}
