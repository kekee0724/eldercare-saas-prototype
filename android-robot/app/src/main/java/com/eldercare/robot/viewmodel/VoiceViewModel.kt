package com.eldercare.robot.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.robot.data.SessionManager
import com.eldercare.robot.data.VoiceAsrData
import com.eldercare.robot.data.VoiceRepository
import java.io.File
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class VoiceViewModel @Inject constructor(
    private val repository: VoiceRepository,
    private val sessionManager: SessionManager,
) : ViewModel() {
    enum class VoicePhase { IDLE, RECORDING, PROCESSING, PERMISSION_DENIED, ASR_UNAVAILABLE }

    data class UiState(
        val phase: VoicePhase = VoicePhase.IDLE,
        val listening: Boolean = false,
        val busy: Boolean = false,
        val answer: String = "",
        val offline: Boolean = false,
        val hint: String = "点下方按钮说话，或在输入框里打字查询",
        val elapsedSeconds: Int = 0,
        val amplitude: Float = 0f,
        val engine: String? = null,
        val permissionHint: String? = null,
        val asrFallback: String? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    fun setListening(listening: Boolean) {
        _ui.update {
            it.copy(
                listening = listening,
                phase = if (listening) VoicePhase.RECORDING else VoicePhase.IDLE,
                hint = if (listening) "正在聆听，请慢慢说…" else "点下方按钮说话，或在输入框里打字查询",
            )
        }
    }

    fun setHint(hint: String) {
        _ui.update { it.copy(listening = false, busy = false, phase = VoicePhase.IDLE, hint = hint) }
    }

    fun startVoiceCapture(engine: String) {
        _ui.update {
            it.copy(
                phase = VoicePhase.RECORDING,
                listening = true,
                busy = false,
                elapsedSeconds = 0,
                amplitude = 0f,
                engine = engine,
                permissionHint = null,
                asrFallback = null,
                hint = if (engine == "system") "系统语音识别中，请慢慢说，随时可取消"
                else "正在录音，最长 30 秒；点「完成」上传转写或「取消」重来",
            )
        }
    }

    fun updateRecording(elapsedSeconds: Int, amplitude: Float) {
        _ui.update { it.copy(elapsedSeconds = elapsedSeconds, amplitude = amplitude) }
    }

    fun setProcessing(message: String = "正在处理录音…") {
        _ui.update { it.copy(phase = VoicePhase.PROCESSING, listening = false, busy = true, hint = message) }
    }

    fun setPermissionDenied(permanently: Boolean) {
        val hint = if (permanently) {
            "麦克风权限已被拒绝，录音无法启动。请点「去系统设置」开启麦克风权限，或直接用文字查询"
        } else {
            "未开启麦克风权限，录音无法启动。可重新允许权限，或直接用文字查询"
        }
        _ui.update {
            it.copy(
                phase = VoicePhase.PERMISSION_DENIED,
                listening = false,
                busy = false,
                elapsedSeconds = 0,
                amplitude = 0f,
                permissionHint = hint,
                hint = hint,
            )
        }
    }

    fun setAsrUnavailable(message: String) {
        _ui.update {
            it.copy(
                phase = VoicePhase.ASR_UNAVAILABLE,
                listening = false,
                busy = false,
                elapsedSeconds = 0,
                amplitude = 0f,
                asrFallback = message,
                hint = message,
            )
        }
    }

    fun cancelRecording() {
        _ui.update {
            it.copy(
                phase = VoicePhase.IDLE,
                listening = false,
                busy = false,
                elapsedSeconds = 0,
                amplitude = 0f,
                engine = null,
                hint = "已取消录音，可重新点按或打字查询",
            )
        }
    }

    suspend fun uploadAudio(file: File): VoiceAsrData {
        val session = sessionManager.session.first()
        return repository.uploadAudio(file, session?.elderUserId, session?.tenantId)
    }

    fun ask(text: String, onAnswer: (String) -> Unit) {
        if (text.isBlank()) {
            _ui.update { it.copy(hint = "请先输入要说的话，再点查询") }
            return
        }
        viewModelScope.launch {
            _ui.update {
                it.copy(
                    phase = VoicePhase.PROCESSING,
                    busy = true,
                    hint = "正在为您查询…",
                    listening = false,
                    elapsedSeconds = 0,
                    amplitude = 0f,
                )
            }
            val session = sessionManager.session.first()
            val result = repository.ask(text, session?.elderUserId, session?.tenantId)
            _ui.update {
                it.copy(
                    phase = VoicePhase.IDLE,
                    busy = false,
                    answer = result.answer,
                    offline = result.offline,
                    hint = if (result.offline) "这次显示的是上次看到的记录，稍后可再查一次" else "查询已完成，并已为您读出结果",
                )
            }
            onAnswer(result.answer)
        }
    }
}
