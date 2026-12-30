package com.eldercare.robot.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.robot.data.ApiService
import com.eldercare.robot.data.DeviceLocationState
import com.eldercare.robot.data.ElderLoginRequest
import com.eldercare.robot.data.PhoneBindingData
import com.eldercare.robot.data.SessionManager
import com.eldercare.robot.data.SmsCodeRequest
import com.eldercare.robot.data.UserFacingError
import com.eldercare.robot.data.UserSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import javax.inject.Inject

/**
 * 安伴终端仅手机号登录：机构与老人由后台预绑定自动带入，无选机构/选类型/微信入口。
 * 演示验证码由真实发码接口返回；正式短信通道未接通，界面明确说明，不模拟短信下发。
 */
@HiltViewModel
class LoginViewModel @Inject constructor(
    private val api: ApiService,
    private val sessionManager: SessionManager,
) : ViewModel() {
    data class UiState(
        val phone: String = "",
        val code: String = "",
        val binding: PhoneBindingData? = null,
        val selectedTenantId: String? = null,
        val locationNote: String = DeviceLocationState.DEMO.note,
        val bindingChecked: Boolean = false,
        val smsSent: Boolean = false,
        val demoCodeHint: String? = null,
        val demoHint: String? = null,
        val productionBoundary: String? = null,
        val loading: Boolean = false,
        val errorMessage: String? = null,
        val errorSource: String? = null,
        val signedIn: UserSession? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    fun setPhone(value: String) {
        val digits = value.filter { it.isDigit() }.take(11)
        _ui.update {
            it.copy(
                phone = digits,
                binding = null,
                selectedTenantId = null,
                bindingChecked = false,
                smsSent = false,
                code = "",
                demoCodeHint = null,
                errorMessage = null,
                errorSource = null,
            )
        }
        if (digits.length == 11) checkBinding(digits)
    }

    fun setCode(value: String) = _ui.update { it.copy(code = value.filter { it.isDigit() }.take(6)) }
    fun clearError() = _ui.update { it.copy(errorMessage = null, errorSource = null) }

    /** 定位成功时按设备坐标重算机构距离；拒绝时显式回退演示位置并标注。 */
    fun setDeviceLocation(lat: Double, lng: Double) {
        DeviceLocationState.useDevice(lat, lng)
        _ui.update { it.copy(locationNote = DeviceLocationState.current.note) }
        if (_ui.value.phone.length == 11) checkBinding(_ui.value.phone)
    }

    fun useDemoLocation() {
        DeviceLocationState.useDemo()
        _ui.update { it.copy(locationNote = DeviceLocationState.current.note) }
        if (_ui.value.phone.length == 11) checkBinding(_ui.value.phone)
    }

    /** 登录前从已绑定机构列表中选择初始机构；验证码与登录均按所选机构校验。 */
    fun selectTenant(tenantId: String) = _ui.update {
        it.copy(
            selectedTenantId = tenantId,
            smsSent = false,
            code = "",
            demoCodeHint = null,
            errorMessage = null,
            errorSource = null,
        )
    }

    private fun selectedTenant(state: UiState) =
        state.binding?.tenants?.firstOrNull { it.tenantId == state.selectedTenantId }

    private fun checkBinding(phone: String) {
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, errorMessage = null, errorSource = null) }
            try {
                val (lat, lng) = DeviceLocationState.query()
                val envelope = api.phoneBinding(phone, lat, lng)
                UserFacingError.requireSuccess(envelope.code)
                val data = envelope.data ?: PhoneBindingData(bound = false)
                _ui.update {
                    it.copy(
                        loading = false,
                        binding = data,
                        selectedTenantId = data.defaultTenantId
                            ?: data.tenants.firstOrNull { it.defaultTenant }?.tenantId
                            ?: data.tenants.firstOrNull()?.tenantId
                            ?: data.tenantId,
                        locationNote = data.locationNote ?: DeviceLocationState.current.note,
                        bindingChecked = true,
                        errorMessage = if (data.bound) null else data.message,
                        errorSource = if (data.bound) null else UserFacingError.SOURCE_REAL,
                    )
                }
            } catch (error: Exception) {
                _ui.update {
                    it.copy(
                        loading = false,
                        bindingChecked = true,
                        errorMessage = friendly(error),
                        errorSource = UserFacingError.SOURCE_REAL,
                    )
                }
            }
        }
    }

    fun sendCode() {
        val current = _ui.value
        val binding = current.binding
        if (binding == null || !binding.bound) {
            _ui.update {
                it.copy(
                    errorMessage = binding?.message ?: "这个手机号还没有绑定长辈，请联系社区工作人员登记后再登录",
                    errorSource = UserFacingError.SOURCE_REAL,
                )
            }
            return
        }
        val target = selectedTenant(current)
        val tenantId = target?.tenantId ?: binding.tenantId.orEmpty()
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, errorMessage = null, errorSource = null) }
            try {
                val envelope = api.smsCode(SmsCodeRequest(tenantId, current.phone.trim()))
                UserFacingError.requireSuccess(envelope.code)
                val data = envelope.data
                _ui.update {
                    it.copy(
                        loading = false,
                        smsSent = true,
                        demoCodeHint = data?.demoCode,
                        demoHint = data?.demoHint,
                        productionBoundary = data?.productionBoundary,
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

    fun loginWithCode() {
        val current = _ui.value
        val binding = current.binding
        if (binding == null || !binding.bound) {
            _ui.update {
                it.copy(
                    errorMessage = "这个手机号还没有绑定长辈，请联系社区工作人员登记后再登录",
                    errorSource = UserFacingError.SOURCE_REAL,
                )
            }
            return
        }
        val target = selectedTenant(current)
        val tenantId = target?.tenantId ?: binding.tenantId
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, errorMessage = null, errorSource = null) }
            try {
                val (lat, lng) = DeviceLocationState.query()
                val envelope = api.elderLogin(
                    ElderLoginRequest(tenantId, current.phone.trim(), current.code.trim()), lat, lng)
                UserFacingError.requireSuccess(envelope.code)
                val data = envelope.data ?: throw IllegalStateException("服务返回异常")
                val access = data.accessToken.orEmpty()
                if (access.isBlank()) throw IllegalStateException("服务返回异常")
                val activeTenant = data.tenantId ?: tenantId.orEmpty()
                val session = UserSession(
                    tenantId = activeTenant,
                    tenantName = data.tenantName ?: target?.tenantName ?: binding.tenantName.orEmpty(),
                    tenantType = data.tenantType ?: target?.tenantType ?: binding.tenantType.orEmpty(),
                    tenantTypeName = data.tenantTypeName ?: target?.tenantTypeName ?: binding.tenantTypeName.orEmpty(),
                    communityLabel = data.communityLabel ?: target?.communityLabel ?: binding.communityLabel.orEmpty(),
                    role = data.role.orEmpty(),
                    username = data.username.orEmpty(),
                    accessToken = access,
                    refreshToken = data.refreshToken,
                    elderUserId = data.elderUserId ?: target?.elderUserId ?: binding.elderUserId,
                    elderName = data.elderName ?: target?.elderName ?: binding.elderName,
                    familyUserId = data.familyUserId ?: target?.familyUserId ?: binding.familyUserId,
                    familyName = data.familyName ?: target?.familyName ?: binding.familyName,
                    identity = data.identity,
                    loginPhone = current.phone.trim(),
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

    private fun friendly(error: Exception): String {
        if (error is HttpException) {
            val body = runCatching { error.response()?.errorBody()?.string() }.getOrNull()
            val msg = Regex("\"message\"\\s*:\\s*\"([^\"]+)\"").find(body.orEmpty())?.groupValues?.getOrNull(1)
            return UserFacingError.friendlyApiError(error.code(), msg)
        }
        return UserFacingError.message(error)
    }
}
