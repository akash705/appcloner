package com.appcloner.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.appcloner.data.db.dao.CloneRecordDao
import com.appcloner.data.db.entity.CloneRecord

@Database(
    entities = [CloneRecord::class],
    version = 2,
    exportSchema = false
)
abstract class AppClonerDatabase : RoomDatabase() {
    abstract fun cloneRecordDao(): CloneRecordDao
}
