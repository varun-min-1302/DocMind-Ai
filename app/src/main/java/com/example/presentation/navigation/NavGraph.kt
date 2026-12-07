package com.example.presentation.navigation

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.presentation.assistant.AssistantScreen
import com.example.presentation.assistant.AssistantViewModel
import com.example.presentation.categories.CategoriesScreen
import com.example.presentation.categories.CategoryDocumentsScreen
import com.example.presentation.documents.DocumentsScreen
import com.example.presentation.expiry.ExpiringDocumentsScreen
import com.example.presentation.home.HomeScreen
import com.example.presentation.home.HomeViewModel
import com.example.presentation.scanner.ScannerScreen
import com.example.presentation.search.SearchScreen
import com.example.presentation.search.SearchViewModel
import com.example.presentation.security.LockScreen
import com.example.presentation.settings.SettingsScreen
import com.example.presentation.share.ShareImportBottomSheet
import com.example.presentation.viewer.DocumentViewerScreen
import com.example.presentation.viewer.DocumentViewerViewModel
import com.example.ui.theme.SwissArchival

sealed class Screen(
    val route: String,
    val title: String,
    val shortLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    data object Home : Screen("home", "Home", "Home", Icons.Filled.Home, Icons.Outlined.Home)
    data object Documents : Screen("documents", "Documents", "Docs", Icons.Filled.Description, Icons.Outlined.Description)
    data object Search : Screen("search", "Search", "Search", Icons.Filled.Search, Icons.Outlined.Search)
    data object Assistant : Screen("assistant", "AI", "Ask AI", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome)
    data object Categories : Screen("categories", "Categories", "Folders", Icons.Filled.Folder, Icons.Outlined.Folder)
    data object Settings : Screen("settings", "Settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

val bottomNavItems = listOf(
    Screen.Home,
    Screen.Documents,
    Screen.Search,
    Screen.Assistant
)

private const val MAIN_TABS_ROUTE = "main_tabs"

private fun NavHostController.safeNavigate(
    route: String,
    builder: NavOptionsBuilder.() -> Unit = {}
) {
    runCatching {
        navigate(route, builder)
    }
}

private fun NavHostController.safePopBackStack(fallbackRoute: String = MAIN_TABS_ROUTE) {
    val currentState = currentBackStackEntry?.lifecycle?.currentState
    if (currentState != null && !currentState.isAtLeast(Lifecycle.State.STARTED)) return
    if (previousBackStackEntry != null) {
        runCatching { popBackStack() }
    } else if (currentBackStackEntry?.destination?.route != fallbackRoute) {
        safeNavigate(fallbackRoute) {
            popUpTo(graph.findStartDestination().id) { inclusive = false }
            launchSingleTop = true
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainAppNavigation(
    homeViewModel: HomeViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    // Hoist primary tab ViewModels so switching Home/Docs/Search/AI never allocates DB/Keystore on transition frames
    val searchViewModel: SearchViewModel = viewModel()
    val assistantViewModel: AssistantViewModel = viewModel()

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    var activeTabRoute by rememberSaveable { mutableStateOf(Screen.Home.route) }
    val isAppLocked by homeViewModel.securityManager.isAppLocked.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    val switchTab: (String) -> Unit = remember(navController) {
        { targetRoute ->
            activeTabRoute = targetRoute
            if (navController.currentBackStackEntry?.destination?.route != MAIN_TABS_ROUTE) {
                runCatching {
                    navController.popBackStack(MAIN_TABS_ROUTE, inclusive = false)
                }
            }
        }
    }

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

    val shareImportState by homeViewModel.shareImportState.collectAsState()
    val categories by homeViewModel.categories.collectAsState()

    shareImportState?.let { state ->
        ShareImportBottomSheet(
            state = state,
            categories = categories,
            onCreateCategory = { name -> homeViewModel.createCategory(name) },
            onConfirm = { targetCategoryId ->
                homeViewModel.confirmShareImport(targetCategoryId) { catId, _ ->
                    navController.safeNavigate("category/$catId")
                }
            },
            onCancel = { activity ->
                homeViewModel.clearShareImport(activity)
            }
        )
    }

    val showNav = currentRoute == null || currentRoute == MAIN_TABS_ROUTE
    val effectiveNavRoute = if (showNav) activeTabRoute else currentRoute

    val swiss = SwissArchival.palette
    val isImeVisible = WindowInsets.isImeVisible

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(swiss.canvas)
            .testTag("main_app_scaffold")
    ) {
        val isExpandedLayout = maxWidth >= 600.dp

        if (isExpandedLayout) {
            Row(modifier = Modifier.fillMaxSize().background(swiss.canvas)) {
                if (showNav) {
                    NavigationRail(
                        containerColor = swiss.paper,
                        contentColor = swiss.ink,
                        modifier = Modifier.testTag("main_app_nav_rail")
                    ) {
                        bottomNavItems.forEach { screen ->
                            val selected = effectiveNavRoute == screen.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { switchTab(screen.route) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = swiss.accent,
                                    selectedTextColor = swiss.ink,
                                    indicatorColor = swiss.accentSubtle,
                                    unselectedIconColor = swiss.inkMuted,
                                    unselectedTextColor = swiss.inkMuted,
                                ),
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
                    searchViewModel = searchViewModel,
                    assistantViewModel = assistantViewModel,
                    activeTabRoute = activeTabRoute,
                    onSelectTab = switchTab,
                    modifier = Modifier.weight(1f).fillMaxSize()
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(swiss.canvas)
            ) {
                AppNavHost(
                    navController = navController,
                    homeViewModel = homeViewModel,
                    searchViewModel = searchViewModel,
                    assistantViewModel = assistantViewModel,
                    activeTabRoute = activeTabRoute,
                    onSelectTab = switchTab,
                    modifier = Modifier.fillMaxSize()
                )

                AnimatedVisibility(
                    visible = showNav && !isImeVisible,
                    enter = slideInVertically(
                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                        initialOffsetY = { it }
                    ) + fadeIn(tween(150)),
                    exit = slideOutVertically(
                        animationSpec = tween(150, easing = FastOutSlowInEasing),
                        targetOffsetY = { it }
                    ) + fadeOut(tween(120)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 14.dp)
                ) {
                    LiquidGlassBottomNavBar(
                        currentRoute = effectiveNavRoute,
                        onSelectTab = { screen -> switchTab(screen.route) }
                    )
                }
            }
        }
    }
}

/**
 * Fixed-bounds centered Liquid Glass floating pill navigation bar.
 * Keeping the outer capsule fixed at 308dp eliminates outer shadow & border re-rasterization
 * during tab switches, while inner tab weights & pill fills animate smoothly at 60-120fps.
 */
@Composable
internal fun LiquidGlassBottomNavBar(
    currentRoute: String?,
    onSelectTab: (Screen) -> Unit,
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    val isDark = swiss.isDark

    val glassBodyBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xDB282725),
                    Color(0xCC181715),
                    Color(0xD4141312)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xE8FFFFFF),
                    Color(0xD4F6F3EC),
                    Color(0xDCEEEAE0)
                )
            )
        }
    }

    val specularRimBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.34f),
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.16f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.95f),
                    Color(0xFFDFDCD3).copy(alpha = 0.7f),
                    Color.White.copy(alpha = 0.65f)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .width(308.dp)
            .height(56.dp)
    ) {
        // Static hardware-cached outer glass body & shadow layer so inner tab animations never re-rasterize the shadow
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer()
                .shadow(
                    elevation = if (isDark) 16.dp else 12.dp,
                    shape = RoundedCornerShape(999.dp),
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.50f else 0.12f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.50f else 0.14f)
                )
                .clip(RoundedCornerShape(999.dp))
                .background(brush = glassBodyBrush)
                .border(width = 1.dp, brush = specularRimBrush, shape = RoundedCornerShape(999.dp))
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer()
                .clip(RoundedCornerShape(999.dp))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            bottomNavItems.forEach { screen ->
                key(screen.route) {
                    val selected = currentRoute == screen.route ||
                            (screen == Screen.Search && currentRoute?.startsWith("search") == true) ||
                            (screen == Screen.Assistant && currentRoute?.startsWith("assistant") == true)

                    val itemWeight by animateFloatAsState(
                        targetValue = if (selected) 1.75f else 0.85f,
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = 520f),
                        label = "tabWeight"
                    )
                    val pillColor by animateColorAsState(
                        targetValue = when {
                            selected && isDark -> Color.White.copy(alpha = 0.14f)
                            selected && !isDark -> Color.White.copy(alpha = 0.90f)
                            else -> Color.Transparent
                        },
                        animationSpec = tween(durationMillis = 150),
                        label = "pillColor"
                    )
                    val iconTint by animateColorAsState(
                        targetValue = if (selected) {
                            if (isDark) Color.White else swiss.ink
                        } else {
                            if (isDark) Color(0xFFBDBAB2) else swiss.inkSecondary
                        },
                        animationSpec = tween(durationMillis = 140),
                        label = "iconTint"
                    )

                    val interactionSource = remember(screen.route) { MutableInteractionSource() }

                    Box(
                        modifier = Modifier
                            .weight(itemWeight)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .background(pillColor)
                            .then(
                                if (selected) {
                                    Modifier.border(
                                        width = 0.85.dp,
                                        color = if (isDark) Color.White.copy(alpha = 0.24f) else swiss.hairline,
                                        shape = RoundedCornerShape(999.dp)
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onSelectTab(screen) }
                            )
                            .padding(horizontal = 8.dp)
                            .testTag("nav_item_${screen.route}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) screen.selectedIcon else screen.unselectedIcon,
                                contentDescription = screen.title,
                                tint = if (selected && screen == Screen.Assistant) swiss.accent else iconTint,
                                modifier = Modifier.size(20.dp)
                            )
                            AnimatedVisibility(
                                visible = selected,
                                enter = expandHorizontally(
                                    animationSpec = tween(170, easing = FastOutSlowInEasing),
                                    expandFrom = Alignment.Start
                                ) + fadeIn(tween(130)),
                                exit = shrinkHorizontally(
                                    animationSpec = tween(130, easing = FastOutSlowInEasing),
                                    shrinkTowards = Alignment.Start
                                ) + fadeOut(tween(80))
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = screen.shortLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        softWrap = false,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = (-0.1).sp,
                                            color = if (isDark) Color.White else swiss.ink
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RetainedTabsHost(
    activeTabRoute: String,
    navController: NavHostController,
    homeViewModel: HomeViewModel,
    searchViewModel: SearchViewModel,
    assistantViewModel: AssistantViewModel,
    onSelectTab: (String) -> Unit
) {
    val composedTabs = remember { mutableStateMapOf(Screen.Home.route to true) }

    // Ensure any newly tapped tab is mounted right away
    composedTabs[activeTabRoute] = true

    // Warm inactive tabs sequentially during idle frames after Home settles so first tap is instant
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(220)
        val warmOrder = listOf(Screen.Documents.route, Screen.Search.route, Screen.Assistant.route)
        for (route in warmOrder) {
            if (composedTabs[route] != true) {
                composedTabs[route] = true
                kotlinx.coroutines.delay(80)
            }
        }
    }

    BackHandler(enabled = activeTabRoute != Screen.Home.route) {
        onSelectTab(Screen.Home.route)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        bottomNavItems.forEach { tab ->
            key(tab.route) {
                if (composedTabs[tab.route] == true) {
                    val isSelected = activeTabRoute == tab.route
                    val alpha by animateFloatAsState(
                        targetValue = if (isSelected) 1f else 0f,
                        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                        label = "tabAlpha_${tab.route}"
                    )

                    Layout(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (isSelected) 1f else 0f),
                        content = {
                            when (tab) {
                                Screen.Home -> HomeScreen(
                                    viewModel = homeViewModel,
                                    onNavigateToDocument = { docId ->
                                        if (docId > 0L) navController.safeNavigate("viewer/$docId")
                                    },
                                    onNavigateToCategory = { catId ->
                                        if (catId > 0L) navController.safeNavigate("category/$catId")
                                    },
                                    onNavigateToCategories = {
                                        navController.safeNavigate(Screen.Categories.route)
                                    },
                                    onNavigateToSearch = { query ->
                                        if (query.isNullOrBlank()) {
                                            onSelectTab(Screen.Search.route)
                                        } else {
                                            val encoded = Uri.encode(query.trim())
                                            navController.safeNavigate("search?query=$encoded&category=-1")
                                        }
                                    },
                                    onNavigateToScanner = {
                                        navController.safeNavigate("scanner")
                                    },
                                    onNavigateToExpiring = {
                                        navController.safeNavigate("expiring")
                                    },
                                    onNavigateToSettings = {
                                        navController.safeNavigate(Screen.Settings.route)
                                    },
                                    onNavigateToAssistant = {
                                        onSelectTab(Screen.Assistant.route)
                                    },
                                    onNavigateToDocuments = {
                                        onSelectTab(Screen.Documents.route)
                                    }
                                )

                                Screen.Documents -> DocumentsScreen(
                                    homeViewModel = homeViewModel,
                                    isTabActive = isSelected,
                                    onNavigateToDocument = { docId ->
                                        if (docId > 0L) navController.safeNavigate("viewer/$docId")
                                    },
                                    onNavigateToSearch = { query ->
                                        if (query.isNullOrBlank()) {
                                            onSelectTab(Screen.Search.route)
                                        } else {
                                            val encoded = Uri.encode(query.trim())
                                            navController.safeNavigate("search?query=$encoded&category=-1")
                                        }
                                    },
                                    onNavigateToScanner = {
                                        navController.safeNavigate("scanner")
                                    },
                                    onNavigateToSettings = {
                                        navController.safeNavigate(Screen.Settings.route)
                                    },
                                    onNavigateBack = {
                                        onSelectTab(Screen.Home.route)
                                    }
                                )

                                Screen.Search -> SearchScreen(
                                    viewModel = searchViewModel,
                                    initialQuery = null,
                                    initialCategoryId = null,
                                    onNavigateBack = { onSelectTab(Screen.Home.route) },
                                    onNavigateToDocument = { docId ->
                                        if (docId > 0L) navController.safeNavigate("viewer/$docId")
                                    }
                                )

                                Screen.Assistant -> AssistantScreen(
                                    viewModel = assistantViewModel,
                                    initialPrompt = null,
                                    initialDocumentId = null,
                                    onNavigateBack = { onSelectTab(Screen.Home.route) },
                                    onNavigateToDocument = { docId ->
                                        if (docId > 0L) navController.safeNavigate("viewer/$docId")
                                    }
                                )

                                else -> Unit
                            }
                        }
                    ) { measurables, constraints ->
                        val placeables = measurables.map { it.measure(constraints) }
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            // Read alpha only inside placement so fade skips Composition & Measure entirely
                            if (alpha > 0.001f) {
                                placeables.forEach { placeable ->
                                    placeable.placeWithLayer(0, 0) {
                                        this.alpha = alpha
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppNavHost(
    navController: NavHostController,
    homeViewModel: HomeViewModel,
    searchViewModel: SearchViewModel,
    assistantViewModel: AssistantViewModel,
    activeTabRoute: String,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = MAIN_TABS_ROUTE,
        modifier = modifier,
        enterTransition = {
            slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 6 } +
                fadeIn(tween(180))
        },
        exitTransition = {
            slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { -it / 10 } +
                fadeOut(tween(150))
        },
        popEnterTransition = {
            slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { -it / 10 } +
                fadeIn(tween(160))
        },
        popExitTransition = {
            slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 6 } +
                fadeOut(tween(150))
        }
    ) {
        composable(MAIN_TABS_ROUTE) {
            RetainedTabsHost(
                activeTabRoute = activeTabRoute,
                navController = navController,
                homeViewModel = homeViewModel,
                searchViewModel = searchViewModel,
                assistantViewModel = assistantViewModel,
                onSelectTab = onSelectTab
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
            val queryArg = backStackEntry.arguments?.getString("query")?.let {
                runCatching { Uri.decode(it) }.getOrDefault(it)
            }
            val catArg = backStackEntry.arguments?.getLong("category")?.let { if (it > 0) it else null }

            SearchScreen(
                viewModel = searchViewModel,
                initialQuery = queryArg,
                initialCategoryId = catArg,
                onNavigateBack = { navController.safePopBackStack(MAIN_TABS_ROUTE) },
                onNavigateToDocument = { docId ->
                    if (docId > 0L) navController.safeNavigate("viewer/$docId")
                }
            )
        }

        composable(
            route = "assistant?prompt={prompt}&documentId={documentId}",
            arguments = listOf(
                navArgument("prompt") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("documentId") {
                    type = NavType.LongType
                    defaultValue = -1L
                }
            )
        ) { backStackEntry ->
            val promptArg = backStackEntry.arguments?.getString("prompt")?.let {
                runCatching { Uri.decode(it) }.getOrDefault(it)
            }
            val docIdArg = backStackEntry.arguments?.getLong("documentId")?.let { if (it > 0) it else null }
            AssistantScreen(
                viewModel = assistantViewModel,
                initialPrompt = promptArg,
                initialDocumentId = docIdArg,
                onNavigateBack = { navController.safePopBackStack(MAIN_TABS_ROUTE) },
                onNavigateToDocument = { docId ->
                    if (docId > 0L) navController.safeNavigate("viewer/$docId")
                }
            )
        }

        composable(Screen.Categories.route) {
            CategoriesScreen(
                homeViewModel = homeViewModel,
                onNavigateBack = { navController.safePopBackStack(MAIN_TABS_ROUTE) },
                onCategoryClick = { catId ->
                    if (catId > 0L) navController.safeNavigate("category/$catId")
                }
            )
        }

        composable(
            route = "category/{categoryId}",
            arguments = listOf(navArgument("categoryId") { type = NavType.LongType })
        ) { backStackEntry ->
            val catId = backStackEntry.arguments?.getLong("categoryId") ?: -1L
            CategoryDocumentsScreen(
                categoryId = catId,
                homeViewModel = homeViewModel,
                onNavigateBack = { navController.safePopBackStack(MAIN_TABS_ROUTE) },
                onNavigateToDocument = { docId ->
                    if (docId > 0L) navController.safeNavigate("viewer/$docId")
                },
                onNavigateToScanner = { targetCatId ->
                    navController.safeNavigate("scanner?category=$targetCatId")
                },
                onNavigateToSearch = { query ->
                    val encoded = Uri.encode(query?.trim().orEmpty())
                    navController.safeNavigate("search?query=$encoded&category=$catId")
                }
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                homeViewModel = homeViewModel,
                onNavigateBack = { navController.safePopBackStack(MAIN_TABS_ROUTE) }
            )
        }

        composable(
            route = "viewer/{docId}",
            arguments = listOf(navArgument("docId") { type = NavType.LongType })
        ) { backStackEntry ->
            val docId = backStackEntry.arguments?.getLong("docId") ?: -1L
            val context = LocalContext.current
            val viewerViewModel = viewModel<DocumentViewerViewModel>(
                key = "viewer_$docId",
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
                onNavigateBack = { navController.safePopBackStack(MAIN_TABS_ROUTE) },
                onNavigateToDocument = { targetDocId ->
                    if (targetDocId > 0L && targetDocId != docId) {
                        navController.safeNavigate("viewer/$targetDocId")
                    }
                },
                onAskAiAboutDoc = { prompt ->
                    navController.safeNavigate("assistant?prompt=${Uri.encode(prompt)}&documentId=$docId")
                }
            )
        }

        composable(
            route = "scanner?category={category}",
            arguments = listOf(
                navArgument("category") {
                    type = NavType.LongType
                    defaultValue = -1L
                }
            )
        ) { backStackEntry ->
            val catArg = backStackEntry.arguments?.getLong("category")?.let { if (it > 0) it else null }
            ScannerScreen(
                homeViewModel = homeViewModel,
                targetCategoryId = catArg,
                onNavigateBack = { navController.safePopBackStack(MAIN_TABS_ROUTE) },
                onScanFinished = { newDocId ->
                    if (newDocId > 0L) {
                        navController.safeNavigate("viewer/$newDocId") {
                            popUpTo("scanner?category={category}") { inclusive = true }
                        }
                    } else {
                        navController.safePopBackStack(MAIN_TABS_ROUTE)
                    }
                }
            )
        }

        composable("expiring") {
            ExpiringDocumentsScreen(
                homeViewModel = homeViewModel,
                onNavigateBack = { navController.safePopBackStack(MAIN_TABS_ROUTE) },
                onNavigateToDocument = { docId ->
                    if (docId > 0L) navController.safeNavigate("viewer/$docId")
                }
            )
        }
    }
}
