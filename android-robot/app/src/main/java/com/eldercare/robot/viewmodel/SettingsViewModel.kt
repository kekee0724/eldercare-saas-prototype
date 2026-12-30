package com.eldercare.robot.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.robot.data.TokenStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val tokenStore: TokenStore,
) : ViewModel() {
    private val _largeText = MutableStateFlow(true)
    val largeText: StateFlow<Boolean> = _largeText.asStateFlow()

    init {
        viewModelScope.launch {
            tokenStore.largeText.collect { _largeText.value = it }
        }
    }

    fun setLargeText(enabled: Boolean) {
        _largeText.value = enabled
        viewModelScope.launch { tokenStore.setLargeText(enabled) }
    }
}
