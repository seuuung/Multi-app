package com.multiclone.space;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public final class EntryActivity extends Activity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 원본이 제거된 경우 기본 프로세스의 제공자 초기화보다 먼저 안내한다.
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            String source = pm.getApplicationInfo(getPackageName(),
                    android.content.pm.PackageManager.GET_META_DATA).metaData.getString("source");
            if (source == null || pm.getLaunchIntentForPackage(source) == null) {
                throw new android.content.pm.PackageManager.NameNotFoundException();
            }
            startActivity(new Intent(this, GuestActivity.class)
                    .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        } catch (android.content.pm.PackageManager.NameNotFoundException | SecurityException failure) {
            new LaunchReport(this).record(LaunchReport.classify(failure));
            startActivity(new Intent(this, DiagnosticsActivity.class));
        }
        finish();
    }
}
