package com.appcloner.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.appcloner.data.db.AppClonerDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PackageUpdateReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "PackageUpdateReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val packageName = intent.data?.schemeSpecificPart ?: return

        when (intent.action) {
            Intent.ACTION_PACKAGE_FULLY_REMOVED -> {
                Log.d(TAG, "Package removed: $packageName")
                // Remove the clone record from DB when the app is actually uninstalled
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val db = androidx.room.Room.databaseBuilder(
                            context.applicationContext,
                            AppClonerDatabase::class.java,
                            "appcloner.db"
                        ).fallbackToDestructiveMigration().build()

                        db.cloneRecordDao().deleteByClonePackage(packageName)
                        Log.d(TAG, "Removed clone record for $packageName")
                        db.close()
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to remove clone record", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            Intent.ACTION_PACKAGE_REPLACED -> {
                Log.d(TAG, "Package updated: $packageName")
                // TODO: trigger update notification for clones of this package
            }
        }
    }
}
