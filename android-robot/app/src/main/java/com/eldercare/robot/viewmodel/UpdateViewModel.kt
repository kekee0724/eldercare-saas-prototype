package com.eldercare.robot.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.robot.data.AppUpdateManager
import com.eldercare.robot.data.AppVersionData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val manager: AppUpdateManager,
) : ViewModel() {
    data class UiState(
        val update: AppVersionData? = null,
        val history: List<AppVersionData> = emptyList(),
        val message: String? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    fun startupCheck() {
        // 先读取版本公告再决定是否提示：强制更新（低于最低支持版）不受 24h「稍后再说」抑制
        check(manual = false)
    }

    fun check(manual: Boolean) {
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { manager.fetchLatest() }
            if (info == null) {
                if (manual) _ui.value = UiState(message = "暂时连不上服务，请检查网络后稍后再试。")
                return@launch
            }
            if (info.updateEligible && info.hasUpdate && (info.forceUpdate || manager.shouldPromptOnStartup())) {
                _ui.value = UiState(update = info)
            } else if (manual) {
                _ui.value = UiState(message = "当前已是最新版本（${manager.currentVersion()}），无需更新。")
            }
        }
    }

    fun openHistory() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { manager.fetchHistory() }
            _ui.value = if (list.isEmpty()) UiState(message = "暂时连不上服务，请检查网络后稍后再试。")
            else UiState(history = list)
        }
    }

    fun dismissLater() {
        manager.dismissLater()
        _ui.value = UiState()
    }

    fun dismissAll() {
        _ui.value = UiState()
    }
}
