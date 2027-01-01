package com.tvvis.neon;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.Toast;

/** The same visualiser, opened from the app row. Left/right: look. Up/down: colours. OK: automatic again. */
public class MainActivity extends Activity {
    private NeonView view;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view = new NeonView(this);
view.choose(getIntent().getStringExtra("look"), getIntent().getStringExtra("theme")); // for testing
        view.demo(getIntent().getBooleanExtra("demo", false));
        setContentView(view);
    }
    @Override protected void onResume() { super.onResume(); view.begin(); }
    @Override protected void onPause() { view.end(); super.onPause(); }
    @Override public boolean onKeyDown(int code, KeyEvent e) {
        String now;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_RIGHT: now = view.step(1, 0); break;
            case KeyEvent.KEYCODE_DPAD_LEFT: now = view.step(-1, 0); break;
            case KeyEvent.KEYCODE_DPAD_UP: now = view.step(0, 1); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: now = view.step(0, -1); break;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: now = view.automatic(); break;
            default: return super.onKeyDown(code, e);
        }
        if (toast != null) toast.cancel();
        toast = Toast.makeText(this, now, Toast.LENGTH_SHORT);
        toast.show();
        return true;
    }
    private Toast toast;
}
