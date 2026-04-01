package com.appcloner.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import com.appcloner.data.model.InstallResult
import com.appcloner.domain.pipeline.ApkInstaller

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

        Log.d("InstallReceiver", "Install status: $status, message: $message")

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                Log.d("InstallReceiver", "User confirmation required")
                val confirmIntent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(confirmIntent)
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Log.d("InstallReceiver", "Installation successful!")
                ApkInstaller.pendingResults.tryEmit(InstallResult.Success)
            }
            else -> {
                val userMessage = mapStatusToMessage(status, message)
                Log.e("InstallReceiver", "Install failed (status=$status): $userMessage")
                ApkInstaller.pendingResults.tryEmit(
                    InstallResult.Failure(status, userMessage)
                )
            }
        }
    }

    private fun mapStatusToMessage(status: Int, systemMessage: String?): String {
        return when (status) {
            PackageInstaller.STATUS_FAILURE ->
                "Installation failed: ${systemMessage ?: "Unknown error"}"
            PackageInstaller.STATUS_FAILURE_ABORTED ->
                "Installation was cancelled."
            PackageInstaller.STATUS_FAILURE_BLOCKED ->
                "Installation blocked. Enable 'Install unknown apps' for AppCloner in Settings."
            PackageInstaller.STATUS_FAILURE_CONFLICT ->
                "A clone with this package name already exists."
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                "This app is incompatible with your device. ${systemMessage ?: ""}"
            PackageInstaller.STATUS_FAILURE_INVALID ->
                "The cloned APK is invalid. This app may not support cloning. ${systemMessage ?: ""}"
            PackageInstaller.STATUS_FAILURE_STORAGE ->
                "Not enough storage space. Free up some space and try again."
            else ->
                systemMessage ?: "Installation failed with error code $status."
        }
    }
}
