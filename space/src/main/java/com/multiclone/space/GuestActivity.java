package com.multiclone.space;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Toast;

/** 시작 화면을 만들 수 없을 때만 표시된다. */
public final class GuestActivity extends Activity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Toast.makeText(this, SpaceApplication.error, Toast.LENGTH_LONG).show();
        finish();
    }
}
