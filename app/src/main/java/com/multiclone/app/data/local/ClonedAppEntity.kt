package com.multiclone.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cloned_apps",
    indices = [Index(value = ["targetPackageName"], unique = true)]
)
data class ClonedAppEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val sourcePackageName: String,
    val sourceAppName: String,
    val targetPackageName: String,
    val targetAppName: String,
    val cloneIndex: Int,
    val versionName: String,
    val isSplitApk: Boolean,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val groupId: Long? = null
)
