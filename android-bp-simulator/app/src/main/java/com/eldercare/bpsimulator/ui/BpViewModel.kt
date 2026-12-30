package com.eldercare.bpsimulator.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.bpsimulator.data.BpRepository
import com.eldercare.bpsimulator.data.IotReadingRequest
import com.eldercare.bpsimulator.data.IotReadingResult
import com.eldercare.bpsimulator.logic.BpSimulatorLogic
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.MeasurementPhase
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.Preset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BpUiState(
    val elderId: Long = BpSimulatorLogic.elders.first().id,
    val deviceId: String = BpSimulatorLogic.devices.first().id,
    val protocol: String = "HTTP",
    val systolic: Int = BpSimulatorLogic.presets.first().systolic,
    val diastolic: Int = BpSimulatorLogic.presets.first().diastolic,
    val heartRate: Int = BpSimulatorLogic.presets.first().heartRate,
    val phase: MeasurementPhase = MeasurementPhase.IDLE,
    val progress: Float = 0f,
    val busy: Boolean = false,
    val result: IotReadingResult? = null,
    val voiceAnswer: String? = null,
    val voiceDisclaimer: String? = null,
    val error: String? = null,
    val statusMessage: String? = null,
    val voiceEnabled: Boolean = true,
)

class BpViewModel(
    private val repository: BpRepository,
    private val speak: (String) -> Unit,
) : ViewModel() {

    private val _state = MutableStateFlow(BpUiState())
    val state: StateFlow<BpUiState> = _state.asStateFlow()

    private var measureJob: Job? = null

    fun selectElder(elderId: Long) {
        if (_state.value.busy) return
        _state.update {
            it.copy(
                elderId = elderId,
                deviceId = BpSimulatorLogic.deviceForElder(elderId).id,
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

    fun setSystolic(value: Int) {
        _state.update { it.copy(systolic = value.coerceIn(60, 250), error = null) }
    }

    fun setDiastolic(value: Int) {
        _state.update { it.copy(diastolic = value.coerceIn(40, 180), error = null) }
    }

    fun setHeartRate(value: Int) {
        _state.update { it.copy(heartRate = value.coerceIn(30, 220), error = null) }
    }

    fun setVoiceEnabled(enabled: Boolean) {
        _state.update { it.copy(voiceEnabled = enabled) }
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
        val validationError = BpSimulatorLogic.validateReading(
            current.systolic, current.diastolic, current.heartRate
        )
        if (validationError != null) {
            _state.update { it.copy(error = validationError) }
            return
        }
        val device = BpSimulatorLogic.devices.firstOrNull { it.id == current.deviceId }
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
                val steps = 50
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
                _state.update {
                    it.copy(
                        busy = false,
                        phase = MeasurementPhase.COMPLETE,
                        progress = 1f,
                        result = result,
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
        super.onCleared()
    }
}
