package com.eldercare.robot.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eldercare.robot.data.ApiService
import com.eldercare.robot.data.TenantItemDto
import com.eldercare.robot.data.TenantTypeDto
import com.eldercare.robot.data.UserFacingError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TenantSelectionViewModel @Inject constructor(
    private val api: ApiService,
) : ViewModel() {
    data class UiState(
        val loading: Boolean = false,
        val types: List<TenantTypeDto> = emptyList(),
        val tenants: List<TenantItemDto> = emptyList(),
        val errorMessage: String? = null,
    )

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    init { reload() }

    fun reload() {
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, errorMessage = null) }
            try {
                val types = api.tenantTypes().also { UserFacingError.requireSuccess(it.code) }.data?.items.orEmpty()
                val tenants = api.tenants().also { UserFacingError.requireSuccess(it.code) }.data?.items.orEmpty()
                _ui.update { UiState(loading = false, types = types, tenants = tenants) }
            } catch (error: Exception) {
                _ui.update {
                    UiState(
                        loading = false,
                        types = it.types,
                        tenants = it.tenants,
                        errorMessage = UserFacingError.message(error),
                    )
                }
            }
        }
    }
}
