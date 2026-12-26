package com.multiclone.app.engine.apk

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.multiclone.app.domain.model.CloneProgress
import com.multiclone.app.domain.model.CloneStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import java.io.File

sealed interface InstallEvent {
    data class ConfirmationRequired(
        val sessionId: Int,
        val targetPackageName: String,
        val confirmIntent: Intent
    ) : InstallEvent

    data class Succeeded(
        val sessionId: Int,
        val targetPackageName: String
    ) : InstallEvent

    data class Failed(
        val sessionId: Int,
        val targetPackageName: String,
        val statusCode: Int,
        val message: String
    ) : InstallEvent {
        fun toCloneProgress(failureMessage: String): CloneProgress = when (statusCode) {
            PackageInstaller.STATUS_FAILURE_ABORTED ->
                CloneProgress(stage = CloneStage.INTERRUPTED, message = message)
            PackageInstaller.STATUS_FAILURE_BLOCKED ->
                CloneProgress(stage = CloneStage.BLOCKED, message = message)
            else -> CloneProgress(stage = CloneStage.FAILED, message = failureMessage, errorDetail = message)
        }
    }
}

object InstallEventBus {
    private val _events = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<InstallEvent> = _events.asSharedFlow()

    fun emit(event: InstallEvent) {
        _events.tryEmit(event)
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val targetPackage = intent.getStringExtra(SplitApkInstaller.EXTRA_TARGET_PACKAGE).orEmpty()
        val rawMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    InstallEventBus.emit(
                        InstallEvent.ConfirmationRequired(
                            sessionId = sessionId,
                            targetPackageName = targetPackage,
                            confirmIntent = confirmIntent
                        )
                    )
                } else {
                    InstallEventBus.emit(
                        InstallEvent.Failed(
                            sessionId = sessionId,
                            targetPackageName = targetPackage,
                            statusCode = status,
                            message = "시스템 설치 확인 창을 열 수 없습니다."
                        )
                    )
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                InstallEventBus.emit(
                    InstallEvent.Succeeded(
                        sessionId = sessionId,
                        targetPackageName = targetPackage
                    )
                )
            }

            else -> {
                InstallEventBus.emit(
                    InstallEvent.Failed(
                        sessionId = sessionId,
                        targetPackageName = targetPackage,
                        statusCode = status,
                        message = translateStatusToKorean(status, rawMessage)
                    )
                )
            }
        }
    }

    private fun translateStatusToKorean(status: Int, rawMessage: String): String {
        val base = when (status) {
            PackageInstaller.STATUS_FAILURE_ABORTED -> "설치가 완료되지 않았어요. 필요하면 다시 시도해 주세요."
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "Android가 설치를 차단했어요. 시스템 경고에서 차단 사유를 확인한 뒤 원본 앱의 출처와 기기 정책을 확인해 주세요."
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "기존 설치된 앱과 패키지명·Provider 또는 권한 충돌이 발생했습니다."
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "현재 기기 OS 버전이나 ABI와 호환되지 않는 APK입니다."
            PackageInstaller.STATUS_FAILURE_INVALID -> "APK 서명 또는 매니페스트 형식이 유효하지 않습니다."
            PackageInstaller.STATUS_FAILURE_STORAGE -> "기기 저장 공간이 부족합니다."
            else -> "앱 설치에 실패했습니다. (코드: $status)"
        }
        if (status == PackageInstaller.STATUS_FAILURE_BLOCKED || status == PackageInstaller.STATUS_FAILURE_ABORTED) return base
        return if (rawMessage.isNotBlank()) "$base\n상세: $rawMessage" else base
    }
}

/**
 * Android PackageInstaller.Session API로 단일 APK 및 Split APK 묶음을 일괄 설치합니다.
 */
class SplitApkInstaller(private val context: Context) {

    fun canRequestPackageInstalls(): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun buildInstallPermissionSettingsIntent(): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    suspend fun installApks(
        apkFiles: List<File>,
        targetPackageName: String
    ): Int = withContext(Dispatchers.IO) {
        require(apkFiles.isNotEmpty()) { "설치할 APK 파일이 없습니다." }
        require(canRequestPackageInstalls()) {
            "출처를 알 수 없는 앱 설치 권한이 필요합니다."
        }

        val packageInstaller = context.packageManager.packageInstaller
        val totalSize = apkFiles.sumOf { it.length() }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setSize(totalSize)
            setAppPackageName(targetPackageName)
        }

        val sessionId = packageInstaller.createSession(params)
        var session: PackageInstaller.Session? = null
        try {
            session = packageInstaller.openSession(sessionId)
            apkFiles.forEachIndexed { index, apkFile ->
                val splitName = apkFile.name.ifBlank { "apk_$index.apk" }
                session.openWrite(splitName, 0L, apkFile.length()).use { out ->
                    apkFile.inputStream().use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                    session.fsync(out)
                }
            }

            val callbackIntent = Intent(context, InstallResultReceiver::class.java).apply {
                putExtra(EXTRA_TARGET_PACKAGE, targetPackageName)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                sessionId,
                callbackIntent,
                flags
            )
            session.commit(pendingIntent.intentSender)
            sessionId
        } catch (e: Exception) {
            runCatching { session?.abandon() }
            throw e
        } finally {
            runCatching { session?.close() }
        }
    }

    companion object {
        const val EXTRA_TARGET_PACKAGE = "extra_target_package"
    }
}
