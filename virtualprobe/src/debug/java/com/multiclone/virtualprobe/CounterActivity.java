package com.multiclone.virtualprobe;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;

/** 서로 다른 설치 공간에서 리소스 조회와 저장소 분리를 확인하는 테스트 전용 앱 화면. */
public class CounterActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        SharedPreferences prefs = getSharedPreferences("counter", MODE_PRIVATE);
        startService(new Intent(this, Worker.class));
        sendBroadcast(new Intent(this, Listener.class));
        Button button = new Button(this);
        button.setText(getString(R.string.counter, prefs.getInt("count", 0)));
        button.setOnLongClickListener(view -> {
            startActivity(new Intent(this, Detail.class));
            return true;
        });
        button.setOnClickListener(view -> {
            int next = prefs.getInt("count", 0) + 1;
            prefs.edit().putInt("count", next).apply();
            button.setText(getString(R.string.counter, next));
        });
        setContentView(button);
    }

    public static class Detail extends Activity {
        @Override protected void onCreate(Bundle state) {
            super.onCreate(state);
            android.widget.TextView detail = new android.widget.TextView(this);
            String type = getContentResolver().getType(android.net.Uri.parse("content://" + getPackageName() + ".probe/"));
            SharedPreferences status = getSharedPreferences("components", MODE_PRIVATE);
            detail.setText("저장소 확인 · " + getPackageName() + "\n서비스 " + status.getBoolean("service", false)
                    + " · 수신기 " + status.getBoolean("receiver", false) + " · 제공자 " + type);
            detail.setOnLongClickListener(view -> {
                throw new IllegalStateException("진단 비공개 메시지", new SecurityException("provider test"));
            });
            setContentView(detail);
        }
    }

    public static class Worker extends android.app.Service {
        @Override public android.os.IBinder onBind(Intent intent) { return null; }
        @Override public int onStartCommand(Intent intent, int flags, int startId) {
            getSharedPreferences("components", MODE_PRIVATE).edit().putBoolean("service", true).apply();
            stopSelf(startId);
            return START_NOT_STICKY;
        }
    }

    public static class Listener extends android.content.BroadcastReceiver {
        @Override public void onReceive(android.content.Context context, Intent intent) {
            context.getSharedPreferences("components", MODE_PRIVATE).edit().putBoolean("receiver", true).apply();
        }
    }

    public static class Store extends android.content.ContentProvider {
        @Override public boolean onCreate() { return true; }
        @Override public String getType(android.net.Uri uri) { return "application/test"; }
        @Override public android.database.Cursor query(android.net.Uri u, String[] p, String s, String[] a, String o) { return null; }
        @Override public android.net.Uri insert(android.net.Uri u, android.content.ContentValues v) { return null; }
        @Override public int delete(android.net.Uri u, String s, String[] a) { return 0; }
        @Override public int update(android.net.Uri u, android.content.ContentValues v, String s, String[] a) { return 0; }
    }
}
