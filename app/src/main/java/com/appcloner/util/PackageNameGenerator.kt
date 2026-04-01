package com.appcloner.util

import android.content.Context
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PackageNameGenerator @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun generateClonePackageName(originalPackage: String, existingClonePackages: Set<String>): String {
        val pm = context.packageManager
        var counter = 1

        while (true) {
            val candidate = "$originalPackage.clone$counter"

            // Check it's not already used by a clone in our DB
            if (candidate in existingClonePackages) {
                counter++
                continue
            }

            // Check it's not installed on the device by another app
            try {
                pm.getPackageInfo(candidate, 0)
                // Package exists, try next
                counter++
                continue
            } catch (_: PackageManager.NameNotFoundException) {
                // Name is free
                return candidate
            }
        }
    }
}
