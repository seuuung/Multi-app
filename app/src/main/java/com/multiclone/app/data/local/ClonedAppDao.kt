package com.multiclone.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ClonedAppDao {
    @Query("UPDATE cloned_apps SET targetAppName = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("UPDATE cloned_apps SET versionName = :versionName, isSplitApk = :split WHERE id = :id")
    suspend fun syncVersion(id: Long, versionName: String, split: Boolean)

    @Query("SELECT * FROM cloned_apps ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<ClonedAppEntity>>

    @Query("SELECT * FROM cloned_apps WHERE sourcePackageName = :sourcePackageName ORDER BY cloneIndex ASC")
    suspend fun findBySourcePackage(sourcePackageName: String): List<ClonedAppEntity>

    @Query("SELECT MAX(cloneIndex) FROM cloned_apps WHERE sourcePackageName = :sourcePackageName")
    suspend fun getMaxCloneIndex(sourcePackageName: String): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ClonedAppEntity): Long

    @Query("DELETE FROM cloned_apps WHERE targetPackageName = :targetPackageName")
    suspend fun deleteByTargetPackage(targetPackageName: String)

    @Query("DELETE FROM cloned_apps WHERE id = :id")
    suspend fun deleteById(id: Long)
}
