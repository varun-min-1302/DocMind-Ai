package com.example.presentation.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.presentation.assistant.AssistantScreen
import com.example.presentation.assistant.AssistantViewModel
import com.example.presentation.categories.CategoriesScreen
import com.example.presentation.expiry.ExpiringDocumentsScreen
import com.example.presentation.home.HomeScreen
import com.example.presentation.home.HomeViewModel
import com.example.presentation.scanner.ScannerScreen
import com.example.presentation.search.SearchScreen
import com.example.presentation.search.SearchViewModel
import com.example.presentation.security.LockScreen
import com.example.presentation.settings.SettingsScreen
import com.example.presentation.viewer.DocumentViewerScreen
import com.example.presentation.viewer.DocumentViewerViewModel

sealed class Screen(
    val route: String,
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Home : Screen("home", "Vault", Icons.Filled.Home, Icons.Outlined.Home)
    data object Search : Screen("search", "Search", Icons.Filled.Search, Icons.Outlined.Search)
    data object Assistant : Screen("assistant", "AI Assistant", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome)
    data object Categories : Screen("categories", "Categories", Icons.Filled.Folder, Icons.Outlined.Folder)
    data object Settings : Screen("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

val bottomNavItems = listOf(
    Screen.Home,
    Screen.Search,
    Screen.Assistant,
    Screen.Categories,
    Screen.Settings
)

@Composable
fun MainAppNavigation(
    homeViewModel: HomeViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val isAppLocked by homeViewModel.securityManager.isAppLocked.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, homeViewModel.securityManager) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> homeViewModel.securityManager.lockIfAutoLockExpired()
                Lifecycle.Event.ON_STOP -> homeViewModel.securityManager.markAppBackgrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (isAppLocked) {
        LockScreen(securityManager = homeViewModel.securityManager)
        return
    }

    val showBottomBar = bottomNavItems.any { item ->
        currentRoute == item.route || (item == Screen.Search && currentRoute?.startsWith("search") == true)
    }

    Scaffold(
        modifier = modifier.testTag("main_app_scaffold"),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomNavItems.forEach { screen ->
                        val selected = currentRoute == screen.route ||
                                (screen == Screen.Search && currentRoute?.startsWith("search") == true)
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) screen.selectedIcon else screen.unselectedIcon,
                                    contentDescription = screen.title
                                )
                            },
                            label = { Text(screen.title) },
                            modifier = Modifier.testTag("nav_item_${screen.route}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    viewModel = homeViewModel,
                    onNavigateToDocument = { docId ->
                        navController.navigate("viewer/$docId")
                    },
                    onNavigateToCategory = { catId ->
                        navController.navigate("search?category=$catId")
                    },
                    onNavigateToSearch = { query ->
                        val queryParam = if (query.isNullOrBlank()) "" else "?query=$query"
                        navController.navigate("search$queryParam")
                    },
                    onNavigateToScanner = {
                        navController.navigate("scanner")
                    },
                    onNavigateToExpiring = {
                        navController.navigate("expiring")
                    },
                    onNavigateToSettings = {
                        navController.navigate(Screen.Settings.route)
                    }
                )
            }

            composable(
                route = "search?query={query}&category={category}",
                arguments = listOf(
                    navArgument("query") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("category") {
                        type = NavType.LongType
                        defaultValue = -1L
                    }
                )
            ) { backStackEntry ->
                val searchViewModel: SearchViewModel = viewModel()
                val queryArg = backStackEntry.arguments?.getString("query")
                val catArg = backStackEntry.arguments?.getLong("category")?.let { if (it > 0) it else null }

                SearchScreen(
                    viewModel = searchViewModel,
                    initialQuery = queryArg,
                    initialCategoryId = catArg,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToDocument = { docId ->
                        navController.navigate("viewer/$docId")
                    }
                )
            }

            composable(Screen.Assistant.route) {
                val assistantViewModel: AssistantViewModel = viewModel()
                AssistantScreen(
                    viewModel = assistantViewModel,
                    onNavigateToDocument = { docId ->
                        navController.navigate("viewer/$docId")
                    }
                )
            }

            composable(Screen.Categories.route) {
                CategoriesScreen(
                    homeViewModel = homeViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onCategoryClick = { catId ->
                        navController.navigate("search?category=$catId")
                    }
                )
            }

            composable(Screen.Settings.route) {
                SettingsScreen(
                    homeViewModel = homeViewModel,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "viewer/{docId}",
                arguments = listOf(navArgument("docId") { type = NavType.LongType })
            ) { backStackEntry ->
                val docId = backStackEntry.arguments?.getLong("docId") ?: 1L
                val context = LocalContext.current
                val viewerViewModel = viewModel<DocumentViewerViewModel>(
                    factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                            return DocumentViewerViewModel(
                                application = context.applicationContext as android.app.Application,
                                documentId = docId
                            ) as T
                        }
                    }
                )

                DocumentViewerScreen(
                    viewModel = viewerViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onAskAiAboutDoc = { prompt ->
                        navController.navigate(Screen.Assistant.route)
                    }
                )
            }

            composable("scanner") {
                ScannerScreen(
                    homeViewModel = homeViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onScanFinished = { newDocId ->
                        navController.navigate("viewer/$newDocId") {
                            popUpTo("scanner") { inclusive = true }
                        }
                    }
                )
            }

            composable("expiring") {
                ExpiringDocumentsScreen(
                    homeViewModel = homeViewModel,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToDocument = { docId ->
                        navController.navigate("viewer/$docId")
                    }
                )
            }
        }
    }
}
