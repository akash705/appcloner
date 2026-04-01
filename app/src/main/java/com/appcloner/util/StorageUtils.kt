package com.appcloner.util

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class StorageInfo(
    val apkBytes: Long = 0,
    val dataBytes: Long = 0,
    val cacheBytes: Long = 0
) {
    val totalBytes: Long get() = apkBytes + dataBytes + cacheBytes
}

@Singleton
class StorageUtils @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun getStorageInfo(packageName: String): StorageInfo {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val storageStatsManager = context.getSystemService(StorageStatsManager::class.java)
                val storageManager = context.getSystemService(StorageManager::class.java)
                val uuid = storageManager.getUuidForPath(context.filesDir)
                val stats = storageStatsManager.queryStatsForPackage(
                    uuid,
                    packageName,
                    Process.myUserHandle()
                )
                StorageInfo(
                    apkBytes = stats.appBytes,
                    dataBytes = stats.dataBytes,
                    cacheBytes = stats.cacheBytes
                )
            } else {
                StorageInfo()
            }
        } catch (_: Exception) {
            // May fail if package not found or permission denied
            StorageInfo()
        }
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes >= 1_073_741_824 -> "%.1f GB".format(bytes / 1_073_741_824.0)
            bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
            bytes >= 1_024 -> "%.1f KB".format(bytes / 1_024.0)
            else -> "$bytes B"
        }
    }
}
