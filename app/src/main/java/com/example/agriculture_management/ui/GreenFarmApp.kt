package com.example.agriculture_management.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.agriculture_management.data.remote.FirebaseCloudSyncManager
import com.example.agriculture_management.data.repository.FarmOperationsRepository
import com.example.agriculture_management.data.repository.FarmRecordStatus
import com.example.agriculture_management.data.repository.FieldSurveyRepository
import com.example.agriculture_management.data.local.database.FarmDatabaseProvider
import com.example.agriculture_management.data.repository.AuthRepository
import com.example.agriculture_management.data.repository.LandPlotRepository
import com.example.agriculture_management.data.repository.PlantingRepository
import com.example.agriculture_management.data.repository.PlotCropZoneRepository
import com.example.agriculture_management.data.repository.SharedPrefsAuthSessionStore
import com.example.agriculture_management.core.Outcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.agriculture_management.domain.model.LandPlot
import com.example.agriculture_management.domain.model.PlantingSummary
import com.example.agriculture_management.feature.auth.AuthViewModel
import com.example.agriculture_management.feature.landplot.LandPlotViewModel
import com.example.agriculture_management.feature.operations.FarmOperationsViewModel
import com.example.agriculture_management.platform.clock.SystemAppClock
import com.example.agriculture_management.platform.reminder.ReminderNotificationWorker

enum class Screen {
    Splash, Onboarding, Login, Home, Lands, LandDetail, AddLand, Crops, AddPlanting, QuickAction,
    Logs, Report, Inventory, Reminders, Settings, Backup, Profile, More, Empty, Record, LandManagement, FarmWork
}

