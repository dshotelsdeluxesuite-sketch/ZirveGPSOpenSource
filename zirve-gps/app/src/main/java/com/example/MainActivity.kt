package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.SettingsStore
import com.example.data.local.ZirveDatabase
import com.example.data.map.OfflineTileCache
import com.example.data.repository.ZirveRepository
import com.example.data.sensors.TelemetryEngine
import com.example.data.sync.NetworkMonitor
import com.example.ui.ZirveViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.AddWaypointDialog
import com.example.ui.components.BarometerCalibrateDialog
import com.example.ui.components.SaveTrackDialog
import com.example.ui.components.SyncStatusPill
import com.example.ui.screens.CockpitScreen
import com.example.ui.screens.OfflineMapScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.CrispSnow
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.MidnightSlate
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.PanelSlate
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SolarAmberContainer
import com.example.ui.theme.ZirveTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class ZirveTab(
    val routeId: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTagName: String
) {
    COCKPIT("cockpit", R.string.nav_cockpit, Icons.Filled.Speed, Icons.Outlined.Speed, "nav_cockpit_tab"),
    MAP("offline_map", R.string.nav_map, Icons.Filled.Map, Icons.Outlined.Map, "nav_map_tab"),
    VAULT("vault", R.string.nav_vault, Icons.Filled.Folder, Icons.Outlined.Folder, "nav_vault_tab")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            ZirveTheme {
                ZirveRootApp()
            }
        }
    }
}

