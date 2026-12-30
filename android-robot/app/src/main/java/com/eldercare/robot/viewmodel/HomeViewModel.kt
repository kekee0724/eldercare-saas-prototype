package com.eldercare.robot.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.robot.data.ApiService
import com.eldercare.robot.data.BoundTenantDto
import com.eldercare.robot.data.DeviceLocationState
import com.eldercare.robot.data.ElderSwitchTenantRequest
import com.eldercare.robot.data.FamilyCallRecordDto
import com.eldercare.robot.data.FamilyCallRequest
import com.eldercare.robot.data.FamilyContactDto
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
        val familyContacts: List<FamilyContactDto> = emptyList(),
        val callHistory: List<FamilyCallRecordDto> = emptyList(),
        val familyNotice: String? = null,
        val callFeedback: String? = null,
        val boundTenants: List<BoundTenantDto> = emptyList(),
        val locationNote: String = DeviceLocationState.DEMO.note,
        val switching: Boolean = false,
        val switchFeedback: String? = null,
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
                val (lat, lng) = DeviceLocationState.query()
                val me = api.me(lat, lng).also { UserFacingError.requireSuccess(it.code) }.data
                val ok = me?.tenantId == session.tenantId && api.serviceHealth().data?.status == "UP"
                _ui.update {
                    it.copy(
                        session = session.copy(
                            tenantName = me?.tenantName ?: session.tenantName,
                            tenantType = me?.tenantType ?: session.tenantType,
                            tenantTypeName = me?.tenantTypeName ?: session.tenantTypeName,
                            communityLabel = me?.communityLabel ?: session.communityLabel,
                            role = me?.role ?: session.role,
                            elderUserId = me?.elderUserId ?: session.elderUserId,
                            elderName = me?.elderName ?: session.elderName,
                            familyUserId = me?.familyUserId ?: session.familyUserId,
                            familyName = me?.familyName ?: session.familyName,
                        ),
                        boundTenants = me?.boundTenants.orEmpty(),
                        locationNote = me?.locationNote ?: DeviceLocationState.current.note,
                        connected = ok,
                        message = if (ok) "演示服务正常，可以正常使用" else UserFacingError.GENERIC_MESSAGE,
                    )
                }
                val elderId = me?.elderUserId ?: session.elderUserId
                if (ok && elderId != null) refreshFamilyData(elderId, session.tenantId)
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

    private suspend fun refreshFamilyData(elderId: Long, tenantId: String) {
        val contacts = api.familyContacts(elderId, tenantId)
            .also { UserFacingError.requireSuccess(it.code) }.data
        val calls = api.familyCalls(elderId, 10, tenantId)
            .also { UserFacingError.requireSuccess(it.code) }.data
        _ui.update {
            it.copy(
                familyContacts = contacts?.items.orEmpty(),
                callHistory = calls?.items.orEmpty(),
                familyNotice = contacts?.notice ?: calls?.notice,
            )
        }
    }

    /** 切换已绑定机构：由后端重签租户令牌，切换后刷新身份、健康与亲情通话数据。 */
    fun switchTenant(tenantId: String) {
        viewModelScope.launch {
            val session = sessionManager.session.first()
            if (session == null) {
                _ui.update { it.copy(switchFeedback = "请先登录后再切换机构") }
                return@launch
            }
            _ui.update { it.copy(switching = true, switchFeedback = null) }
            try {
                val (lat, lng) = DeviceLocationState.query()
                val envelope = api.elderSwitchTenant(
                    ElderSwitchTenantRequest(tenantId, session.refreshToken), lat, lng)
                    .also { UserFacingError.requireSuccess(it.code) }
                val data = envelope.data ?: throw IllegalStateException("服务返回异常")
                val access = data.accessToken.orEmpty()
                if (access.isBlank()) throw IllegalStateException("服务返回异常")
                val next = UserSession(
                    tenantId = data.tenantId.orEmpty(),
                    tenantName = data.tenantName.orEmpty(),
                    tenantType = data.tenantType.orEmpty(),
                    tenantTypeName = data.tenantTypeName.orEmpty(),
                    communityLabel = data.communityLabel.orEmpty(),
                    role = data.role.orEmpty(),
                    username = data.username.orEmpty(),
                    accessToken = access,
                    refreshToken = data.refreshToken,
                    elderUserId = data.elderUserId ?: session.elderUserId,
                    elderName = data.elderName ?: session.elderName,
                    familyUserId = data.familyUserId ?: session.familyUserId,
                    familyName = data.familyName ?: session.familyName,
                    identity = data.identity ?: session.identity,
                    loginPhone = session.loginPhone,
                )
                sessionManager.save(next)
                sessionManager.clearCache()
                _ui.update { it.copy(session = next, switching = false, switchFeedback = "已切换到${next.tenantName}") }
                checkService()
            } catch (error: Exception) {
                val friendly = when (error) {
                    is HttpException -> UserFacingError.friendlyApiError(error.code(), error.message())
                    else -> UserFacingError.message(error)
                }
                _ui.update { it.copy(switching = false, switchFeedback = friendly) }
            }
        }
    }

    /** 点选一位家属并防误触确认后，写入演示通话记录并刷新记录列表；RTC 未接通。 */
    fun confirmFamilyCall(contact: FamilyContactDto) {
        viewModelScope.launch {
            val session = sessionManager.session.first()
            val elderId = session?.elderUserId
            if (session == null || elderId == null) {
                _ui.update { it.copy(callFeedback = "请先登录后再使用亲情通话") }
                return@launch
            }
            try {
                api.placeFamilyCall(FamilyCallRequest(elderId, contact.id), session.tenantId)
                    .also { UserFacingError.requireSuccess(it.code) }
                refreshFamilyData(elderId, session.tenantId)
                _ui.update {
                    it.copy(callFeedback = "已确认：打给${contact.name}（${contact.relation}）的亲情通话为演示入口占位，RTC 未接通，通话记录已保存。")
                }
            } catch (error: Exception) {
                val friendly = when (error) {
                    is HttpException -> UserFacingError.friendlyApiError(error.code(), error.message())
                    else -> UserFacingError.message(error)
                }
                _ui.update { it.copy(callFeedback = friendly) }
            }
        }
    }
}
