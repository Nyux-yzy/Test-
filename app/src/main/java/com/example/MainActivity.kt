package com.example

import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.di.ZayonAppContainer
import com.example.engine.UsageAccessHelper
import com.example.overlay.FloatingOverlayBus
import com.example.overlay.ZayonFloatingService
import com.example.shizuku.ShizukuBridge
import com.example.ui.components.ZayonFloatingBottomPillBar
import com.example.ui.components.ZayonMainTab
import com.example.ui.navigation.ZayonDestination
import com.example.ui.screens.audio.AudioHudScreen
import com.example.ui.screens.audio.AudioHudViewModel
import com.example.ui.screens.home.ZayonHomeScreen
import com.example.ui.screens.lab.GameLabScreen
import com.example.ui.screens.lab.GameLabViewModel
import com.example.ui.screens.profile.ZayonProfileScreen
import com.example.ui.screens.setup.SetupPermissionsScreen
import com.example.ui.screens.space.GameSpaceIntroScreen
import com.example.ui.screens.space.GameSpaceViewModel
import com.example.ui.screens.space.ZayonSpaceConsoleScreen
import com.example.ui.screens.system.SystemScreen
import com.example.ui.screens.system.SystemViewModel
import com.example.ui.screens.texture.TexturaLeveScreen
import com.example.ui.screens.touch.ZayonTouchScreen
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ZayonSpaceTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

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
            val prefs = container.preferencesRepository
            val autoMode = prefs.autoGameSpaceMode.first()
            val autoExpand = prefs.autoExpandOnGameOpen.first()
            val texConfig = prefs.texturaLeveConfig.first()
            val savedTouchArea = prefs.touchAreaMode.first()
            val savedTouchZoneApi = prefs.touchZoneApiEnabled.first()
            val savedX = Math.max(0.5f, Math.min(20.0f, prefs.sensiX.first()))
            val savedY = Math.max(0.5f, Math.min(20.0f, prefs.sensiY.first()))
            val bubbleScale = prefs.overlayBubbleScale.first()
            val bubbleOpacity = prefs.overlayBubbleOpacity.first()
            val menuVibration = prefs.overlayMenuVibration.first()
            val macroOn = prefs.macroEnabled.first()
            val macroSize = prefs.macroButtonSizeDp.first()
            val macroOpacity = prefs.macroButtonOpacity.first()
            val macroTargetX = prefs.macroTargetXPct.first()
            val macroTargetY = prefs.macroTargetYPct.first()
            val macroTrig1X = prefs.macroTrig1XPct.first()
            val macroTrig1Y = prefs.macroTrig1YPct.first()
            val macroTrig2On = prefs.macroTrig2Enabled.first()
            val macroTrig2X = prefs.macroTrig2XPct.first()
            val macroTrig2Y = prefs.macroTrig2YPct.first()
            val stableOn = prefs.stableAimEnabled.first()
            val stablePct = prefs.stableAimPercent.first()
            val stableSize = prefs.stableAimSizeDp.first()
            val stableOpacity = prefs.stableAimOpacity.first()
            val stableDelay = prefs.stableAimDelayMs.first()
            val stableXPct = prefs.stableAimXPct.first()
            val stableYPct = prefs.stableAimYPct.first()
            val dragXPct = prefs.dragCircleXPct.first()
            val dragYPct = prefs.dragCircleYPct.first()
            val sensiOn = prefs.sensiEnabled.first()
            val sensiAccel = prefs.sensiAcceleration.first()
            val focusSize = prefs.focusCircleSizeDp.first()
            val focusOpacity = prefs.focusCircleOpacity.first()
            val focusXPct = prefs.focusCircleXPct.first()
            val focusYPct = prefs.focusCircleYPct.first()
            val gfxConsole = prefs.graphicsConsoleConfig.first()

            FloatingOverlayBus.update {
                it.copy(
                    sensiEnabled = sensiOn,
                    sensiAcceleration = sensiAccel,
                    sensiX = savedX,
                    sensiY = savedY,
                    focusCircleSizeDp = focusSize,
                    focusCircleOpacity = focusOpacity,
                    focusCircleXPercent = focusXPct,
                    focusCircleYPercent = focusYPct,
                    graphicsPreset = gfxConsole.graphicsPreset,
                    textureLodBias = gfxConsole.textureLodBias,
                    gpuDriverMode = gfxConsole.driverMode,
                    disableVsync = gfxConsole.disableVsync,
                    touchAreaMode = savedTouchArea,
                    touchZoneApiEnabled = savedTouchZoneApi,
                    autoGameSpaceMode = autoMode,
                    autoExpandOnGameOpen = autoExpand,
                    texturaCrispPixels = texConfig.crispPixels,
                    texturaSteppedDistance = texConfig.steppedDistance,
                    texturaPreserveSensiAndHud = texConfig.preserveSensiAndHud,
                    texturaForceGpu = texConfig.forceGpuDriver,
                    overlayBubbleScale = bubbleScale,
                    overlayBubbleOpacity = bubbleOpacity,
                    overlayMenuVibration = menuVibration,
                    macroEnabled = macroOn,
                    macroButtonSizeDp = macroSize,
                    macroButtonOpacity = macroOpacity,
                    macroTargetXPercent = macroTargetX,
                    macroTargetYPercent = macroTargetY,
                    macroTrigger1XPercent = macroTrig1X,
                    macroTrigger1YPercent = macroTrig1Y,
                    macroTrigger2Enabled = macroTrig2On,
                    macroTrigger2XPercent = macroTrig2X,
                    macroTrigger2YPercent = macroTrig2Y,
                    stableAimEnabled = stableOn,
                    stableAimPercent = stablePct,
                    stableAimCircleSizeDp = stableSize,
                    stableAimOpacity = stableOpacity,
                    stableAimDelayMs = stableDelay,
                    stableAimXPercent = stableXPct,
                    stableAimYPercent = stableYPct,
                    dragCircleXPercent = dragXPct,
                    dragCircleYPercent = dragYPct
                )
            }

            // Crash-safety recovery: if the service was killed mid-game, restore native resolution
            if (!FloatingOverlayBus.state.value.isServiceRunning && prefs.isResolutionOverridden.first()) {
                ShizukuBridge.bindIfAuthorized()
                repeat(12) {
                    if (ShizukuBridge.status.value.isServiceBound) return@repeat
                    kotlinx.coroutines.delay(150L)
                }
                if (ShizukuBridge.status.value.isReady) {
                    ShizukuBridge.resetResolutionAndDensity()
                    ShizukuBridge.resetRefreshRate()
                    prefs.setResolutionOverridden(false)
                }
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
    val appScope = rememberCoroutineScope()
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
    val isHome = currentDestination?.hasRoute(ZayonDestination.Home::class) == true
    val isProfile = currentDestination?.hasRoute(ZayonDestination.Profile::class) == true
    val isTouch = currentDestination?.hasRoute(ZayonDestination.Touch::class) == true
    val isGameSpaceIntro = currentDestination?.hasRoute(ZayonDestination.GameSpaceIntro::class) == true
    val isGameSpace = currentDestination?.hasRoute(ZayonDestination.GameSpace::class) == true
    val isTexturaFromGameSpace = currentDestination?.hasRoute(ZayonDestination.TexturaLeve::class) == true &&
        runCatching { backStackEntry?.toRoute<ZayonDestination.TexturaLeve>()?.fromGameSpace == true }
            .getOrDefault(false)
    val enforceGameSpaceLandscape = isGameSpace || isGameSpaceIntro || isTexturaFromGameSpace
    val showFloatingPillBar = isHome || isProfile || isTouch

    LaunchedEffect(enforceGameSpaceLandscape) {
        activityContext.requestedOrientation = if (enforceGameSpaceLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val activeMainTab = when {
        isProfile -> ZayonMainTab.PROFILE
        isTouch -> ZayonMainTab.TOUCH
        else -> ZayonMainTab.HOME
    }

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
    val spaceState by gameSpaceVm.uiState.collectAsStateWithLifecycle()

    fun navigateToMainTab(tab: ZayonMainTab) {
        val target = when (tab) {
            ZayonMainTab.PROFILE -> ZayonDestination.Profile
            ZayonMainTab.HOME -> ZayonDestination.Home
            ZayonMainTab.TOUCH -> ZayonDestination.Touch
        }
        navController.navigate(target) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            ) {
                NavHost(
                    navController = navController,
                    startDestination = when {
                        startInTextura -> ZayonDestination.TexturaLeve(startTexturaPackage)
                        onboardingCompleted == false -> ZayonDestination.Setup
                        else -> ZayonDestination.Home
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 1040.dp)
                ) {
                    composable<ZayonDestination.Setup> {
                        SetupPermissionsScreen(
                            onEnterApp = {
                                appScope.launch {
                                    container.preferencesRepository.setOnboardingCompleted(true)
                                }
                                navController.navigate(ZayonDestination.Home) {
                                    popUpTo(ZayonDestination.Setup) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        )
                    }
                    composable<ZayonDestination.Home> {
                        ZayonHomeScreen(
                            viewModel = gameSpaceVm,
                            onEnterGameSpace = {
                                navController.navigate(ZayonDestination.GameSpaceIntro)
                            },
                            onOpenProfile = {
                                navigateToMainTab(ZayonMainTab.PROFILE)
                            },
                            onOpenTouch = {
                                navigateToMainTab(ZayonMainTab.TOUCH)
                            }
                        )
                    }
                    composable<ZayonDestination.Profile> {
                        ZayonProfileScreen(
                            viewModel = systemVm,
                            onOpenSystemSettings = {
                                navController.navigate(ZayonDestination.System)
                            },
                            onOpenSetup = {
                                navController.navigate(ZayonDestination.Setup)
                            },
                            onOpenAudioHud = {
                                navController.navigate(ZayonDestination.AudioHud)
                            }
                        )
                    }
                    composable<ZayonDestination.Touch> {
                        val activePkg = spaceState.pinnedGames.firstOrNull()?.packageName.orEmpty()
                        ZayonTouchScreen(
                            activePackageName = activePkg,
                            onOpenGameLab = {
                                navController.navigate(ZayonDestination.GameLab)
                            },
                            onOpenTexturaLeve = { pkg ->
                                navController.navigate(ZayonDestination.TexturaLeve(pkg))
                            }
                        )
                    }
                    composable<ZayonDestination.GameSpaceIntro> {
                        GameSpaceIntroScreen(
                            onIntroFinished = {
                                navController.navigate(ZayonDestination.GameSpace) {
                                    popUpTo(ZayonDestination.GameSpaceIntro) { inclusive = true }
                                    launchSingleTop = true
                                }
                            },
                            onBack = {
                                navController.popBackStack()
                            }
                        )
                    }
                    composable<ZayonDestination.GameSpace> {
                        ZayonSpaceConsoleScreen(
                            viewModel = gameSpaceVm,
                            onOpenTexturaLeve = { pkg ->
                                navController.navigate(
                                    ZayonDestination.TexturaLeve(
                                        packageName = pkg,
                                        fromGameSpace = true
                                    )
                                )
                            },
                            onExitConsole = {
                                if (!navController.popBackStack()) {
                                    navController.navigate(ZayonDestination.Home) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        )
                    }
                    composable<ZayonDestination.GameLab> {
                        SubScreenTopBarShell(
                            title = "Game Lab",
                            onBack = { navController.popBackStack() }
                        ) {
                            GameLabScreen(viewModel = gameLabVm)
                        }
                    }
                    composable<ZayonDestination.AudioHud> {
                        SubScreenTopBarShell(
                            title = "Áudio EQ & HUD",
                            onBack = { navController.popBackStack() }
                        ) {
                            AudioHudScreen(viewModel = audioHudVm)
                        }
                    }
                    composable<ZayonDestination.System> {
                        SubScreenTopBarShell(
                            title = "Sistema",
                            onBack = { navController.popBackStack() }
                        ) {
                            SystemScreen(
                                viewModel = systemVm,
                                onOpenSetup = {
                                    navController.navigate(ZayonDestination.Setup)
                                }
                            )
                        }
                    }
                    composable<ZayonDestination.TexturaLeve> { entry ->
                        val route = entry.toRoute<ZayonDestination.TexturaLeve>()
                        TexturaLeveScreen(
                            gameRepository = container.gameRepository,
                            preferencesRepository = container.preferencesRepository,
                            initialPackageName = route.packageName,
                            onBack = {
                                if (!navController.popBackStack()) {
                                    navController.navigate(ZayonDestination.Home) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        )
                    }
                }

                if (showFloatingPillBar) {
                    ZayonFloatingBottomPillBar(
                        selectedTab = activeMainTab,
                        onSelectTab = ::navigateToMainTab,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubScreenTopBarShell(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        CenterAlignedTopAppBar(
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Voltar",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            },
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )
        Box(modifier = Modifier.weight(1f)) {
            content()
        }
    }
}
