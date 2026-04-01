package com.appcloner.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object NotificationChannels {
    const val UPDATE_AVAILABLE = "update_available"
    const val CLONE_PROGRESS = "clone_progress"

    fun createAll(context: Context) {
        val notificationManager = context.getSystemService(NotificationManager::class.java)

        val updateChannel = NotificationChannel(
            UPDATE_AVAILABLE,
            "Clone Updates",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifies when cloned apps have updates available"
        }

        val progressChannel = NotificationChannel(
            CLONE_PROGRESS,
            "Cloning Progress",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows progress during app cloning"
        }

        notificationManager.createNotificationChannels(
            listOf(updateChannel, progressChannel)
        )
    }
}
