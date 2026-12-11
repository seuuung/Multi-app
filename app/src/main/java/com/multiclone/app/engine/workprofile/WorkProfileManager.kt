package com.multiclone.app.engine.workprofile

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.CrossProfileApps
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import com.multiclone.app.MainActivity
import com.multiclone.app.domain.model.InstalledAppInfo
import com.multiclone.app.domain.model.WorkProfileAppInfo
import com.multiclone.app.domain.model.WorkProfileMode
import com.multiclone.app.domain.model.WorkProfileUiState
import com.multiclone.app.engine.apk.SplitApkInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Android 공식 직장 프로필(Work Profile) 상태 감지, 생성·해제, 앱 목록 조회·실행 및
 * 원본 APK 직접 설치 / Play Store 설치 연동을 담당합니다.
 */
class WorkProfileManager(
    private val context: Context,
    private val splitApkInstaller: SplitApkInstaller
) {
    private val dpm: DevicePolicyManager? =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
    private val userManager: UserManager? =
        context.getSystemService(Context.USER_SERVICE) as? UserManager
    private val launcherApps: LauncherApps? =
        context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
    private val crossProfileApps: CrossProfileApps? =
        context.getSystemService(Context.CROSS_PROFILE_APPS_SERVICE) as? CrossProfileApps

    fun isManagedProfileSupported(): Boolean {
        return context.packageManager.hasSystemFeature(PackageManager.FEATURE_MANAGED_USERS)
    }

    fun isProfileOwnerNow(): Boolean {
        return runCatching { dpm?.isProfileOwnerApp(context.packageName) == true }.getOrDefault(false)
    }

    fun findWorkUserHandle(): UserHandle? {
        val myHandle = Process.myUserHandle()
        val profiles = userManager?.userProfiles.orEmpty()
        return if (isProfileOwnerNow()) {
            myHandle
        } else {
            profiles.firstOrNull { it != myHandle }
        }
    }

    suspend fun inspectState(): WorkProfileUiState = withContext(Dispatchers.IO) {
        val supported = isManagedProfileSupported()
        val profileOwnerNow = isProfileOwnerNow()
        val workHandle = findWorkUserHandle()
        val hasSecondary = workHandle != null && workHandle != Process.myUserHandle()

        val workApps = if (workHandle != null) {
            loadAppsInProfile(workHandle)
        } else {
            emptyList()
        }

        val isOwnedBySelfFromPersonal = hasSecondary &&
            workApps.any { it.packageName == context.packageName }

        val mode = WorkProfileUiState.resolveMode(
            isProfileOwnerNow = profileOwnerNow,
            hasSecondaryWorkProfile = hasSecondary,
            isWorkProfileOwnedBySelf = isOwnedBySelfFromPersonal
        )

        val hasPlayStore = workApps.any { it.packageName == PLAY_STORE_PACKAGE }

        WorkProfileUiState(
            mode = mode,
            isSupportedByDevice = supported,
            isInsideWorkProfile = profileOwnerNow,
            workApps = workApps.filter { it.packageName != context.packageName },
            isLoading = false,
            hasWorkPlayStore = hasPlayStore
        )
    }

    private fun loadAppsInProfile(userHandle: UserHandle): List<WorkProfileAppInfo> {
        val activities = runCatching {
            launcherApps?.getActivityList(null, userHandle).orEmpty()
        }.getOrDefault(emptyList())

        val seenPackages = HashSet<String>()
        return activities.mapNotNull { info ->
            val pkg = info.applicationInfo.packageName
            if (!seenPackages.add(pkg)) return@mapNotNull null
            WorkProfileAppInfo(
                packageName = pkg,
                activityClassName = info.componentName.className,
                appName = info.label?.toString()?.ifBlank { pkg } ?: pkg
            )
        }.sortedBy { it.appName.lowercase() }
    }

    /**
     * MultiClone을 Profile Owner로 하는 새 직장 프로필 프로비저닝 인텐트를 생성합니다.
     */
    fun buildProvisionWorkProfileIntent(): Intent {
        return Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE).apply {
            putExtra(
                DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME,
                WorkProfileAdminReceiver.getComponentName(context)
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putExtra(DevicePolicyManager.EXTRA_PROVISIONING_ALLOW_OFFLINE, true)
            }
        }
    }

    /**
     * 시스템의 계정/직장 프로필 관리 설정 화면 인텐트를 생성합니다.
     */
    fun buildWorkProfileSettingsIntent(): Intent {
        return Intent(Settings.ACTION_SYNC_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /**
     * 직장 프로필 안에 설치된 특정 앱을 바로 실행합니다.
     */
    fun launchWorkApp(app: WorkProfileAppInfo): Boolean {
        val workHandle = findWorkUserHandle() ?: return false
        return runCatching {
            val component = ComponentName(app.packageName, app.activityClassName)
            launcherApps?.startMainActivity(component, workHandle, null, null)
            true
        }.getOrDefault(false)
    }

    /**
     * 개인 프로필에서 MultiClone의 직장 프로필 인스턴스를 엽니다.
     */
    fun openMultiCloneInWorkProfile(): Boolean {
        val targetUsers = runCatching { crossProfileApps?.targetUserProfiles.orEmpty() }.getOrDefault(emptyList())
        val target = targetUsers.firstOrNull() ?: findWorkUserHandle() ?: return false
        return runCatching {
            val component = ComponentName(context.packageName, MainActivity::class.java.name)
            if (target in targetUsers) {
                crossProfileApps?.startMainActivity(component, target)
            } else {
                launcherApps?.startMainActivity(component, target, null, null)
            }
            true
        }.getOrDefault(false)
    }

    /**
     * 직장 프로필의 Play Store를 엽니다.
     * 직장 프로필 내부에서 실행 중이면 대상 패키지 상세 페이지를 바로 열고,
     * 개인 프로필에서는 직장 공간 Play Store 메인 화면을 엽니다.
     */
    fun openWorkPlayStore(targetPackageName: String? = null): Boolean {
        if (isProfileOwnerNow()) {
            // 직장 프로필 내부에서는 Play Store가 비활성 상태일 수 있으므로 우선 활성화 시도
            runCatching {
                dpm?.enableSystemApp(WorkProfileAdminReceiver.getComponentName(context), PLAY_STORE_PACKAGE)
            }
            val uri = if (!targetPackageName.isNullOrBlank()) {
                Uri.parse("market://details?id=$targetPackageName")
            } else {
                Uri.parse("market://search?q=")
            }
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(PLAY_STORE_PACKAGE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }

        // 개인 프로필에서는 LauncherApps로 직장 공간의 Play Store 실행
        val workHandle = findWorkUserHandle() ?: return false
        val storeActivities = runCatching {
            launcherApps?.getActivityList(PLAY_STORE_PACKAGE, workHandle).orEmpty()
        }.getOrDefault(emptyList())
        val storeComponent = storeActivities.firstOrNull()?.componentName ?: return false
        return runCatching {
            launcherApps?.startMainActivity(storeComponent, workHandle, null, null)
            true
        }.getOrDefault(false)
    }

    /**
     * MultiClone이 직장 프로필 내부(Profile Owner)에서 실행 중일 때,
     * 원본 APK를 변조/재서명 없이 그대로 직장 프로필에 설치합니다.
     */
    suspend fun installOriginalApkIntoWorkProfile(app: InstalledAppInfo): Int = withContext(Dispatchers.IO) {
        require(isProfileOwnerNow()) {
            "원본 APK 직접 설치는 MultiClone 직장 공간 내부에서 실행해야 합니다."
        }
        val apkFiles = (listOf(app.sourceApkPath) + app.splitApkPaths)
            .map { File(it) }
            .filter { it.exists() && it.canRead() }
        require(apkFiles.isNotEmpty()) {
            "원본 APK 파일에 접근할 수 없습니다. Play Store에서 설치해 주세요."
        }
        splitApkInstaller.installApks(apkFiles, app.packageName)
    }

    /**
     * MultiClone이 Profile Owner로 관리하는 직장 프로필을 삭제합니다.
     * (개인 프로필의 앱과 데이터에는 영향을 주지 않습니다.)
     */
    fun removeManagedWorkProfile(): Boolean {
        if (!isProfileOwnerNow()) return false
        return runCatching {
            dpm?.wipeData(0)
            true
        }.getOrDefault(false)
    }

    companion object {
        const val PLAY_STORE_PACKAGE = "com.android.vending"
    }
}
