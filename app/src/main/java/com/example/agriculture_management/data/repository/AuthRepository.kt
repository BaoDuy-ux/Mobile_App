package com.example.agriculture_management.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.agriculture_management.core.Outcome
import com.example.agriculture_management.core.PasswordHasher
import com.example.agriculture_management.data.local.database.FarmDatabase
import com.example.agriculture_management.data.local.entity.FarmEntity
import com.example.agriculture_management.data.local.entity.UserEntity
import com.example.agriculture_management.data.remote.CloudAuthResult
import com.example.agriculture_management.data.remote.FirebaseCloudSyncManager
import com.example.agriculture_management.platform.clock.AppClock
import com.example.agriculture_management.platform.clock.SystemAppClock
import kotlinx.coroutines.flow.Flow
import java.util.UUID

interface AuthSessionStore {
    fun getCurrentUserId(): String?
    fun setCurrentUserId(userId: String?)
}

class SharedPrefsAuthSessionStore(context: Context) : AuthSessionStore {
    private val prefs = context.applicationContext.getSharedPreferences("auth_session", Context.MODE_PRIVATE)

    override fun getCurrentUserId(): String? = prefs.getString("current_user_id", null)?.takeIf { it.isNotBlank() }

    override fun setCurrentUserId(userId: String?) {
        prefs.edit().apply {
            if (userId.isNullOrBlank()) remove("current_user_id") else putString("current_user_id", userId)
        }.apply()
    }
}

data class AuthSession(
    val user: UserEntity,
    val farm: FarmEntity
)

