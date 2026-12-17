package org.twiliom.gesture;

import android.app.Activity;
import android.app.KeyguardManager;
import android.os.Bundle;

/** Wakes the screen and asks Android to show its own PIN/password prompt. */
public class UnlockActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        KeyguardManager km = getSystemService(KeyguardManager.class);
        km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
            @Override public void onDismissSucceeded() { finish(); }
            @Override public void onDismissCancelled() { finish(); }
            @Override public void onDismissError() { finish(); }
        });
    }
}
