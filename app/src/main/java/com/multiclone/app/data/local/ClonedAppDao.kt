package com.multiclone.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ClonedAppDao {
    @Query("SELECT * FROM virtual_spaces ORDER BY id")
    fun observeGroups(): Flow<List<SpaceGroup>>

    @Insert
    suspend fun addGroup(group: SpaceGroup): Long

    @Update
    suspend fun updateGroup(group: SpaceGroup)

    @Query("UPDATE cloned_apps SET groupId = :groupId WHERE id = :id AND (:groupId IS NULL OR EXISTS (SELECT 1 FROM virtual_spaces WHERE id = :groupId))")
    suspend fun assignGroup(id: Long, groupId: Long?)

    @Query("UPDATE cloned_apps SET groupId = NULL WHERE groupId = :groupId")
    suspend fun detachGroup(groupId: Long)

    @Query("DELETE FROM virtual_spaces WHERE id = :groupId")
    suspend fun deleteGroup(groupId: Long)

    @Transaction
    suspend fun removeGroup(groupId: Long) {
        detachGroup(groupId)
        deleteGroup(groupId)
    }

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
