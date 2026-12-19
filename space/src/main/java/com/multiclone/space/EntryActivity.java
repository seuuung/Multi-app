package com.multiclone.space;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

public final class EntryActivity extends Activity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (SpaceApplication.error == null) {
            startActivity(new Intent(this, GuestActivity.class)
                    .setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        } else {
            Toast.makeText(this, SpaceApplication.error, Toast.LENGTH_LONG).show();
        }
        finish();
    }
}
