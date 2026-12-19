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
            detail.setText("저장소 확인 · " + getPackageName());
            setContentView(detail);
        }
    }
}
