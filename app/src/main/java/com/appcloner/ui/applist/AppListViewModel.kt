package com.appcloner.ui.applist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appcloner.data.model.InstalledApp
import com.appcloner.data.repository.AppRepository
import com.appcloner.data.repository.CloneRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AppListUiState(
    val apps: List<InstalledApp> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val cloneCounts: Map<String, Int> = emptyMap()
)

@OptIn(FlowPreview::class)
@HiltViewModel
class AppListViewModel @Inject constructor(
    private val appRepository: AppRepository,
    private val cloneRepository: CloneRepository
) : ViewModel() {

    private val _allApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    private val _isLoading = MutableStateFlow(true)
    private val _error = MutableStateFlow<String?>(null)
    private val _cloneCounts = cloneRepository.getCloneCountsByPackage()

    val searchQuery = MutableStateFlow("")

    val uiState: StateFlow<AppListUiState> = combine(
        _allApps,
        searchQuery.debounce(300),
        _isLoading,
        _error,
        _cloneCounts
    ) { args ->
        val apps = args[0] as List<InstalledApp>
        val query = args[1] as String
        val loading = args[2] as Boolean
        val error = args[3] as String?
        val counts = args[4] as Map<String, Int>

        val filtered = if (query.isBlank()) {
            apps
        } else {
            apps.filter { app ->
                app.label.contains(query, ignoreCase = true) ||
                    app.packageName.contains(query, ignoreCase = true)
            }
        }
        AppListUiState(
            apps = filtered,
            isLoading = loading,
            error = error,
            cloneCounts = counts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppListUiState()
    )

    init {
        loadApps()
    }

    private fun loadApps() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                _allApps.value = appRepository.getInstalledApps()
                _error.value = null
            } catch (e: Exception) {
                _error.value = "Failed to load apps: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun refresh() {
        loadApps()
    }

    /**
     * Returns the list of existing clone package names for a given app.
     * Empty list means no clones exist yet.
     */
    suspend fun getExistingClones(packageName: String): List<String> {
        return cloneRepository.getClonePackageNames(packageName).toList()
    }
}
