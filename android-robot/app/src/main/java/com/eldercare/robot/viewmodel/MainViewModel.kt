package com.eldercare.robot.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.robot.data.ApiService
import com.eldercare.robot.data.SessionManager
import com.eldercare.robot.data.UserSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val sessionManager: SessionManager,
    private val api: ApiService,
) : ViewModel() {
    private val _session = MutableStateFlow<UserSession?>(null)
    val session: StateFlow<UserSession?> = _session.asStateFlow()

    init {
        viewModelScope.launch {
            sessionManager.session.collect { current ->
                _session.value = current
                // 启动时过期自动恢复：触发一次轻量鉴权请求，由拦截器完成刷新/重登
                if (current != null) {
                    launch { runCatching { api.me() } }
                }
            }
        }
    }

    /** 退出登录：清 DataStore 令牌/会话与 Room 缓存，回到手机号登录页。 */
    fun clearSession(onDone: () -> Unit) {
        viewModelScope.launch {
            sessionManager.clear()
            _session.value = null
            onDone()
        }
    }
}
