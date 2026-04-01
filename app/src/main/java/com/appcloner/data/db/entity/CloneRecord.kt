package com.appcloner.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.appcloner.data.model.CloneStatus

@Entity(tableName = "clone_records")
data class CloneRecord(
    @PrimaryKey
    val clonePackage: String,
    val originalPackage: String,
    val displayName: String,
    val tag: String? = null,
    val tagColor: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val lastClonedAt: Long = System.currentTimeMillis(),
    val originalVersionAtClone: String,
    val originalVersionCodeAtClone: Long,
    val apkSizeBytes: Long = 0,
    val cloneStatus: CloneStatus = CloneStatus.HEALTHY,
    val updateAvailable: Boolean = false,
    val iconTint: Int? = null
)
