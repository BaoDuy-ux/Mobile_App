package com.example.agriculture_management.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.agriculture_management.core.Outcome
import com.example.agriculture_management.data.local.entity.FarmEntity
import com.example.agriculture_management.data.local.entity.UserEntity
import com.example.agriculture_management.data.repository.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val initialized: Boolean = false,
    val loading: Boolean = false,
    val user: UserEntity? = null,
    val farm: FarmEntity? = null,
    val error: String? = null,
    val successMessage: String? = null
) {
    val isLoggedIn: Boolean get() = user != null && farm != null
}

class AuthViewModel(
    private val repository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var sessionObserverJob: Job? = null

    init {
        restoreSession()
    }

    private fun restoreSession() {
        viewModelScope.launch {
            try {
                val session = repository.loadSavedSession()
                if (session != null) {
                    observeSession(session.user.id)
                    _uiState.update {
                        it.copy(
                            initialized = true,
                            user = session.user,
                            farm = session.farm
                        )
                    }
                } else {
                    _uiState.update { it.copy(initialized = true) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(initialized = true, error = e.message ?: "Không thể khôi phục phiên đăng nhập.")
                }
            }
        }
    }

    private fun observeSession(userId: String) {
        sessionObserverJob?.cancel()
        sessionObserverJob = viewModelScope.launch {
            combine(
                repository.observeUser(userId),
                repository.observeFarmForUser(userId)
            ) { user, farm -> user to farm }
                .collect { (user, farm) ->
                    _uiState.update { state ->
                        if (user == null) state else state.copy(user = user, farm = farm ?: state.farm)
                    }
                }
        }
    }

    fun login(identifier: String, password: String, onSuccess: () -> Unit) {
        if (_uiState.value.loading) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null, successMessage = null) }
            try {
                when (val outcome = repository.login(identifier, password)) {
                    is Outcome.Ok -> {
                        observeSession(outcome.value.user.id)
                        _uiState.update {
                            it.copy(
                                initialized = true,
                                loading = false,
                                user = outcome.value.user,
                                farm = outcome.value.farm,
                                successMessage = "Đăng nhập thành công"
                            )
                        }
                        onSuccess()
                    }
                    is Outcome.Rejected -> _uiState.update {
                        it.copy(loading = false, error = outcome.reasons.firstOrNull())
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(loading = false, error = e.message ?: "Đăng nhập thất bại.") }
            }
        }
    }

    fun register(
        displayName: String,
        email: String,
        phone: String,
        password: String,
        farmName: String,
        onSuccess: () -> Unit
    ) {
        if (_uiState.value.loading) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null, successMessage = null) }
            try {
                when (val outcome = repository.register(displayName, email, phone, password, farmName)) {
                    is Outcome.Ok -> {
                        observeSession(outcome.value.user.id)
                        _uiState.update {
                            it.copy(
                                initialized = true,
                                loading = false,
                                user = outcome.value.user,
                                farm = outcome.value.farm,
                                successMessage = "Đăng ký tài khoản thành công"
                            )
                        }
                        onSuccess()
                    }
                    is Outcome.Rejected -> _uiState.update {
                        it.copy(loading = false, error = outcome.reasons.firstOrNull())
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(loading = false, error = e.message ?: "Đăng ký thất bại.") }
            }
        }
    }

    fun resetPassword(
        email: String,
        phone: String,
        newPassword: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit = {}
    ) {
        if (_uiState.value.loading) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null, successMessage = null) }
            try {
                when (val outcome = repository.resetPassword(email, phone, newPassword)) {
                    is Outcome.Ok -> {
                        _uiState.update {
                            it.copy(loading = false, successMessage = "Đã đặt lại mật khẩu. Vui lòng đăng nhập.")
                        }
                        onSuccess()
                    }
                    is Outcome.Rejected -> {
                        val message = outcome.reasons.firstOrNull() ?: "Không thể đặt lại mật khẩu."
                        _uiState.update { it.copy(loading = false, error = message) }
                        onError(message)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.message ?: "Không thể đặt lại mật khẩu."
                _uiState.update { it.copy(loading = false, error = message) }
                onError(message)
            }
        }
    }

    fun updateProfile(
        displayName: String,
        email: String,
        phone: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val userId = _uiState.value.user?.id ?: return
        if (_uiState.value.loading) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null, successMessage = null) }
            try {
                when (val outcome = repository.updateProfile(userId, displayName, email, phone)) {
                    is Outcome.Ok -> {
                        _uiState.update {
                            it.copy(loading = false, user = outcome.value, successMessage = "Đã cập nhật hồ sơ")
                        }
                        onSuccess()
                    }
                    is Outcome.Rejected -> {
                        val message = outcome.reasons.firstOrNull() ?: "Không thể cập nhật hồ sơ."
                        _uiState.update { it.copy(loading = false, error = message) }
                        onError(message)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.message ?: "Không thể cập nhật hồ sơ."
                _uiState.update { it.copy(loading = false, error = message) }
                onError(message)
            }
        }
    }

    fun changePassword(
        currentPassword: String,
        newPassword: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val userId = _uiState.value.user?.id ?: return
        if (_uiState.value.loading) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null, successMessage = null) }
            try {
                when (val outcome = repository.changePassword(userId, currentPassword, newPassword)) {
                    is Outcome.Ok -> {
                        _uiState.update {
                            it.copy(loading = false, successMessage = "Đã đổi mật khẩu thành công")
                        }
                        onSuccess()
                    }
                    is Outcome.Rejected -> {
                        val message = outcome.reasons.firstOrNull() ?: "Không thể đổi mật khẩu."
                        _uiState.update { it.copy(loading = false, error = message) }
                        onError(message)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.message ?: "Không thể đổi mật khẩu."
                _uiState.update { it.copy(loading = false, error = message) }
                onError(message)
            }
        }
    }

    fun updateFarm(
        name: String,
        address: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val farmId = _uiState.value.farm?.id ?: return
        if (_uiState.value.loading) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null, successMessage = null) }
            try {
                when (val outcome = repository.updateFarm(farmId, name, address)) {
                    is Outcome.Ok -> {
                        _uiState.update {
                            it.copy(
                                loading = false,
                                farm = outcome.value,
                                successMessage = "Đã cập nhật thông tin nông trại"
                            )
                        }
                        onSuccess()
                    }
                    is Outcome.Rejected -> {
                        val message = outcome.reasons.firstOrNull() ?: "Không thể cập nhật thông tin nông trại."
                        _uiState.update { it.copy(loading = false, error = message) }
                        onError(message)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.message ?: "Không thể cập nhật thông tin nông trại."
                _uiState.update { it.copy(loading = false, error = message) }
                onError(message)
            }
        }
    }

    fun logout() {
        sessionObserverJob?.cancel()
        sessionObserverJob = null
        repository.logout()
        _uiState.update {
            it.copy(user = null, farm = null, error = null, successMessage = null)
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(error = null, successMessage = null) }
    }

    class Factory(private val repository: AuthRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AuthViewModel(repository) as T
    }
}
