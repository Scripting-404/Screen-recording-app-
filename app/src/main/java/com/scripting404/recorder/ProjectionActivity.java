package com.scripting404.recorder;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

/** Activity transparan: minta izin rekam layar lalu serahkan ke RecorderService. */
public class ProjectionActivity extends Activity {
    private static final int REQ = 42;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Beri izin audio dulu di aplikasi Scripting 404", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
            return;
        }
        if (RecorderService.state != RecorderService.IDLE) { finish(); return; }
        MediaProjectionManager m = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        Intent i;
        if (Build.VERSION.SDK_INT >= 34) {
            MediaProjectionConfig cfg = Prefs.scope(this) == 1
                    ? MediaProjectionConfig.createConfigForUserChoice()
                    : MediaProjectionConfig.createConfigForDefaultDisplay();
            i = m.createScreenCaptureIntent(cfg);
        } else {
            i = m.createScreenCaptureIntent();
        }
        startActivityForResult(i, REQ);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ && res == RESULT_OK && data != null) {
            Intent s = new Intent(this, RecorderService.class)
                    .setAction(RecorderService.ACTION_START)
                    .putExtra("code", res)
                    .putExtra("data", data);
            startForegroundService(s);
        }
        finish();
    }
}
