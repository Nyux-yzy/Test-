package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.lifecycleScope
import com.example.di.ZayonAppContainer
import com.example.engine.UsageAccessHelper
import com.example.overlay.FloatingOverlayBus
import com.example.overlay.ZayonFloatingService
import com.example.shizuku.ShizukuBridge
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.example.ui.navigation.ZayonDestination
import com.example.ui.screens.audio.AudioHudScreen
import com.example.ui.screens.audio.AudioHudViewModel
import com.example.ui.screens.lab.GameLabScreen
import com.example.ui.screens.lab.GameLabViewModel
import com.example.ui.screens.setup.SetupPermissionsScreen
import com.example.ui.screens.space.GameSpaceScreen
import com.example.ui.screens.space.GameSpaceViewModel
import com.example.ui.screens.system.SystemScreen
import com.example.ui.screens.system.SystemViewModel
import com.example.ui.screens.texture.TexturaLeveScreen
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ZayonSpaceTheme
import kotlinx.coroutines.launch as ktxLaunch

private data class NavTabItem(
    val route: ZayonDestination,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val ZAYON_TABS = listOf(
    NavTabItem(
        route = ZayonDestination.GameSpace,
        labelRes = R.string.nav_space,
        selectedIcon = Icons.Rounded.SportsEsports,
        unselectedIcon = Icons.Outlined.SportsEsports,
        testTag = "nav_tab_space"
    ),
    NavTabItem(
        route = ZayonDestination.GameLab,
        labelRes = R.string.nav_lab,
        selectedIcon = Icons.Rounded.Science,
        unselectedIcon = Icons.Outlined.Science,
        testTag = "nav_tab_lab"
    ),
    NavTabItem(
        route = ZayonDestination.AudioHud,
        labelRes = R.string.nav_audio_hud,
        selectedIcon = Icons.Rounded.GraphicEq,
        unselectedIcon = Icons.Outlined.GraphicEq,
        testTag = "nav_tab_audio_hud"
    ),
    NavTabItem(
        route = ZayonDestination.System,
        labelRes = R.string.nav_system,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_system"
    )
)

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_OPEN_TEXTURA_LEVE = "extra_open_textura_leve"
        const val EXTRA_TEXTURA_PACKAGE = "extra_textura_package"
    }

    private val pendingTexturaEvent = mutableStateOf<Pair<Long, String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ShizukuBridge.init(applicationContext)
        val container = ZayonAppContainer(applicationContext)
        lifecycleScope.launch {
            val autoMode = container.preferencesRepository.autoGameSpaceMode.first()
            val autoExpand = container.preferencesRepository.autoExpandOnGameOpen.first()
            val texConfig = container.preferencesRepository.texturaLeveConfig.first()
            FloatingOverlayBus.update {
                it.copy(
                    autoGameSpaceMode = autoMode,
                    autoExpandOnGameOpen = autoExpand,
                    texturaCrispPixels = texConfig.crispPixels,
                    texturaSteppedDistance = texConfig.steppedDistance,
                    texturaPreserveSensiAndHud = texConfig.preserveSensiAndHud,
                    texturaForceGpu = texConfig.forceGpuDriver
                )
            }
            val canDetect = UsageAccessHelper.hasUsageStatsPermission(applicationContext) ||
                ShizukuBridge.status.value.isReady
            if (autoMode && canDetect && Settings.canDrawOverlays(applicationContext) &&
                !FloatingOverlayBus.state.value.isServiceRunning
            ) {
                ZayonFloatingService.startWatcher(applicationContext)
            }
        }

        val startInTextura = intent?.getBooleanExtra(EXTRA_OPEN_TEXTURA_LEVE, false) == true
        val startTexturaPkg = intent?.getStringExtra(EXTRA_TEXTURA_PACKAGE).orEmpty()

        setContent {
            val themeMode by container.preferencesRepository.themeMode
                .collectAsStateWithLifecycle(initialValue = ThemeMode.DARK)
            val dynamicColor by container.preferencesRepository.dynamicColor
                .collectAsStateWithLifecycle(initialValue = false)

            val isDark = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            ZayonSpaceTheme(
                darkTheme = isDark,
                dynamicColor = dynamicColor
            ) {
                ZayonAppShell(
                    container = container,
                    activityContext = this,
                    startInTextura = startInTextura,
                    startTexturaPackage = startTexturaPkg,
                    pendingTexturaEvent = pendingTexturaEvent.value
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_TEXTURA_LEVE, false)) {
            val pkg = intent.getStringExtra(EXTRA_TEXTURA_PACKAGE).orEmpty()
            pendingTexturaEvent.value = System.currentTimeMillis() to pkg
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZayonAppShell(
    container: ZayonAppContainer,
    activityContext: MainActivity,
    startInTextura: Boolean = false,
    startTexturaPackage: String = "",
    pendingTexturaEvent: Pair<Long, String>? = null
) {
    val navController = rememberNavController()
    val appScope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(pendingTexturaEvent) {
        if (pendingTexturaEvent != null) {
            navController.navigate(ZayonDestination.TexturaLeve(pendingTexturaEvent.second)) {
                launchSingleTop = true
            }
        }
    }
    val onboardingCompleted by container.preferencesRepository.onboardingCompleted
        .collectAsStateWithLifecycle(initialValue = null)

    if (onboardingCompleted == null && !startInTextura) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )
        return
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isTexturaScreen = currentDestination?.hasRoute(ZayonDestination.TexturaLeve::class) == true
    val isSetupScreen = currentDestination?.hasRoute(ZayonDestination.Setup::class) == true
    val hideChrome = isTexturaScreen || isSetupScreen

    val vmFactory = remember(container) {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return when {
                    modelClass.isAssignableFrom(GameSpaceViewModel::class.java) -> GameSpaceViewModel(
                        gameRepository = container.gameRepository,
                        preferencesRepository = container.preferencesRepository,
                        telemetryEngine = container.telemetryEngine,
                        appsScanner = container.appsScanner,
                        pingEngine = container.pingEngine
                    ) as T
                    modelClass.isAssignableFrom(GameLabViewModel::class.java) -> GameLabViewModel(
                        pingEngine = container.pingEngine
                    ) as T
                    modelClass.isAssignableFrom(AudioHudViewModel::class.java) -> AudioHudViewModel(
                        preferencesRepository = container.preferencesRepository,
                        audioEngine = container.audioEngine,
                        telemetryEngine = container.telemetryEngine
                    ) as T
                    modelClass.isAssignableFrom(SystemViewModel::class.java) -> SystemViewModel(
                        context = activityContext.applicationContext,
                        preferencesRepository = container.preferencesRepository,
                        telemetryEngine = container.telemetryEngine
                    ) as T
                    else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }
    }

    val gameSpaceVm: GameSpaceViewModel = viewModel(factory = vmFactory)
    val gameLabVm: GameLabViewModel = viewModel(factory = vmFactory)
    val audioHudVm: AudioHudViewModel = viewModel(factory = vmFactory)
    val systemVm: SystemViewModel = viewModel(factory = vmFactory)

    fun navigateToTab(route: ZayonDestination) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp && !hideChrome
        val isExpandedGrid = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                if (!hideChrome) {
                    CenterAlignedTopAppBar(
                        title = {
                            Text(
                                text = "ZAYON SPACE",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                }
            },
            bottomBar = {
                if (!useRail && !hideChrome) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        ZAYON_TABS.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            val label = stringResource(tab.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        ZAYON_TABS.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            val label = stringResource(tab.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = when {
                            startInTextura -> ZayonDestination.TexturaLeve(startTexturaPackage)
                            onboardingCompleted == false -> ZayonDestination.Setup
                            else -> ZayonDestination.GameSpace
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 1040.dp)
                    ) {
                        composable<ZayonDestination.Setup> {
                            SetupPermissionsScreen(
                                onEnterApp = {
                                    appScope.ktxLaunch {
                                        container.preferencesRepository.setOnboardingCompleted(true)
                                        val canDetect = UsageAccessHelper.hasUsageStatsPermission(activityContext.applicationContext) ||
                                            ShizukuBridge.status.value.isReady
                                        if (canDetect && Settings.canDrawOverlays(activityContext.applicationContext) &&
                                            !FloatingOverlayBus.state.value.isServiceRunning
                                        ) {
                                            ZayonFloatingService.startWatcher(activityContext.applicationContext)
                                        }
                                    }
                                    navController.navigate(ZayonDestination.GameSpace) {
                                        popUpTo(ZayonDestination.Setup) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }
                        composable<ZayonDestination.GameSpace> {
                            GameSpaceScreen(
                                viewModel = gameSpaceVm,
                                isExpandedWidth = isExpandedGrid,
                                onOpenTexturaLeve = { pkg ->
                                    navController.navigate(ZayonDestination.TexturaLeve(pkg))
                                }
                            )
                        }
                        composable<ZayonDestination.GameLab> {
                            GameLabScreen(viewModel = gameLabVm)
                        }
                        composable<ZayonDestination.AudioHud> {
                            AudioHudScreen(viewModel = audioHudVm)
                        }
                        composable<ZayonDestination.System> {
                            SystemScreen(
                                viewModel = systemVm,
                                onOpenSetup = {
                                    navController.navigate(ZayonDestination.Setup)
                                }
                            )
                        }
                        composable<ZayonDestination.TexturaLeve> { entry ->
                            val route = entry.toRoute<ZayonDestination.TexturaLeve>()
                            TexturaLeveScreen(
                                gameRepository = container.gameRepository,
                                preferencesRepository = container.preferencesRepository,
                                initialPackageName = route.packageName,
                                onBack = {
                                    if (!navController.popBackStack()) {
                                        navController.navigate(ZayonDestination.GameSpace) {
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
