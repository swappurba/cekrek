package com.photobooth.photobooth.ui.template

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.photobooth.photobooth.data.repository.TemplateRepository
import com.photobooth.photobooth.data.settings.SettingsRepository
import com.photobooth.photobooth.domain.model.CaptureMode
import com.photobooth.photobooth.domain.model.Template
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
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
    private val templateRepository: TemplateRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TemplateUiState())
    val uiState: StateFlow<TemplateUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                flow { emit(templateRepository.getTemplatesForMode(mode)) },
                settingsRepository.settings
            ) { allForMode, settings ->
                allForMode.filter { settings.isTemplateEnabled(it) }
            }.collect { activeTemplates ->
                _uiState.update { prev ->
                    val preservedSelection = prev.selectedTemplateId
                        ?.takeIf { id -> activeTemplates.any { it.id == id } }
                        ?: activeTemplates.firstOrNull()?.id
                    prev.copy(
                        isLoading = false,
                        templates = activeTemplates,
                        selectedTemplateId = preservedSelection
                    )
                }
            }
        }
    }

    fun selectTemplate(templateId: String) {
        _uiState.update { it.copy(selectedTemplateId = templateId) }
    }

    class Factory(
        private val mode: CaptureMode,
        private val templateRepository: TemplateRepository,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TemplateViewModel(
                mode = mode,
                templateRepository = templateRepository,
                settingsRepository = settingsRepository
            ) as T
        }
    }
}
