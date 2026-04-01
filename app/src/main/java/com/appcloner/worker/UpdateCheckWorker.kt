package com.appcloner.worker

import android.content.Context
import android.content.pm.PackageManager
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.appcloner.data.db.dao.CloneRecordDao
import com.appcloner.data.model.CloneStatus
import com.appcloner.notification.UpdateNotificationHelper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class UpdateCheckWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val cloneRecordDao: CloneRecordDao,
    private val notificationHelper: UpdateNotificationHelper
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val pm = applicationContext.packageManager
        val clones = cloneRecordDao.getAllClones().first()

        for (clone in clones) {
            try {
                // Check if original app has a newer version
                val originalInfo = pm.getPackageInfo(clone.originalPackage, 0)
                val currentVersionCode = originalInfo.longVersionCode

                if (currentVersionCode > clone.originalVersionCodeAtClone) {
                    // Newer version available
                    if (!clone.updateAvailable) {
                        cloneRecordDao.setUpdateAvailable(clone.clonePackage, true)
                        notificationHelper.notifyUpdateAvailable(clone)
                    }
                }

                // Also check clone health
                try {
                    pm.getPackageInfo(clone.clonePackage, 0)
                    // Clone is still installed
                    if (clone.cloneStatus == CloneStatus.MISSING) {
                        cloneRecordDao.updateStatus(clone.clonePackage, CloneStatus.HEALTHY)
                    }
                } catch (_: PackageManager.NameNotFoundException) {
                    cloneRecordDao.updateStatus(clone.clonePackage, CloneStatus.MISSING)
                }

            } catch (_: PackageManager.NameNotFoundException) {
                // Original app was uninstalled — keep clone record as-is
            }
        }

        return Result.success()
    }
}