@Composable
fun GreenFarmApp(store: FarmState? = null) {
    val context = LocalContext.current
    val state = remember(store) { store ?: FarmState(context.applicationContext) }
    val systemDark = isSystemInDarkTheme()
    val themePrefs = remember(context) { context.getSharedPreferences("farm_appearance", android.content.Context.MODE_PRIVATE) }
    var appearanceOverride by remember { mutableStateOf(themePrefs.takeIf { it.contains("dark") }?.getBoolean("dark", false)) }
    val dark = appearanceOverride ?: systemDark
    fun setAppearance(value: Boolean) {
        appearanceOverride = value
        themePrefs.edit().putBoolean("dark", value).apply()
    }
    val database = remember { FarmDatabaseProvider.get(context.applicationContext) }
    val cloudSyncManager = remember(context, database) {
        FirebaseCloudSyncManager(context.applicationContext, database, SystemAppClock)
    }
    val cloudSyncState by cloudSyncManager.state.collectAsState()
    val appScope = rememberCoroutineScope()

    val authRepository = remember(database, context, cloudSyncManager) {
        AuthRepository(database, SharedPrefsAuthSessionStore(context.applicationContext), SystemAppClock, cloudSyncManager)
    }
    val authViewModel: AuthViewModel = viewModel(factory = AuthViewModel.Factory(authRepository))
    val authState by authViewModel.uiState.collectAsState()

    val activeFarmId = authState.farm?.id ?: LandPlotRepository.DEFAULT_FARM_ID

    val plotViewModel: LandPlotViewModel = viewModel(
        key = "plots-$activeFarmId",
        factory = remember(database, activeFarmId) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                    LandPlotViewModel(
                        repository = LandPlotRepository(database, SystemAppClock),
                        plantings = PlantingRepository(database, SystemAppClock),
                        farmId = activeFarmId,
                        ensureDefaultFarmOnInit = false
                    ) as T
            }
        }
    )
    val plotState = plotViewModel.uiState
    val roomLands = plotState.plots.map { plot -> plot.toLand(plotState.plantings.filter { it.plotId == plot.id }) }

    val operationsRepository = remember(database) { FarmOperationsRepository(database) }
    val operationsViewModel: FarmOperationsViewModel = viewModel(
        key = "ops-$activeFarmId",
        factory = remember(operationsRepository, activeFarmId) {
            FarmOperationsViewModel.Factory(operationsRepository, activeFarmId)
        }
    )
    val opsState by operationsViewModel.uiState.collectAsState()
    val surveyRepository = remember(database) { FieldSurveyRepository(database) }
    val surveys = key(activeFarmId) {
        val flow = remember(surveyRepository, activeFarmId) { surveyRepository.observe(activeFarmId) }
        flow.collectAsState(initial = emptyList()).value
    }
    val plotCropZoneRepository = remember(database) { PlotCropZoneRepository(database) }
    val cropZones = key(activeFarmId) {
        val flow = remember(plotCropZoneRepository, activeFarmId) { plotCropZoneRepository.observe(activeFarmId) }
        flow.collectAsState(initial = emptyList()).value
    }
    val roomLogs = remember(opsState.activities, opsState.harvests, opsState.sales, opsState.expenses) {
        buildRoomLogs(opsState)
    }

    var route by rememberSaveable { mutableStateOf(Screen.Splash.name) }
    var history by rememberSaveable { mutableStateOf(listOf<String>()) }
    var selectedLand by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    var recordKind by rememberSaveable { mutableStateOf(0) }

    fun go(screen: Screen) { history = history + route; route = screen.name }
    fun back() { route = history.lastOrNull() ?: Screen.Home.name; history = history.dropLast(1) }
    fun home() { history = emptyList(); route = Screen.Home.name }
    fun message(text: String) { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }

    LaunchedEffect(authState.user?.displayName) {
        val realName = authState.user?.displayName
        if (!realName.isNullOrBlank() && state.name != realName) {
            state.name = realName
        }
    }

    LaunchedEffect(authState.initialized, authState.isLoggedIn, route) {
        val screen = Screen.valueOf(route)
        if (authState.initialized && !authState.isLoggedIn && screen !in setOf(Screen.Splash, Screen.Onboarding, Screen.Login)) {
            history = emptyList()
            route = Screen.Login.name
        }
    }

    LaunchedEffect(authState.error, authState.successMessage, route) {
        val currentScreen = runCatching { Screen.valueOf(route) }.getOrNull()
        val msg = authState.successMessage ?: if (currentScreen != Screen.Login) authState.error else null
        if (msg != null) {
            message(msg)
            authViewModel.clearMessages()
        }
    }

    LaunchedEffect(opsState.error, opsState.successMessage) {
        (opsState.error ?: opsState.successMessage)?.let {
            message(it)
            operationsViewModel.clearMessages()
        }
    }

    LaunchedEffect(Unit) {
        if (state.notifications) {
            ReminderNotificationWorker.schedulePeriodicChecks(context.applicationContext)
        }
    }

    LaunchedEffect(
        authState.isLoggedIn,
        cloudSyncState.signedIn,
        authState.user,
        authState.farm,
        plotState.plots,
        plotState.crops,
        plotState.plantings,
        plotState.plantingHistory,
        opsState.activities,
        opsState.harvests,
        opsState.sales,
        opsState.expenses,
        opsState.reminders,
        surveys,
        cropZones
    ) {
        val currentUser = authState.user ?: return@LaunchedEffect
        val currentFarm = authState.farm ?: return@LaunchedEffect
        if (!authState.isLoggedIn || !cloudSyncState.signedIn || plotState.loading || opsState.loading) {
            return@LaunchedEffect
        }
        delay(3_000L)
        withContext(Dispatchers.IO) {
            cloudSyncManager.pushSnapshot(currentUser, currentFarm)
        }
    }

    LaunchedEffect(plotState.error) {
        plotState.error?.let { message(it); plotViewModel.clearError() }
    }

    val screen = Screen.valueOf(route)
    val land = roomLands.find { it.id == selectedLand }
    BackHandler(history.isNotEmpty()) { back() }

    FarmTheme(dark = dark) {
        val palette = FarmColors
        Scaffold(
            modifier = Modifier.background(
                Brush.verticalGradient(listOf(palette.glow, palette.background, palette.background, palette.glow))
            ),
            containerColor = Color.Transparent,
            contentColor = palette.text,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (screen.showsFarmBottomNav) {
                    FarmBottomNavBar(
                        currentScreen = screen,
                        onNavigate = { target ->
                            history = emptyList()
                            route = target.name
                        },
                        onQuickAdd = {
                            recordKind = 0
                            go(Screen.Record)
                        }
                    )
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).imePadding()) {
                key(route, activeFarmId) {
                    when (screen) {
                        Screen.Splash -> FieldWelcome(
                            next = { if (authState.isLoggedIn) home() else go(Screen.Onboarding) },
                            toggleAppearance = { setAppearance(!dark) }
                        )
                        Screen.Onboarding -> OnboardingScreen {
                            if (authState.isLoggedIn) home() else go(Screen.Login)
                        }
                        Screen.Login -> LoginScreen(
                            loading = authState.loading,
                            authError = authState.error,
                            onLogin = { id, pass ->
                                authViewModel.login(id, pass) { home() }
                            },
                            onRegister = { name, email, phone, pass, farmName ->
                                authViewModel.register(name, email, phone, pass, farmName) { home() }
                            },
                            onResetPassword = { email, phone, newPass, onDone, onError ->
                                authViewModel.resetPassword(email, phone, newPass, onDone, onError)
                            }
                        )
                        Screen.Home -> ReferenceHome(
                            displayName = authState.user?.displayName ?: "Anh Nông Dân",
                            lands = roomLands,
                            plantings = plotState.plantings,
                            cropPhotos = plotState.crops.associate { it.id to it.photoUri },
                            report = opsState.report,
                            stock = opsState.inventory.sumOf { it.totalKg },
                            logs = roomLogs,
                            reminders = opsState.reminders.count { FarmRecordStatus.isOpenReminder(it.status) },
                            go = ::go,
                            detail = { selectedLand = it; go(Screen.LandDetail) },
                            record = { recordKind = it; go(Screen.Record) },
                            toggleAppearance = { setAppearance(!dark) },
                            weather = { FarmWeatherCard(activeFarmId) },
                            monitoring = {
                                ReferenceCard(Modifier.fillMaxWidth(), onClick = { go(Screen.FarmWork) }) {
                                    Row(Modifier.fillMaxWidth().padding(11.dp), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ReferenceIcon(Icons.Outlined.Checklist, palette.accent)
                                        Column(Modifier.weight(1f)) {
                                            Text("Điều phối công việc", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                            Text("${opsState.reminders.count { FarmRecordStatus.isOpenReminder(it.status) }} việc đang mở", color = palette.muted, fontSize = 11.sp)
                                        }
                                        Icon(Icons.Outlined.ChevronRight, null, tint = palette.accent)
                                    }
                                }
                                FieldOverview(
                                    roomLands, plotState.plantings, surveys,
                                    allLands = { go(Screen.Lands) },
                                    detail = { selectedLand = it; go(Screen.LandDetail) },
                                    crops = plotState.crops
                                )
                            }
                        )
                        Screen.Lands -> ReferenceLands(
                            lands = roomLands,
                            archived = plotState.archivedPlots.map { it.toLand(emptyList()) },
                            plantings = plotState.plantings,
                            history = plotState.plantingHistory,
                            detail = { selectedLand = it; go(Screen.LandDetail) },
                            restore = { plotViewModel.restorePlot(it) { message("Đã khôi phục thửa đất") } },
                            newLand = { editing = false; go(Screen.AddLand) },
                            newPlanting = { selectedLand = ""; go(Screen.AddPlanting) },
                            crops = { go(Screen.Crops) },
                            harvestedPlotIds = opsState.harvests.map { it.plotId }.toSet()
                        )
                        Screen.LandDetail -> if (land != null) {
                            val current = plotState.plantings.filter { it.plotId == land.id }
                            val all = current + plotState.plantingHistory.filter { it.plotId == land.id }
                            val active = current.firstOrNull { it.status == "ACTIVE" }
                            val display = active ?: current.firstOrNull()
                            val plantingId = display?.id
                            FieldMonitorScreen(
                                land = land,
                                planting = display,
                                surveys = surveys.filter { it.plotId == land.id },
                                activities = opsState.activities.filter { it.plotId == land.id },
                                tasks = opsState.reminders.filter { reminder -> all.any { it.id == reminder.plantingId } },
                                saving = opsState.saving,
                                back = ::back,
                                manage = { go(Screen.LandManagement) },
                                editPhoto = { editing = true; go(Screen.AddLand) },
                                startPlanting = { go(Screen.AddPlanting) },
                                openLogs = { go(Screen.Logs) },
                                saveSurvey = { scores, moisture, note, estimate, cropId, rows, cols ->
                                    surveyRepository.record(activeFarmId, land.id, scores, note, estimate, moisture, cropId, rows, cols)
                                },
                                deleteSurvey = { surveyRepository.delete(activeFarmId, it) },
                                water = { minutes, note, onSaved ->
                                    if (plantingId != null) operationsViewModel.recordIrrigation(plantingId, minutes, note, onSaved)
                                },
                                addTask = { title, date, onSaved ->
                                    if (plantingId != null) operationsViewModel.addReminder(plantingId, title, date, onSaved)
                                },
                                moveTask = operationsViewModel::moveTask,
                                postpone = { operationsViewModel.postponeTask(it) { message("Đã dời lịch tưới thêm 1 giờ") } },
                                plantings = all,
                                crops = plotState.crops,
                                farmId = activeFarmId,
                                cropZones = cropZones.filter { it.plotId == land.id },
                                saveCropZones = { rows, cols, cells ->
                                    plotCropZoneRepository.save(activeFarmId, land.id, rows, cols, cells).let { outcome ->
                                        when (outcome) {
                                            is Outcome.Ok -> Outcome.Ok(Unit)
                                            is Outcome.Rejected -> outcome
                                        }
                                    }
                                },
                                onSplitPlot = { parts ->
                                    plotViewModel.splitPlot(land.id, parts) {
                                        message("Đã chia thành ${parts.size} thửa đất nhỏ")
                                    }
                                }
                            )
                        } else {
                            EmptyScreen(::back) { editing = false; go(Screen.AddLand) }
                        }
                        Screen.LandManagement -> if (land != null) {
                            val plotPlantings = plotState.plantings.filter { it.plotId == land.id }
                            val plotHistory = plotState.plantingHistory.filter { it.plotId == land.id }
                            val plotPlantingIds = (plotPlantings + plotHistory).map { it.id }.toSet()
                            LandDetailScreen(
                                land = land,
                                state = state,
                                back = ::back,
                                edit = { editing = true; go(Screen.AddLand) },
                                plant = { go(Screen.AddPlanting) },
                                plantings = plotPlantings,
                                plotLogs = roomLogs.filter { it.plotId == land.id },
                                plotExpenses = opsState.expenses.filter {
                                    it.status == FarmRecordStatus.POSTED && it.plantingId in plotPlantingIds
                                },
                                plantingHistory = plotHistory,
                                cropPhotos = plotState.crops.associate { it.id to it.photoUri },
                                onCompletePlanting = { plantingId ->
                                    plotViewModel.completePlanting(plantingId) {
                                        message("Đã hoàn thành vụ trồng")
                                    }
                                },
                                onCancelPlanting = { plantingId ->
                                    plotViewModel.cancelPlanting(plantingId) {
                                        message("Đã hủy vụ trồng")
                                    }
                                },
                                onArchivePlot = {
                                    plotViewModel.archivePlot(land.id) {
                                        history = emptyList()
                                        route = Screen.Lands.name
                                        message("Đã lưu trữ thửa đất")
                                    }
                                },
                                onActivatePlanting = { plantingId ->
                                    plotViewModel.activatePlanting(plantingId) {
                                        message("Đã kích hoạt vụ trồng")
                                    }
                                },
                                onSplitPlot = { parts ->
                                    plotViewModel.splitPlot(land.id, parts) {
                                        message("Đã chia thành ${parts.size} thửa đất nhỏ")
                                    }
                                },
                                saving = plotState.saving
                            )
                        } else {
                            EmptyScreen(::back) { editing = false; go(Screen.AddLand) }
                        }
                        Screen.AddLand -> AddLandScreen(if (editing) land else null, ::back) { updated ->
                            val existing = plotState.plots.firstOrNull { it.id == updated.id }
                            if (existing == null) {
                                plotViewModel.createPlot(
                                    name = updated.name,
                                    areaM2 = updated.area.toLong(),
                                    location = updated.location,
                                    note = updated.note,
                                    photoUri = updated.photo.ifBlank { null },
                                    latitude = updated.latitude,
                                    longitude = updated.longitude
                                ) { created ->
                                    selectedLand = created.id
                                    editing = false
                                    back()
                                    message("Đã lưu thửa đất")
                                }
                            } else {
                                plotViewModel.updatePlot(
                                    existing.copy(
                                        name = updated.name,
                                        areaM2 = updated.area.toLong(),
                                        location = updated.location,
                                        note = updated.note,
                                        photoUri = updated.photo.ifBlank { null },
                                        latitude = updated.latitude,
                                        longitude = updated.longitude
                                    )
                                ) {
                                    selectedLand = updated.id
                                    editing = false
                                    back()
                                    message("Đã cập nhật thửa đất")
                                }
                            }
                        }
                        Screen.Crops -> CropsScreen(
                            crops = plotState.crops,
                            archivedCrops = plotState.archivedCrops,
                            saving = plotState.saving,
                            back = ::back,
                            onCreateCrop = { name, variety, days, note, photoUri ->
                                plotViewModel.createCrop(name, variety, days, note, photoUri) {
                                    message("Đã thêm loại cây trồng")
                                }
                            },
                            onUpdateCrop = { cropId, name, variety, days, note, photoUri ->
                                plotViewModel.updateCrop(cropId, name, variety, days, note, photoUri) {
                                    message("Đã cập nhật loại cây trồng")
                                }
                            },
                            onArchiveCrop = { cropId ->
                                plotViewModel.archiveCrop(cropId) {
                                    message("Đã ẩn loại cây trồng")
                                }
                            },
                            onRestoreCrop = { cropId ->
                                plotViewModel.restoreCrop(cropId) {
                                    message("Đã khôi phục loại cây trồng")
                                }
                            }
                        )
                        Screen.AddPlanting -> AddPlantingScreen(
                            lands = roomLands,
                            crops = plotState.crops,
                            plantings = plotState.plantings,
                            selectedId = selectedLand,
                            back = ::back,
                            loading = plotState.loading,
                            saving = plotState.saving,
                            addLand = { editing = false; go(Screen.AddLand) },
                            onQuickAddCrop = { name, variety, days, note, photoUri, onDone ->
                                plotViewModel.createCrop(name, variety, days, note, photoUri) { created ->
                                    message("Đã thêm cây \"${created.name}\"")
                                    onDone(created)
                                }
                            }
                        ) { input ->
                            plotViewModel.createPlanting(input) {
                                selectedLand = input.plotId
                                back()
                                message(
                                    if (input.status == "PLANNED") "Đã đặt lịch vụ trồng dự kiến"
                                    else "Đã lưu vụ trồng"
                                )
                            }
                        }
                        Screen.QuickAction -> QuickActionScreen(
                            back = ::back,
                            go = { target ->
                                if (target == Screen.AddLand) editing = false
                                go(target)
                            }
                        ) { recordKind = it; go(Screen.Record) }
                        Screen.Logs -> LogsScreen(state, ::back, operationsViewModel, farmId = activeFarmId) { go(Screen.QuickAction) }
                        Screen.Report -> ReportScreen(operationsViewModel, activeFarmId) { go(Screen.Logs) }
                        Screen.FarmWork -> FarmWorkScreen(
                            tasks = opsState.reminders,
                            logs = opsState.activities,
                            report = opsState.report,
                            saving = opsState.saving,
                            back = ::back,
                            openReminders = { go(Screen.Reminders) },
                            openReport = { go(Screen.Report) },
                            move = operationsViewModel::moveTask
                        )
                        Screen.Inventory -> InventoryScreen(state, ::back, plotState.crops, operationsViewModel, activeFarmId)
                        Screen.Reminders -> RemindersScreen(state, ::back, operationsViewModel, roomLands, plotState.plantings)
                        Screen.Settings -> SettingsScreen(state, ::back, ::go, ::message, operationsViewModel, ::setAppearance)
                        Screen.Backup -> BackupScreen(
                            state = state,
                            back = ::back,
                            message = ::message,
                            operationsViewModel = operationsViewModel,
                            cloudSyncState = cloudSyncState,
                            onCloudSyncUp = {
                                val u = authState.user
                                val f = authState.farm
                                if (u == null || f == null) {
                                    message("Vui lòng đăng nhập để đồng bộ lên Firebase")
                                } else {
                                    appScope.launch {
                                        when (val out = withContext(Dispatchers.IO) { cloudSyncManager.pushSnapshot(u, f) }) {
                                            is Outcome.Ok -> message("Đã đồng bộ dữ liệu lên Firebase")
                                            is Outcome.Rejected -> message(out.reasons.firstOrNull() ?: "Đồng bộ thất bại")
                                        }
                                    }
                                }
                            },
                            onCloudSyncDown = {
                                appScope.launch {
                                    when (val out = withContext(Dispatchers.IO) { cloudSyncManager.pullAndRestoreSnapshot() }) {
                                        is Outcome.Ok -> message(
                                            if (out.value) "Đã tải và khôi phục dữ liệu từ Firebase"
                                            else "Chưa có bản sao lưu nào trên Firebase"
                                        )
                                        is Outcome.Rejected -> message(out.reasons.firstOrNull() ?: "Không thể tải từ Firebase")
                                    }
                                }
                            }
                        )
                        Screen.Profile -> ProfileScreen(
                            state = state,
                            back = ::back,
                            operationsViewModel = operationsViewModel,
                            user = authState.user,
                            farmName = authState.farm?.name.orEmpty(),
                            farmAddress = authState.farm?.address.orEmpty(),
                            cloudSyncState = cloudSyncState,
                            onUpdateProfile = { name, email, phone, onDone, onError ->
                                authViewModel.updateProfile(name, email, phone, onDone, onError)
                            },
                            onUpdateFarm = { name, address, onDone, onError ->
                                authViewModel.updateFarm(name, address, onDone, onError)
                            },
                            onChangePassword = { oldPass, newPass, onDone, onError ->
                                authViewModel.changePassword(oldPass, newPass, onDone, onError)
                            },
                            onNavigate = ::go,
                            logout = {
                                authViewModel.logout()
                                history = emptyList()
                                route = Screen.Login.name
                            }
                        )
                        Screen.More -> MoreScreen(
                            state = state,
                            back = ::back,
                            go = ::go,
                            message = ::message,
                            operationsViewModel = operationsViewModel,
                            farmName = authState.farm?.name.orEmpty(),
                            farmAddress = authState.farm?.address.orEmpty(),
                            ownerName = authState.user?.displayName.orEmpty(),
                            plotCount = roomLands.size
                        )
                        Screen.Empty -> EmptyScreen(::back) { editing = false; go(Screen.AddLand) }
                        Screen.Record -> RecordScreen(
                            kind = recordKind,
                            state = state,
                            back = ::back,
                            plantings = plotState.plantings,
                            crops = plotState.crops,
                            operationsViewModel = operationsViewModel,
                            lands = roomLands,
                            onCreatePlanting = { go(Screen.AddPlanting) }
                        ) {
                            back()
                            message("Đã lưu hoạt động")
                        }
                    }
                }
            }
        }
    }
}

