package com.example.agriculture_management.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.example.agriculture_management.core.Outcome
import com.example.agriculture_management.data.local.dao.CategoryExpenseTotal
import com.example.agriculture_management.data.local.dao.CropHarvestTotal
import com.example.agriculture_management.data.local.dao.CropRevenueTotal
import com.example.agriculture_management.data.local.dao.FarmReportSummary
import com.example.agriculture_management.data.local.dao.MonthlyFinanceRow
import com.example.agriculture_management.data.local.dao.MonthlyHarvestRow
import com.example.agriculture_management.domain.model.CropOption
import com.example.agriculture_management.domain.model.PlantingSummary

class FarmScreenPreviewProvider : PreviewParameterProvider<Screen> {
    override val values = Screen.entries.asSequence()
}

/** Open this file in Android Studio's Split/Design mode to preview the app screens. */
@Preview(name = "Nông Sản Xanh", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
fun FarmScreenPreview(@PreviewParameter(FarmScreenPreviewProvider::class) screen: Screen) {
    val context=LocalContext.current
    val state=remember { FarmState(context,"green_farm_preview", seedPreview = true) }
    FarmTheme { Surface(color=Cream) { ScreenGallery(screen,state) } }
}

@Composable
fun ScreenGallery(screen: Screen, state: FarmState) {
    val previewPlantings = remember {
        listOf(
            PlantingSummary("pl-1", "1", "crop-1", "Rau cải", 45000L, "2026-11-25", "2027-01-10", "ACTIVE"),
            PlantingSummary("pl-2", "2", "crop-3", "Cà chua", 30000L, "2026-12-01", "2027-02-15", "PLANNED")
        )
    }
    val previewReport = remember {
        FarmReportSummary(
            totalRevenueVnd = 4_850_000L,
            totalExpenseVnd = 1_620_000L,
            totalHarvestGrams = 185_000L,
            expenseByCategory = listOf(CategoryExpenseTotal("Phân bón", 920_000L), CategoryExpenseTotal("Hạt giống", 700_000L)),
            harvestByCrop = listOf(CropHarvestTotal("Rau cải", 110_000L), CropHarvestTotal("Cà chua", 75_000L)),
            revenueByCrop = listOf(CropRevenueTotal("Rau cải", 2_900_000L), CropRevenueTotal("Cà chua", 1_950_000L)),
            monthlyRevenue = listOf(MonthlyFinanceRow("2026-11", 2_100_000L), MonthlyFinanceRow("2026-12", 2_750_000L)),
            monthlyExpense = listOf(MonthlyFinanceRow("2026-11", 800_000L), MonthlyFinanceRow("2026-12", 820_000L)),
            monthlyHarvest = listOf(MonthlyHarvestRow("2026-11", 80_000L), MonthlyHarvestRow("2026-12", 105_000L))
        )
    }
    val previewCrops = remember {
        cropNames.map { CropOption(it, "preview", it, variety = "Giống chuẩn", growthDays = 45) }
    }

    @Composable
    fun ScreenContent() {
        when (screen) {
            Screen.Splash -> FieldWelcome(next = {}, toggleAppearance = {})
            Screen.Onboarding -> OnboardingScreen {}
            Screen.Login -> LoginScreen {}
            Screen.Home -> ReferenceHome(
                go = {},
                detail = {},
                lands = state.lands,
                displayName = "Nguyễn Văn An",
                cropPhotos = emptyMap(),
                report = previewReport,
                logs = state.logs,
                plantings = previewPlantings,
                stock = state.products.sumOf { it.quantity },
                reminders = state.reminders.count { !it.done },
                record = {}
            )
            Screen.Lands -> ReferenceLands(
                lands = state.lands,
                archived = emptyList(),
                plantings = previewPlantings,
                history = emptyList(),
                detail = {},
                restore = {},
                newLand = {},
                newPlanting = {},
                crops = {}
            )
            Screen.LandDetail -> {
                val land = state.lands.firstOrNull()
                if (land == null) {
                    EmptyScreen({}, {})
                } else {
                    FieldMonitorScreen(
                        land = land,
                        planting = previewPlantings.firstOrNull { it.plotId == land.id },
                        surveys = emptyList(),
                        activities = emptyList(),
                        tasks = emptyList(),
                        saving = false,
                        back = {},
                        manage = {},
                        editPhoto = {},
                        startPlanting = {},
                        openLogs = {},
                        saveSurvey = { _, _, _, _, _, _, _ -> Outcome.Ok(Unit) },
                        deleteSurvey = {},
                        water = { _, _, _ -> },
                        addTask = { _, _, _ -> },
                        moveTask = { _, _ -> },
                        postpone = {}
                    )
                }
            }
            Screen.LandManagement -> LandDetailScreen(state.lands.first(), state, {}, {}, {})
            Screen.AddLand -> AddLandScreen(null, {}, {})
            Screen.Crops -> CropsScreen(
                crops = previewCrops,
                back = {},
                onCreateCrop = { _, _, _, _, _ -> },
                onUpdateCrop = { _, _, _, _, _, _ -> },
                onArchiveCrop = {}
            )
            Screen.AddPlanting -> AddPlantingScreen(state.lands, previewCrops, previewPlantings, "1", {}, save = {})
            Screen.QuickAction -> QuickActionScreen({}, {}, {})
            Screen.Logs -> LogsScreen(state, {}, add = {})
            Screen.Report -> ReportScreen()
            Screen.FarmWork -> FarmWorkScreen(
                tasks = emptyList(),
                logs = emptyList(),
                report = previewReport,
                saving = false,
                back = {},
                openReminders = {},
                openReport = {},
                move = { _, _ -> }
            )
            Screen.Inventory -> InventoryScreen(state, {})
            Screen.Reminders -> RemindersScreen(state, {})
            Screen.Settings -> SettingsScreen(state, {}, {}, {})
            Screen.Backup -> BackupScreen(state, {}, {})
            Screen.Profile -> ProfileScreen(
                state = state,
                back = {},
                farmName = "Nông trại Xanh Đà Lạt",
                farmAddress = "Đà Lạt, Lâm Đồng",
                logout = {}
            )
            Screen.More -> MoreScreen(state, {}, {}, {})
            Screen.Empty -> EmptyScreen({}, {})
            Screen.Record -> RecordScreen(0, state, {}, saved = {})
        }
    }

    if (screen.showsFarmBottomNav) {
        Scaffold(
            containerColor = FarmColors.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = { FarmBottomNavBar(currentScreen = screen, onNavigate = {}, onQuickAdd = {}) }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                ScreenContent()
            }
        }
    } else {
        ScreenContent()
    }
}
