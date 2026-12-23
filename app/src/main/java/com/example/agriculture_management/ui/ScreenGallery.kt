package com.example.agriculture_management.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider

class FarmScreenPreviewProvider : PreviewParameterProvider<Screen> {
    override val values = Screen.entries.filter { it != Screen.Record }.asSequence()
}

/** Open this file in Android Studio's Split/Design mode for all 18 reference screens. */
@Preview(name="Nông Sản Xanh · 18 màn hình",showBackground=true,widthDp=393,heightDp=852)
@Composable
fun FarmScreenPreview(@PreviewParameter(FarmScreenPreviewProvider::class) screen: Screen) {
    val context=LocalContext.current
    val state=remember { FarmState(context,"green_farm_preview", seedPreview = true) }
    FarmTheme { Surface(color=Cream) { ScreenGallery(screen,state) } }
}

@Composable
fun ScreenGallery(screen: Screen,state: FarmState) {
    when(screen) {
        Screen.Splash -> SplashScreen {}
        Screen.Onboarding -> OnboardingScreen {}
        Screen.Login -> LoginScreen {}
        Screen.Home -> ReferenceHome(state.name, state.lands, emptyList(), emptyMap(), com.example.agriculture_management.data.local.dao.FarmReportSummary(), state.products.sumOf { it.quantity }, state.logs, state.reminders.size, {}, {}, {})
        Screen.Lands -> ReferenceLands(state.lands, emptyList(), emptyList(), emptyList(), {}, {}, {}, {}, {})
        Screen.LandDetail, Screen.LandManagement -> LandDetailScreen(state.lands.first(),state,{},{},{})
        Screen.AddLand -> AddLandScreen(null,{},{})
        Screen.Crops -> CropsScreen(cropNames.map { com.example.agriculture_management.domain.model.CropOption(it, "preview", it) }, back = {}, onCreateCrop = { _, _, _, _, _ -> }, onUpdateCrop = { _, _, _, _, _, _ -> }, onArchiveCrop = {})
        Screen.AddPlanting -> AddPlantingScreen(state.lands,
            cropNames.map { com.example.agriculture_management.domain.model.CropOption(it, "preview", it) },
            emptyList(), "1", {}, save = {})
        Screen.QuickAction -> QuickActionScreen({},{},{})
        Screen.Logs -> LogsScreen(state, {}, add = {})
        Screen.Report -> ReportScreen()
        Screen.FarmWork -> FarmWorkScreen(
            emptyList(), emptyList(),
            com.example.agriculture_management.data.local.dao.FarmReportSummary(),
            false, {}, {}, {}, { _, _ -> }
        )
        Screen.Inventory -> InventoryScreen(state,{})
        Screen.Reminders -> RemindersScreen(state,{})
        Screen.Settings -> SettingsScreen(state,{},{},{})
        Screen.Backup -> BackupScreen(state,{},{})
        Screen.Profile -> ProfileScreen(state,{},logout={})
        Screen.More -> MoreScreen(state,{},{},{})
        Screen.Empty -> EmptyScreen({},{})
        Screen.Record -> RecordScreen(0,state,{},saved={})
    }
}
