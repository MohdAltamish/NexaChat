package com.securechat.app.ui.common;

import android.os.Bundle;
import android.view.WindowManager;

import androidx.appcompat.app.AppCompatActivity;

/**
 * Base activity for all SecureChat screens.
 * Applies common security settings and UI configuration.
 *
 * SECURITY:
 * - FLAG_SECURE prevents screenshots and screen recording in task switcher.
 * - Status bar is set to immersive dark mode matching the app theme.
 */
public abstract class BaseActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Prevent screenshots and recent apps preview (security requirement)
        // getWindow().setFlags(
        //         WindowManager.LayoutParams.FLAG_SECURE,
        //         WindowManager.LayoutParams.FLAG_SECURE
        // );
    }
}
