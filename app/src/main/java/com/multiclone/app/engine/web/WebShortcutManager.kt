package com.multiclone.app.engine.web

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.multiclone.app.domain.model.WebProfile
import com.multiclone.app.ui.screens.webcontainer.WebProfileActivity

/**
 * 웹 컨테이너 프로필을 홈 화면에 독립 앱 아이콘처럼 고정하는 바로가기 관리자입니다.
 */
class WebShortcutManager(private val context: Context) {

    fun isPinShortcutSupported(): Boolean {
        return ShortcutManagerCompat.isRequestPinShortcutSupported(context)
    }

    fun requestPinShortcut(profile: WebProfile): Boolean {
        if (!isPinShortcutSupported()) return false

        val launchIntent = WebProfileActivity.createLaunchIntent(context, profile).apply {
            action = WebProfileActivity.ACTION_OPEN_WEB_PROFILE
        }

        val iconBitmap = renderProfileIconBitmap(
            label = profile.displayName,
            backgroundColor = profile.accentColorHex.toInt()
        )

        val shortcutInfo = ShortcutInfoCompat.Builder(context, "web_profile_${profile.profileKey}")
            .setShortLabel(profile.displayName.take(24))
            .setLongLabel(profile.displayName)
            .setIcon(IconCompat.createWithBitmap(iconBitmap))
            .setIntent(launchIntent)
            .build()

        return ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
    }

    /**
     * 삭제된 웹 프로필의 홈 화면 고정 바로가기를 비활성화해 잔여 실행 경로와 메타데이터를 무효화합니다.
     */
    fun disableShortcut(profileKey: String) {
        if (profileKey.isBlank()) return
        val shortcutId = "web_profile_$profileKey"
        runCatching {
            ShortcutManagerCompat.disableShortcuts(
                context,
                listOf(shortcutId),
                "삭제된 웹 프로필입니다."
            )
            ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(shortcutId))
        }
    }

    private fun renderProfileIconBitmap(label: String, backgroundColor: Int): Bitmap {
        val size = 192
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = backgroundColor
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(8f, 8f, size - 8f, size - 8f), 42f, 42f, bgPaint)

        val initial = label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "W"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 86f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val baseline = (size / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
        canvas.drawText(initial, size / 2f, baseline, textPaint)

        return bitmap
    }
}
