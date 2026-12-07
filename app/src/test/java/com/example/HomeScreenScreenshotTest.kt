package com.example

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.presentation.assistant.AssistantScreen
import com.example.presentation.assistant.AssistantViewModel
import com.example.presentation.home.HomeScreen
import com.example.presentation.home.HomeViewModel
import com.example.presentation.navigation.LiquidGlassBottomNavBar
import com.example.presentation.navigation.Screen
import com.example.ui.theme.DocMindTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class HomeScreenScreenshotTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun home_screen_redesign_screenshot() {
    val application = ApplicationProvider.getApplicationContext<Application>()
    val viewModel = HomeViewModel(application)

    composeTestRule.setContent {
      DocMindTheme(darkTheme = true) {
        Box(modifier = Modifier.fillMaxSize()) {
          HomeScreen(
            viewModel = viewModel,
            onNavigateToDocument = {},
            onNavigateToCategory = {},
            onNavigateToSearch = {},
            onNavigateToScanner = {},
            onNavigateToExpiring = {},
            onNavigateToSettings = {},
            modifier = Modifier.fillMaxSize()
          )
          LiquidGlassBottomNavBar(
            currentRoute = Screen.Home.route,
            onSelectTab = {},
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .navigationBarsPadding()
              .padding(bottom = 14.dp)
          )
        }
      }
    }

    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/home_screen_redesign.png")
  }

  @Test
  fun home_screen_swiss_light_screenshot() {
    val application = ApplicationProvider.getApplicationContext<Application>()
    val viewModel = HomeViewModel(application)

    composeTestRule.setContent {
      DocMindTheme(darkTheme = false) {
        Box(modifier = Modifier.fillMaxSize()) {
          HomeScreen(
            viewModel = viewModel,
            onNavigateToDocument = {},
            onNavigateToCategory = {},
            onNavigateToSearch = {},
            onNavigateToScanner = {},
            onNavigateToExpiring = {},
            onNavigateToSettings = {},
            modifier = Modifier.fillMaxSize()
          )
          LiquidGlassBottomNavBar(
            currentRoute = Screen.Home.route,
            onSelectTab = {},
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .navigationBarsPadding()
              .padding(bottom = 14.dp)
          )
        }
      }
    }

    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/home_screen_swiss_light.png")
  }

  @Test
  fun assistant_compact_chatbox_screenshot() {
    val application = ApplicationProvider.getApplicationContext<Application>()
    val assistantViewModel = AssistantViewModel(application)

    composeTestRule.setContent {
      DocMindTheme(darkTheme = false) {
        Box(modifier = Modifier.fillMaxSize()) {
          AssistantScreen(
            viewModel = assistantViewModel,
            onNavigateToDocument = {},
            onNavigateBack = {},
            modifier = Modifier.fillMaxSize()
          )
          LiquidGlassBottomNavBar(
            currentRoute = Screen.Assistant.route,
            onSelectTab = {},
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .navigationBarsPadding()
              .padding(bottom = 14.dp)
          )
        }
      }
    }

    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/assistant_compact_chatbox.png")
  }
}
