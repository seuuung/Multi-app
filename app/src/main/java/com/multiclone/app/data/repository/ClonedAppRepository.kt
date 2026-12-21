package com.multiclone.app.data.repository

import com.multiclone.app.data.local.ClonedAppDao
import com.multiclone.app.data.local.ClonedAppEntity
import kotlinx.coroutines.flow.Flow

class ClonedAppRepository(
    private val dao: ClonedAppDao,
    private val installedAppsRepository: InstalledAppsRepository
) {
    fun observeClonedApps(): Flow<List<ClonedAppEntity>> = dao.observeAll()

    suspend fun rename(id: Long, name: String) = dao.rename(id, name)

    suspend fun syncVersion(id: Long, version: String, split: Boolean) = dao.syncVersion(id, version, split)

    suspend fun suggestNextCloneIndex(sourcePackageName: String): Int {
        var candidate = (dao.getMaxCloneIndex(sourcePackageName) ?: 0) + 1
        while (installedAppsRepository.isPackageInstalled("$sourcePackageName.mc$candidate")) {
            candidate++
        }
        return candidate
    }

    suspend fun saveClonedApp(entity: ClonedAppEntity): Long = dao.upsert(entity)

    suspend fun removeRecord(id: Long) = dao.deleteById(id)

    suspend fun removeRecordByTargetPackage(targetPackageName: String) =
        dao.deleteByTargetPackage(targetPackageName)

    fun isCloneInstalled(targetPackageName: String): Boolean =
        installedAppsRepository.isPackageInstalled(targetPackageName)
}
