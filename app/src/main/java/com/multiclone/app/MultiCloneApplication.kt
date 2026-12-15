package com.multiclone.app

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.multiclone.app.data.local.AppDatabase
import com.multiclone.app.data.repository.ClonedAppRepository
import com.multiclone.app.data.repository.InstalledAppsRepository
import com.multiclone.app.data.repository.WebProfileRepository
import com.multiclone.app.engine.apk.ApkClonerEngine
import com.multiclone.app.engine.apk.ApkCompatibilityAnalyzer
import com.multiclone.app.engine.apk.ApkSignerManager
import com.multiclone.app.engine.apk.SplitApkInstaller
import com.multiclone.app.engine.network.NetworkPrivacyConfigStore
import com.multiclone.app.engine.network.NetworkPrivacyController
import com.multiclone.app.engine.security.AppLockSessionTracker
import com.multiclone.app.engine.security.PrivacyConfigStore
import com.multiclone.app.engine.update.AppUpdateManager
import com.multiclone.app.engine.update.UpdateConfigStore
import com.multiclone.app.engine.web.WebNavigationStateStore
import com.multiclone.app.engine.web.WebProfileManager
import com.multiclone.app.engine.web.WebShortcutManager
import com.multiclone.app.engine.web.adblock.AdBlockManager
import com.multiclone.app.engine.workprofile.WorkProfileManager
import com.multiclone.app.ui.screens.webcontainer.WebProfileActivity

class AppContainer(val application: Application) {
    val selfPackageName: String = application.packageName
    private val database: AppDatabase = AppDatabase.getInstance(application)

    val installedAppsRepository = InstalledAppsRepository(application)
    val clonedAppRepository = ClonedAppRepository(database.clonedAppDao(), installedAppsRepository)
    val webProfileRepository = WebProfileRepository(database.webProfileDao())

    val compatibilityAnalyzer = ApkCompatibilityAnalyzer()
    val signerManager = ApkSignerManager(application)
    val splitApkInstaller = SplitApkInstaller(application)
    val apkClonerEngine = ApkClonerEngine(
        context = application,
        signerManager = signerManager,
        installer = splitApkInstaller
    )

    val webProfileManager = WebProfileManager()
    val webShortcutManager = WebShortcutManager(application)
    val webNavigationStateStore = WebNavigationStateStore(application)
    val adBlockManager = AdBlockManager(application)

    val updateConfigStore = UpdateConfigStore(application)
    val appUpdateManager = AppUpdateManager(
        context = application,
        configStore = updateConfigStore,
        installer = splitApkInstaller
    )

    val workProfileManager = WorkProfileManager(
        context = application,
        splitApkInstaller = splitApkInstaller
    )

    val privacyConfigStore = PrivacyConfigStore(application)
    val appLockSessionTracker = AppLockSessionTracker()
    val hiddenVaultSessionTracker = AppLockSessionTracker()

    val networkPrivacyConfigStore = NetworkPrivacyConfigStore(application)
    val networkPrivacyController = NetworkPrivacyController(
        context = application,
        configStore = networkPrivacyConfigStore
    )
}

class MultiCloneApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        if (container.networkPrivacyConfigStore.config.value.enabled) {
            container.networkPrivacyController.applyCurrentConfig()
        }

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                PrivacyConfigStore.applyWindowSecurity(
                    activity.window,
                    container.privacyConfigStore.isSecureWindowEnabled()
                )
            }

            override fun onActivityStarted(activity: Activity) {
                container.appLockSessionTracker.onActivityStarted()
                container.hiddenVaultSessionTracker.onActivityStarted()
            }

            override fun onActivityResumed(activity: Activity) {
                val forceSecure = (activity as? WebProfileActivity)?.isHiddenProfileWindow == true
                PrivacyConfigStore.applyWindowSecurity(
                    activity.window,
                    container.privacyConfigStore.isSecureWindowEnabled() || forceSecure
                )
            }

            override fun onActivityPaused(activity: Activity) = Unit

            override fun onActivityStopped(activity: Activity) {
                container.appLockSessionTracker.onActivityStopped(activity.isChangingConfigurations)
                container.hiddenVaultSessionTracker.onActivityStopped(activity.isChangingConfigurations)
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
