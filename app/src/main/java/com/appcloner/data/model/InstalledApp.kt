package com.appcloner.data.model

import android.graphics.drawable.Drawable

data class InstalledApp(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val versionName: String,
    val versionCode: Long,
    val lastUpdateTime: Long,
    val apkPath: String
)
