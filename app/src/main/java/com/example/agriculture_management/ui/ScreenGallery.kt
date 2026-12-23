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

/** Open this file in Android Studio's Split/Design mode for all 20 reference screens. */
@Preview(name = "Nông Sản Xanh · 20 màn hình", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
fun FarmScreenPreview(@PreviewParameter(FarmScreenPreviewProvider::class) screen: Screen) {
    val context=LocalContext.current
    val state=remember { FarmState(context,"green_farm_preview", seedPreview = true) }
    FarmTheme { Surface(color=Cream) { ScreenGallery(screen,state) } }
}

@Composable
fun ScreenGallery(screen: Screen,state: FarmState) {
    val mainTabs = remember { setOf(Screen.Home, Screen.Lands, Screen.Report, Screen.Profile) }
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
            Screen.Splash -> SplashScreen {}
            Screen.Onboarding -> OnboardingScreen {}
            Screen.Login -> LoginScreen {}
            Screen.Home -> HomeScreen(
                state = state,
                go = {},
                detail = {},
                lands = state.lands,
                displayName = "Nguyễn Văn An",
                farmName = "Nông trại Xanh Đà Lạt",
                cropsCount = previewCrops.size,
                report = previewReport,
                recentLogs = state.logs,
                plantings = previewPlantings
            )
            Screen.Lands -> LandListScreen(
                state = state,
                back = {},
                add = {},
                detail = {},
                lands = state.lands,
                plantings = previewPlantings
            )
            Screen.LandDetail -> LandDetailScreen(state.lands.first(), state, {}, {}, {})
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
            Screen.Report -> ReportScreen(back = {})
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

    if (screen in mainTabs) {
        Scaffold(
            containerColor = Cream,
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
