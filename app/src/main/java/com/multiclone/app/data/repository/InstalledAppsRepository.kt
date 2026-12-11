package com.multiclone.app.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.multiclone.app.domain.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class InstalledAppsRepository(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    suspend fun getInstalledApps(includeSystemApps: Boolean = false): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getInstalledPackages(0)
            }

            packages.mapNotNull { pkgInfo ->
                val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
                if (pkgInfo.packageName == context.packageName) return@mapNotNull null

                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                if (!includeSystemApps && isSystem) return@mapNotNull null

                val sourceDir = appInfo.sourceDir ?: return@mapNotNull null
                val splitDirs = appInfo.splitSourceDirs?.toList().orEmpty()
                val totalSize = (listOf(sourceDir) + splitDirs).sumOf { path ->
                    File(path).takeIf { it.exists() }?.length() ?: 0L
                }

                InstalledAppInfo(
                    packageName = pkgInfo.packageName,
                    appName = packageManager.getApplicationLabel(appInfo).toString().ifBlank { pkgInfo.packageName },
                    versionName = pkgInfo.versionName ?: "unknown",
                    versionCode = pkgInfo.longVersionCodeCompat(),
                    sourceApkPath = sourceDir,
                    splitApkPaths = splitDirs,
                    isSystemApp = isSystem,
                    totalApkSizeBytes = totalSize
                )
            }.sortedBy { it.appName.lowercase() }
        }

    suspend fun getInstalledApp(packageName: String): InstalledAppInfo? =
        withContext(Dispatchers.IO) {
            try {
                val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(packageName, 0)
                }
                val appInfo = pkgInfo.applicationInfo ?: return@withContext null
                val sourceDir = appInfo.sourceDir ?: return@withContext null
                val splitDirs = appInfo.splitSourceDirs?.toList().orEmpty()
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                val totalSize = (listOf(sourceDir) + splitDirs).sumOf { path ->
                    File(path).takeIf { it.exists() }?.length() ?: 0L
                }
                InstalledAppInfo(
                    packageName = pkgInfo.packageName,
                    appName = packageManager.getApplicationLabel(appInfo).toString().ifBlank { pkgInfo.packageName },
                    versionName = pkgInfo.versionName ?: "unknown",
                    versionCode = pkgInfo.longVersionCodeCompat(),
                    sourceApkPath = sourceDir,
                    splitApkPaths = splitDirs,
                    isSystemApp = isSystem,
                    totalApkSizeBytes = totalSize
                )
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }

    fun isPackageInstalled(packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun PackageInfo.longVersionCodeCompat(): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            longVersionCode
        } else {
            @Suppress("DEPRECATION")
            versionCode.toLong()
        }
    }
}
