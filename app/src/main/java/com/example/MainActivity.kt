package com.example

import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import com.example.di.NexoraAppContainer
import com.example.engine.UsageAccessHelper
import com.example.overlay.FloatingOverlayBus
import com.example.overlay.NexoraFloatingService
import com.example.shizuku.ShizukuBridge
import com.example.ui.components.NexoraFloatingBottomPillBar
import com.example.ui.components.NexoraOrbEmblem
import com.example.ui.components.NexoraMainTab
import com.example.ui.navigation.NexoraDestination
import com.example.ui.screens.audio.AudioHudScreen
import com.example.ui.screens.audio.AudioHudViewModel
import com.example.ui.screens.home.NexoraHomeScreen
import com.example.ui.screens.lab.GameLabScreen
import com.example.ui.screens.lab.GameLabViewModel
import com.example.ui.screens.profile.NexoraProfileScreen
import com.example.ui.screens.setup.SetupPermissionsScreen
import com.example.ui.screens.space.GameSpaceIntroScreen
import com.example.ui.screens.space.GameSpaceViewModel
import com.example.ui.screens.space.NexoraSpaceConsoleScreen
import com.example.ui.screens.system.SystemScreen
import com.example.ui.screens.system.SystemViewModel
import com.example.ui.screens.texture.TexturaLeveScreen
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.NexoraSpaceTheme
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
        val container = NexoraAppContainer(applicationContext)
        lifecycleScope.launch {
            val prefs = container.preferencesRepository
            val snap = prefs.readInitialOverlayPrefs()
            val texConfig = snap.texturaLeveConfig
            val gfxConsole = snap.graphicsConsoleConfig

            FloatingOverlayBus.update {
                it.copy(
                    sensiEnabled = snap.sensiEnabled,
                    sensiAcceleration = snap.sensiAcceleration,
                    sensiX = snap.sensiX.coerceIn(0.5f, 5.0f),
                    sensiY = snap.sensiY.coerceIn(0.5f, 5.0f),
                    sensiCurveMode = snap.sensiCurveMode,
                    sensiCurveMidX = snap.sensiCurveMidX.coerceIn(0.5f, 5.0f),
                    sensiCurveMidY = snap.sensiCurveMidY.coerceIn(0.5f, 5.0f),
                    sensiCurveSmoothing = snap.sensiCurveSmoothing,
                    sensiDeadzonePx = snap.sensiDeadzonePx,
                    focusCircleSizeDp = snap.focusCircleSizeDp,
                    focusCircleOpacity = snap.focusCircleOpacity,
                    focusCircleXPercent = snap.focusCircleXPercent,
                    focusCircleYPercent = snap.focusCircleYPercent,
                    graphicsPreset = gfxConsole.graphicsPreset,
                    textureLodBias = gfxConsole.textureLodBias,
                    gpuDriverMode = gfxConsole.driverMode,
                    disableVsync = gfxConsole.disableVsync,
                    dragBoostEnabled = snap.dragBoostEnabled,
                    dragBoostIntensity = snap.dragBoostIntensity,
                    dragPercent = snap.dragPercent,
                    dragCircleSizeDp = snap.dragCircleSizeDp,
                    dragCircleOpacity = snap.dragCircleOpacity,
                    reducedGraphicsScale = snap.reducedGraphicsScale,
                    touchAreaMode = snap.touchAreaMode,
                    touchZoneApiEnabled = snap.touchZoneApiEnabled,
                    autoGameSpaceMode = snap.autoGameSpaceMode,
                    autoExpandOnGameOpen = snap.autoExpandOnGameOpen,
                    texturaCrispPixels = texConfig.crispPixels,
                    texturaSteppedDistance = texConfig.steppedDistance,
                    texturaPreserveSensiAndHud = texConfig.preserveSensiAndHud,
                    texturaForceGpu = texConfig.forceGpuDriver,
                    overlayBubbleScale = snap.overlayBubbleScale,
                    overlayBubbleOpacity = snap.overlayBubbleOpacity,
                    overlayMenuVibration = snap.overlayMenuVibration,
                    macroEnabled = snap.macroEnabled,
                    macroButtonSizeDp = snap.macroButtonSizeDp,
                    macroButtonOpacity = snap.macroButtonOpacity,
                    macroTargetXPercent = snap.macroTargetXPercent,
                    macroTargetYPercent = snap.macroTargetYPercent,
                    macroTrigger1XPercent = snap.macroTrigger1XPercent,
                    macroTrigger1YPercent = snap.macroTrigger1YPercent,
                    macroTrigger2Enabled = snap.macroTrigger2Enabled,
                    macroTrigger2XPercent = snap.macroTrigger2XPercent,
                    macroTrigger2YPercent = snap.macroTrigger2YPercent,
                    stableAimEnabled = snap.stableAimEnabled,
                    stableAimPercent = snap.stableAimPercent,
                    stableAimCircleSizeDp = snap.stableAimCircleSizeDp,
                    stableAimOpacity = snap.stableAimOpacity,
                    stableAimDelayMs = snap.stableAimDelayMs,
                    stableAimXPercent = snap.stableAimXPercent,
                    stableAimYPercent = snap.stableAimYPercent,
                    dragCircleXPercent = snap.dragCircleXPercent,
                    dragCircleYPercent = snap.dragCircleYPercent
                )
            }

            // Crash-safety recovery: if the service was killed mid-game, restore native motors, sensitivity & resolution
            if (!FloatingOverlayBus.state.value.isServiceRunning) {
                ShizukuBridge.bindIfAuthorized()
                repeat(12) {
                    if (ShizukuBridge.status.value.isServiceBound) return@repeat
                    kotlinx.coroutines.delay(150L)
                }
                if (ShizukuBridge.status.value.isReady) {
                    ShizukuBridge.stopNativeTouchMotor()
                    ShizukuBridge.stopNativeGraphicsMotor(true)
                    ShizukuBridge.resetSensitivity()
                    if (snap.isResolutionOverridden) {
                        ShizukuBridge.resetResolutionAndDensity()
                        ShizukuBridge.resetRefreshRate()
                        prefs.setResolutionOverridden(false)
                    }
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

            NexoraSpaceTheme(
                darkTheme = isDark,
                dynamicColor = dynamicColor
            ) {
                NexoraAppShell(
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
private fun NexoraAppShell(
    container: NexoraAppContainer,
    activityContext: MainActivity,
    startInTextura: Boolean = false,
    startTexturaPackage: String = "",
    pendingTexturaEvent: Pair<Long, String>? = null
) {
    val navController = rememberNavController()
    val appScope = rememberCoroutineScope()
    LaunchedEffect(pendingTexturaEvent) {
        if (pendingTexturaEvent != null) {
            navController.navigate(NexoraDestination.TexturaLeve(pendingTexturaEvent.second)) {
                launchSingleTop = true
            }
        }
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isHome = currentDestination?.hasRoute(NexoraDestination.Home::class) == true
    val isGameLab = currentDestination?.hasRoute(NexoraDestination.GameLab::class) == true
    val isSystem = currentDestination?.hasRoute(NexoraDestination.System::class) == true
    val isProfile = currentDestination?.hasRoute(NexoraDestination.Profile::class) == true
    val isGameSpaceIntro = currentDestination?.hasRoute(NexoraDestination.GameSpaceIntro::class) == true
    val isGameSpace = currentDestination?.hasRoute(NexoraDestination.GameSpace::class) == true
    val isTexturaFromGameSpace = currentDestination?.hasRoute(NexoraDestination.TexturaLeve::class) == true &&
        runCatching { backStackEntry?.toRoute<NexoraDestination.TexturaLeve>()?.fromGameSpace == true }
            .getOrDefault(false)
    val enforceGameSpaceLandscape = isGameSpace || isGameSpaceIntro || isTexturaFromGameSpace
    val showFloatingPillBar = isHome || isGameLab || isSystem || isProfile

    LaunchedEffect(enforceGameSpaceLandscape) {
        activityContext.requestedOrientation = if (enforceGameSpaceLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val activeMainTab = when {
        isGameLab -> NexoraMainTab.TOOLS
        isSystem -> NexoraMainTab.SETTINGS
        isProfile -> NexoraMainTab.PROFILE
        else -> NexoraMainTab.HOME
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
                        pingEngine = container.pingEngine,
                        preferencesRepository = container.preferencesRepository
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

    fun navigateToMainTab(tab: NexoraMainTab) {
        val target = when (tab) {
            NexoraMainTab.HOME -> NexoraDestination.Home
            NexoraMainTab.TOOLS -> NexoraDestination.GameLab
            NexoraMainTab.SETTINGS -> NexoraDestination.System
            NexoraMainTab.PROFILE -> NexoraDestination.Profile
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
                    // Keep the permission checklist available from Settings, but never
                    // interrupt app/game launch with first-run activation screens.
                    startDestination = if (startInTextura) {
                        NexoraDestination.TexturaLeve(startTexturaPackage)
                    } else {
                        NexoraDestination.Home
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 1040.dp)
                ) {
                    composable<NexoraDestination.Setup> {
                        SetupPermissionsScreen(
                            onEnterApp = {
                                appScope.launch {
                                    container.preferencesRepository.setOnboardingCompleted(true)
                                }
                                navController.navigate(NexoraDestination.Home) {
                                    popUpTo(NexoraDestination.Setup) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        )
                    }
                    composable<NexoraDestination.Home> {
                        NexoraHomeScreen(
                            viewModel = gameSpaceVm,
                            onEnterGameSpace = {
                                navController.navigate(NexoraDestination.GameSpaceIntro)
                            },
                            onOpenProfile = {
                                navigateToMainTab(NexoraMainTab.PROFILE)
                            },
                            onOpenGameLab = {
                                navigateToMainTab(NexoraMainTab.TOOLS)
                            },
                            onOpenSensitivityEngine = {
                                gameLabVm.openSensitivityEngine()
                                navigateToMainTab(NexoraMainTab.TOOLS)
                            },
                            onOpenSystemSettings = {
                                navigateToMainTab(NexoraMainTab.SETTINGS)
                            }
                        )
                    }
                    composable<NexoraDestination.Profile> {
                        NexoraProfileScreen(
                            viewModel = systemVm,
                            onOpenSystemSettings = {
                                navigateToMainTab(NexoraMainTab.SETTINGS)
                            },
                            onOpenSetup = {
                                navController.navigate(NexoraDestination.Setup)
                            },
                            onOpenAudioHud = {
                                navController.navigate(NexoraDestination.AudioHud)
                            }
                        )
                    }
                    composable<NexoraDestination.GameSpaceIntro> {
                        GameSpaceIntroScreen(
                            onIntroFinished = {
                                navController.navigate(NexoraDestination.GameSpace) {
                                    popUpTo(NexoraDestination.GameSpaceIntro) { inclusive = true }
                                    launchSingleTop = true
                                }
                            },
                            onBack = {
                                navController.popBackStack()
                            }
                        )
                    }
                    composable<NexoraDestination.GameSpace> {
                        NexoraSpaceConsoleScreen(
                            viewModel = gameSpaceVm,
                            onOpenTexturaLeve = { pkg ->
                                navController.navigate(
                                    NexoraDestination.TexturaLeve(
                                        packageName = pkg,
                                        fromGameSpace = true
                                    )
                                )
                            },
                            onExitConsole = {
                                if (!navController.popBackStack()) {
                                    navController.navigate(NexoraDestination.Home) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        )
                    }
                    composable<NexoraDestination.GameLab> {
                        MainTabScreenShell(
                            onOpenSettings = { navigateToMainTab(NexoraMainTab.SETTINGS) },
                            isSettingsActive = false
                        ) {
                            GameLabScreen(viewModel = gameLabVm)
                        }
                    }
                    composable<NexoraDestination.AudioHud> {
                        SubScreenTopBarShell(
                            title = "Áudio EQ & HUD",
                            onBack = { navController.popBackStack() }
                        ) {
                            AudioHudScreen(viewModel = audioHudVm)
                        }
                    }
                    composable<NexoraDestination.System> {
                        MainTabScreenShell(
                            onOpenSettings = { navigateToMainTab(NexoraMainTab.SETTINGS) },
                            isSettingsActive = true
                        ) {
                            SystemScreen(
                                viewModel = systemVm,
                                onOpenSetup = {
                                    navController.navigate(NexoraDestination.Setup)
                                }
                            )
                        }
                    }
                    composable<NexoraDestination.TexturaLeve> { entry ->
                        val route = entry.toRoute<NexoraDestination.TexturaLeve>()
                        TexturaLeveScreen(
                            gameRepository = container.gameRepository,
                            preferencesRepository = container.preferencesRepository,
                            initialPackageName = route.packageName,
                            onBack = {
                                if (!navController.popBackStack()) {
                                    navController.navigate(NexoraDestination.Home) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        )
                    }
                }

                if (showFloatingPillBar) {
                    NexoraFloatingBottomPillBar(
                        selectedTab = activeMainTab,
                        onSelectTab = ::navigateToMainTab,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }
}

@Composable
private fun MainTabScreenShell(
    onOpenSettings: () -> Unit,
    isSettingsActive: Boolean,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(bottom = 78.dp)
    ) {
        com.example.ui.components.NexoraTopBar(
            onSettingsClick = onOpenSettings,
            isSettingsActive = isSettingsActive,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
        )
        Box(modifier = Modifier.weight(1f)) {
            content()
        }
    }
}

@Composable
private fun SubScreenTopBarShell(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onBack,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Voltar",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NEXORA  /  CENTRAL",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                NexoraOrbEmblem(size = 42.dp)
            }
        }
        Box(modifier = Modifier.weight(1f)) {
            content()
        }
    }
}
