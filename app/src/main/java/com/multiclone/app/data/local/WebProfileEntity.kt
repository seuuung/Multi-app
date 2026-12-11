package com.multiclone.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "web_profiles",
    indices = [Index(value = ["profileKey"], unique = true)]
)
data class WebProfileEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val profileKey: String,
    val displayName: String,
    val url: String,
    val presetId: String? = null,
    val useDesktopMode: Boolean = false,
    val accentColorHex: Long = 0xFF1A56DB,
    val isHidden: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)
