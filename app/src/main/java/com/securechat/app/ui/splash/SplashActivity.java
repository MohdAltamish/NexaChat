package com.securechat.app.ui.splash;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import com.securechat.app.R;
import com.securechat.app.crypto.KeyStoreManager;
import com.securechat.app.ui.auth.LoginActivity;
import com.securechat.app.ui.common.BaseActivity;
import com.securechat.app.ui.home.HomeActivity;

/**
 * Splash / Auth Gate screen.
 * Per spec §3.5 Screen 1:
 * - Logo fades in over 400ms
 * - Text slides up from 20dp over 300ms
 * - Checks Keystore for existing session token
 * - Navigates within 1.2s max
 */
public class SplashActivity extends BaseActivity {

    private static final long MAX_SPLASH_DURATION_MS = 1200;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        // Initialize encrypted preferences
        KeyStoreManager.init(this);

        // Run entrance animations
        playEntranceAnimation();

        // Check auth state and navigate
        new Handler(Looper.getMainLooper()).postDelayed(this::navigateBasedOnAuthState,
                MAX_SPLASH_DURATION_MS);
    }

    /**
     * Plays the splash screen entrance animation.
     * Logo fades in (400ms), text slides up (300ms) with stagger.
     */
    private void playEntranceAnimation() {
        ImageView logo = findViewById(R.id.logoImage);
        TextView appName = findViewById(R.id.appNameText);
        TextView tagline = findViewById(R.id.taglineText);

        // Logo fade in — 400ms
        ObjectAnimator logoFade = ObjectAnimator.ofFloat(logo, View.ALPHA, 0f, 1f);
        logoFade.setDuration(400);

        // App name — slide up + fade in — 300ms, starts at 200ms
        ObjectAnimator nameAlpha = ObjectAnimator.ofFloat(appName, View.ALPHA, 0f, 1f);
        nameAlpha.setDuration(300);
        nameAlpha.setStartDelay(200);

        ObjectAnimator nameSlide = ObjectAnimator.ofFloat(appName, View.TRANSLATION_Y, 20f, 0f);
        nameSlide.setDuration(300);
        nameSlide.setStartDelay(200);
        nameSlide.setInterpolator(new DecelerateInterpolator());

        // Tagline — slide up + fade in — 300ms, starts at 350ms
        ObjectAnimator tagAlpha = ObjectAnimator.ofFloat(tagline, View.ALPHA, 0f, 1f);
        tagAlpha.setDuration(300);
        tagAlpha.setStartDelay(350);

        ObjectAnimator tagSlide = ObjectAnimator.ofFloat(tagline, View.TRANSLATION_Y, 20f, 0f);
        tagSlide.setDuration(300);
        tagSlide.setStartDelay(350);
        tagSlide.setInterpolator(new DecelerateInterpolator());

        AnimatorSet animSet = new AnimatorSet();
        animSet.playTogether(logoFade, nameAlpha, nameSlide, tagAlpha, tagSlide);
        animSet.start();
    }

    /**
     * Checks for existing session token and navigates appropriately.
     * - Valid session → HomeActivity
     * - No session / expired → LoginActivity
     */
    private void navigateBasedOnAuthState() {
        Intent intent;
        if (KeyStoreManager.hasValidSession()) {
            intent = new Intent(this, HomeActivity.class);
        } else {
            intent = new Intent(this, LoginActivity.class);
        }

        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }
}
