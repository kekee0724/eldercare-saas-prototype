package com.eldercare.robot.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
) : ViewModel() {
    private val _session = MutableStateFlow<UserSession?>(null)
    val session: StateFlow<UserSession?> = _session.asStateFlow()

    init {
        viewModelScope.launch { sessionManager.session.collect { _session.value = it } }
    }

    /** 切换租户或退出登录：清 DataStore 令牌/会话与 Room 缓存，要求重新选机构登录。 */
    fun clearSession(onDone: () -> Unit) {
        viewModelScope.launch {
            sessionManager.clear()
            _session.value = null
            onDone()
        }
    }
}
