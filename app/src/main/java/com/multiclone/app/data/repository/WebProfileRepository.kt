package com.multiclone.app.data.repository

import com.multiclone.app.data.local.WebProfileDao
import com.multiclone.app.data.local.WebProfileEntity
import com.multiclone.app.domain.model.WebProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class WebProfileRepository(
    private val dao: WebProfileDao
) {
    fun observeWebProfiles(): Flow<List<WebProfile>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun findById(id: Long): WebProfile? = dao.findById(id)?.toDomain()

    suspend fun findByProfileKey(profileKey: String): WebProfile? =
        dao.findByProfileKey(profileKey)?.toDomain()

    suspend fun createProfile(
        displayName: String,
        url: String,
        presetId: String? = null,
        useDesktopMode: Boolean = false,
        accentColorHex: Long = 0xFF1A56DB,
        isHidden: Boolean = false
    ): WebProfile {
        val normalizedUrl = normalizeUrl(url)
        val profileKey = "mc_web_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val entity = WebProfileEntity(
            profileKey = profileKey,
            displayName = displayName.trim(),
            url = normalizedUrl,
            presetId = presetId,
            useDesktopMode = useDesktopMode,
            accentColorHex = accentColorHex,
            isHidden = isHidden,
            createdAtMillis = System.currentTimeMillis()
        )
        val id = dao.insert(entity)
        return entity.copy(id = id).toDomain()
    }

    suspend fun updateProfile(profile: WebProfile) {
        dao.update(
            WebProfileEntity(
                id = profile.id,
                profileKey = profile.profileKey,
                displayName = profile.displayName.trim(),
                url = normalizeUrl(profile.url),
                presetId = profile.presetId,
                useDesktopMode = profile.useDesktopMode,
                accentColorHex = profile.accentColorHex,
                isHidden = profile.isHidden,
                createdAtMillis = profile.createdAtMillis
            )
        )
    }

    suspend fun setProfileHidden(id: Long, isHidden: Boolean) {
        dao.updateHidden(id, isHidden)
    }

    suspend fun deleteProfile(id: Long) {
        dao.deleteById(id)
    }

    companion object {
        fun normalizeUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return "https://www.google.com/"
            return if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }
    }
}

private fun WebProfileEntity.toDomain(): WebProfile = WebProfile(
    id = id,
    profileKey = profileKey,
    displayName = displayName,
    url = url,
    presetId = presetId,
    useDesktopMode = useDesktopMode,
    accentColorHex = accentColorHex,
    isHidden = isHidden,
    createdAtMillis = createdAtMillis
)
