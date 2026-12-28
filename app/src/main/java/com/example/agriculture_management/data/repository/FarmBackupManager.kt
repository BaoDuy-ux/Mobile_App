package com.example.agriculture_management.data.repository

import androidx.room.withTransaction
import com.example.agriculture_management.core.Outcome
import com.example.agriculture_management.data.local.database.FarmDatabase
import com.example.agriculture_management.data.local.entity.ActivityEntity
import com.example.agriculture_management.data.local.entity.CropEntity
import com.example.agriculture_management.data.local.entity.ExpenseEntity
import com.example.agriculture_management.data.local.entity.FarmEntity
import com.example.agriculture_management.data.local.entity.HarvestEntity
import com.example.agriculture_management.data.local.entity.LandPlotEntity
import com.example.agriculture_management.data.local.entity.PlantingEntity
import com.example.agriculture_management.data.local.entity.ReminderEntity
import com.example.agriculture_management.data.local.entity.SaleEntity
import com.example.agriculture_management.data.local.entity.SaleItemEntity
import com.example.agriculture_management.data.local.entity.StockLotEntity
import com.example.agriculture_management.data.local.entity.SupplyMove
import com.example.agriculture_management.data.local.entity.StockMovementEntity
import com.example.agriculture_management.data.local.entity.UserEntity
import com.example.agriculture_management.platform.clock.AppClock
import com.example.agriculture_management.platform.clock.SystemAppClock
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Handles deterministic JSON export with SHA-256 integrity checksum
 * and validated transactional restore in strict foreign-key order.
 */
