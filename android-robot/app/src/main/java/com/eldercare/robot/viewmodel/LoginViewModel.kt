package com.eldercare.robot.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.robot.data.ApiService
import com.eldercare.robot.data.ElderLoginRequest
import com.eldercare.robot.data.SessionManager
import com.eldercare.robot.data.SmsCodeRequest
import com.eldercare.robot.data.TenantItemDto
import com.eldercare.robot.data.UserFacingError
import com.eldercare.robot.data.UserSession
import com.eldercare.robot.data.WechatDemoBindData
import com.eldercare.robot.data.WechatDemoBindRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val api: ApiService,
    private val sessionManager: SessionManager,
) : ViewModel() {
    data class UiState(
        val phone: String = "",
        val code: String = "",
        val smsSent: Boolean = false,
        val demoCodeHint: String? = null,
        val demoHint: String? = null,
        val loading: Boolean = false,
        val errorMessage: String? = null,
        val errorSource: String? = null,
        val wechatPreview: WechatDemoBindData? = null,
        val signedIn: UserSession? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    fun initTenant(tenant: TenantItemDto) {
        _ui.update { it.copy(phone = tenant.demoPhone.orEmpty(), errorMessage = null, errorSource = null) }
    }

    fun setPhone(value: String) = _ui.update { it.copy(phone = value) }
    fun setCode(value: String) = _ui.update { it.copy(code = value) }
    fun clearError() = _ui.update { it.copy(errorMessage = null, errorSource = null) }

    fun sendCode(tenant: TenantItemDto) {
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, errorMessage = null, errorSource = null) }
            try {
                val envelope = api.smsCode(SmsCodeRequest(tenant.tenantId, _ui.value.phone.trim()))
                UserFacingError.requireSuccess(envelope.code)
                val data = envelope.data
                _ui.update {
                    it.copy(
                        loading = false,
                        smsSent = true,
                        demoCodeHint = data?.demoCode,
                        demoHint = data?.demoHint,
                    )
                }
            } catch (error: Exception) {
                _ui.update {
                    it.copy(
                        loading = false,
                        errorMessage = friendly(error),
                        errorSource = UserFacingError.SOURCE_REAL,
                    )
                }
            }
        }
    }

    fun loginWithCode(tenant: TenantItemDto) {
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, errorMessage = null, errorSource = null) }
            try {
                val envelope = api.elderLogin(
                    ElderLoginRequest(tenant.tenantId, _ui.value.phone.trim(), _ui.value.code.trim()))
                UserFacingError.requireSuccess(envelope.code)
                val data = envelope.data ?: throw IllegalStateException("服务返回异常")
                val access = data.accessToken.orEmpty()
                if (access.isBlank()) throw IllegalStateException("服务返回异常")
                val tenantId = data.tenantId ?: tenant.tenantId
                val session = UserSession(
                    tenantId = tenantId,
                    tenantName = data.tenantName ?: tenant.displayName,
                    tenantType = data.tenantType ?: tenant.tenantType,
                    tenantTypeName = data.tenantTypeName ?: tenant.tenantTypeName,
                    communityLabel = data.communityLabel ?: tenant.communityLabel,
                    role = data.role.orEmpty(),
                    username = data.username.orEmpty(),
                    accessToken = access,
                    refreshToken = data.refreshToken,
                    elderUserId = data.elderUserId ?: sessionManager.elderUserIdFor(tenantId),
                    elderName = data.elderName,
                    familyUserId = data.familyUserId,
                    familyName = data.familyName,
                    identity = data.identity,
                )
                sessionManager.save(session)
                _ui.update { it.copy(loading = false, signedIn = session) }
            } catch (error: Exception) {
                _ui.update {
                    it.copy(
                        loading = false,
                        errorMessage = friendly(error),
                        errorSource = UserFacingError.SOURCE_REAL,
                    )
                }
            }
        }
    }

    fun wechatDemoBind(tenant: TenantItemDto) {
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, errorMessage = null, errorSource = UserFacingError.SOURCE_PREVIEW) }
            try {
                val envelope = api.wechatDemoBind(
                    WechatDemoBindRequest(tenant.tenantId, _ui.value.phone.trim(), _ui.value.code.trim()))
                UserFacingError.requireSuccess(envelope.code)
                _ui.update { it.copy(loading = false, wechatPreview = envelope.data) }
            } catch (error: Exception) {
                _ui.update { it.copy(loading = false, errorMessage = friendly(error), errorSource = UserFacingError.SOURCE_REAL) }
            }
        }
    }

    private fun friendly(error: Exception): String {
        if (error is HttpException) {
            val body = runCatching { error.response()?.errorBody()?.string() }.getOrNull()
            val msg = Regex("\"message\"\\s*:\\s*\"([^\"]+)\"").find(body.orEmpty())?.groupValues?.getOrNull(1)
            return UserFacingError.friendlyApiError(error.code(), msg)
        }
        return UserFacingError.message(error)
    }
}
