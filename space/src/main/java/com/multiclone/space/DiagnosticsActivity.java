package com.multiclone.space;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.ApplicationExitInfo;
import android.content.Intent;
import android.os.Bundle;
import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.os.storage.StorageManager;
import android.text.format.Formatter;

/** 게스트의 Application 초기화가 실패해도 별도 프로세스에서 열 수 있다. */
public final class DiagnosticsActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String details = new LaunchReport(this).read();
        try {
            for (ApplicationExitInfo exit : getSystemService(ActivityManager.class)
                    .getHistoricalProcessExitReasons(getPackageName(), 0, 12)) {
                if (!getPackageName().equals(exit.getProcessName())) continue;
                String reason;
                switch (exit.getReason()) {
                    case ApplicationExitInfo.REASON_CRASH: reason = "앱 충돌"; break;
                    case ApplicationExitInfo.REASON_CRASH_NATIVE: reason = "네이티브 충돌"; break;
                    case ApplicationExitInfo.REASON_ANR: reason = "응답 없음"; break;
                    case ApplicationExitInfo.REASON_LOW_MEMORY: reason = "메모리 부족"; break;
                    default: continue;
                }
                details += "\n\nAndroid 종료 기록\n" + java.text.DateFormat.getDateTimeInstance()
                        .format(new java.util.Date(exit.getTimestamp())) + " · " + reason;
                break;
            }
        } catch (RuntimeException unavailable) {
            details += "\nAndroid 종료 기록을 조회할 수 없어요.";
        }
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("최근 실행 진단")
                .setMessage(details)
                .setPositiveButton("다시 실행", (d, which) ->
                        startActivity(new Intent(this, EntryActivity.class)))
                .setNegativeButton("닫기", null).setOnDismissListener(d -> finish()).show();
        String summary = details;
        new Thread(() -> {
            try {
                StorageStats stats = getSystemService(StorageStatsManager.class)
                        .queryStatsForUid(getSystemService(StorageManager.class).getUuidForPath(getDataDir()),
                                android.os.Process.myUid());
                String size = Formatter.formatFileSize(this, stats.getDataBytes());
                runOnUiThread(() -> {
                    if (dialog.isShowing()) dialog.setMessage(summary + "\n\n이 공간의 앱 데이터(캐시 포함)  " + size);
                });
            } catch (java.io.IOException | RuntimeException unavailable) {
                // 저장소 통계가 제한되는 기기에서도 종료 기록은 표시한다.
            }
        }).start();
    }
}
