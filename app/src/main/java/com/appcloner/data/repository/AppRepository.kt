package com.appcloner.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.appcloner.data.model.InstalledApp
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun getInstalledApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(0)
        }

        packages
            .filter { pkg ->
                // Filter out system apps and our own app
                (pkg.applicationInfo?.flags?.and(ApplicationInfo.FLAG_SYSTEM) == 0) &&
                    pkg.packageName != context.packageName
            }
            .map { pkg ->
                val appInfo = pkg.applicationInfo
                InstalledApp(
                    packageName = pkg.packageName,
                    label = appInfo?.loadLabel(pm)?.toString() ?: pkg.packageName,
                    icon = appInfo?.loadIcon(pm),
                    versionName = pkg.versionName ?: "Unknown",
                    versionCode = pkg.longVersionCode,
                    lastUpdateTime = pkg.lastUpdateTime,
                    apkPath = appInfo?.sourceDir ?: ""
                )
            }
            .sortedBy { it.label.lowercase() }
    }
}
