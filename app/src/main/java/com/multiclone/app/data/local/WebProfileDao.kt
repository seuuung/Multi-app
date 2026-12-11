package com.multiclone.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WebProfileDao {
    @Query("SELECT * FROM web_profiles ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<WebProfileEntity>>

    @Query("SELECT * FROM web_profiles WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): WebProfileEntity?

    @Query("SELECT * FROM web_profiles WHERE profileKey = :profileKey LIMIT 1")
    suspend fun findByProfileKey(profileKey: String): WebProfileEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: WebProfileEntity): Long

    @Update
    suspend fun update(entity: WebProfileEntity)

    @Query("UPDATE web_profiles SET isHidden = :isHidden WHERE id = :id")
    suspend fun updateHidden(id: Long, isHidden: Boolean)

    @Query("DELETE FROM web_profiles WHERE id = :id")
    suspend fun deleteById(id: Long)
}
