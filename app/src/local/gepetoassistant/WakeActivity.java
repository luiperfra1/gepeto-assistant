package local.gepetoassistant;

import android.app.Activity;
import android.app.KeyguardManager;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.TextView;

/** Turns on the display and dismisses a swipe-only lock using the public Android API. */
public class WakeActivity extends Activity {
    private boolean requested;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        if (keyguard.isDeviceLocked() || (keyguard.isKeyguardSecure() && keyguard.isKeyguardLocked())) {
            fail(); return;
        }
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        TextView text = new TextView(this);
        text.setText("Abriendo Gepeto…");
        text.setTextSize(24);
        setContentView(text);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused || requested || isFinishing()) return;
        requested = true;
        ZipService service = ZipService.instance;
        if (service == null || !service.waitingForWake()) { finish(); return; }
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        if (keyguard.isDeviceLocked() || (keyguard.isKeyguardSecure() && keyguard.isKeyguardLocked())) { fail(); return; }
        if (keyguard.isKeyguardLocked()) {
            if (keyguard.isKeyguardSecure()) { fail(); return; }
            keyguard.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override public void onDismissSucceeded() { proceed(); }
                @Override public void onDismissCancelled() { fail(); }
                @Override public void onDismissError() { fail(); }
            });
        } else proceed();
    }

    private void proceed() {
        if (ZipService.instance != null) ZipService.instance.openChatGpt();
        finish();
    }

    private void fail() {
        if (ZipService.instance != null) ZipService.instance.wakeFailed();
        finish();
    }
}