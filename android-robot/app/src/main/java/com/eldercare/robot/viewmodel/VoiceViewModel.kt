package com.eldercare.robot.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.robot.data.SessionManager
import com.eldercare.robot.data.VoiceRepository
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
    data class UiState(
        val listening: Boolean = false,
        val busy: Boolean = false,
        val answer: String = "",
        val offline: Boolean = false,
        val hint: String = "点下方按钮说话，或在输入框里打字查询",
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    fun setListening(listening: Boolean) {
        _ui.update {
            it.copy(
                listening = listening,
                hint = if (listening) "正在聆听，请慢慢说…" else "点下方按钮说话，或在输入框里打字查询",
            )
        }
    }

    fun setHint(hint: String) {
        _ui.update { it.copy(listening = false, hint = hint) }
    }

    fun ask(text: String, onAnswer: (String) -> Unit) {
        if (text.isBlank()) {
            _ui.update { it.copy(hint = "请先输入要说的话，再点查询") }
            return
        }
        viewModelScope.launch {
            _ui.update { it.copy(busy = true, hint = "正在为您查询…", listening = false) }
            val session = sessionManager.session.first()
            val result = repository.ask(text, session?.elderUserId, session?.tenantId)
            _ui.update {
                it.copy(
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
