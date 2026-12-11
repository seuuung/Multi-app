package com.multiclone.app

import android.app.Application
import com.multiclone.app.data.local.AppDatabase
import com.multiclone.app.data.repository.ClonedAppRepository
import com.multiclone.app.data.repository.InstalledAppsRepository
import com.multiclone.app.data.repository.WebProfileRepository
import com.multiclone.app.engine.apk.ApkClonerEngine
import com.multiclone.app.engine.apk.ApkCompatibilityAnalyzer
import com.multiclone.app.engine.apk.ApkSignerManager
import com.multiclone.app.engine.apk.SplitApkInstaller
import com.multiclone.app.engine.update.AppUpdateManager
import com.multiclone.app.engine.update.UpdateConfigStore
import com.multiclone.app.engine.web.WebProfileManager
import com.multiclone.app.engine.web.WebShortcutManager
import com.multiclone.app.engine.workprofile.WorkProfileManager

class AppContainer(application: Application) {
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
}

class MultiCloneApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
