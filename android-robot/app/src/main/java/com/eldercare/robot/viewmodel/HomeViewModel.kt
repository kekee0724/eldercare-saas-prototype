package com.eldercare.robot.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.robot.data.ApiService
import com.eldercare.robot.data.UserFacingError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val api: ApiService,
) : ViewModel() {
    data class UiState(
        val connected: Boolean? = null,
        val message: String = "正在连接服务…",
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    init {
        checkService()
    }

    fun checkService() {
        viewModelScope.launch {
            _ui.update { it.copy(connected = null, message = "正在连接服务…") }
            try {
                val envelope = api.serviceHealth()
                UserFacingError.requireSuccess(envelope.code)
                val ok = envelope.data?.status == "UP"
                _ui.update {
                    it.copy(
                        connected = ok,
                        message = if (ok) "服务已连接，可以正常使用" else UserFacingError.GENERIC_MESSAGE,
                    )
                }
            } catch (error: Exception) {
                val friendly = when (error) {
                    is retrofit2.HttpException -> UserFacingError.httpMessage(error.code())
                    else -> UserFacingError.message(error)
                }
                _ui.update { it.copy(connected = false, message = friendly) }
            }
        }
    }
}
