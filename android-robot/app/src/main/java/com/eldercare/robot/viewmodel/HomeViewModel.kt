package com.eldercare.robot.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.robot.data.ApiService
import com.eldercare.robot.data.SessionManager
import com.eldercare.robot.data.UserFacingError
import com.eldercare.robot.data.UserSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val api: ApiService,
    private val sessionManager: SessionManager,
) : ViewModel() {
    data class UiState(
        val session: UserSession? = null,
        val connected: Boolean? = null,
        val message: String = "正在连接服务…",
        val disabledMessage: String? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            val session = sessionManager.session.first()
            _ui.update { it.copy(session = session) }
            checkService()
        }
    }

    fun checkService() {
        viewModelScope.launch {
            _ui.update { it.copy(connected = null, message = "正在连接服务…", disabledMessage = null) }
            try {
                val session = sessionManager.session.first()
                if (session == null) {
                    _ui.update { it.copy(connected = false, message = "请先选择机构并登录") }
                    return@launch
                }
                // 以真实登录态回读 /api/auth/me，确认首页展示来自真实登录返回
                val me = api.me().also { UserFacingError.requireSuccess(it.code) }.data
                val ok = me?.tenantId == session.tenantId && api.serviceHealth().data?.status == "UP"
                _ui.update {
                    it.copy(
                        session = session.copy(
                            tenantName = me?.tenantName ?: session.tenantName,
                            tenantType = me?.tenantType ?: session.tenantType,
                            tenantTypeName = me?.tenantTypeName ?: session.tenantTypeName,
                            communityLabel = me?.communityLabel ?: session.communityLabel,
                            role = me?.role ?: session.role,
                        ),
                        connected = ok,
                        message = if (ok) "演示服务正常，可以正常使用" else UserFacingError.GENERIC_MESSAGE,
                    )
                }
            } catch (error: Exception) {
                val friendly = when (error) {
                    is HttpException -> UserFacingError.friendlyApiError(error.code(), error.message())
                    else -> UserFacingError.message(error)
                }
                val disabled = if (friendly.contains("暂时停止服务")) friendly else null
                _ui.update {
                    it.copy(
                        connected = false,
                        message = friendly,
                        disabledMessage = disabled,
                    )
                }
            }
        }
    }
}
