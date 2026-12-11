package com.multiclone.app.engine.workprofile

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.multiclone.app.MainActivity

/**
 * Android 직장 프로필(Managed Profile)의 Profile Owner 리시버입니다.
 * 프로비저닝 완료 시 직장 공간을 활성화하고 Play Store를 사용할 수 있도록 준비합니다.
 */
class WorkProfileAdminReceiver : DeviceAdminReceiver() {

    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = getComponentName(context)

        runCatching { dpm.setProfileName(admin, "MultiClone 직장 공간") }
        runCatching { dpm.setProfileEnabled(admin) }
        // 직장 공간에서 원본 앱 설치 및 자동 업데이트를 위해 Play Store 활성화 시도
        runCatching { dpm.enableSystemApp(admin, "com.android.vending") }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(EXTRA_OPEN_WORK_TAB, true)
        }
        runCatching { context.startActivity(launchIntent) }
    }

    companion object {
        const val EXTRA_OPEN_WORK_TAB = "extra_open_work_tab"

        fun getComponentName(context: Context): ComponentName {
            return ComponentName(context.applicationContext, WorkProfileAdminReceiver::class.java)
        }
    }
}
