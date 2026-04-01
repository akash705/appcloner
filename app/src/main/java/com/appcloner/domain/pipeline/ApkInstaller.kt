package com.appcloner.domain.pipeline

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import com.appcloner.data.model.InstallResult
import com.appcloner.receiver.InstallReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import java.io.File
import java.io.FileInputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ApkInstaller @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "ApkInstaller"

        /** Static channel so InstallReceiver (non-DI) can report results back */
        val pendingResults = MutableSharedFlow<InstallResult>(extraBufferCapacity = 5)
    }

    /**
     * Installs one or more APKs (base + splits) in a single PackageInstaller session.
     */
    fun installApks(signedApks: List<File>) {
        val installer = context.packageManager.packageInstaller

        val totalSize = signedApks.sumOf { it.length() }

        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL
        ).apply {
            setSize(totalSize)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }

        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)

        try {
            // Add each APK to the session
            for ((index, apk) in signedApks.withIndex()) {
                val name = if (index == 0) "base.apk" else "split_$index.apk"
                Log.d(TAG, "Adding $name (${apk.length()} bytes) to session $sessionId")

                session.openWrite(name, 0, apk.length()).use { outputStream ->
                    FileInputStream(apk).use { inputStream ->
                        val buffer = ByteArray(65536)
                        var bytesRead: Int
                        while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                            outputStream.write(buffer, 0, bytesRead)
                        }
                        session.fsync(outputStream)
                    }
                }
            }

            val intent = Intent(context, InstallReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                sessionId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )

            Log.d(TAG, "Committing session $sessionId with ${signedApks.size} APK(s), total $totalSize bytes")
            session.commit(pendingIntent.intentSender)
        } catch (e: Exception) {
            Log.e(TAG, "Install session failed", e)
            session.abandon()
            pendingResults.tryEmit(
                InstallResult.Failure(-1, "Install session failed: ${e.message}")
            )
        }
    }
}
