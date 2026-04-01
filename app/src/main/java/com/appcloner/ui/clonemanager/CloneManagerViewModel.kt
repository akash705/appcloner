package com.appcloner.ui.clonemanager

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appcloner.data.db.entity.CloneRecord
import com.appcloner.data.repository.CloneRepository
import com.appcloner.util.StorageInfo
import com.appcloner.util.StorageUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class CloneUiItem(
    val record: CloneRecord,
    val icon: Drawable?,
    val storageInfo: StorageInfo
)

@HiltViewModel
class CloneManagerViewModel @Inject constructor(
    private val cloneRepository: CloneRepository,
    private val storageUtils: StorageUtils,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val clones: StateFlow<List<CloneUiItem>> = cloneRepository.getAllClones()
        .map { records ->
            records.map { record ->
                CloneUiItem(
                    record = record,
                    icon = loadIcon(record.originalPackage),
                    storageInfo = withContext(Dispatchers.IO) {
                        storageUtils.getStorageInfo(record.clonePackage)
                    }
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val selectedClones = MutableStateFlow<Set<String>>(emptySet())
    val isRefreshing = MutableStateFlow(false)

    private fun loadIcon(packageName: String): Drawable? {
        return try {
            context.packageManager.getApplicationIcon(packageName)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    fun toggleSelection(clonePackage: String) {
        val current = selectedClones.value.toMutableSet()
        if (clonePackage in current) current.remove(clonePackage) else current.add(clonePackage)
        selectedClones.value = current
    }

    fun clearSelection() {
        selectedClones.value = emptySet()
    }

    /**
     * Returns an uninstall intent. Must be launched from an Activity context.
     * DB record is removed after launching — the health check will handle
     * cases where the user cancels the uninstall.
     */
    fun getUninstallIntent(clonePackage: String): Intent {
        return Intent(Intent.ACTION_DELETE).apply {
            data = Uri.parse("package:$clonePackage")
        }
    }

    fun removeAfterUninstall(clonePackage: String) {
        viewModelScope.launch {
            cloneRepository.delete(clonePackage)
        }
    }

    /**
     * Removes the clone record from the list without uninstalling the app.
     */
    fun removeFromList(clonePackage: String) {
        viewModelScope.launch {
            cloneRepository.delete(clonePackage)
        }
    }

    fun deleteSelectedClones() {
        // For batch, just remove from list. User can uninstall individually.
        viewModelScope.launch {
            selectedClones.value.forEach { clonePackage ->
                cloneRepository.delete(clonePackage)
            }
            clearSelection()
        }
    }

    fun updateTag(clonePackage: String, tag: String?, tagColor: Int?) {
        viewModelScope.launch {
            cloneRepository.updateTag(clonePackage, tag, tagColor)
        }
    }

    /**
     * Checks all clone records and removes any whose packages are no longer installed.
     */
    fun cleanupUninstalledClones() {
        viewModelScope.launch(Dispatchers.IO) {
            isRefreshing.value = true
            try {
                // Get fresh data from DB via Flow.first()
                val records = cloneRepository.getAllClones().first()
                for (record in records) {
                    val stillInstalled = try {
                        context.packageManager.getPackageInfo(record.clonePackage, 0)
                        true
                    } catch (_: PackageManager.NameNotFoundException) {
                        false
                    }
                    if (!stillInstalled) {
                        cloneRepository.delete(record.clonePackage)
                    }
                }
            } finally {
                isRefreshing.value = false
            }
        }
    }
}