private fun LandPlot.toLand(plantings: List<PlantingSummary>): Land = Land(
    id = id,
    name = name,
    area = areaM2.toInt(),
    location = location,
    note = note,
    photo = photoUri.orEmpty(),
    crop = plantings.map { it.cropName }.distinct().joinToString(", "),
    cropAreas = plantings.groupBy { it.cropName }.mapValues { (_, rows) ->
        ((rows.sumOf { it.areaM2x100 } + 99) / 100).toInt()
    },
    latitude = latitude,
    longitude = longitude
)

internal val Screen.showsFarmBottomNav: Boolean
    get() = when (this) {
        Screen.Home, Screen.Lands, Screen.LandDetail, Screen.LandManagement, Screen.Report, Screen.Profile -> true
        else -> false
    }

@Composable
fun FarmBottomNavBar(
    currentScreen: Screen,
    onNavigate: (Screen) -> Unit,
    onQuickAdd: () -> Unit
) {
    val palette = FarmColors
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp)
        .shadow(5.dp, RoundedCornerShape(28.dp)).farmGlass(palette, RoundedCornerShape(28.dp))) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            @Composable
            fun NavTabItem(target: Screen, label: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
                val selected = currentScreen == target || target == Screen.Lands &&
                    (currentScreen == Screen.LandDetail || currentScreen == Screen.LandManagement)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .clickable { onNavigate(target) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        icon,
                        contentDescription = label,
                        tint = if (selected) palette.accent else palette.muted,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) palette.accent else palette.muted,
                        maxLines = 1
                    )
                }
            }

            NavTabItem(Screen.Home, "Trang chủ", Icons.Filled.Home)
            NavTabItem(Screen.Lands, "Thửa đất", Icons.Filled.Landscape)

            // Elevated center circular green "+" action button
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .shadow(6.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(if (palette.dark) Color(0xFF90B94F) else Color(0xFF66944D), palette.action)))
                        .clickable(onClick = onQuickAdd),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.Add,
                        contentDescription = "Thêm nhật ký",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            NavTabItem(Screen.Report, "Báo cáo", Icons.Filled.BarChart)
            NavTabItem(Screen.Profile, "Cá nhân", Icons.Filled.Person)
        }
    }
}
