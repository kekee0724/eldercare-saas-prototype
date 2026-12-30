package com.eldercare.bpsimulator.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.bpsimulator.data.BpRepository
import com.eldercare.bpsimulator.data.BoundTenantDto
import com.eldercare.bpsimulator.data.IotReadingRequest
import com.eldercare.bpsimulator.data.IotReadingResult
import com.eldercare.bpsimulator.data.ReadbackResult
import com.eldercare.bpsimulator.logic.BpSimulatorLogic
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.CatalogSource
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.MeasurementPhase
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.Metric
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class BpUiState(
    val elders: List<BpSimulatorLogic.Elder> = BpSimulatorLogic.elders,
    val devices: List<BpSimulatorLogic.Device> = BpSimulatorLogic.devices,
    val catalogSource: CatalogSource = CatalogSource.FALLBACK,
    val catalogNotice: String? = "正在读取公网演示目录…",
    val catalogLoading: Boolean = true,
    val elderId: Long = BpSimulatorLogic.elders.first().id,
    val deviceId: String = BpSimulatorLogic.devices.first().id,
    val protocol: String = BpSimulatorLogic.DEFAULT_REPORT_MODE,
    val metric: Metric = Metric.BLOOD_PRESSURE,
    val systolic: Int = BpSimulatorLogic.presets.first().systolic,
    val diastolic: Int = BpSimulatorLogic.presets.first().diastolic,
    val heartRate: Int = BpSimulatorLogic.presets.first().heartRate,
    val glucose: Int = 56,                 // 0.1 mmol/L
    val glucoseContext: String = "FASTING",
    val spo2: Int = 98,
    val temperature: Int = 365,            // 0.1 ℃
    val phase: MeasurementPhase = MeasurementPhase.IDLE,
    val progress: Float = 0f,
    val busy: Boolean = false,
    val result: IotReadingResult? = null,
    val readback: ReadbackResult? = null,
    val voiceAnswer: String? = null,
    val voiceDisclaimer: String? = null,
    val error: String? = null,
    val statusMessage: String? = null,
    val voiceEnabled: Boolean = true,
    val autoReportEnabled: Boolean = false,
    val autoReportIntervalMinutes: Long = BpSimulatorLogic.DEFAULT_AUTO_REPORT_INTERVAL_MINUTES,
    val nextAutoReportSeconds: Int? = null,
    val autoReportCount: Int = 0,
) {
    val validationError: String?
        get() = BpSimulatorLogic.validateMetric(
            metric, systolic, diastolic, heartRate, glucose, spo2, temperature, glucoseContext)
}

