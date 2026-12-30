package com.eldercare.robot.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.robot.data.ApiService
import com.eldercare.robot.data.BoundTenantDto
import com.eldercare.robot.data.DeviceLocationState
import com.eldercare.robot.data.ElderLoginRequest
import com.eldercare.robot.data.PhoneBindingData
import com.eldercare.robot.data.PhoneVerifyRequest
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
 * 安伴终端统一登录顺序：第 1 步仅手机号 + 验证码完成身份验证；
 * 第 2 步凭验证凭证进入机构选择（默认最近机构、显示距离、可切换）；老人本人自动绑定其所属机构。
 * 禁止未验手机号先选机构或先选机构再输手机号；演示验证码由真实发码接口返回，不模拟短信下发。
 */
@HiltViewModel
class LoginViewModel @Inject constructor(
    private val api: ApiService,
    private val sessionManager: SessionManager,
) : ViewModel() {
    data class UiState(
        val step: Int = 1,
        val phone: String = "",
        val code: String = "",
        val phoneVerifyToken: String? = null,
        val maskedPhone: String? = null,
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
                step = 1,
                phoneVerifyToken = null,
                maskedPhone = null,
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
    }

    fun setCode(value: String) = _ui.update { it.copy(code = value.filter { it.isDigit() }.take(6)) }
    fun clearError() = _ui.update { it.copy(errorMessage = null, errorSource = null) }

    /** 定位成功时按设备坐标重算机构距离；拒绝时显式回退演示位置并标注。 */
    fun setDeviceLocation(lat: Double, lng: Double) {
        DeviceLocationState.useDevice(lat, lng)
        _ui.update { it.copy(locationNote = DeviceLocationState.current.note) }
        if (_ui.value.step == 2 && _ui.value.phoneVerifyToken != null) refreshBinding(lat, lng)
    }

    fun useDemoLocation() {
        DeviceLocationState.useDemo()
        _ui.update { it.copy(locationNote = DeviceLocationState.current.note) }
        if (_ui.value.step == 2 && _ui.value.phoneVerifyToken != null) refreshBinding(null, null)
    }

    /** 第 1 步发码：仅手机号，不要求机构。 */
    fun sendCode() {
        val current = _ui.value
        if (current.phone.trim().length != 11) {
            _ui.update { it.copy(errorMessage = "请输入正确的 11 位手机号码", errorSource = UserFacingError.SOURCE_REAL) }
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, errorMessage = null, errorSource = null) }
            try {
                val envelope = api.smsCode(SmsCodeRequest(current.phone.trim()))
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

    /** 第 1 步验证：手机号 + 验证码通过后才进入第 2 步机构选择。 */
    fun verifyPhoneCode() {
        val current = _ui.value
        if (current.phone.trim().length != 11 || current.code.trim().length < 4) return
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, errorMessage = null, errorSource = null) }
            try {
                val (lat, lng) = DeviceLocationState.query()
                val envelope = api.phoneVerify(PhoneVerifyRequest(current.phone.trim(), current.code.trim()), lat, lng)
                UserFacingError.requireSuccess(envelope.code)
                val data = envelope.data ?: throw IllegalStateException("服务返回异常")
                if (!data.verified || data.phoneVerifyToken.isBlank()) {
                    throw IllegalStateException("手机号验证失败，请重新获取验证码")
                }
                val binding = PhoneBindingData(
                    bound = data.bound,
                    tenantId = data.tenantId,
                    tenantName = data.tenantName,
                    tenantType = null,
                    tenantTypeName = null,
                    communityLabel = null,
                    elderUserId = data.elderUserId,
                    elderName = data.elderName,
                    familyUserId = data.familyUserId,
                    familyName = data.familyName,
                    tenants = data.tenants,
                    defaultTenantId = data.defaultTenantId,
                    nearestTenantId = data.nearestTenantId,
                    locationSource = data.locationSource,
                    locationNote = data.locationNote,
                    distanceKm = data.distanceKm,
                    message = data.message,
                )
                if (!data.bound || data.tenants.isEmpty()) {
                    _ui.update {
                        it.copy(
                            loading = false,
                            bindingChecked = true,
                            errorMessage = data.message ?: "这个手机号还没有绑定长辈，请联系社区工作人员登记后再登录",
                            errorSource = UserFacingError.SOURCE_REAL,
                        )
                    }
                    return@launch
                }
                _ui.update {
                    it.copy(
                        loading = false,
                        step = 2,
                        phoneVerifyToken = data.phoneVerifyToken,
                        maskedPhone = data.maskedPhone,
                        binding = binding,
                        selectedTenantId = data.defaultTenantId
                            ?: data.tenants.firstOrNull { t -> t.defaultTenant }?.tenantId
                            ?: data.tenants.firstOrNull()?.tenantId
                            ?: data.tenantId,
                        locationNote = data.locationNote ?: DeviceLocationState.current.note,
                        bindingChecked = true,
                        errorMessage = null,
                        code = "",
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

    /** 第 2 步：按参考位置刷新已验证机构列表的距离与默认机构。 */
    private fun refreshBinding(lat: Double?, lng: Double?) {
        val token = _ui.value.phoneVerifyToken ?: return
        val phone = _ui.value.phone.trim()
        viewModelScope.launch {
            try {
                val envelope = api.phoneBinding(phone, lat, lng, token)
                UserFacingError.requireSuccess(envelope.code)
                val data = envelope.data ?: return@launch
                _ui.update {
                    it.copy(
                        binding = data,
                        selectedTenantId = data.defaultTenantId ?: it.selectedTenantId,
                        locationNote = data.locationNote ?: it.locationNote,
                    )
                }
            } catch (_: Exception) {
                // 距离更新失败不阻断已验证的机构选择流程
            }
        }
    }

    /** 第 2 步：在已绑定机构中切换，无需重新输入验证码。 */
    fun selectTenant(tenantId: String) = _ui.update {
        if (it.step != 2) it else it.copy(selectedTenantId = tenantId, errorMessage = null, errorSource = null)
    }

    fun backToPhoneStep() = _ui.update {
        it.copy(
            step = 1,
            phoneVerifyToken = null,
            maskedPhone = null,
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

    /** 第 2 步登录：凭手机号验证凭证与所选机构签发老人本人身份令牌。 */
    fun loginWithCode() {
        val current = _ui.value
        val token = current.phoneVerifyToken
        if (current.step != 2 || token.isNullOrBlank()) {
            _ui.update {
                it.copy(
                    errorMessage = "请先输入手机号并完成验证码验证，再选择机构",
                    errorSource = UserFacingError.SOURCE_REAL,
                )
            }
            return
        }
        val tenantId = current.selectedTenantId
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, errorMessage = null, errorSource = null) }
            try {
                val (lat, lng) = DeviceLocationState.query()
                val envelope = api.elderLogin(
                    ElderLoginRequest(phoneVerifyToken = token, tenantId = tenantId), lat, lng)
                UserFacingError.requireSuccess(envelope.code)
                val data = envelope.data ?: throw IllegalStateException("服务返回异常")
                val access = data.accessToken.orEmpty()
                if (access.isBlank()) throw IllegalStateException("服务返回异常")
                val activeTenant = data.tenantId ?: tenantId.orEmpty()
                val session = UserSession(
                    tenantId = activeTenant,
                    tenantName = data.tenantName.orEmpty(),
                    tenantType = data.tenantType.orEmpty(),
                    tenantTypeName = data.tenantTypeName.orEmpty(),
                    communityLabel = data.communityLabel.orEmpty(),
                    role = data.role.orEmpty(),
                    username = data.username.orEmpty(),
                    accessToken = access,
                    refreshToken = data.refreshToken,
                    elderUserId = data.elderUserId ?: current.binding?.elderUserId,
                    elderName = data.elderName ?: current.binding?.elderName,
                    familyUserId = data.familyUserId ?: current.binding?.familyUserId,
                    familyName = data.familyName ?: current.binding?.familyName,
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
