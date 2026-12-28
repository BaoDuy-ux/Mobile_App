package com.example.agriculture_management.data.remote

import android.content.Context
import com.example.agriculture_management.core.Outcome
import com.example.agriculture_management.data.local.database.FarmDatabase
import com.example.agriculture_management.data.local.entity.FarmEntity
import com.example.agriculture_management.data.local.entity.UserEntity
import com.example.agriculture_management.data.repository.FarmBackupManager
import com.example.agriculture_management.platform.clock.AppClock
import com.example.agriculture_management.platform.clock.SystemAppClock
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal const val FIREBASE_CHUNK_SIZE = 450_000
internal const val FIREBASE_MAX_CHUNKS = 20

internal fun splitBackupIntoChunks(json: String, chunkSize: Int = FIREBASE_CHUNK_SIZE): List<String> {
    if (json.isEmpty()) return listOf("")
    val safeSize = chunkSize.coerceAtLeast(1)
    val chunks = ArrayList<String>((json.length + safeSize - 1) / safeSize)
    var index = 0
    while (index < json.length) {
        val end = (index + safeSize).coerceAtMost(json.length)
        chunks += json.substring(index, end)
        index = end
    }
    return chunks
}

internal fun joinBackupChunks(chunks: List<Pair<Int, String>>, expectedCount: Int): String? {
    if (expectedCount <= 0 || chunks.size < expectedCount) return null
    val byIndex = chunks.toMap()
    val builder = StringBuilder()
    for (i in 0 until expectedCount) {
        val piece = byIndex[i] ?: return null
        builder.append(piece)
    }
    return builder.toString()
}

data class CloudSyncState(
    val available: Boolean = false,
    val signedIn: Boolean = false,
    val cloudEmail: String = "",
    val syncing: Boolean = false,
    val lastSyncedAt: Long? = null,
    val lastError: String? = null
)

sealed interface CloudAuthResult<out T> {
    data class Ok<T>(val value: T) : CloudAuthResult<T>
    data class NetworkError(val message: String) : CloudAuthResult<Nothing>
    data class Rejected(val message: String, val isUserCollision: Boolean = false) : CloudAuthResult<Nothing>
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { error ->
        if (cont.isActive) cont.resumeWithException(error)
    }
    addOnCanceledListener {
        if (cont.isActive) cont.cancel()
    }
}

