package com.appcloner.data.repository

import android.content.Context
import android.content.pm.PackageManager
import com.appcloner.data.db.dao.CloneRecordDao
import com.appcloner.data.db.entity.CloneRecord
import com.appcloner.data.model.CloneStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CloneRepository @Inject constructor(
    private val cloneRecordDao: CloneRecordDao,
    @ApplicationContext private val context: Context
) {
    fun getAllClones(): Flow<List<CloneRecord>> = cloneRecordDao.getAllClones()

    fun getCloneCountsByPackage(): Flow<Map<String, Int>> =
        cloneRecordDao.getCloneCountsByPackage().map { results ->
            results.associate { it.originalPackage to it.count }
        }

    fun getClonesByOriginalPackage(packageName: String): Flow<List<CloneRecord>> =
        cloneRecordDao.getClonesByOriginalPackage(packageName)

    suspend fun getClonePackageNames(packageName: String): Set<String> =
        cloneRecordDao.getClonePackageNames(packageName).toSet()

    suspend fun insert(record: CloneRecord) = cloneRecordDao.insert(record)

    suspend fun delete(clonePackage: String) = cloneRecordDao.deleteByClonePackage(clonePackage)

    suspend fun updateTag(clonePackage: String, tag: String?, tagColor: Int?) =
        cloneRecordDao.updateTag(clonePackage, tag, tagColor)

    suspend fun setUpdateAvailable(clonePackage: String, available: Boolean) =
        cloneRecordDao.setUpdateAvailable(clonePackage, available)

    suspend fun getOutdatedClones(): List<CloneRecord> = cloneRecordDao.getOutdatedClones()

    /**
     * Check health of all clones by verifying they're still installed.
     */
    suspend fun refreshHealthStatuses() {
        val pm = context.packageManager
        cloneRecordDao.getAllClones().collect { clones ->
            for (clone in clones) {
                val newStatus = try {
                    val info = pm.getPackageInfo(clone.clonePackage, 0)
                    // Check if the original has a newer version
                    try {
                        val originalInfo = pm.getPackageInfo(clone.originalPackage, 0)
                        if (originalInfo.longVersionCode > clone.originalVersionCodeAtClone) {
                            CloneStatus.DEGRADED
                        } else {
                            CloneStatus.HEALTHY
                        }
                    } catch (_: PackageManager.NameNotFoundException) {
                        // Original was uninstalled but clone is still there
                        CloneStatus.HEALTHY
                    }
                } catch (_: PackageManager.NameNotFoundException) {
                    CloneStatus.MISSING
                }

                if (clone.cloneStatus != newStatus) {
                    cloneRecordDao.updateStatus(clone.clonePackage, newStatus)
                }
            }
        }
    }
}
