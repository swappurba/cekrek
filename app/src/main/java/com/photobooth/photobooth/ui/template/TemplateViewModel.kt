package com.photobooth.photobooth.ui.template

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.photobooth.photobooth.data.repository.TemplateRepository
import com.photobooth.photobooth.domain.model.CaptureMode
import com.photobooth.photobooth.domain.model.Template
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TemplateUiState(
    val isLoading: Boolean = true,
    val templates: List<Template> = emptyList(),
    val selectedTemplateId: String? = null
) {
    val selectedTemplate: Template?
        get() = templates.firstOrNull { it.id == selectedTemplateId }
}

class TemplateViewModel(
    private val mode: CaptureMode,
    private val templateRepository: TemplateRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TemplateUiState())
    val uiState: StateFlow<TemplateUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val templates = templateRepository.getTemplatesForMode(mode)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    templates = templates,
                    selectedTemplateId = templates.firstOrNull()?.id
                )
            }
        }
    }

    fun selectTemplate(templateId: String) {
        _uiState.update { it.copy(selectedTemplateId = templateId) }
    }

    class Factory(
        private val mode: CaptureMode,
        private val templateRepository: TemplateRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TemplateViewModel(
                mode = mode,
                templateRepository = templateRepository
            ) as T
        }
    }
}
