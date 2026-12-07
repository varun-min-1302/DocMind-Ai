package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.ThemeMode
import com.example.presentation.home.HomeViewModel
import com.example.presentation.navigation.MainAppNavigation
import com.example.ui.theme.DocMindTheme

class MainActivity : FragmentActivity() {
    private val homeViewModel: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            homeViewModel.handleShareIntent(intent, isColdShare = isTaskRoot)
        }

        setContent {
            val appPreferences = remember { AppPreferences.getInstance(applicationContext) }
            val themeMode by appPreferences.themeMode.collectAsState()
            val dynamicColor by appPreferences.dynamicColor.collectAsState()
            val colorTheme by appPreferences.colorTheme.collectAsState()

            val isDark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            DocMindTheme(
                darkTheme = isDark,
                dynamicColor = dynamicColor,
                colorTheme = colorTheme,
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MainAppNavigation(homeViewModel = homeViewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        homeViewModel.handleShareIntent(intent, isColdShare = false)
    }
}
