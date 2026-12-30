package com.eldercare.robot.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.robot.data.HealthRecordDto
import com.eldercare.robot.data.HealthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HealthViewModel @Inject constructor(
    private val repository: HealthRepository,
) : ViewModel() {
    data class UiState(
        val loading: Boolean = true,
        val latest: HealthRecordDto? = null,
        val records: List<HealthRecordDto> = emptyList(),
        val offline: Boolean = false,
        val message: String? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _ui.update { it.copy(loading = true) }
            val bundle = repository.load()
            _ui.update {
                UiState(
                    loading = false,
                    latest = bundle.latest,
                    records = bundle.records,
                    offline = bundle.offline,
                    message = bundle.message,
                )
            }
        }
    }
}
