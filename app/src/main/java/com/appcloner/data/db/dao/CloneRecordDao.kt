package com.appcloner.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.appcloner.data.db.entity.CloneRecord
import com.appcloner.data.model.CloneStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface CloneRecordDao {

    @Query("SELECT * FROM clone_records ORDER BY createdAt DESC")
    fun getAllClones(): Flow<List<CloneRecord>>

    @Query("SELECT * FROM clone_records WHERE originalPackage = :packageName")
    fun getClonesByOriginalPackage(packageName: String): Flow<List<CloneRecord>>

    @Query("SELECT * FROM clone_records WHERE clonePackage = :clonePackage")
    suspend fun getByClonePackage(clonePackage: String): CloneRecord?

    @Query("SELECT clonePackage FROM clone_records WHERE originalPackage = :packageName")
    suspend fun getClonePackageNames(packageName: String): List<String>

    @Query("SELECT * FROM clone_records WHERE updateAvailable = 1")
    suspend fun getOutdatedClones(): List<CloneRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: CloneRecord)

    @Update
    suspend fun update(record: CloneRecord)

    @Delete
    suspend fun delete(record: CloneRecord)

    @Query("DELETE FROM clone_records WHERE clonePackage = :clonePackage")
    suspend fun deleteByClonePackage(clonePackage: String)

    @Query("UPDATE clone_records SET tag = :tag, tagColor = :tagColor WHERE clonePackage = :clonePackage")
    suspend fun updateTag(clonePackage: String, tag: String?, tagColor: Int?)

    @Query("UPDATE clone_records SET updateAvailable = :available WHERE clonePackage = :clonePackage")
    suspend fun setUpdateAvailable(clonePackage: String, available: Boolean)

    @Query("UPDATE clone_records SET cloneStatus = :status WHERE clonePackage = :clonePackage")
    suspend fun updateStatus(clonePackage: String, status: CloneStatus)

    @Query("SELECT originalPackage, COUNT(*) as count FROM clone_records GROUP BY originalPackage")
    fun getCloneCountsByPackage(): Flow<List<CloneCountResult>>
}

data class CloneCountResult(
    val originalPackage: String,
    val count: Int
)
