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
import com.example.presentation.categories.CategoriesScreen
import com.example.presentation.documents.DocumentsScreen
import com.example.presentation.home.HomeScreen
import com.example.presentation.home.HomeViewModel
import com.example.presentation.navigation.LiquidGlassBottomNavBar
import com.example.presentation.navigation.Screen
import com.example.presentation.search.SearchScreen
import com.example.presentation.search.SearchViewModel
import com.example.presentation.settings.SettingsScreen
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
class ReadmeScreenshotsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun readme_documents_light_screenshot() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val homeViewModel = HomeViewModel(application)

        composeTestRule.setContent {
            DocMindTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize()) {
                    DocumentsScreen(
                        homeViewModel = homeViewModel,
                        onNavigateToDocument = {},
                        onNavigateToSearch = {},
                        onNavigateToScanner = {},
                        onNavigateToSettings = {},
                        modifier = Modifier.fillMaxSize()
                    )
                    LiquidGlassBottomNavBar(
                        currentRoute = Screen.Documents.route,
                        onSelectTab = {},
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 14.dp)
                    )
                }
            }
        }

        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/readme_documents.png")
    }

    @Test
    fun readme_search_light_screenshot() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val searchViewModel = SearchViewModel(application)

        composeTestRule.setContent {
            DocMindTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize()) {
                    SearchScreen(
                        viewModel = searchViewModel,
                        onNavigateBack = {},
                        onNavigateToDocument = {},
                        modifier = Modifier.fillMaxSize()
                    )
                    LiquidGlassBottomNavBar(
                        currentRoute = Screen.Search.route,
                        onSelectTab = {},
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 14.dp)
                    )
                }
            }
        }

        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/readme_search.png")
    }

    @Test
    fun readme_categories_light_screenshot() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val homeViewModel = HomeViewModel(application)

        composeTestRule.setContent {
            DocMindTheme(darkTheme = false) {
                CategoriesScreen(
                    homeViewModel = homeViewModel,
                    onNavigateBack = {},
                    onCategoryClick = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/readme_categories.png")
    }

    @Test
    fun readme_settings_light_screenshot() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val homeViewModel = HomeViewModel(application)

        composeTestRule.setContent {
            DocMindTheme(darkTheme = false) {
                SettingsScreen(
                    homeViewModel = homeViewModel,
                    onNavigateBack = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/readme_settings.png")
    }
}