class FirebaseCloudSyncManager(
    context: Context,
    private val database: FarmDatabase,
    private val clock: AppClock = SystemAppClock
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("cloud_sync", Context.MODE_PRIVATE)
    private val backupManager = FarmBackupManager(database, clock)

    val isAvailable: Boolean = runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }.getOrDefault(false)

    private val auth: FirebaseAuth?
        get() = if (isAvailable) runCatching { FirebaseAuth.getInstance() }.getOrNull() else null

    private val firestore: FirebaseFirestore?
        get() = if (isAvailable) runCatching { FirebaseFirestore.getInstance() }.getOrNull() else null

    private val _state = MutableStateFlow(
        CloudSyncState(
            available = isAvailable,
            signedIn = auth?.currentUser != null,
            cloudEmail = auth?.currentUser?.email.orEmpty(),
            lastSyncedAt = prefs.getLong("last_synced_at", 0L).takeIf { it > 0L }
        )
    )
    val state: StateFlow<CloudSyncState> = _state.asStateFlow()

    fun currentUid(): String? = auth?.currentUser?.uid
    fun currentEmail(): String? = auth?.currentUser?.email

    fun refreshAuthState() {
        val current = auth?.currentUser
        _state.update {
            it.copy(
                available = isAvailable,
                signedIn = current != null,
                cloudEmail = current?.email.orEmpty()
            )
        }
    }

    suspend fun signUp(email: String, password: String): CloudAuthResult<String> {
        val firebaseAuth = auth ?: return CloudAuthResult.NetworkError("Firebase chưa được cấu hình.")
        return try {
            val result = firebaseAuth.createUserWithEmailAndPassword(email, password).awaitResult()
            val uid = result.user?.uid ?: return CloudAuthResult.Rejected("Không lấy được mã tài khoản Firebase.")
            refreshAuthState()
            CloudAuthResult.Ok(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthUserCollisionException) {
            CloudAuthResult.Rejected("Email này đã được đăng ký trên đám mây.", isUserCollision = true)
        } catch (e: FirebaseAuthWeakPasswordException) {
            CloudAuthResult.Rejected("Mật khẩu quá yếu (tối thiểu 6 ký tự).")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            CloudAuthResult.Rejected("Địa chỉ email không hợp lệ.")
        } catch (e: FirebaseNetworkException) {
            CloudAuthResult.NetworkError("Không có kết nối mạng. Tài khoản sẽ được tạo cục bộ trước.")
        } catch (e: Exception) {
            CloudAuthResult.NetworkError(e.message ?: "Không thể kết nối Firebase Auth.")
        }
    }

    suspend fun signIn(email: String, password: String): CloudAuthResult<String> {
        val firebaseAuth = auth ?: return CloudAuthResult.NetworkError("Firebase chưa được cấu hình.")
        return try {
            val result = firebaseAuth.signInWithEmailAndPassword(email, password).awaitResult()
            val uid = result.user?.uid ?: return CloudAuthResult.Rejected("Không lấy được mã tài khoản Firebase.")
            refreshAuthState()
            CloudAuthResult.Ok(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            CloudAuthResult.Rejected("Không tìm thấy tài khoản với email này trên đám mây.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            CloudAuthResult.Rejected("Email hoặc mật khẩu không chính xác.")
        } catch (e: FirebaseNetworkException) {
            CloudAuthResult.NetworkError("Không có kết nối mạng.")
        } catch (e: Exception) {
            CloudAuthResult.NetworkError(e.message ?: "Không thể kết nối Firebase Auth.")
        }
    }

    suspend fun sendPasswordResetEmail(email: String): Outcome<Unit> {
        val firebaseAuth = auth ?: return Outcome.Rejected(listOf("Firebase chưa được cấu hình."))
        return try {
            firebaseAuth.sendPasswordResetEmail(email).awaitResult()
            Outcome.Ok(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            Outcome.Rejected(listOf("Không tìm thấy tài khoản với email này."))
        } catch (e: FirebaseNetworkException) {
            Outcome.Rejected(listOf("Không có kết nối mạng để gửi email đặt lại mật khẩu."))
        } catch (e: Exception) {
            Outcome.Rejected(listOf(e.message ?: "Không thể gửi email đặt lại mật khẩu."))
        }
    }

    fun signOut() {
        runCatching { auth?.signOut() }
        _state.update { it.copy(signedIn = false, cloudEmail = "", lastError = null) }
    }

    suspend fun fetchUserProfile(): Map<String, Any>? {
        val uid = currentUid() ?: return null
        val db = firestore ?: return null
        return try {
            val snapshot = db.collection("users").document(uid).get().awaitResult()
            if (snapshot.exists()) snapshot.data else null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun pushSnapshot(user: UserEntity, farm: FarmEntity): Outcome<Long> {
        val uid = currentUid()
            ?: return Outcome.Rejected(listOf("Chưa đăng nhập tài khoản Firebase."))
        val db = firestore
            ?: return Outcome.Rejected(listOf("Firestore chưa sẵn sàng."))
        if (_state.value.syncing) {
            return Outcome.Rejected(listOf("Đang đồng bộ dữ liệu, vui lòng chờ."))
        }
        _state.update { it.copy(syncing = true, lastError = null) }
        return try {
            val json = backupManager.exportFullBackupJson()
            val parsed = JSONObject(json)
            val checksum = parsed.optString("checksum", "")
            val schemaVersion = parsed.optInt("schemaVersion", FarmBackupManager.SUPPORTED_SCHEMA_VERSION)
            val exportedAt = parsed.optLong("exportedAt", clock.nowEpochMs())
            val chunks = splitBackupIntoChunks(json, FIREBASE_CHUNK_SIZE)
            if (chunks.size > FIREBASE_MAX_CHUNKS) {
                val msg = "Dữ liệu vượt quá giới hạn đồng bộ đám mây (${chunks.size} phần)."
                _state.update { it.copy(syncing = false, lastError = msg) }
                return Outcome.Rejected(listOf(msg))
            }

            val now = clock.nowEpochMs()
            val userRef = db.collection("users").document(uid)
            val backupMetaRef = userRef.collection("backups").document("latest")
            val chunksCol = userRef.collection("backup_chunks")

            val batch = db.batch()
            batch.set(
                userRef,
                mapOf(
                    "uid" to uid,
                    "email" to user.email.take(254),
                    "displayName" to user.displayName.take(120),
                    "phone" to user.phone.take(32),
                    "farmId" to farm.id.take(128),
                    "farmName" to farm.name.take(160),
                    "farmAddress" to farm.address.take(256),
                    "updatedAt" to now,
                    "lastSyncedAt" to now,
                    "schemaVersion" to schemaVersion
                )
            )
            batch.set(
                backupMetaRef,
                mapOf(
                    "schemaVersion" to schemaVersion,
                    "checksum" to checksum,
                    "exportedAt" to exportedAt,
                    "updatedAt" to now,
                    "farmId" to farm.id.take(128),
                    "farmName" to farm.name.take(160),
                    "chunkCount" to chunks.size,
                    "totalLength" to json.length
                )
            )
            chunks.forEachIndexed { index, piece ->
                batch.set(
                    chunksCol.document("chunk_$index"),
                    mapOf(
                        "index" to index,
                        "data" to piece,
                        "updatedAt" to now
                    )
                )
            }
            batch.commit().awaitResult()

            prefs.edit().putLong("last_synced_at", now).apply()
            _state.update {
                it.copy(
                    signedIn = true,
                    cloudEmail = currentEmail().orEmpty(),
                    syncing = false,
                    lastSyncedAt = now,
                    lastError = null
                )
            }
            Outcome.Ok(now)
        } catch (e: CancellationException) {
            _state.update { it.copy(syncing = false) }
            throw e
        } catch (e: Exception) {
            val msg = if (e is FirebaseNetworkException) {
                "Không có kết nối mạng để đồng bộ lên Firebase."
            } else {
                e.message ?: "Đồng bộ lên Firebase thất bại."
            }
            _state.update { it.copy(syncing = false, lastError = msg) }
            Outcome.Rejected(listOf(msg))
        }
    }

    suspend fun pullAndRestoreSnapshot(): Outcome<Boolean> {
        val uid = currentUid()
            ?: return Outcome.Rejected(listOf("Chưa đăng nhập tài khoản Firebase."))
        val db = firestore
            ?: return Outcome.Rejected(listOf("Firestore chưa sẵn sàng."))
        _state.update { it.copy(syncing = true, lastError = null) }
        return try {
            val userRef = db.collection("users").document(uid)
            val metaSnap = userRef.collection("backups").document("latest").get().awaitResult()
            if (!metaSnap.exists()) {
                _state.update { it.copy(syncing = false, lastError = null) }
                return Outcome.Ok(false)
            }
            val expectedChunks = (metaSnap.getLong("chunkCount") ?: 0L).toInt()
            if (expectedChunks !in 1..FIREBASE_MAX_CHUNKS) {
                val msg = "Metadata bản sao lưu đám mây không hợp lệ."
                _state.update { it.copy(syncing = false, lastError = msg) }
                return Outcome.Rejected(listOf(msg))
            }
            val chunkDocs = userRef.collection("backup_chunks").get().awaitResult()
            val pieces = chunkDocs.documents.mapNotNull { doc ->
                val idx = doc.getLong("index")?.toInt()
                val piece = doc.getString("data")
                if (idx != null && piece != null) idx to piece else null
            }
            val joined = joinBackupChunks(pieces, expectedChunks)
            if (joined == null) {
                val msg = "Bản sao lưu đám mây bị thiếu mảnh dữ liệu."
                _state.update { it.copy(syncing = false, lastError = msg) }
                return Outcome.Rejected(listOf(msg))
            }
            val restoreOutcome = backupManager.restoreFromBackupJson(joined)
            when (restoreOutcome) {
                is Outcome.Ok -> {
                    val syncedAt = metaSnap.getLong("updatedAt") ?: clock.nowEpochMs()
                    prefs.edit().putLong("last_synced_at", syncedAt).apply()
                    _state.update { it.copy(syncing = false, lastSyncedAt = syncedAt, lastError = null) }
                    Outcome.Ok(true)
                }
                is Outcome.Rejected -> {
                    val msg = restoreOutcome.reasons.firstOrNull() ?: "Không thể khôi phục dữ liệu từ đám mây."
                    _state.update { it.copy(syncing = false, lastError = msg) }
                    restoreOutcome
                }
            }
        } catch (e: CancellationException) {
            _state.update { it.copy(syncing = false) }
            throw e
        } catch (e: Exception) {
            val msg = if (e is FirebaseNetworkException) {
                "Không có kết nối mạng để tải dữ liệu từ Firebase."
            } else {
                e.message ?: "Tải dữ liệu từ Firebase thất bại."
            }
            _state.update { it.copy(syncing = false, lastError = msg) }
            Outcome.Rejected(listOf(msg))
        }
    }
}
