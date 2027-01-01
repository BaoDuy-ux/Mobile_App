package com.example.agriculture_management.feature.landplot

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.agriculture_management.data.repository.LandPlotRepository
import com.example.agriculture_management.data.repository.PlantingRepository
import com.example.agriculture_management.domain.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class LandPlotUiState(
    val plots: List<LandPlot> = emptyList(),
    val archivedPlots: List<LandPlot> = emptyList(),
    val crops: List<CropOption> = emptyList(),
    val archivedCrops: List<CropOption> = emptyList(),
    val plantings: List<PlantingSummary> = emptyList(),
    val plantingHistory: List<PlantingSummary> = emptyList(),
    val loading: Boolean = true,
    val saving: Boolean = false,
    val error: String? = null
)

class LandPlotViewModel(
    private val repository: LandPlotRepository,
    private val plantings: PlantingRepository,
    private val farmId: String = LandPlotRepository.DEFAULT_FARM_ID,
    private val ensureDefaultFarmOnInit: Boolean = true
) : ViewModel() {
    var uiState by mutableStateOf(LandPlotUiState())
        private set

    init { load() }

    private fun load() {
        viewModelScope.launch {
            try {
                if (ensureDefaultFarmOnInit && farmId == LandPlotRepository.DEFAULT_FARM_ID) {
                    repository.ensureDefaultFarm()
                }
                plantings.ensureDefaultCrops(farmId)
                val plotPairFlow = combine(
                    repository.observePlots(farmId),
                    repository.observeArchivedPlots(farmId),
                    ::Pair
                )
                val cropPairFlow = combine(
                    plantings.observeCrops(farmId),
                    plantings.observeArchivedCrops(farmId),
                    ::Pair
                )
                val plantingPairFlow = combine(
                    plantings.observePlantings(farmId),
                    plantings.observePlantingHistory(farmId),
                    ::Pair
                )
                combine(plotPairFlow, cropPairFlow, plantingPairFlow) { plotPair, cropPair, plantingPair ->
                    Triple(plotPair, cropPair, plantingPair)
                }.collect { (plotPair, cropPair, plantingPair) ->
                    uiState = uiState.copy(
                        plots = plotPair.first,
                        archivedPlots = plotPair.second,
                        crops = cropPair.first,
                        archivedCrops = cropPair.second,
                        plantings = plantingPair.first,
                        plantingHistory = plantingPair.second,
                        loading = false
                    )
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { uiState = uiState.copy(loading = false, error = "Không thể tải dữ liệu. " + e.message.orEmpty()) }
        }
    }

    private fun save(operation: suspend () -> Unit) {
        if (uiState.saving || uiState.loading) return
        uiState = uiState.copy(saving = true, error = null)
        viewModelScope.launch {
            try { operation() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { uiState = uiState.copy(error = e.message ?: "Không thể lưu dữ liệu. Vui lòng thử lại.") }
            finally { uiState = uiState.copy(saving = false) }
        }
    }

    fun createPlot(
        name: String,
        areaM2: Long,
        location: String,
        note: String,
        photoUri: String?,
        latitude: Double? = null,
        longitude: Double? = null,
        onSaved: (LandPlot) -> Unit = {}
    ) = save {
        val plot = repository.createPlot(farmId, name, areaM2, location, note, photoUri, latitude, longitude).getOrThrow()
        onSaved(plot)
    }

    fun updatePlot(plot: LandPlot, onSaved: () -> Unit = {}) = save {
        repository.updatePlot(plot).getOrThrow()
        onSaved()
    }

    fun archivePlot(plotId: String, onArchived: () -> Unit = {}) = save {
        repository.archivePlot(plotId).getOrThrow()
        onArchived()
    }

    fun restorePlot(plotId: String, onRestored: () -> Unit = {}) = save {
        repository.restorePlot(plotId).getOrThrow()
        onRestored()
    }

    fun splitPlot(sourcePlotId: String, parts: List<SplitPlotPart>, onSplit: (List<LandPlot>) -> Unit = {}) = save {
        val result = repository.splitPlot(farmId, sourcePlotId, parts).getOrThrow()
        onSplit(result)
    }

    fun createPlanting(input: CreatePlanting, onSaved: () -> Unit) = save {
        plantings.create(farmId, input).getOrThrow()
        onSaved()
    }

    fun activatePlanting(plantingId: String, onActivated: () -> Unit = {}) = save {
        plantings.activatePlanting(farmId, plantingId).getOrThrow()
        onActivated()
    }

    fun completePlanting(plantingId: String, onCompleted: () -> Unit = {}) = save {
        plantings.completePlanting(farmId, plantingId).getOrThrow()
        onCompleted()
    }

    fun cancelPlanting(plantingId: String, onCancelled: () -> Unit = {}) = save {
        plantings.cancelPlanting(farmId, plantingId).getOrThrow()
        onCancelled()
    }

    fun createCrop(
        name: String,
        variety: String = "",
        growthDays: Int? = null,
        note: String = "",
        photoUri: String? = null,
        onSaved: (CropOption) -> Unit = {}
    ) = save {
        val crop = plantings.createCrop(farmId, name, variety, growthDays, note, photoUri, requirePhoto = true).getOrThrow()
        onSaved(crop)
    }

    fun updateCrop(
        cropId: String,
        name: String,
        variety: String = "",
        growthDays: Int? = null,
        note: String = "",
        photoUri: String? = null,
        onSaved: () -> Unit = {}
    ) = save {
        plantings.updateCrop(farmId, cropId, name, variety, growthDays, note, photoUri).getOrThrow()
        onSaved()
    }

    fun archiveCrop(cropId: String, onSaved: () -> Unit = {}) = save {
        plantings.archiveCrop(farmId, cropId).getOrThrow()
        onSaved()
    }

    fun restoreCrop(cropId: String, onRestored: () -> Unit = {}) = save {
        plantings.restoreCrop(farmId, cropId).getOrThrow()
        onRestored()
    }

    fun clearError() { uiState = uiState.copy(error = null) }
}