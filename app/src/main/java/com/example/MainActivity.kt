package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.credentials.CredentialManager
import com.example.auth.AuthScreen
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.data.AiMealAnalyzer
import com.example.data.NutritionRepository
import com.example.firebase.configureAppCheck
import com.example.model.FoodEntry
import com.example.model.UserProfile
import com.example.ui.CalorieViewModel
import com.example.ui.UiState
import com.example.ui.components.AiScanModal
import com.example.ui.components.GoalSettingsDialog
import com.example.ui.components.ManualFoodDialog
import com.example.ui.components.ProfileDialog
import com.example.ui.screens.CameraCaptureScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.screens.TrendsScreen
import com.example.ui.theme.CalorieTrackerTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class DashboardTab {
    TODAY,
    TRENDS
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before any UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            CalorieTrackerTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            val credentialManager = CredentialManager.create(context)
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            MainDashboardScreen(
                currentUserId = user.uid,
                userDisplayName = user.displayName,
                userEmail = user.email
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainDashboardScreen(
    currentUserId: String,
    userDisplayName: String?,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: CalorieViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                CalorieViewModel(
                    repository = NutritionRepository(db),
                    aiMealAnalyzer = AiMealAnalyzer(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val entriesState by viewModel.foodEntriesState.collectAsStateWithLifecycle()
    val dayEntries by viewModel.selectedDayEntries.collectAsStateWithLifecycle()
    val dayTotals by viewModel.selectedDayTotals.collectAsStateWithLifecycle()
    val weeklySummary by viewModel.weeklySummary.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var activeTab by rememberSaveable { mutableStateOf(DashboardTab.TODAY) }
    var showManualDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<FoodEntry?>(null) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showCameraCapture by remember { mutableStateOf(false) }
    var showCameraDeniedDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val message = snackbarMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearSnackbar()
        }
    }

    if (activeTab == DashboardTab.TRENDS && !showCameraCapture) {
        BackHandler {
            activeTab = DashboardTab.TODAY
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.analyzeMealPhoto(context, uri)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            showCameraDeniedDialog = false
            showCameraCapture = true
        } else {
            showCameraDeniedDialog = true
        }
    }

    fun launchCameraCapture() {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            showCameraCapture = true
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun launchPhotoPicker() {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = { showProfileDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("profile_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = "Account and settings"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = activeTab == DashboardTab.TODAY,
                            onClick = { activeTab = DashboardTab.TODAY },
                            icon = {
                                Icon(
                                    imageVector = if (activeTab == DashboardTab.TODAY) Icons.Rounded.Today else Icons.Outlined.Today,
                                    contentDescription = stringResource(R.string.nav_today)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_today)) },
                            modifier = Modifier.testTag("nav_today")
                        )
                        NavigationBarItem(
                            selected = activeTab == DashboardTab.TRENDS,
                            onClick = { activeTab = DashboardTab.TRENDS },
                            icon = {
                                Icon(
                                    imageVector = if (activeTab == DashboardTab.TRENDS) Icons.Rounded.BarChart else Icons.Outlined.BarChart,
                                    contentDescription = stringResource(R.string.nav_trends)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_trends)) },
                            modifier = Modifier.testTag("nav_trends")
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
                if (useNavigationRail) {
                    NavigationRail {
                        NavigationRailItem(
                            selected = activeTab == DashboardTab.TODAY,
                            onClick = { activeTab = DashboardTab.TODAY },
                            icon = {
                                Icon(
                                    imageVector = if (activeTab == DashboardTab.TODAY) Icons.Rounded.Today else Icons.Outlined.Today,
                                    contentDescription = stringResource(R.string.nav_today)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_today)) }
                        )
                        NavigationRailItem(
                            selected = activeTab == DashboardTab.TRENDS,
                            onClick = { activeTab = DashboardTab.TRENDS },
                            icon = {
                                Icon(
                                    imageVector = if (activeTab == DashboardTab.TRENDS) Icons.Rounded.BarChart else Icons.Outlined.BarChart,
                                    contentDescription = stringResource(R.string.nav_trends)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_trends)) }
                        )
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 720.dp)) {
                        when (activeTab) {
                            DashboardTab.TODAY -> TodayScreen(
                                selectedDate = selectedDate,
                                profileState = profileState,
                                entriesState = entriesState,
                                dayEntries = dayEntries,
                                dayTotals = dayTotals,
                                onPreviousDay = { viewModel.shiftSelectedDate(-1) },
                                onNextDay = { viewModel.shiftSelectedDate(1) },
                                onEditGoalClick = { showGoalDialog = true },
                                onTakePhotoClick = ::launchCameraCapture,
                                onChoosePhotoClick = ::launchPhotoPicker,
                                onAddManualClick = {
                                    editingEntry = null
                                    showManualDialog = true
                                },
                                onEditEntryClick = { entry ->
                                    editingEntry = entry
                                    showManualDialog = true
                                },
                                onDeleteEntryClick = { entry ->
                                    viewModel.deleteFoodEntry(entry)
                                }
                            )

                            DashboardTab.TRENDS -> TrendsScreen(
                                weeklySummary = weeklySummary,
                                profileState = profileState,
                                selectedDate = selectedDate,
                                onSelectDate = { dateIso ->
                                    viewModel.selectDate(dateIso)
                                    activeTab = DashboardTab.TODAY
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showManualDialog) {
        ManualFoodDialog(
            initialEntry = editingEntry,
            onDismiss = {
                showManualDialog = false
                editingEntry = null
            },
            onConfirm = { name, calories, protein, carbs, fat, mealType ->
                val current = editingEntry
                if (current == null) {
                    viewModel.addManualFood(name, calories, protein, carbs, fat, mealType)
                } else {
                    viewModel.updateFoodEntry(
                        entryId = current.id,
                        name = name,
                        calories = calories,
                        protein = protein,
                        carbs = carbs,
                        fat = fat,
                        dateIso = current.date,
                        mealType = mealType
                    )
                }
                showManualDialog = false
                editingEntry = null
            }
        )
    }

    if (showGoalDialog) {
        val currentProfile = (profileState as? UiState.Success)?.data ?: UserProfile()
        GoalSettingsDialog(
            profile = currentProfile,
            onDismiss = { showGoalDialog = false },
            onSave = { dailyGoal, proteinGoal, carbsGoal, fatGoal ->
                viewModel.updateGoals(dailyGoal, proteinGoal, carbsGoal, fatGoal)
                showGoalDialog = false
            }
        )
    }

    if (showProfileDialog) {
        ProfileDialog(
            displayName = userDisplayName,
            email = userEmail,
            onEditGoals = { showGoalDialog = true },
            onSignOut = {
                showProfileDialog = false
                signOutUser(credentialManager, scope)
            },
            onDismiss = { showProfileDialog = false }
        )
    }

    AiScanModal(
        scanState = scanState,
        isSaving = isSaving,
        onDismiss = viewModel::dismissScan,
        onRetry = viewModel::retryAnalysis,
        onMealTypeSelected = viewModel::setReviewMealType,
        onItemUpdated = viewModel::updateScannedItem,
        onSaveSelected = viewModel::saveScannedItems
    )

    if (showCameraCapture) {
        CameraCaptureScreen(
            onPhotoCaptured = { uri ->
                showCameraCapture = false
                viewModel.analyzeMealPhoto(context, uri)
            },
            onClose = { showCameraCapture = false },
            onError = { message ->
                showCameraCapture = false
                viewModel.showMessage(message)
            }
        )
    }

    if (showCameraDeniedDialog) {
        val activity = context as? android.app.Activity
        val canShowRationale = activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
        AlertDialog(
            onDismissRequest = { showCameraDeniedDialog = false },
            title = { Text("Camera Permission Needed") },
            text = {
                Text(
                    "Camera access lets you take photos of your meals directly inside Calorie Tracker for AI calorie and macro estimation. You can also choose a meal photo from your gallery."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCameraDeniedDialog = false
                        if (canShowRationale) {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        } else {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            )
                            context.startActivity(intent)
                        }
                    }
                ) {
                    Text(if (canShowRationale) "Allow Camera" else "Open Settings")
                }
            },
            dismissButton = {
                Row {
                    OutlinedButton(
                        onClick = {
                            showCameraDeniedDialog = false
                            launchPhotoPicker()
                        }
                    ) {
                        Text("Gallery")
                    }
                    TextButton(onClick = { showCameraDeniedDialog = false }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}
