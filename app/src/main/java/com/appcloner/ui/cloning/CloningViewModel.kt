package com.appcloner.ui.cloning

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appcloner.data.db.entity.CloneRecord
import com.appcloner.data.model.CloningProgress
import com.appcloner.data.repository.AppRepository
import com.appcloner.data.repository.CloneRepository
import com.appcloner.domain.pipeline.CloningPipeline
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CloningUiState(
    val appLabel: String = "",
    val isCustomizing: Boolean = true,
    val customName: String = "",
    val selectedIconTint: Int? = null,
    val progress: CloningProgress = CloningProgress.Extracting,
    val isComplete: Boolean = false,
    val isFailed: Boolean = false
)

@HiltViewModel
class CloningViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val appRepository: AppRepository,
    private val cloneRepository: CloneRepository,
    private val cloningPipeline: CloningPipeline
) : ViewModel() {

    private val packageName: String = savedStateHandle["packageName"] ?: ""

    private val _uiState = MutableStateFlow(CloningUiState())
    val uiState: StateFlow<CloningUiState> = _uiState

    init {
        // Load app info but don't start cloning yet
        viewModelScope.launch {
            val apps = appRepository.getInstalledApps()
            val app = apps.find { it.packageName == packageName }
            if (app != null) {
                _uiState.value = _uiState.value.copy(
                    appLabel = app.label,
                    customName = "${app.label} Clone"
                )
            } else {
                _uiState.value = CloningUiState(
                    isCustomizing = false,
                    progress = CloningProgress.Failed("App not found: $packageName"),
                    isFailed = true
                )
            }
        }
    }

    fun onCustomNameChanged(name: String) {
        _uiState.value = _uiState.value.copy(customName = name)
    }

    fun onIconTintSelected(tint: Int?) {
        _uiState.value = _uiState.value.copy(selectedIconTint = tint)
    }

    fun startCloning() {
        _uiState.value = _uiState.value.copy(isCustomizing = false)

        viewModelScope.launch {
            val apps = appRepository.getInstalledApps()
            val app = apps.find { it.packageName == packageName } ?: return@launch

            val existingClonePackages = cloneRepository.getClonePackageNames(packageName)

            val label = _uiState.value.customName.ifBlank { "${app.label} Clone" }
            cloningPipeline.clone(app, existingClonePackages, label).collect { progress ->
                _uiState.value = _uiState.value.copy(
                    progress = progress,
                    isComplete = progress is CloningProgress.Complete,
                    isFailed = progress is CloningProgress.Failed
                )

                if (progress is CloningProgress.Complete) {
                    val clonePackage = cloningPipeline.lastClonePackageName
                    Log.d("CloningViewModel", "Saving clone record: $clonePackage")
                    if (clonePackage != null) {
                        cloneRepository.insert(
                            CloneRecord(
                                clonePackage = clonePackage,
                                originalPackage = app.packageName,
                                displayName = _uiState.value.customName.ifBlank { "${app.label} Clone" },
                                originalVersionAtClone = app.versionName,
                                originalVersionCodeAtClone = app.versionCode,
                                apkSizeBytes = java.io.File(app.apkPath).length(),
                                iconTint = _uiState.value.selectedIconTint
                            )
                        )
                    }
                }
            }
        }
    }
}
