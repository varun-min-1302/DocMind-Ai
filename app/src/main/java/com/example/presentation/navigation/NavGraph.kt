package com.example.presentation.navigation

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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

import android.net.Uri
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.outlined.Description
import com.example.presentation.documents.DocumentsScreen

sealed class Screen(
    val route: String,
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Home : Screen("home", "Home", Icons.Filled.Home, Icons.Outlined.Home)
    data object Documents : Screen("documents", "Documents", Icons.Filled.Description, Icons.Outlined.Description)
    data object Search : Screen("search", "Search", Icons.Filled.Search, Icons.Outlined.Search)
    data object Assistant : Screen("assistant", "AI", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome)
    data object Categories : Screen("categories", "Categories", Icons.Filled.Folder, Icons.Outlined.Folder)
    data object Settings : Screen("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

val bottomNavItems = listOf(
    Screen.Home,
    Screen.Documents,
    Screen.Search,
    Screen.Assistant
)

@OptIn(ExperimentalLayoutApi::class)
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

    val showNav = bottomNavItems.any { item ->
        currentRoute == item.route ||
                (item == Screen.Search && currentRoute?.startsWith("search") == true) ||
                (item == Screen.Assistant && currentRoute?.startsWith("assistant") == true)
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().testTag("main_app_scaffold")) {
        val isExpandedLayout = maxWidth >= 600.dp

        if (isExpandedLayout) {
            // Adaptive wide layout: NavigationRail on leading side
            Row(modifier = Modifier.fillMaxSize()) {
                if (showNav) {
                    NavigationRail(
                        modifier = Modifier.testTag("main_app_nav_rail")
                    ) {
                        bottomNavItems.forEach { screen ->
                            val selected = currentRoute == screen.route ||
                                    (screen == Screen.Search && currentRoute?.startsWith("search") == true) ||
                                    (screen == Screen.Assistant && currentRoute?.startsWith("assistant") == true)
                            NavigationRailItem(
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
                                label = { Text(screen.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag("nav_item_${screen.route}")
                            )
                        }
                    }
                }

                AppNavHost(
                    navController = navController,
                    homeViewModel = homeViewModel,
                    modifier = Modifier.weight(1f).fillMaxSize()
                )
            }
        } else {
            // Standard compact phone layout: NavigationBar at bottom
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (showNav && !WindowInsets.isImeVisible) {
                        NavigationBar {
                            bottomNavItems.forEach { screen ->
                                val selected = currentRoute == screen.route ||
                                        (screen == Screen.Search && currentRoute?.startsWith("search") == true) ||
                                        (screen == Screen.Assistant && currentRoute?.startsWith("assistant") == true)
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
                                    label = {
                                        Text(
                                            text = screen.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.5.sp,
                                                letterSpacing = 0.sp
                                            )
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_item_${screen.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                AppNavHost(
                    navController = navController,
                    homeViewModel = homeViewModel,
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}

@Composable
private fun AppNavHost(
    navController: androidx.navigation.NavHostController,
    homeViewModel: HomeViewModel,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = Screen.Home.route,
        modifier = modifier
    ) {
        composable(Screen.Home.route) {
            HomeScreen(
                viewModel = homeViewModel,
                onNavigateToDocument = { docId ->
                    navController.navigate("viewer/$docId")
                },
                onNavigateToCategory = { catId ->
                    navController.navigate("search?query=&category=$catId")
                },
                onNavigateToSearch = { query ->
                    val q = query?.trim() ?: ""
                    navController.navigate("search?query=$q&category=-1")
                },
                onNavigateToScanner = {
                    navController.navigate("scanner")
                },
                onNavigateToExpiring = {
                    navController.navigate("expiring")
                },
                onNavigateToSettings = {
                    navController.navigate(Screen.Settings.route)
                },
                onNavigateToAssistant = {
                    navController.navigate(Screen.Assistant.route)
                },
                onNavigateToDocuments = {
                    navController.navigate(Screen.Documents.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }

        composable(Screen.Documents.route) {
            DocumentsScreen(
                homeViewModel = homeViewModel,
                onNavigateToDocument = { docId ->
                    navController.navigate("viewer/$docId")
                },
                onNavigateToSearch = { query ->
                    val q = query?.trim() ?: ""
                    navController.navigate("search?query=$q&category=-1")
                },
                onNavigateToScanner = {
                    navController.navigate("scanner")
                },
                onNavigateToSettings = {
                    navController.navigate(Screen.Settings.route)
                },
                onNavigateBack = {
                    if (navController.previousBackStackEntry != null) {
                        navController.popBackStack()
                    } else {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Home.route) { inclusive = false }
                        }
                    }
                }
            )
        }

        composable(
            route = "search"
        ) {
            val searchViewModel: SearchViewModel = viewModel()
            SearchScreen(
                viewModel = searchViewModel,
                initialQuery = null,
                initialCategoryId = null,
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Screen.Home.route)
                    }
                },
                onNavigateToDocument = { docId ->
                    navController.navigate("viewer/$docId")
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
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Screen.Home.route)
                    }
                },
                onNavigateToDocument = { docId ->
                    navController.navigate("viewer/$docId")
                }
            )
        }

        composable(
            route = "assistant?prompt={prompt}",
            arguments = listOf(
                navArgument("prompt") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val promptArg = backStackEntry.arguments?.getString("prompt")?.let { Uri.decode(it) }
            val assistantViewModel: AssistantViewModel = viewModel()
            AssistantScreen(
                viewModel = assistantViewModel,
                initialPrompt = promptArg,
                onNavigateToDocument = { docId ->
                    navController.navigate("viewer/$docId")
                }
            )
        }

        composable(Screen.Categories.route) {
            CategoriesScreen(
                homeViewModel = homeViewModel,
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Screen.Home.route)
                    }
                },
                onCategoryClick = { catId ->
                    navController.navigate("search?query=&category=$catId")
                }
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                homeViewModel = homeViewModel,
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Screen.Home.route)
                    }
                }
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
                onNavigateToDocument = { targetDocId ->
                    navController.navigate("viewer/$targetDocId")
                },
                onAskAiAboutDoc = { prompt ->
                    navController.navigate("assistant?prompt=${Uri.encode(prompt)}")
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