data class BpLoginUiState(
    val step: Int = 1,
    val phone: String = "13800000001",
    val bound: Boolean = false,
    val elderName: String? = null,
    val maskedPhone: String? = null,
    val phoneVerifyToken: String? = null,
    val tenants: List<BoundTenantDto> = emptyList(),
    val selectedTenantId: String? = null,
    val smsSent: Boolean = false,
    val demoCodeHint: String? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

class BpViewModel(
    private val repository: BpRepository,
    private val speak: (String) -> Unit,
) : ViewModel() {

    private val _state = MutableStateFlow(BpUiState())
    val state: StateFlow<BpUiState> = _state.asStateFlow()

    private val _authenticated = MutableStateFlow(repository.hasSession())
    val authenticated: StateFlow<Boolean> = _authenticated.asStateFlow()

    private val _login = MutableStateFlow(BpLoginUiState())
    val login: StateFlow<BpLoginUiState> = _login.asStateFlow()

    private var measureJob: Job? = null
    private var autoReportJob: Job? = null

    init {
        if (repository.hasSession()) refreshCatalog()
    }

    /** 统一顺序：修改手机号回到第 1 步，未验证前不查机构列表。 */
    fun setLoginPhone(value: String) {
        val digits = value.filter { it.isDigit() }.take(11)
        _login.value = BpLoginUiState(phone = digits)
    }

    fun selectLoginTenant(tenantId: String) {
        _login.update { if (it.step != 2) it else it.copy(selectedTenantId = tenantId, error = null) }
    }

    fun backToPhoneStep() {
        _login.value = BpLoginUiState(phone = _login.value.phone)
    }

    /** 第 1 步发码：仅手机号。 */
    fun sendLoginCode() {
        val current = _login.value
        if (current.phone.trim().length != 11) return
        viewModelScope.launch {
            _login.update { it.copy(loading = true, error = null) }
            try {
                val data = repository.sendCode(current.phone)
                _login.update { it.copy(loading = false, smsSent = true, demoCodeHint = data.demoCode) }
            } catch (ex: Exception) {
                _login.update { it.copy(loading = false, error = BpSimulatorLogic.friendlyError(ex)) }
            }
        }
    }

    /** 第 1 步验证：手机号 + 验证码通过后进入第 2 步机构选择。 */
    fun verifyLoginPhone(code: String) {
        val current = _login.value
        if (current.phone.trim().length != 11 || code.trim().length < 4) return
        viewModelScope.launch {
            _login.update { it.copy(loading = true, error = null) }
            try {
                val data = repository.verifyPhone(current.phone, code)
                val tenants = data.tenants.orEmpty()
                if (!data.bound || tenants.isEmpty()) {
                    _login.update {
                        it.copy(
                            loading = false,
                            error = data.message ?: "这个手机号还没有绑定长辈，请联系社区工作人员登记后再登录",
                        )
                    }
                    return@launch
                }
                _login.update {
                    it.copy(
                        loading = false,
                        step = 2,
                        bound = true,
                        elderName = data.elderName,
                        maskedPhone = data.maskedPhone,
                        phoneVerifyToken = data.phoneVerifyToken,
                        tenants = tenants,
                        selectedTenantId = data.defaultTenantId ?: tenants.firstOrNull()?.tenantId ?: data.tenantId,
                        error = null,
                    )
                }
            } catch (ex: Exception) {
                _login.update { it.copy(loading = false, error = BpSimulatorLogic.friendlyError(ex)) }
            }
        }
    }

    /** 第 2 步登录：凭已验证手机号凭证与所选机构完成登录。 */
    fun submitLogin(onResult: (Boolean) -> Unit) {
        val current = _login.value
        val token = current.phoneVerifyToken
        val tenantId = current.selectedTenantId ?: current.tenants.firstOrNull()?.tenantId
        if (current.step != 2 || token.isNullOrBlank() || tenantId.isNullOrBlank()) {
            _login.update { it.copy(error = "请先输入手机号并完成验证码验证，再选择机构") }
            onResult(false)
            return
        }
        viewModelScope.launch {
            val ok = try {
                _login.update { it.copy(loading = true, error = null) }
                repository.login(token, tenantId, current.phone)
                _login.update { it.copy(loading = false) }
                _authenticated.value = true
                refreshCatalog()
                true
            } catch (ex: Exception) {
                _login.update { it.copy(loading = false, error = BpSimulatorLogic.friendlyError(ex)) }
                false
            }
            onResult(ok)
        }
    }

    fun logout() {
        viewModelScope.launch {
            measureJob?.cancel()
            autoReportJob?.cancel()
            repository.logout()
            _authenticated.value = false
            _state.update {
                BpUiState(
                    statusMessage = "已退出登录，可继续浏览公开内容",
                    voiceEnabled = it.voiceEnabled,
                )
            }
            _login.value = BpLoginUiState()
        }
    }

    fun refreshCatalog() {
        viewModelScope.launch {
            _state.update { it.copy(catalogLoading = true) }
            try {
                val catalog = repository.loadCatalog()
                val preferredElderId = catalog.devices.firstOrNull()?.elderUserId
                    ?: catalog.elders.firstOrNull()?.id
                    ?: BpSimulatorLogic.elders.first().id
                _state.update { current ->
                    val elderId = catalog.elders.firstOrNull { it.id == preferredElderId }?.id
                        ?: catalog.elders.first().id
                    val device = BpSimulatorLogic.deviceForElder(elderId, catalog.devices)
                    current.copy(
                        elders = catalog.elders,
                        devices = catalog.devices,
                        catalogSource = catalog.source,
                        catalogNotice = catalog.notice,
                        catalogLoading = false,
                        elderId = elderId,
                        deviceId = device.id,
                        result = null,
                        voiceAnswer = null,
                        voiceDisclaimer = null,
                    )
                }
            } catch (ex: Exception) {
                _state.update {
                    it.copy(
                        catalogSource = CatalogSource.FALLBACK,
                        catalogNotice = "暂时连不上目录服务，已使用内置演示目录",
                        catalogLoading = false,
                    )
                }
            }
        }
    }

    fun selectElder(elderId: Long) {
        if (_state.value.busy) return
        val device = BpSimulatorLogic.deviceForElder(elderId, _state.value.devices)
        _state.update {
            it.copy(
                elderId = elderId,
                deviceId = device.id,
                result = null,
                voiceAnswer = null,
                voiceDisclaimer = null,
                error = null,
                statusMessage = null,
            )
        }
    }

    fun selectDevice(deviceId: String) {
        if (_state.value.busy) return
        _state.update { it.copy(deviceId = deviceId, error = null) }
    }

    fun selectProtocol(protocol: String) {
        if (_state.value.busy) return
        _state.update { it.copy(protocol = protocol, error = null) }
    }

    fun selectMetric(metric: Metric) {
        if (_state.value.busy) return
        _state.update { it.copy(metric = metric, error = null, statusMessage = null, result = null, readback = null) }
    }

    fun applyPreset(label: String) {
        if (_state.value.busy) return
        val metric = _state.value.metric
        val preset = BpSimulatorLogic.presetsOf(metric).firstOrNull { it.first == label } ?: return
        val value = preset.second
        _state.update {
            when (metric) {
                Metric.BLOOD_PRESSURE -> it.copy(systolic = value, diastolic = preset.third, heartRate = 72)
                Metric.BLOOD_GLUCOSE -> it.copy(glucose = value, glucoseContext = if (label.contains("餐后")) "POSTPRANDIAL" else "FASTING")
                Metric.BLOOD_OXYGEN -> it.copy(spo2 = value)
                Metric.BODY_TEMPERATURE -> it.copy(temperature = value)
                Metric.HEART_RATE -> it.copy(heartRate = value)
            }.copy(error = null, statusMessage = null)
        }
    }

    fun setGlucoseContext(context: String) = _state.update { it.copy(glucoseContext = context, error = null) }

    fun setValue(field: String, value: Int) {
        if (_state.value.busy) return
        _state.update {
            when (field) {
                "systolic" -> it.copy(systolic = value)
                "diastolic" -> it.copy(diastolic = value)
                "heartRate" -> it.copy(heartRate = value)
                "glucose" -> it.copy(glucose = value)
                "spo2" -> it.copy(spo2 = value)
                "temperature" -> it.copy(temperature = value)
                else -> it
            }.copy(error = null)
        }
    }

    fun setSystolicText(text: String) = setValue("systolic", parseInput(text))
    fun setDiastolicText(text: String) = setValue("diastolic", parseInput(text))
    fun setHeartRateText(text: String) = setValue("heartRate", parseInput(text))
    fun setGlucoseText(text: String) = setValue("glucose", (parseInput(text) * 10))
    fun setSpo2Text(text: String) = setValue("spo2", parseInput(text))
    fun setTemperatureText(text: String) = setValue("temperature", (parseInput(text) * 10))

    fun step(field: String, delta: Int) {
        val current = _state.value
        val metric = current.metric
        val step = if (metric == Metric.BLOOD_GLUCOSE || metric == Metric.BODY_TEMPERATURE) delta * 5 else delta * 2
        val map = mapOf(
            "systolic" to current.systolic, "diastolic" to current.diastolic,
            "heartRate" to current.heartRate, "glucose" to current.glucose,
            "spo2" to current.spo2, "temperature" to current.temperature,
        )
        val base = map[field] ?: return
        val safe = if (base == BpSimulatorLogic.INVALID_INPUT) BpSimulatorLogic.rangeOf(metric).first else base
        val range = if (field == "systolic") BpSimulatorLogic.SYSTOLIC_RANGE
        else if (field == "diastolic") BpSimulatorLogic.DIASTOLIC_RANGE
        else BpSimulatorLogic.rangeOf(metric)
        setValue(field, (safe + step).coerceIn(range))
    }

    fun setVoiceEnabled(enabled: Boolean) {
        _state.update { it.copy(voiceEnabled = enabled) }
    }

    fun setAutoReportEnabled(enabled: Boolean) {
        if (enabled) {
            val error = _state.value.validationError
            if (error != null) {
                _state.update { it.copy(error = error) }
                return
            }
        }
        _state.update {
            it.copy(
                autoReportEnabled = enabled,
                nextAutoReportSeconds = if (enabled) (it.autoReportIntervalMinutes * 60).toInt() else null,
                statusMessage = if (enabled) "已开启定时自动上报，关闭开关即停止" else "已关闭定时自动上报",
            )
        }
        restartAutoReportLoop()
    }

    fun setAutoReportInterval(minutes: Long) {
        if (minutes !in BpSimulatorLogic.AUTO_REPORT_INTERVALS_MINUTES) return
        _state.update {
            it.copy(
                autoReportIntervalMinutes = minutes,
                nextAutoReportSeconds = if (it.autoReportEnabled) (minutes * 60).toInt() else null,
            )
        }
        if (_state.value.autoReportEnabled) restartAutoReportLoop()
    }

    private fun restartAutoReportLoop() {
        autoReportJob?.cancel()
        if (!_state.value.autoReportEnabled) return
        autoReportJob = viewModelScope.launch {
            var remaining = _state.value.autoReportIntervalMinutes * 60
            while (isActive && _state.value.autoReportEnabled) {
                _state.update { it.copy(nextAutoReportSeconds = remaining.toInt()) }
                delay(1_000)
                remaining -= 1
                if (remaining <= 0) {
                    if (!_state.value.busy && _state.value.validationError == null) {
                        _state.update { it.copy(autoReportCount = it.autoReportCount + 1) }
                        startMeasurement()
                    }
                    remaining = _state.value.autoReportIntervalMinutes * 60
                }
            }
        }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    fun cancelMeasurement() {
        measureJob?.cancel()
        measureJob = null
        _state.update {
            it.copy(
                busy = false,
                phase = MeasurementPhase.IDLE,
                progress = 0f,
                statusMessage = "已取消本次模拟测量",
            )
        }
    }

    fun startMeasurement() {
        val current = _state.value
        if (current.busy) return
        val validationError = current.validationError
        if (validationError != null) {
            _state.update { it.copy(error = validationError) }
            return
        }
        val device = current.devices.firstOrNull { it.id == current.deviceId }
        if (device == null) {
            _state.update { it.copy(error = "请先选择一台演示设备") }
            return
        }
        val metric = current.metric
        measureJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    busy = true,
                    phase = MeasurementPhase.INFLATING,
                    progress = 0f,
                    result = null,
                    error = null,
                    statusMessage = null,
                )
            }
            try {
                val steps = BpSimulatorLogic.MEASURE_STEPS
                val stepDelay = BpSimulatorLogic.MEASURE_DURATION_MS / steps
                for (i in 1..steps) {
                    delay(stepDelay)
                    val progress = i.toFloat() / steps
                    _state.update { it.copy(progress = progress, phase = BpSimulatorLogic.phaseOf(progress)) }
                }
                val snapshot = _state.value
                val result = repository.reportReading(
                    IotReadingRequest(
                        deviceId = snapshot.deviceId,
                        elderUserId = snapshot.elderId,
                        recordType = metric.key,
                        systolic = snapshot.systolic.takeIf { metric == Metric.BLOOD_PRESSURE },
                        diastolic = snapshot.diastolic.takeIf { metric == Metric.BLOOD_PRESSURE },
                        heartRate = snapshot.heartRate.takeIf { metric == Metric.HEART_RATE || metric == Metric.BLOOD_PRESSURE },
                        glucoseValue = (snapshot.glucose / 10.0).takeIf { metric == Metric.BLOOD_GLUCOSE },
                        glucoseContext = snapshot.glucoseContext.takeIf { metric == Metric.BLOOD_GLUCOSE },
                        spo2 = snapshot.spo2.takeIf { metric == Metric.BLOOD_OXYGEN },
                        temperature = (snapshot.temperature / 10.0).takeIf { metric == Metric.BODY_TEMPERATURE },
                        protocol = snapshot.protocol,
                        model = device.model,
                    )
                )
                val expected = BpSimulatorLogic.expectedText(
                    metric, snapshot.systolic, snapshot.diastolic, snapshot.heartRate,
                    snapshot.glucose, snapshot.spo2, snapshot.temperature)
                val readback = repository.verifyReadback(
                    snapshot.elderId, metric.key, expected, BpSimulatorLogic.voiceQuestion(metric))
                _state.update {
                    it.copy(
                        busy = false,
                        phase = MeasurementPhase.COMPLETE,
                        progress = 1f,
                        result = result,
                        readback = readback,
                        voiceAnswer = readback.voiceAnswer ?: it.voiceAnswer,
                        voiceDisclaimer = readback.voiceAnswer?.let {
                            "AI 生成说明：基于规则与关键词解析，数值来自数据库数据库真实演示记录，非医疗诊断依据"
                        } ?: it.voiceDisclaimer,
                        statusMessage = "模拟测量已上报（${result.alert?.title ?: "正常范围"}）",
                    )
                }
                if (snapshot.voiceEnabled) {
                    speak("本次模拟${metric.label}测量为 $expected ${metric.unit}。非医疗诊断依据。")
                }
            } catch (ex: Exception) {
                _state.update {
                    it.copy(
                        busy = false,
                        phase = MeasurementPhase.IDLE,
                        progress = 0f,
                        result = null,
                        readback = null,
                        error = BpSimulatorLogic.friendlyError(ex),
                        statusMessage = "填写的数值已保留，可稍后重试上报",
                    )
                }
                handleAuthExpiry(ex)
            }
        }
    }

    private fun handleAuthExpiry(ex: Exception) {
        if (ex.message?.contains("登录已过期") == true) {
            _authenticated.value = false
        }
    }

    fun queryVoice() {
        val snapshot = _state.value
        if (snapshot.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            try {
                val data = repository.queryVoice(snapshot.elderId, BpSimulatorLogic.voiceQuestion(snapshot.metric))
                val disclaimer = data.disclaimer?.takeIf { it.isNotBlank() }
                    ?.replace("数据库真实演示记录", "数据库记录")
                    ?: "AI 生成说明：基于规则与关键词解析，数值来自数据库记录，非医疗诊断依据"
                _state.update {
                    it.copy(
                        busy = false,
                        voiceAnswer = data.answer ?: "暂时没有查到最近的${snapshot.metric.label}记录",
                        voiceDisclaimer = disclaimer,
                    )
                }
                data.answer?.let { answer ->
                    if (snapshot.voiceEnabled) speak("$answer。$disclaimer")
                }
            } catch (ex: Exception) {
                _state.update {
                    it.copy(busy = false, error = BpSimulatorLogic.friendlyError(ex))
                }
                handleAuthExpiry(ex)
            }
        }
    }

    override fun onCleared() {
        measureJob?.cancel()
        autoReportJob?.cancel()
        super.onCleared()
    }

    private fun parseInput(text: String): Int =
        if (text.isBlank()) BpSimulatorLogic.INVALID_INPUT else text.toIntOrNull() ?: BpSimulatorLogic.INVALID_INPUT
}
