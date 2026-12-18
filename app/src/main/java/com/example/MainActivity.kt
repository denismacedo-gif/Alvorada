package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.NightlightRound
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.alarm.ProgressiveAlarmService
import com.example.data.AlarmEntity
import com.example.data.SoundProfile
import com.example.data.WakeChallengeType
import com.example.ui.AlvoradaViewModel
import com.example.ui.screens.AlarmEditorScreen
import com.example.ui.screens.AlarmsHomeScreen
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SleepAuditScreen
import com.example.ui.theme.AlvoradaTheme
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.MidnightDeep
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MoonlitGray
import com.example.wake.WakeUpScreen

private const val ROUTE_ALARMS = "alarms"
private const val ROUTE_SLEEP = "sleep"
private const val ROUTE_INSIGHTS = "insights"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_EDITOR = "editor/{alarmId}"

class MainActivity : ComponentActivity() {
    private val viewModel: AlvoradaViewModel by viewModels { AlvoradaViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            AlvoradaTheme {
                AlvoradaApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun AlvoradaApp(viewModel: AlvoradaViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val activeWakeState by viewModel.activeWakeState.collectAsStateWithLifecycle()
    val activeSleepAudit by viewModel.activeSleepAudit.collectAsStateWithLifecycle()
    val sleepInductorState by viewModel.sleepInductorState.collectAsStateWithLifecycle()
    val previewingSound by viewModel.previewingSound.collectAsStateWithLifecycle()
    val playingClipPath by viewModel.playingClipPath.collectAsStateWithLifecycle()

    var wakeOverlayVisible by remember { mutableStateOf(false) }

    LaunchedEffect(activeWakeState) {
        if (activeWakeState != null) {
            wakeOverlayVisible = true
        }
    }

    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        viewModel.refreshSystemPermissionsAndVolume()
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            viewModel.startSleepAudit(context)
        }
    }

    val bluetoothLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshSystemPermissionsAndVolume()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemPermissionsAndVolume()
                hasMicPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    hasNotificationPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (wakeOverlayVisible) {
        WakeUpScreen(
            activeState = activeWakeState,
            onSilenceAlarmOnly = { state ->
                ProgressiveAlarmService.stopWake(context, state.alarmId, state.isPreview)
            },
            onCompleteWithEnergy = { state, energy ->
                viewModel.completeWakeAndRecord(context, state, energy)
            },
            onSnooze = { state ->
                viewModel.gentleSnooze(context, state)
                wakeOverlayVisible = false
            },
            onCloseScreen = {
                wakeOverlayVisible = false
            }
        )
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isTopLevelRoute = currentRoute in setOf(ROUTE_ALARMS, ROUTE_SLEEP, ROUTE_INSIGHTS, ROUTE_SETTINGS)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

    val navItems = listOf(
        Triple(ROUTE_ALARMS, R.string.nav_alarms, Pair(Icons.Rounded.WbTwilight, Icons.Outlined.WbTwilight)),
        Triple(ROUTE_SLEEP, R.string.nav_sleep, Pair(Icons.Rounded.NightlightRound, Icons.Outlined.NightlightRound)),
        Triple(ROUTE_INSIGHTS, R.string.nav_insights, Pair(Icons.Rounded.Insights, Icons.Outlined.Insights)),
        Triple(ROUTE_SETTINGS, R.string.nav_settings, Pair(Icons.Rounded.Settings, Icons.Outlined.Settings))
    )

    Scaffold(
        containerColor = MidnightDeep,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (isTopLevelRoute && !useNavigationRail) {
                NavigationBar(
                    containerColor = MidnightSurface,
                    tonalElevation = 0.dp
                ) {
                    navItems.forEach { (route, labelRes, icons) ->
                        val selected = currentRoute == route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(route) {
                                        popUpTo(ROUTE_ALARMS) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) icons.first else icons.second,
                                    contentDescription = stringResource(labelRes)
                                )
                            },
                            label = { Text(stringResource(labelRes)) },
                            modifier = Modifier.testTag("nav_$route"),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MidnightDeep,
                                selectedTextColor = DawnAmber,
                                indicatorColor = DawnAmber,
                                unselectedIconColor = MoonlitGray,
                                unselectedTextColor = MoonlitGray
                            )
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (currentRoute == ROUTE_ALARMS) {
                FloatingActionButton(
                    onClick = { navController.navigate("editor/-1") },
                    containerColor = DawnAmber,
                    contentColor = MidnightDeep,
                    modifier = Modifier.testTag("fab_create_alarm")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.create_alarm_cd)
                    )
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isTopLevelRoute && useNavigationRail) {
                NavigationRail(
                    containerColor = MidnightSurface
                ) {
                    navItems.forEach { (route, labelRes, icons) ->
                        val selected = currentRoute == route
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    navController.navigate(route) {
                                        popUpTo(ROUTE_ALARMS) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) icons.first else icons.second,
                                    contentDescription = stringResource(labelRes)
                                )
                            },
                            label = { Text(stringResource(labelRes)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MidnightDeep,
                                selectedTextColor = DawnAmber,
                                indicatorColor = DawnAmber,
                                unselectedIconColor = MoonlitGray,
                                unselectedTextColor = MoonlitGray
                            )
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                NavHost(
                    navController = navController,
                    startDestination = ROUTE_ALARMS
                ) {
                    composable(ROUTE_ALARMS) {
                        AlarmsHomeScreen(
                            uiState = uiState,
                            activeWakeState = activeWakeState,
                            needsNotificationPermission = !hasNotificationPermission,
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onRequestExactAlarmPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    openSettingsSafely(
                                        context,
                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                    )
                                }
                            },
                            onOpenBatterySettings = {
                                openSettingsSafely(
                                    context,
                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                )
                            },
                            onOpenFullScreenIntentSettings = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                    openSettingsSafely(
                                        context,
                                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                    )
                                }
                            },
                            onToggleAlarm = { alarm, enabled ->
                                viewModel.toggleAlarm(alarm, enabled)
                            },
                            onEditAlarm = { alarmId ->
                                navController.navigate("editor/$alarmId")
                            },
                            onSimulateAlarm = { alarm ->
                                viewModel.startSimulation(context, alarm)
                                wakeOverlayVisible = true
                            },
                            onOpenActiveWake = {
                                wakeOverlayVisible = true
                            }
                        )
                    }

                    composable(ROUTE_SLEEP) {
                        SleepAuditScreen(
                            activeAudit = activeSleepAudit,
                            sleepSessions = uiState.sleepSessions,
                            inductorState = sleepInductorState,
                            playingClipPath = playingClipPath,
                            hasMicPermission = hasMicPermission,
                            hasMicHardware = uiState.reliabilityStatus.hasMicrophoneHardware,
                            batteryPercent = uiState.reliabilityStatus.batteryPercent,
                            isCharging = uiState.reliabilityStatus.isCharging,
                            observeSessionEvents = { sessionId -> viewModel.observeSleepEvents(sessionId) },
                            onRequestMicPermissionAndStart = {
                                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onStartAudit = { viewModel.startSleepAudit(context) },
                            onStopAudit = { viewModel.stopSleepAudit(context) },
                            onStartInductor = { sound, vol ->
                                viewModel.startSleepInductor(context, sound, vol)
                            },
                            onUpdateInductorVolume = { vol ->
                                viewModel.updateSleepInductorVolume(context, vol)
                            },
                            onStopInductor = { viewModel.stopSleepInductor(context) },
                            onTogglePlayClip = { path -> viewModel.toggleSleepClip(path) },
                            onClearHistory = { viewModel.clearSleepAuditHistory() }
                        )
                    }

                    composable(ROUTE_INSIGHTS) {
                        InsightsScreen(
                            sessions = uiState.sessions,
                            sleepSessions = uiState.sleepSessions,
                            onClearHistory = { viewModel.clearWakeHistory() }
                        )
                    }

                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(
                            preferences = uiState.preferences,
                            alarmVolumeInfo = uiState.alarmVolumeInfo,
                            reliabilityStatus = uiState.reliabilityStatus,
                            smartwatchStatus = uiState.smartwatchStatus,
                            onToggleSmartwatchSync = { viewModel.setSmartwatchSyncEnabled(it) },
                            onRequestBluetoothPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    bluetoothLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                }
                            },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    openSettingsSafely(
                                        context,
                                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        }
                                    )
                                }
                            },
                            onRefreshWatches = { viewModel.refreshSystemPermissionsAndVolume() },
                            onSelectPreferredWatch = { address, name ->
                                viewModel.selectPreferredWatch(address, name)
                            },
                            onTestWatchVibration = { cb ->
                                viewModel.testSmartwatchVibration(cb)
                            },
                            onTestWatchVibrationDelayed = { onTick, cb ->
                                viewModel.testSmartwatchVibrationDelayed(
                                    delaySeconds = 5,
                                    onTick = onTick,
                                    onResult = cb
                                )
                            },
                            onSetSystemAlarmVolumeStep = { viewModel.setSystemAlarmVolumeStep(it) },
                            onToggleOverrideSystemVolume = { viewModel.setOverrideSystemAlarmVolume(it) },
                            onToggleRestoreSystemVolume = { viewModel.setRestoreSystemVolumeAfterWake(it) },
                            onRequestDndAccess = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                    openSettingsSafely(
                                        context,
                                        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                    )
                                }
                            },
                            onOpenBatterySettings = {
                                openSettingsSafely(
                                    context,
                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                )
                            },
                            onOpenExactAlarmSettings = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    openSettingsSafely(
                                        context,
                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                    )
                                }
                            },
                            onOpenFullScreenIntentSettings = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                    openSettingsSafely(
                                        context,
                                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                    )
                                }
                            },
                            onSelectDefaultWindow = { viewModel.setDefaultWindowMinutes(it) },
                            onSelectGentleSnooze = { viewModel.setGentleSnoozeMinutes(it) },
                            onStartDemoSimulation = {
                                val demoAlarm = uiState.nextEnabledAlarm ?: AlarmEntity(
                                    id = 0L,
                                    targetHour = 7,
                                    targetMinute = 0,
                                    label = "Demonstração Alvorada",
                                    windowMinutes = uiState.preferences.defaultWindowMinutes,
                                    soundProfileName = SoundProfile.MELODIA_ANTI_INERCIA.name,
                                    challengeTypeName = WakeChallengeType.DESLIZAR.name
                                )
                                viewModel.startSimulation(context, demoAlarm)
                                wakeOverlayVisible = true
                            }
                        )
                    }

                    composable(
                        route = ROUTE_EDITOR,
                        arguments = listOf(navArgument("alarmId") { type = NavType.LongType })
                    ) { entry ->
                        val alarmId = entry.arguments?.getLong("alarmId") ?: -1L
                        val loadedAlarm by produceState<AlarmEntity?>(initialValue = null, alarmId) {
                            value = if (alarmId > 0L) viewModel.getAlarm(alarmId) else null
                        }

                        if (alarmId <= 0L || loadedAlarm != null) {
                            AlarmEditorScreen(
                                existingAlarm = loadedAlarm,
                                defaultWindowMinutes = uiState.preferences.defaultWindowMinutes,
                                previewingSound = previewingSound,
                                onToggleSoundPreview = { viewModel.toggleSoundPreview(it) },
                                onStopSoundPreview = { viewModel.stopSoundPreview() },
                                onSave = { savedAlarm ->
                                    viewModel.saveAlarm(savedAlarm) {
                                        navController.popBackStack()
                                    }
                                },
                                onDelete = if (loadedAlarm != null) {
                                    { toDelete ->
                                        viewModel.deleteAlarm(toDelete) {
                                            navController.popBackStack()
                                        }
                                    }
                                } else null,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

private fun openSettingsSafely(context: android.content.Context, primaryIntent: Intent) {
    val launched = runCatching {
        context.startActivity(primaryIntent)
        true
    }.getOrDefault(false)
    if (!launched) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
            )
        }
    }
}