class AuthRepository(
    private val database: FarmDatabase,
    private val sessionStore: AuthSessionStore,
    private val clock: AppClock = SystemAppClock,
    private val cloudSync: FirebaseCloudSyncManager? = null
) {
    private val userDao = database.userDao()
    private val farmDao = database.farmDao()

    fun savedUserId(): String? = sessionStore.getCurrentUserId()

    fun observeUser(userId: String): Flow<UserEntity?> = userDao.observeById(userId)

    fun observeFarmForUser(userId: String): Flow<FarmEntity?> = farmDao.observeByOwnerId(userId)

    suspend fun loadSavedSession(): AuthSession? {
        val userId = sessionStore.getCurrentUserId() ?: return null
        val user = userDao.findById(userId)?.takeIf { it.status == "ACTIVE" } ?: run {
            sessionStore.setCurrentUserId(null)
            return null
        }
        val farm = ensureFarmForUser(user)
        return AuthSession(user = user, farm = farm)
    }

    suspend fun register(
        displayName: String,
        email: String,
        phone: String,
        password: String,
        farmName: String = "Nông trại của tôi"
    ): Outcome<AuthSession> {
        val cleanName = displayName.trim()
        val cleanEmail = email.trim().lowercase()
        val cleanPhone = phone.trim()
        val cleanFarm = farmName.trim().ifBlank { "Nông trại của $cleanName" }

        validateRegistration(cleanName, cleanEmail, cleanPhone, password)?.let { reason ->
            return Outcome.Rejected(listOf(reason))
        }

        var cloudUid: String? = null
        if (cloudSync?.isAvailable == true) {
            when (val cloudRes = cloudSync.signUp(cleanEmail, password)) {
                is CloudAuthResult.Ok -> cloudUid = cloudRes.value
                is CloudAuthResult.Rejected -> return Outcome.Rejected(listOf(cloudRes.message))
                is CloudAuthResult.NetworkError -> cloudUid = null // offline-first fallback
            }
        }

        val createdOutcome = database.withTransaction {
            if (userDao.findByEmail(cleanEmail) != null) {
                return@withTransaction Outcome.Rejected(listOf("Email này đã được đăng ký."))
            }
            if (cleanPhone.isNotBlank() && userDao.findByPhone(cleanPhone) != null) {
                return@withTransaction Outcome.Rejected(listOf("Số điện thoại này đã được đăng ký."))
            }

            val now = clock.nowEpochMs()
            val userId = cloudUid ?: "user-${UUID.randomUUID()}"
            val user = UserEntity(
                id = userId,
                email = cleanEmail,
                displayName = cleanName,
                phone = cleanPhone,
                passwordHash = PasswordHasher.hash(password),
                status = "ACTIVE",
                createdAt = now,
                updatedAt = now
            )
            userDao.insert(user)

            val farm = FarmEntity(
                id = "farm-$userId",
                ownerId = userId,
                name = cleanFarm,
                address = "",
                timezone = "Asia/Bangkok",
                createdAt = now,
                updatedAt = now
            )
            farmDao.insert(farm)
            sessionStore.setCurrentUserId(userId)
            Outcome.Ok(AuthSession(user = user, farm = farm))
        }
        if (createdOutcome is Outcome.Ok && cloudUid != null) {
            // Best-effort initial cloud snapshot right after registration.
            runCatching { cloudSync?.pushSnapshot(createdOutcome.value.user, createdOutcome.value.farm) }
        }
        return createdOutcome
    }

    suspend fun login(identifier: String, password: String): Outcome<AuthSession> {
        val cleanId = identifier.trim()
        if (cleanId.isBlank() || password.isBlank()) {
            return Outcome.Rejected(listOf("Vui lòng nhập email/số điện thoại và mật khẩu."))
        }
        val cleanEmail = cleanId.lowercase()
        if (cloudSync?.isAvailable == true && isValidEmail(cleanEmail)) {
            when (val cloudRes = cloudSync.signIn(cleanEmail, password)) {
                is CloudAuthResult.Ok -> {
                    val uid = cloudRes.value
                    // Restore full 15-table Room backup from Firestore if available.
                    cloudSync.pullAndRestoreSnapshot()
                    val now = clock.nowEpochMs()
                    val existing = userDao.findById(uid) ?: userDao.findByEmail(cleanEmail)
                    val session = if (existing != null) {
                        val refreshed = existing.copy(
                            email = cleanEmail,
                            passwordHash = PasswordHasher.hash(password),
                            updatedAt = now
                        )
                        userDao.update(refreshed)
                        val farm = ensureFarmForUser(refreshed)
                        AuthSession(refreshed, farm)
                    } else {
                        val remoteProfile = cloudSync.fetchUserProfile()
                        val displayName = (remoteProfile?.get("displayName") as? String)?.takeIf { it.isNotBlank() }
                            ?: cleanEmail.substringBefore('@')
                        val phone = (remoteProfile?.get("phone") as? String).orEmpty()
                        val farmName = (remoteProfile?.get("farmName") as? String)?.takeIf { it.isNotBlank() }
                            ?: "Nông trại của $displayName"
                        val farmAddress = (remoteProfile?.get("farmAddress") as? String).orEmpty()
                        val farmId = (remoteProfile?.get("farmId") as? String)?.takeIf { it.isNotBlank() }
                            ?: "farm-$uid"
                        val user = UserEntity(
                            id = uid,
                            email = cleanEmail,
                            displayName = displayName,
                            phone = phone,
                            passwordHash = PasswordHasher.hash(password),
                            status = "ACTIVE",
                            createdAt = now,
                            updatedAt = now
                        )
                        userDao.insert(user)
                        val farm = FarmEntity(
                            id = farmId,
                            ownerId = uid,
                            name = farmName,
                            address = farmAddress,
                            timezone = "Asia/Bangkok",
                            createdAt = now,
                            updatedAt = now
                        )
                        farmDao.insert(farm)
                        AuthSession(user, farm)
                    }
                    sessionStore.setCurrentUserId(session.user.id)
                    return Outcome.Ok(session)
                }
                is CloudAuthResult.Rejected -> {
                    // Legacy local-only account migration: allow local login & upgrade to Firebase best-effort.
                    val localUser = userDao.findByEmail(cleanEmail)
                    if (localUser != null && localUser.status == "ACTIVE" &&
                        localUser.passwordHash.isNotBlank() && PasswordHasher.verify(password, localUser.passwordHash)
                    ) {
                        val farm = ensureFarmForUser(localUser)
                        sessionStore.setCurrentUserId(localUser.id)
                        runCatching {
                            val sync = cloudSync ?: return@runCatching
                            if (sync.signUp(cleanEmail, password) is CloudAuthResult.Ok) {
                                sync.pushSnapshot(localUser, farm)
                            }
                        }
                        return Outcome.Ok(AuthSession(localUser, farm))
                    }
                    return Outcome.Rejected(listOf(cloudRes.message))
                }
                is CloudAuthResult.NetworkError -> {
                    // Fall back to local Room login when offline.
                }
            }
        }

        val user = userDao.findByEmailOrPhone(cleanId)
            ?: return Outcome.Rejected(listOf("Không tìm thấy tài khoản khớp với thông tin đã nhập."))

        if (user.status != "ACTIVE") {
            return Outcome.Rejected(listOf("Tài khoản hiện đang bị khóa hoặc ngừng hoạt động."))
        }
        if (user.passwordHash.isBlank()) {
            return Outcome.Rejected(listOf("Tài khoản chưa thiết lập mật khẩu. Vui lòng dùng Quên mật khẩu để đặt lại."))
        }
        if (!PasswordHasher.verify(password, user.passwordHash)) {
            return Outcome.Rejected(listOf("Mật khẩu không chính xác."))
        }

        val farm = ensureFarmForUser(user)
        sessionStore.setCurrentUserId(user.id)
        return Outcome.Ok(AuthSession(user = user, farm = farm))
    }

    suspend fun resetPassword(email: String, phone: String, newPassword: String): Outcome<Unit> {
        val cleanEmail = email.trim().lowercase()
        val cleanPhone = phone.trim()
        if (cleanEmail.isBlank() || newPassword.length < 6) {
            return Outcome.Rejected(listOf("Vui lòng nhập email hợp lệ và mật khẩu mới tối thiểu 6 ký tự."))
        }
        if (cloudSync?.isAvailable == true && isValidEmail(cleanEmail)) {
            cloudSync.sendPasswordResetEmail(cleanEmail)
        }
        val user = userDao.findByEmail(cleanEmail)
            ?: return Outcome.Rejected(listOf("Không tìm thấy tài khoản với email này."))
        if (user.phone.isNotBlank() && user.phone != cleanPhone) {
            return Outcome.Rejected(listOf("Số điện thoại xác nhận không khớp với tài khoản."))
        }

        val updated = user.copy(
            passwordHash = PasswordHasher.hash(newPassword),
            updatedAt = clock.nowEpochMs()
        )
        userDao.update(updated)
        return Outcome.Ok(Unit)
    }

    suspend fun updateProfile(
        userId: String,
        displayName: String,
        email: String,
        phone: String
    ): Outcome<UserEntity> {
        val cleanName = displayName.trim()
        val cleanEmail = email.trim().lowercase()
        val cleanPhone = phone.trim()
        if (cleanName.isBlank()) {
            return Outcome.Rejected(listOf("Họ và tên không được để trống."))
        }
        if (!isValidEmail(cleanEmail)) {
            return Outcome.Rejected(listOf("Email không hợp lệ."))
        }

        return database.withTransaction {
            val current = userDao.findById(userId)
                ?: return@withTransaction Outcome.Rejected(listOf("Không tìm thấy hồ sơ người dùng."))
            val existingEmail = userDao.findByEmail(cleanEmail)
            if (existingEmail != null && existingEmail.id != userId) {
                return@withTransaction Outcome.Rejected(listOf("Email đã được sử dụng bởi tài khoản khác."))
            }
            if (cleanPhone.isNotBlank()) {
                val existingPhone = userDao.findByPhone(cleanPhone)
                if (existingPhone != null && existingPhone.id != userId) {
                    return@withTransaction Outcome.Rejected(listOf("Số điện thoại đã được sử dụng bởi tài khoản khác."))
                }
            }
            val updated = current.copy(
                displayName = cleanName,
                email = cleanEmail,
                phone = cleanPhone,
                updatedAt = clock.nowEpochMs()
            )
            userDao.update(updated)
            Outcome.Ok(updated)
        }
    }

    suspend fun changePassword(
        userId: String,
        currentPassword: String,
        newPassword: String
    ): Outcome<Unit> {
        if (newPassword.length < 6) {
            return Outcome.Rejected(listOf("Mật khẩu mới phải có ít nhất 6 ký tự."))
        }
        val user = userDao.findById(userId)
            ?: return Outcome.Rejected(listOf("Không tìm thấy tài khoản."))
        if (user.passwordHash.isNotBlank() && !PasswordHasher.verify(currentPassword, user.passwordHash)) {
            return Outcome.Rejected(listOf("Mật khẩu hiện tại không đúng."))
        }
        userDao.update(
            user.copy(
                passwordHash = PasswordHasher.hash(newPassword),
                updatedAt = clock.nowEpochMs()
            )
        )
        return Outcome.Ok(Unit)
    }

    suspend fun updateFarm(
        farmId: String,
        name: String,
        address: String
    ): Outcome<FarmEntity> {
        val cleanName = name.trim()
        val cleanAddress = address.trim()
        if (cleanName.isBlank()) {
            return Outcome.Rejected(listOf("Tên nông trại không được để trống."))
        }
        return database.withTransaction {
            val current = farmDao.findById(farmId)
                ?: return@withTransaction Outcome.Rejected(listOf("Không tìm thấy thông tin nông trại."))
            val updated = current.copy(
                name = cleanName,
                address = cleanAddress,
                updatedAt = clock.nowEpochMs()
            )
            farmDao.update(updated)
            Outcome.Ok(updated)
        }
    }

    fun logout() {
        cloudSync?.signOut()
        sessionStore.setCurrentUserId(null)
    }

    private suspend fun ensureFarmForUser(user: UserEntity): FarmEntity {
        val existing = farmDao.findByOwnerId(user.id)
        if (existing != null) return existing
        val now = clock.nowEpochMs()
        val created = FarmEntity(
            id = if (user.id == LandPlotRepository.DEFAULT_USER_ID) LandPlotRepository.DEFAULT_FARM_ID else "farm-${user.id}",
            ownerId = user.id,
            name = "Nông trại của ${user.displayName}",
            address = "",
            timezone = "Asia/Bangkok",
            createdAt = now,
            updatedAt = now
        )
        farmDao.insert(created)
        return created
    }

    companion object {
        internal fun isValidEmail(email: String): Boolean =
            email.contains('@') && email.substringAfter('@').contains('.') && !email.contains(' ')

        internal fun validateRegistration(
            displayName: String,
            email: String,
            phone: String,
            password: String
        ): String? = when {
            displayName.isBlank() -> "Vui lòng nhập họ và tên."
            !isValidEmail(email) -> "Email không hợp lệ."
            phone.isNotBlank() && phone.length < 9 -> "Số điện thoại phải có ít nhất 9 chữ số."
            password.length < 6 -> "Mật khẩu phải có ít nhất 6 ký tự."
            else -> null
        }
    }
}
