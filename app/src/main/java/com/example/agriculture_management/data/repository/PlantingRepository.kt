package com.example.agriculture_management.data.repository

import androidx.room.withTransaction
import com.example.agriculture_management.data.local.database.FarmDatabase
import com.example.agriculture_management.data.local.entity.CropEntity
import com.example.agriculture_management.data.local.entity.PlantingEntity
import com.example.agriculture_management.domain.model.CreatePlanting
import com.example.agriculture_management.domain.model.CropOption
import com.example.agriculture_management.platform.clock.AppClock
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class PlantingRepository(private val database: FarmDatabase, private val clock: AppClock) {
    fun observeCrops(farmId: String) = database.cropDao().observeCrops(farmId)
    fun observeArchivedCrops(farmId: String) = database.cropDao().observeArchivedCrops(farmId)
    fun observePlantings(farmId: String) = database.plantingDao().observeCurrent(farmId)
    fun observePlantingHistory(farmId: String) = database.plantingDao().observeHistory(farmId)

    suspend fun ensureDefaultCrops(farmId: String) {
        database.withTransaction {
            requireNotNull(database.farmDao().findById(farmId)) { "Không tìm thấy nông trại." }
            val now = clock.nowEpochMs()
            database.cropDao().insertDefaults(listOf("Rau cải", "Rau muống", "Cà chua", "Ớt").mapIndexed { index, name ->
                CropEntity("$farmId-crop-$index", farmId, name, createdAt = now, updatedAt = now)
            })
            database.cropDao().deleteUnusedLegacyDefaultCrop(farmId, "$farmId-crop-4")
        }
    }

    suspend fun create(farmId: String, input: CreatePlanting): Result<String> = try {
        val (planted, harvest) = validateCreateInput(input)
        val id = database.withTransaction {
            val plot = requireNotNull(database.plotDao().findById(input.plotId)) { "Thửa đất không tồn tại hoặc đã được ẩn." }
            val crop = requireNotNull(database.cropDao().findById(input.cropId)) { "Cây trồng không tồn tại hoặc đã được ẩn." }
            require(plot.farmId == farmId && crop.farmId == farmId) { "Thửa đất và cây trồng phải thuộc cùng nông trại." }
            val capacity = Math.multiplyExact(plot.areaM2, 100L)
            val occupied = database.plantingDao().occupiedArea(plot.id)
            require(input.areaM2x100 <= capacity - occupied) { "Diện tích vượt phần còn lại của thửa đất." }
            val now = clock.nowEpochMs()
            val targetStatus = normalizeCreateStatus(input.status)
            val plantingId = UUID.randomUUID().toString()
            database.plantingDao().insert(PlantingEntity(
                id = plantingId, plotId = plot.id, cropId = crop.id,
                name = "${crop.name} - $planted", areaM2x100 = input.areaM2x100,
                plantedOn = planted.toString(), expectedHarvestOn = harvest.toString(),
                status = targetStatus, createdAt = now, updatedAt = now
            ))
            plantingId
        }
        Result.success(id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun activatePlanting(farmId: String, plantingId: String): Result<Unit> = try {
        val now = clock.nowEpochMs()
        database.withTransaction {
            val planting = requireNotNull(database.plantingDao().findById(plantingId)) {
                "Không tìm thấy vụ trồng."
            }
            val plot = requireNotNull(database.plotDao().findById(planting.plotId)) {
                "Không tìm thấy thửa đất của vụ trồng."
            }
            require(plot.farmId == farmId) { "Vụ trồng không thuộc nông trại hiện tại." }
            require(planting.endedOn == null && planting.status == "PLANNED") {
                "Chỉ có thể kích hoạt vụ trồng ở trạng thái dự kiến."
            }
            database.plantingDao().activate(
                plantingId = plantingId,
                status = "ACTIVE",
                updatedAt = now
            )
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun completePlanting(farmId: String, plantingId: String): Result<Unit> =
        finishPlanting(farmId, plantingId, targetStatus = "COMPLETED")

    suspend fun cancelPlanting(farmId: String, plantingId: String): Result<Unit> =
        finishPlanting(farmId, plantingId, targetStatus = "CANCELLED")

    private suspend fun finishPlanting(
        farmId: String,
        plantingId: String,
        targetStatus: String
    ): Result<Unit> = try {
        val now = clock.nowEpochMs()
        val endedDate = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        database.withTransaction {
            val planting = requireNotNull(database.plantingDao().findById(plantingId)) {
                "Không tìm thấy vụ trồng."
            }
            val plot = requireNotNull(database.plotDao().findById(planting.plotId)) {
                "Không tìm thấy thửa đất của vụ trồng."
            }
            require(plot.farmId == farmId) { "Vụ trồng không thuộc nông trại hiện tại." }
            require(planting.endedOn == null && planting.status in setOf("ACTIVE", "PLANNED")) {
                "Vụ trồng này đã kết thúc trước đó."
            }
            if (targetStatus == "CANCELLED") {
                val harvestCount = database.plantingDao().countHarvestsForPlanting(plantingId)
                require(harvestCount == 0) {
                    "Vụ trồng đã có bản ghi thu hoạch, không thể hủy. Vui lòng chọn Hoàn thành vụ."
                }
            }
            database.plantingDao().updateLifecycleStatus(
                plantingId = plantingId,
                status = targetStatus,
                endedOn = endedDate,
                updatedAt = now
            )
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun createCrop(
        farmId: String,
        name: String,
        variety: String = "",
        growthDays: Int? = null,
        note: String = "",
        photoUri: String? = null,
        requirePhoto: Boolean = true
    ): Result<CropOption> = try {
        val cleanName = validateCropInput(name, growthDays, photoUri, requirePhoto)
        val cleanVariety = variety.trim().ifBlank { null }
        val cleanNote = note.trim()
        val cleanPhoto = photoUri?.trim()?.ifBlank { null }
        val crop = database.withTransaction {
            requireNotNull(database.farmDao().findById(farmId)) { "Không tìm thấy nông trại." }
            val existing = database.cropDao().findByName(farmId, cleanName)
            val now = clock.nowEpochMs()
            if (existing != null) {
                require(existing.archived) { "Loại cây \"$cleanName\" đã tồn tại." }
                val restored = existing.copy(
                    name = cleanName,
                    variety = cleanVariety,
                    growthDays = growthDays,
                    note = cleanNote,
                    photoUri = cleanPhoto ?: existing.photoUri,
                    archived = false,
                    updatedAt = now
                )
                database.cropDao().update(restored)
                CropOption(
                    restored.id,
                    restored.farmId,
                    restored.name,
                    restored.variety.orEmpty(),
                    restored.growthDays,
                    restored.note,
                    restored.photoUri
                )
            } else {
                val id = "crop-${UUID.randomUUID()}"
                val entity = CropEntity(
                    id = id,
                    farmId = farmId,
                    name = cleanName,
                    variety = cleanVariety,
                    growthDays = growthDays,
                    note = cleanNote,
                    photoUri = cleanPhoto,
                    archived = false,
                    createdAt = now,
                    updatedAt = now
                )
                database.cropDao().insert(entity)
                CropOption(
                    entity.id,
                    entity.farmId,
                    entity.name,
                    entity.variety.orEmpty(),
                    entity.growthDays,
                    entity.note,
                    entity.photoUri
                )
            }
        }
        Result.success(crop)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateCrop(
        farmId: String,
        cropId: String,
        name: String,
        variety: String = "",
        growthDays: Int? = null,
        note: String = "",
        photoUri: String? = null
    ): Result<Unit> = try {
        val cleanName = validateCropInput(name, growthDays)
        val cleanPhoto = photoUri?.trim()?.ifBlank { null }
        database.withTransaction {
            val current = requireNotNull(database.cropDao().findById(cropId)) { "Loại cây không tồn tại hoặc đã bị ẩn." }
            require(current.farmId == farmId) { "Loại cây không thuộc nông trại hiện tại." }
            val duplicate = database.cropDao().findByName(farmId, cleanName)
            require(duplicate == null || duplicate.id == cropId) { "Tên loại cây \"$cleanName\" đã được sử dụng." }
            database.cropDao().update(
                current.copy(
                    name = cleanName,
                    variety = variety.trim().ifBlank { null },
                    growthDays = growthDays,
                    note = note.trim(),
                    photoUri = cleanPhoto,
                    updatedAt = clock.nowEpochMs()
                )
            )
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun archiveCrop(farmId: String, cropId: String): Result<Unit> = try {
        database.withTransaction {
            val current = requireNotNull(database.cropDao().findById(cropId)) { "Loại cây không tồn tại." }
            require(current.farmId == farmId) { "Loại cây không thuộc nông trại hiện tại." }
            database.cropDao().archive(cropId, clock.nowEpochMs())
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun restoreCrop(farmId: String, cropId: String): Result<Unit> = try {
        database.withTransaction {
            val current = requireNotNull(database.cropDao().findAnyById(cropId)) { "Không tìm thấy loại cây cần khôi phục." }
            require(current.farmId == farmId) { "Loại cây không thuộc nông trại hiện tại." }
            require(current.archived) { "Loại cây này đang hoạt động." }
            val activeDuplicate = database.cropDao().findActiveByName(farmId, current.name)
            require(activeDuplicate == null || activeDuplicate.id == cropId) {
                "Đã có loại cây \"${current.name}\" đang hoạt động."
            }
            database.cropDao().unarchive(cropId, clock.nowEpochMs())
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    companion object {
        internal fun validateCropInput(
            name: String,
            growthDays: Int?,
            photoUri: String? = null,
            requirePhoto: Boolean = false
        ): String {
            val clean = name.trim()
            require(clean.isNotEmpty()) { "Tên loại cây trồng không được để trống." }
            if (growthDays != null) {
                require(growthDays > 0) { "Số ngày sinh trưởng phải lớn hơn 0." }
            }
            if (requirePhoto) {
                require(!photoUri.isNullOrBlank()) { "Vui lòng chọn hoặc chụp hình ảnh cho loại cây hoặc củ." }
            }
            return clean
        }

        internal fun validateCreateInput(input: CreatePlanting): Pair<LocalDate, LocalDate> {
            require(input.areaM2x100 > 0) { "Diện tích phải lớn hơn 0." }
            normalizeCreateStatus(input.status)
            val planted = parseDate(input.plantedOn)
            val harvest = parseDate(input.expectedHarvestOn)
            require(!harvest.isBefore(planted)) { "Ngày thu hoạch phải từ ngày trồng trở đi." }
            return planted to harvest
        }

        internal fun normalizeCreateStatus(rawStatus: String): String {
            return when (val normalized = rawStatus.trim().uppercase()) {
                "ACTIVE", "PLANNED" -> normalized
                else -> throw IllegalArgumentException("Trạng thái vụ trồng không hợp lệ.")
            }
        }

        private fun parseDate(value: String): LocalDate = try {
            LocalDate.parse(value)
        } catch (e: java.time.format.DateTimeParseException) {
            throw IllegalArgumentException("Ngày không hợp lệ. Vui lòng chọn lại ngày.", e)
        }
    }
}
