package com.multiclone.app.domain.model

data class WebProfile(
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