class FarmBackupManager(
    private val database: FarmDatabase,
    private val clock: AppClock = SystemAppClock
) {
    private val userDao = database.userDao()
    private val farmDao = database.farmDao()
    private val plotDao = database.plotDao()
    private val cropDao = database.cropDao()
    private val plantingDao = database.plantingDao()
    private val activityDao = database.activityDao()
    private val inventoryDao = database.harvestAndInventoryDao()
    private val financeDao = database.financeDao()
    private val reminderDao = database.reminderDao()

    suspend fun exportFullBackupJson(): String {
        val root = JSONObject()
        root.put("version", SUPPORTED_SCHEMA_VERSION)
        root.put("schemaVersion", SUPPORTED_SCHEMA_VERSION)
        root.put("exportedAt", clock.nowEpochMs())

        root.put("users", JSONArray().apply {
            for (u in userDao.listAll()) {
                put(JSONObject().apply {
                    put("id", u.id); put("email", u.email); put("displayName", u.displayName)
                    put("phone", u.phone); put("passwordHash", u.passwordHash); put("status", u.status)
                    put("createdAt", u.createdAt); put("updatedAt", u.updatedAt)
                })
            }
        })
        root.put("farms", JSONArray().apply {
            for (f in farmDao.listAll()) {
                put(JSONObject().apply {
                    put("id", f.id); put("ownerId", f.ownerId); put("name", f.name)
                    put("address", f.address); put("timezone", f.timezone)
                    put("createdAt", f.createdAt); put("updatedAt", f.updatedAt)
                })
            }
        })
        root.put("plots", JSONArray().apply {
            for (p in plotDao.listAll()) {
                put(JSONObject().apply {
                    put("id", p.id); put("farmId", p.farmId); put("name", p.name)
                    put("areaM2", p.areaM2); put("location", p.location); put("note", p.note)
                    put("photoUri", p.photoUri); put("archived", p.archived)
                    put("createdAt", p.createdAt); put("updatedAt", p.updatedAt)
                })
            }
        })
        root.put("crops", JSONArray().apply {
            for (c in cropDao.listAll()) {
                put(JSONObject().apply {
                    put("id", c.id); put("farmId", c.farmId); put("name", c.name)
                    put("variety", c.variety); put("growthDays", c.growthDays); put("note", c.note)
                    put("photoUri", c.photoUri); put("archived", c.archived)
                    put("createdAt", c.createdAt); put("updatedAt", c.updatedAt)
                })
            }
        })
        root.put("plantings", JSONArray().apply {
            for (p in plantingDao.listAll()) {
                put(JSONObject().apply {
                    put("id", p.id); put("plotId", p.plotId); put("cropId", p.cropId)
                    put("name", p.name); put("areaM2x100", p.areaM2x100)
                    put("plantedOn", p.plantedOn); put("expectedHarvestOn", p.expectedHarvestOn)
                    put("endedOn", p.endedOn); put("status", p.status)
                    put("createdAt", p.createdAt); put("updatedAt", p.updatedAt)
                })
            }
        })
        root.put("activities", JSONArray().apply {
            for (a in activityDao.listAll()) {
                put(JSONObject().apply {
                    put("id", a.id); put("plantingId", a.plantingId); put("type", a.type)
                    put("title", a.title); put("performedAt", a.performedAt)
                    put("note", a.note); put("photoUri", a.photoUri); put("createdAt", a.createdAt)
                    put("irrigationMinutes", a.irrigationMinutes)
                })
            }
        })
        root.put("harvests", JSONArray().apply {
            for (h in inventoryDao.listAllHarvests()) {
                put(JSONObject().apply {
                    put("id", h.id); put("plantingId", h.plantingId); put("quantityGrams", h.quantityGrams)
                    put("harvestedAt", h.harvestedAt); put("note", h.note); put("photoUri", h.photoUri); put("createdAt", h.createdAt)
                })
            }
        })
        root.put("supply_moves", JSONArray().apply {
            for (m in inventoryDao.allSupplies()) put(JSONObject().apply {
                put("id", m.id); put("farmId", m.farmId); put("name", m.name)
                put("unit", m.unit); put("milli", m.milli); put("occurredAt", m.occurredAt)
            })
        })
        root.put("stock_lots", JSONArray().apply {
            for (l in inventoryDao.listAllStockLots()) {
                put(JSONObject().apply {
                    put("id", l.id); put("farmId", l.farmId); put("cropId", l.cropId)
                    put("harvestId", l.harvestId); put("lotCode", l.lotCode)
                    put("receivedAt", l.receivedAt); put("expiresOn", l.expiresOn); put("createdAt", l.createdAt)
                })
            }
        })
        root.put("sales", JSONArray().apply {
            for (s in financeDao.listAllSales()) {
                put(JSONObject().apply {
                    put("id", s.id); put("farmId", s.farmId); put("customerName", s.customerName)
                    put("soldAt", s.soldAt); put("status", s.status); put("totalVnd", s.totalVnd)
                    put("voidedAt", s.voidedAt); put("createdAt", s.createdAt)
                })
            }
        })
        root.put("sale_items", JSONArray().apply {
            for (si in financeDao.listAllSaleItems()) {
                put(JSONObject().apply {
                    put("id", si.id); put("saleId", si.saleId); put("lotId", si.lotId)
                    put("quantityGrams", si.quantityGrams); put("unitPriceVndPerKg", si.unitPriceVndPerKg)
                    put("lineTotalVnd", si.lineTotalVnd)
                })
            }
        })
        root.put("stock_movements", JSONArray().apply {
            for (m in inventoryDao.listAllStockMovements()) {
                put(JSONObject().apply {
                    put("id", m.id); put("lotId", m.lotId); put("saleItemId", m.saleItemId)
                    put("type", m.type); put("quantityDeltaGrams", m.quantityDeltaGrams)
                    put("occurredAt", m.occurredAt); put("reason", m.reason)
                })
            }
        })
        root.put("expenses", JSONArray().apply {
            for (e in financeDao.listAllExpenses()) {
                put(JSONObject().apply {
                    put("id", e.id); put("farmId", e.farmId); put("plantingId", e.plantingId)
                    put("category", e.category); put("description", e.description)
                    put("amountVnd", e.amountVnd); put("paidAt", e.paidAt)
                    put("status", e.status); put("createdAt", e.createdAt)
                })
            }
        })
        root.put("reminders", JSONArray().apply {
            for (r in reminderDao.listAll()) {
                put(JSONObject().apply {
                    put("id", r.id); put("farmId", r.farmId); put("plantingId", r.plantingId)
                    put("title", r.title); put("dueAt", r.dueAt); put("completedAt", r.completedAt)
                    put("status", r.status); put("createdAt", r.createdAt); put("updatedAt", r.updatedAt)
                })
            }
        })

        root.put("field_surveys", JSONArray().apply {
            for (survey in database.fieldSurveyDao().listAll()) {
                put(JSONObject().apply {
                    put("id", survey.id)
                    put("plotId", survey.plotId)
                    put("zones", survey.zones)
                    put("note", survey.note)
                    put("estimatedKg", survey.estimatedKg)
                    put("observedAt", survey.observedAt)
                    put("moistureZones", survey.moistureZones)
                    put("cropId", survey.cropId)
                    put("gridRows", survey.normalizedRows())
                    put("gridCols", survey.normalizedCols())
                })
            }
        })
        root.put("checksumAlgorithm", CHECKSUM_ALGORITHM)
        root.put("checksum", computeTablesChecksum(root))

        return root.toString(2)
    }

    suspend fun restoreFromBackupJson(rawJson: String): Outcome<Unit> {
        return try {
            val root = JSONObject(rawJson)

            val declaredVersion = when {
                root.has("schemaVersion") && !root.isNull("schemaVersion") -> root.getInt("schemaVersion")
                root.has("version") && !root.isNull("version") -> root.getInt("version")
                else -> null
            }
            if (declaredVersion != null && (declaredVersion < 1 || declaredVersion > SUPPORTED_SCHEMA_VERSION)) {
                return Outcome.Rejected(
                    listOf("Phiên bản tệp sao lưu ($declaredVersion) không được hỗ trợ (tối đa v$SUPPORTED_SCHEMA_VERSION).")
                )
            }

            if (TABLE_KEYS.none { root.has(it) }) {
                return Outcome.Rejected(listOf("Tệp sao lưu không chứa bảng dữ liệu hợp lệ."))
            }

            if (root.has("checksum") && !root.isNull("checksum")) {
                val expectedChecksum = root.optString("checksum", "").trim()
                val actualChecksum = computeTablesChecksum(root)
                if (expectedChecksum.isBlank() || !expectedChecksum.equals(actualChecksum, ignoreCase = true)) {
                    return Outcome.Rejected(
                        listOf("Tệp sao lưu bị hỏng hoặc đã bị chỉnh sửa (sai mã kiểm tra checksum).")
                    )
                }
            }

            val now = clock.nowEpochMs()
            val parsed = parseBackupPayload(root, now)

            database.withTransaction {
                parsed.users.forEach { userDao.insert(it) }
                parsed.farms.forEach { farmDao.insert(it) }
                parsed.plots.forEach { plotDao.insert(it) }
                parsed.crops.forEach { cropDao.insert(it) }
                parsed.plantings.forEach { plantingDao.upsert(it) }
                parsed.activities.forEach { activityDao.insert(it) }
                parsed.harvests.forEach { inventoryDao.insertHarvest(it) }
                parsed.supplies.forEach { inventoryDao.saveSupply(it) }
                parsed.stockLots.forEach { inventoryDao.insertStockLot(it) }
                parsed.sales.forEach { financeDao.insertSale(it) }
                parsed.saleItems.forEach { financeDao.insertSaleItem(it) }
                parsed.stockMovements.forEach { inventoryDao.insertStockMovement(it) }
                parsed.expenses.forEach { financeDao.insertExpense(it) }
                parsed.reminders.forEach { reminderDao.insert(it) }
                parsed.fieldSurveys.forEach { database.fieldSurveyDao().upsert(it) }
            }
            Outcome.Ok(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Outcome.Rejected(listOf("Tệp sao lưu không hợp lệ: ${e.message ?: "Lỗi định dạng JSON"}"))
        }
    }

    private data class ParsedBackup(
        val users: List<UserEntity>,
        val farms: List<FarmEntity>,
        val plots: List<LandPlotEntity>,
        val crops: List<CropEntity>,
        val plantings: List<PlantingEntity>,
        val activities: List<ActivityEntity>,
        val harvests: List<HarvestEntity>,
        val supplies: List<SupplyMove>,
        val stockLots: List<StockLotEntity>,
        val sales: List<SaleEntity>,
        val saleItems: List<SaleItemEntity>,
        val stockMovements: List<StockMovementEntity>,
        val expenses: List<ExpenseEntity>,
        val reminders: List<ReminderEntity>,
        val fieldSurveys: List<com.example.agriculture_management.data.local.entity.FieldSurveyEntity>
    )

    private fun parseBackupPayload(root: JSONObject, now: Long): ParsedBackup {
        fun <T> parseArray(key: String, mapper: (JSONObject) -> T): List<T> {
            val arr = root.optJSONArray(key) ?: return emptyList()
            return List(arr.length()) { index -> mapper(arr.getJSONObject(index)) }
        }

        return ParsedBackup(
            users = parseArray("users") { o ->
                UserEntity(
                    id = o.getString("id"),
                    email = o.getString("email"),
                    displayName = o.getString("displayName"),
                    phone = o.optString("phone", ""),
                    passwordHash = o.optString("passwordHash", ""),
                    status = o.optString("status", "ACTIVE"),
                    createdAt = o.optLong("createdAt", now),
                    updatedAt = o.optLong("updatedAt", now)
                )
            },
            farms = parseArray("farms") { o ->
                FarmEntity(
                    id = o.getString("id"),
                    ownerId = o.getString("ownerId"),
                    name = o.getString("name"),
                    address = o.optString("address", ""),
                    timezone = o.optString("timezone", "Asia/Bangkok"),
                    createdAt = o.optLong("createdAt", now),
                    updatedAt = o.optLong("updatedAt", now)
                )
            },
            plots = parseArray("plots") { o ->
                LandPlotEntity(
                    id = o.getString("id"),
                    farmId = o.getString("farmId"),
                    name = o.getString("name"),
                    areaM2 = o.getLong("areaM2"),
                    location = o.optString("location", ""),
                    note = o.optString("note", ""),
                    photoUri = o.optString("photoUri").takeIf { it.isNotEmpty() && !o.isNull("photoUri") },
                    archived = o.optBoolean("archived", false),
                    createdAt = o.optLong("createdAt", now),
                    updatedAt = o.optLong("updatedAt", now)
                )
            },
            crops = parseArray("crops") { o ->
                CropEntity(
                    id = o.getString("id"),
                    farmId = o.getString("farmId"),
                    name = o.getString("name"),
                    variety = o.optString("variety").takeIf { it.isNotEmpty() && !o.isNull("variety") },
                    growthDays = if (o.has("growthDays") && !o.isNull("growthDays")) o.optInt("growthDays") else null,
                    note = o.optString("note", ""),
                    photoUri = o.optString("photoUri").takeIf { it.isNotEmpty() && !o.isNull("photoUri") },
                    archived = o.optBoolean("archived", false),
                    createdAt = o.optLong("createdAt", now),
                    updatedAt = o.optLong("updatedAt", now)
                )
            },
            plantings = parseArray("plantings") { o ->
                PlantingEntity(
                    id = o.getString("id"),
                    plotId = o.getString("plotId"),
                    cropId = o.getString("cropId"),
                    name = o.getString("name"),
                    areaM2x100 = o.getLong("areaM2x100"),
                    plantedOn = o.getString("plantedOn"),
                    expectedHarvestOn = o.getString("expectedHarvestOn"),
                    endedOn = o.optString("endedOn").takeIf { it.isNotEmpty() && !o.isNull("endedOn") },
                    status = o.optString("status", "ACTIVE"),
                    createdAt = o.optLong("createdAt", now),
                    updatedAt = o.optLong("updatedAt", now)
                )
            },
            activities = parseArray("activities") { o ->
                ActivityEntity(
                    id = o.getString("id"),
                    plantingId = o.getString("plantingId"),
                    type = o.optString("type", "CARE"),
                    title = o.getString("title"),
                    performedAt = o.getLong("performedAt"),
                    note = o.optString("note", ""),
                    photoUri = o.optString("photoUri").takeIf { it.isNotEmpty() && !o.isNull("photoUri") },
                    createdAt = o.optLong("createdAt", now),
                    irrigationMinutes = if (o.isNull("irrigationMinutes")) null else o.getInt("irrigationMinutes")
                )
            },
            harvests = parseArray("harvests") { o ->
                HarvestEntity(
                    id = o.getString("id"),
                    plantingId = o.getString("plantingId"),
                    quantityGrams = o.getLong("quantityGrams"),
                    harvestedAt = o.getLong("harvestedAt"),
                    note = o.optString("note", ""),
                    photoUri = o.optString("photoUri").takeIf { it.isNotEmpty() && !o.isNull("photoUri") },
                    createdAt = o.optLong("createdAt", now)
                )
            },
            supplies = parseArray("supply_moves") { o ->
                SupplyMove(o.getString("id"), o.getString("farmId"), o.getString("name"),
                    o.getString("unit"), o.getLong("milli"), o.getLong("occurredAt"))
            },
            stockLots = parseArray("stock_lots") { o ->
                StockLotEntity(
                    id = o.getString("id"),
                    farmId = o.getString("farmId"),
                    cropId = o.getString("cropId"),
                    harvestId = o.optString("harvestId").takeIf { it.isNotEmpty() && !o.isNull("harvestId") },
                    lotCode = o.getString("lotCode"),
                    receivedAt = o.getLong("receivedAt"),
                    expiresOn = o.optString("expiresOn").takeIf { it.isNotEmpty() && !o.isNull("expiresOn") },
                    createdAt = o.optLong("createdAt", now)
                )
            },
            sales = parseArray("sales") { o ->
                SaleEntity(
                    id = o.getString("id"),
                    farmId = o.optString("farmId", LandPlotRepository.DEFAULT_FARM_ID),
                    customerName = o.optString("customerName").takeIf { it.isNotEmpty() && !o.isNull("customerName") },
                    soldAt = o.getLong("soldAt"),
                    status = FarmRecordStatus.normalizeFinancial(o.optString("status", FarmRecordStatus.POSTED)),
                    totalVnd = o.getLong("totalVnd"),
                    voidedAt = if (o.isNull("voidedAt")) null else o.optLong("voidedAt"),
                    createdAt = o.optLong("createdAt", now)
                )
            },
            saleItems = parseArray("sale_items") { o ->
                SaleItemEntity(
                    id = o.getString("id"),
                    saleId = o.getString("saleId"),
                    lotId = o.getString("lotId"),
                    quantityGrams = o.getLong("quantityGrams"),
                    unitPriceVndPerKg = o.getLong("unitPriceVndPerKg"),
                    lineTotalVnd = o.getLong("lineTotalVnd")
                )
            },
            stockMovements = parseArray("stock_movements") { o ->
                StockMovementEntity(
                    id = o.getString("id"),
                    lotId = o.getString("lotId"),
                    saleItemId = o.optString("saleItemId").takeIf { it.isNotEmpty() && !o.isNull("saleItemId") },
                    type = o.getString("type"),
                    quantityDeltaGrams = o.getLong("quantityDeltaGrams"),
                    occurredAt = o.getLong("occurredAt"),
                    reason = o.optString("reason", "")
                )
            },
            expenses = parseArray("expenses") { o ->
                ExpenseEntity(
                    id = o.getString("id"),
                    farmId = o.optString("farmId", LandPlotRepository.DEFAULT_FARM_ID),
                    plantingId = o.optString("plantingId").takeIf { it.isNotEmpty() && !o.isNull("plantingId") },
                    category = o.optString("category", "Vật tư"),
                    description = o.getString("description"),
                    amountVnd = o.getLong("amountVnd"),
                    paidAt = o.getLong("paidAt"),
                    status = FarmRecordStatus.normalizeFinancial(o.optString("status", FarmRecordStatus.POSTED)),
                    createdAt = o.optLong("createdAt", now)
                )
            },
            fieldSurveys = parseArray("field_surveys") { o ->
                com.example.agriculture_management.data.local.entity.FieldSurveyEntity(
                    id = o.getString("id"),
                    plotId = o.getString("plotId"),
                    zones = o.getString("zones"),
                    note = o.optString("note"),
                    estimatedKg = if (o.isNull("estimatedKg")) null else o.getLong("estimatedKg"),
                    observedAt = o.getLong("observedAt"),
                    moistureZones = if (o.isNull("moistureZones")) null else o.getString("moistureZones"),
                    cropId = o.optString("cropId").takeIf { it.isNotEmpty() && !o.isNull("cropId") },
                    gridRows = when {
                        o.has("gridRows") && !o.isNull("gridRows") -> o.optInt("gridRows", 3).coerceIn(2, 6)
                        o.has("gridSize") && !o.isNull("gridSize") -> o.optInt("gridSize", 3).coerceIn(2, 6)
                        else -> 3
                    },
                    gridCols = when {
                        o.has("gridCols") && !o.isNull("gridCols") -> o.optInt("gridCols", 3).coerceIn(2, 6)
                        o.has("gridSize") && !o.isNull("gridSize") -> o.optInt("gridSize", 3).coerceIn(2, 6)
                        else -> 3
                    }
                )
            },
            reminders = parseArray("reminders") { o ->
                ReminderEntity(
                    id = o.getString("id"),
                    farmId = o.optString("farmId", LandPlotRepository.DEFAULT_FARM_ID),
                    plantingId = o.optString("plantingId").takeIf { it.isNotEmpty() && !o.isNull("plantingId") },
                    title = o.getString("title"),
                    dueAt = o.getLong("dueAt"),
                    completedAt = if (o.isNull("completedAt")) null else o.optLong("completedAt"),
                    status = FarmRecordStatus.normalizeReminder(o.optString("status", FarmRecordStatus.PENDING)),
                    createdAt = o.optLong("createdAt", now),
                    updatedAt = o.optLong("updatedAt", now)
                )
            }
        )
    }

    companion object {
        const val SUPPORTED_SCHEMA_VERSION = 10
        const val CHECKSUM_ALGORITHM = "SHA-256"

        val TABLE_KEYS = listOf(
            "users",
            "farms",
            "plots",
            "crops",
            "plantings",
            "activities",
            "harvests",
            "stock_lots",
            "sales",
            "sale_items",
            "stock_movements",
            "expenses",
            "reminders",
            "field_surveys", "supply_moves"
        )

        fun computeTablesChecksum(root: JSONObject): String {
            val digest = MessageDigest.getInstance(CHECKSUM_ALGORITHM)
            for (tableKey in TABLE_KEYS) {
                // A backup created before schema 6 did not include this table in its digest.
                if (tableKey in listOf("field_surveys", "supply_moves") && !root.has(tableKey)) continue
                val arr = root.optJSONArray(tableKey) ?: JSONArray()
                digest.update(tableKey.toByteArray(Charsets.UTF_8))
                digest.update('='.code.toByte())
                digest.update(canonicalizeJsonArray(arr).toByteArray(Charsets.UTF_8))
                digest.update('\n'.code.toByte())
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        private fun canonicalizeJsonArray(array: JSONArray): String {
            val parts = ArrayList<String>(array.length())
            for (i in 0 until array.length()) {
                parts += canonicalizeValue(array.opt(i))
            }
            return parts.joinToString(prefix = "[", postfix = "]", separator = ",")
        }

        private fun canonicalizeJsonObject(obj: JSONObject): String {
            val keys = obj.keys().asSequence().toList().sorted()
            return keys.joinToString(prefix = "{", postfix = "}", separator = ",") { key ->
                "${JSONObject.quote(key)}:${canonicalizeValue(obj.opt(key))}"
            }
        }

        private fun canonicalizeValue(value: Any?): String = when (value) {
            null, JSONObject.NULL -> "null"
            is JSONObject -> canonicalizeJsonObject(value)
            is JSONArray -> canonicalizeJsonArray(value)
            is String -> JSONObject.quote(value)
            else -> value.toString()
        }
    }
}
