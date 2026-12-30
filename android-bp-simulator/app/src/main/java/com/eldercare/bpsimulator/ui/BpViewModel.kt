package com.eldercare.bpsimulator.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.bpsimulator.data.BpRepository
import com.eldercare.bpsimulator.data.IotReadingRequest
import com.eldercare.bpsimulator.data.IotReadingResult
import com.eldercare.bpsimulator.data.ReadbackResult
import com.eldercare.bpsimulator.logic.BpSimulatorLogic
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.CatalogSource
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.MeasurementPhase
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.Preset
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
    val systolic: Int = BpSimulatorLogic.presets.first().systolic,
    val diastolic: Int = BpSimulatorLogic.presets.first().diastolic,
    val heartRate: Int = BpSimulatorLogic.presets.first().heartRate,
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
        get() = BpSimulatorLogic.validateReading(systolic, diastolic, heartRate)
}

class BpViewModel(
    private val repository: BpRepository,
    private val speak: (String) -> Unit,
) : ViewModel() {

    private val _state = MutableStateFlow(BpUiState())
    val state: StateFlow<BpUiState> = _state.asStateFlow()

    private var measureJob: Job? = null
    private var autoReportJob: Job? = null

    init {
        refreshCatalog()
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

    fun applyPreset(preset: Preset) {
        if (_state.value.busy) return
        _state.update {
            it.copy(
                systolic = preset.systolic,
                diastolic = preset.diastolic,
                heartRate = preset.heartRate,
                error = null,
                statusMessage = null,
            )
        }
    }

    /** 数字输入允许越界以触发诚实提示；滑块与步进按钮负责把值限制在合法区间。 */
    fun setSystolic(value: Int) {
        if (_state.value.busy) return
        _state.update { it.copy(systolic = value, error = null) }
    }

    fun setDiastolic(value: Int) {
        if (_state.value.busy) return
        _state.update { it.copy(diastolic = value, error = null) }
    }

    fun setHeartRate(value: Int) {
        if (_state.value.busy) return
        _state.update { it.copy(heartRate = value, error = null) }
    }

    fun setSystolicText(text: String) = setSystolic(parseInput(text))
    fun setDiastolicText(text: String) = setDiastolic(parseInput(text))
    fun setHeartRateText(text: String) = setHeartRate(parseInput(text))

    fun stepSystolic(delta: Int) {
        val current = _state.value.systolic
        val base = if (current == BpSimulatorLogic.INVALID_INPUT) BpSimulatorLogic.SYSTOLIC_MIN else current
        setSystolic(BpSimulatorLogic.clamp("systolic", base + delta))
    }

    fun stepDiastolic(delta: Int) {
        val current = _state.value.diastolic
        val base = if (current == BpSimulatorLogic.INVALID_INPUT) BpSimulatorLogic.DIASTOLIC_MIN else current
        setDiastolic(BpSimulatorLogic.clamp("diastolic", base + delta))
    }

    fun stepHeartRate(delta: Int) {
        val current = _state.value.heartRate
        val base = if (current == BpSimulatorLogic.INVALID_INPUT) BpSimulatorLogic.HEART_RATE_MIN else current
        setHeartRate(BpSimulatorLogic.clamp("heartRate", base + delta))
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
            _state.update { it.copy(error = "请先选择一台演示血压计") }
            return
        }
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
                        systolic = snapshot.systolic,
                        diastolic = snapshot.diastolic,
                        heartRate = snapshot.heartRate,
                        protocol = snapshot.protocol,
                        model = device.model,
                    )
                )
                val level = BpSimulatorLogic.classify(snapshot.systolic, snapshot.diastolic)
                val readback = repository.verifyReadback(snapshot.elderId, snapshot.systolic, snapshot.diastolic)
                _state.update {
                    it.copy(
                        busy = false,
                        phase = MeasurementPhase.COMPLETE,
                        progress = 1f,
                        result = result,
                        readback = readback,
                        voiceAnswer = readback.voiceAnswer ?: it.voiceAnswer,
                        voiceDisclaimer = readback.voiceAnswer?.let {
                            "AI 生成说明：基于规则与关键词解析，演示数据全虚构，非医疗诊断依据"
                        } ?: it.voiceDisclaimer,
                        statusMessage = "模拟测量已上报，${level.label}",
                    )
                }
                if (snapshot.voiceEnabled) {
                    speak(BpSimulatorLogic.speechText(snapshot.systolic, snapshot.diastolic, snapshot.heartRate, level))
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
                    )
                }
            }
        }
    }

    fun queryVoice() {
        val snapshot = _state.value
        if (snapshot.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            try {
                val data = repository.queryVoice(snapshot.elderId)
                val disclaimer = data.disclaimer?.takeIf { it.isNotBlank() }
                    ?: "AI 生成说明：基于规则与关键词解析，演示数据全虚构，非医疗诊断依据"
                _state.update {
                    it.copy(
                        busy = false,
                        voiceAnswer = data.answer ?: "暂时没有查到最近的血压记录",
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