@Composable
private fun ZirveRootApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            ZirveMainShell(
                currentUserId = user.uid,
                userEmail = user.email
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZirveMainShell(
    currentUserId: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ZirveViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(databaseId)
                val roomDb = ZirveDatabase.getInstance(app)
                val repository = ZirveRepository(
                    trackDao = roomDb.trackSessionDao(),
                    waypointDao = roomDb.waypointDao(),
                    db = firestore
                )
                ZirveViewModel(
                    currentUserId = currentUserId,
                    repository = repository,
                    telemetryEngine = TelemetryEngine(app),
                    networkMonitor = NetworkMonitor(app),
                    settingsStore = SettingsStore(app),
                    tileCache = OfflineTileCache(app)
                )
            }
        }
    )

    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val recording by viewModel.recordingState.collectAsStateWithLifecycle()
    val altitudeHistory by viewModel.altitudeHistory.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val waypoints by viewModel.waypoints.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val unitSystem by viewModel.unitSystem.collectAsStateWithLifecycle()
    val qnhHpa by viewModel.qnhHpa.collectAsStateWithLifecycle()
    val useTileLayer by viewModel.useTileLayer.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(ZirveTab.COCKPIT) }
    var showSaveTrackDialog by remember { mutableStateOf(false) }
    var showCalibrateDialog by remember { mutableStateOf(false) }
    var waypointDialogCoords by remember { mutableStateOf<Pair<Double?, Double?>?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    // Return to Cockpit tab on Back press from secondary tabs
    BackHandler(enabled = currentTab != ZirveTab.COCKPIT) {
        currentTab = ZirveTab.COCKPIT
    }

    // Collect ViewModel snackbar messages
    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (result[Manifest.permission.ACCESS_COARSE_LOCATION] == true)
        if (granted) {
            viewModel.onLocationPermissionGranted()
        } else {
            viewModel.onLocationPermissionDenied()
        }
    }

    // Check existing foreground location permission at startup
    LaunchedEffect(Unit) {
        val fineGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (fineGranted || coarseGranted) {
            viewModel.onLocationPermissionGranted()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MidnightSlate,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = DeepSlate,
                        titleContentColor = CrispSnow
                    ),
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall
                        )
                    },
                    actions = {
                        SyncStatusPill(
                            isOnline = isOnline,
                            pendingCount = pendingSyncCount,
                            syncState = syncState,
                            onClick = { viewModel.syncNow(silent = false) }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = DeepSlate,
                        contentColor = CrispSnow
                    ) {
                        ZirveTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SolarAmber,
                                    selectedTextColor = SolarAmber,
                                    indicatorColor = SolarAmberContainer,
                                    unselectedIconColor = MutedSteel,
                                    unselectedTextColor = MutedSteel
                                ),
                                modifier = Modifier.testTag(tab.testTagName)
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
                        containerColor = PanelSlate,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        ZirveTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = SolarAmber,
                                    selectedTextColor = SolarAmber,
                                    indicatorColor = SolarAmberContainer,
                                    unselectedIconColor = MutedSteel,
                                    unselectedTextColor = MutedSteel
                                ),
                                modifier = Modifier.testTag(tab.testTagName)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentTab) {
                        ZirveTab.COCKPIT -> CockpitScreen(
                            telemetry = telemetry,
                            recording = recording,
                            altitudeHistory = altitudeHistory,
                            unitSystem = unitSystem,
                            onRequestLocationPermission = {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            onStartRecording = { viewModel.startRecording() },
                            onStopRecordingRequested = { showSaveTrackDialog = true },
                            onOpenWaypointDialog = {
                                waypointDialogCoords = Pair(telemetry.latitude, telemetry.longitude)
                            },
                            onToggleUnitSystem = { viewModel.toggleUnitSystem() },
                            onOpenCalibrateDialog = { showCalibrateDialog = true }
                        )

                        ZirveTab.MAP -> OfflineMapScreen(
                            telemetry = telemetry,
                            recording = recording,
                            savedTracks = tracks,
                            waypoints = waypoints,
                            unitSystem = unitSystem,
                            isOnline = isOnline,
                            useTileLayer = useTileLayer,
                            tileCache = viewModel.tileCache,
                            onToggleMapLayer = { viewModel.toggleMapLayer() },
                            onRequestAddWaypoint = { lat, lon ->
                                waypointDialogCoords = Pair(lat, lon)
                            },
                            onDeleteWaypoint = { viewModel.deleteWaypoint(it) }
                        )

                        ZirveTab.VAULT -> VaultScreen(
                            userEmail = userEmail,
                            tracks = tracks,
                            waypoints = waypoints,
                            telemetry = telemetry,
                            unitSystem = unitSystem,
                            isOnline = isOnline,
                            pendingSyncCount = pendingSyncCount,
                            syncState = syncState,
                            onSyncNow = { viewModel.syncNow(silent = false) },
                            onDeleteTrack = { viewModel.deleteTrack(it) },
                            onDeleteWaypoint = { viewModel.deleteWaypoint(it) },
                            onSignOut = {
                                signOutUser(
                                    credentialManager = credentialManager,
                                    scope = scope
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    if (showSaveTrackDialog) {
        SaveTrackDialog(
            recording = recording,
            unitSystem = unitSystem,
            onSave = { title ->
                viewModel.stopAndSaveTrack(title)
                showSaveTrackDialog = false
            },
            onDiscard = {
                viewModel.discardRecording()
                showSaveTrackDialog = false
            },
            onDismiss = { showSaveTrackDialog = false }
        )
    }

    waypointDialogCoords?.let { (lat, lon) ->
        AddWaypointDialog(
            latitude = lat,
            longitude = lon,
            altitudeM = telemetry.effectiveAltitudeM,
            unitSystem = unitSystem,
            onSave = { name, category, note ->
                viewModel.addWaypoint(
                    name = name,
                    category = category,
                    note = note,
                    overrideLat = lat,
                    overrideLon = lon
                )
                waypointDialogCoords = null
            },
            onDismiss = { waypointDialogCoords = null }
        )
    }

    if (showCalibrateDialog) {
        BarometerCalibrateDialog(
            currentQnhHpa = qnhHpa,
            canCalibrateFromGps = telemetry.hasBarometer && telemetry.gpsAltitudeM != null,
            onApplyQnh = { viewModel.updateQnhPressure(it) },
            onCalibrateFromGps = { viewModel.calibrateBarometerFromGps() },
            onDismiss = { showCalibrateDialog = false }
        )
    }
}
