package com.hamza.gotube.mod;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Rational;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import java.util.ArrayList;
import java.util.List;

/**
 * Picture-in-Picture (GoTube 2.0): while a video is playing,
 * leaving the app (Home / recents / swipe gesture via
 * onUserLeaveHint + auto-enter params on Android 12+) or pressing
 * Back at the root of a watch page shrinks GoTube into a floating
 * PiP window and playback continues. Paused video never enters
 * PiP. The flame pill and app subtitle overlays hide in PiP;
 * returning restores the normal UI.
 *
 * A 600ms poller tracks playing state + aspect ratio from the
 * WebView video element so onUserLeaveHint can decide
 * synchronously. Manifest: supportsPictureInPicture + config
 * changes on MainActivity. All entry points guarded.
 */
public final class PipHook {
    private PipHook() {}

    private static final Handler handler =
            new Handler(Looper.getMainLooper());
    private static boolean running = false;
    private static int failures = 0;
    private static boolean disabled = false;

    static volatile boolean playing = false;
    static volatile boolean watchPage = false;
    private static volatile long lastPlayingAt = 0L;
    private static volatile int aspectW = 16;
    private static volatile int aspectH = 9;
    static volatile boolean inPip = false;

    private static final String STATE_JS =
            "(function(){try{"
            + "var vs=document.querySelectorAll('video');"
            + "var best=null;"
            + "for(var i=0;i<vs.length;i++){var v=vs[i];"
            + "if(!v.paused&&!v.ended&&v.readyState>2"
            + "&&v.currentTime>0){best=v;break;}}"
            + "var ad=document.querySelector('.ad-showing')"
            + "||document.querySelector('.ytp-ad-player-overlay');"
            + "if(!best||ad)return '0|16|9';"
            + "return '1|'+(best.videoWidth||16)+'|'"
            + "+(best.videoHeight||9);"
            + "}catch(e){return '0|16|9';}})()";

    private static final String PLAY_JS =
            "(function(){try{var vs=document.querySelectorAll('video');"
            + "for(var i=0;i<vs.length;i++){var v=vs[i];"
            + "if(v.paused&&!v.ended&&v.currentTime>0){"
            + "var p=v.play();if(p&&p.catch)p.catch(function(){});}}"
            + "var mp=document.getElementById('movie_player');"
            + "if(mp&&mp.playVideo)mp.playVideo();"
            + "}catch(e){}})()";

    static void start() {
        try {
            if (running || disabled) return;
            running = true;
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, 500L);
        } catch (Throwable ignored) { running = false; }
    }

    static void stop() {
        try {
            running = false;
            handler.removeCallbacks(tick);
        } catch (Throwable ignored) {}
    }

    private static final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            try { poll(); failures = 0; }
            catch (Throwable ignored) {
                if (++failures >= 5) { disabled = true; stop(); return; }
            }
            if (running) handler.postDelayed(this, 600L);
        }
    };

    private static void poll() {
        Activity activity = StreakHook.activityRef.get();
        if (activity == null || activity.isFinishing()) {
            playing = false;
            return;
        }
        boolean any = false;
        for (final WebView wv : webViews(activity)) {
            String url = wv.getUrl();
            if (url == null || !(url.contains("youtube.com")
                    || url.contains("youtu.be")
                    || wv.isShown())) {
                continue;
            }
            if (!wv.isShown() && !inPip) continue;
            any = true;
            watchPage = url.contains("/watch")
                    || url.contains("/shorts/");
            try {
                wv.evaluateJavascript(STATE_JS,
                        new ValueCallback<String>() {
                    @Override public void onReceiveValue(String value) {
                        try { onState(activity, value); }
                        catch (Throwable ignored) {}
                    }
                });
            } catch (Throwable ignored) {}
            break; // first visible player WebView decides
        }
        if (!any) {
            playing = false;
            watchPage = false;
        }
    }

    private static void onState(Activity activity, String raw) {
        if (raw == null) return;
        String v = raw.replace("\"", "").trim();
        String[] parts = v.split("\\|");
        boolean nowPlaying = parts.length > 0 && "1".equals(parts[0]);
        if (parts.length == 3) {
            try {
                int w = Integer.parseInt(parts[1]);
                int h = Integer.parseInt(parts[2]);
                if (w > 0 && h > 0) {
                    // PiP aspect must stay within ~0.42..2.39.
                    double ratio = (double) w / (double) h;
                    if (ratio < 0.42) { w = 42; h = 100; }
                    if (ratio > 2.39) { w = 239; h = 100; }
                    aspectW = w;
                    aspectH = h;
                }
            } catch (Throwable ignored) {}
        }
        playing = nowPlaying;
        if (nowPlaying) lastPlayingAt = System.currentTimeMillis();
        updateParams(activity);
        if (inPip && !nowPlaying) {
            // Keep PiP playback alive if the page paused itself.
            for (WebView wv : webViews(activity)) {
                try { wv.evaluateJavascript(PLAY_JS, null); }
                catch (Throwable ignored) {}
            }
        }
    }

    private static boolean supported(Activity activity) {
        try {
            return Build.VERSION.SDK_INT >= 26
                    && activity.getPackageManager().hasSystemFeature(
                            PackageManager.FEATURE_PICTURE_IN_PICTURE);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static PictureInPictureParams params() {
        PictureInPictureParams.Builder b =
                new PictureInPictureParams.Builder()
                        .setAspectRatio(new Rational(aspectW, aspectH));
        if (Build.VERSION.SDK_INT >= 31) {
            b.setAutoEnterEnabled(playing);
        }
        return b.build();
    }

    private static void updateParams(Activity activity) {
        try {
            if (supported(activity) && !activity.isFinishing()) {
                activity.setPictureInPictureParams(params());
            }
        } catch (Throwable ignored) {}
    }

    private static boolean freshPlaying() {
        return playing
                && System.currentTimeMillis() - lastPlayingAt < 2500L;
    }

    /** MainActivity.onUserLeaveHint. */
    public static void onUserLeaveHint(Activity activity) {
        try {
            if (activity == null || !supported(activity)
                    || activity.isInPictureInPictureMode()
                    || !freshPlaying()) {
                return;
            }
            activity.enterPictureInPictureMode(params());
        } catch (Throwable ignored) {}
    }

    /**
     * MainActivity.onBackPressed: returns true when PiP was
     * entered instead of leaving. Only at a playing watch page
     * whose WebView has no back history of its own.
     */
    public static boolean onBack(Activity activity) {
        try {
            if (activity == null || !supported(activity)
                    || activity.isInPictureInPictureMode()
                    || !freshPlaying() || !watchPage) {
                return false;
            }
            for (WebView wv : webViews(activity)) {
                if (wv.isShown() && wv.canGoBack()) return false;
            }
            return activity.enterPictureInPictureMode(params());
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** MainActivity.onPictureInPictureModeChanged. */
    public static void onModeChanged(Activity activity,
                                     boolean isInPip,
                                     Configuration newConfig) {
        try {
            inPip = isInPip;
            CcSyncHook.setPipHidden(isInPip);
            if (isInPip) {
                FlameHook.stop();
                start();
                if (activity != null) {
                    for (WebView wv : webViews(activity)) {
                        try {
                            wv.onResume();
                            wv.evaluateJavascript(PLAY_JS, null);
                        } catch (Throwable ignored) {}
                    }
                }
            } else {
                // Back to full UI: overlays restart via onResume.
                handler.postDelayed(new Runnable() {
                    @Override public void run() {
                        try { FlameHook.start(); }
                        catch (Throwable ignored) {}
                        try { CcSyncHook.start(); }
                        catch (Throwable ignored) {}
                    }
                }, 800L);
            }
        } catch (Throwable ignored) {}
    }

    static List<WebView> webViews(Activity activity) {
        List<WebView> out = new ArrayList<>();
        try {
            collect(activity.getWindow().getDecorView(), out);
        } catch (Throwable ignored) {}
        return out;
    }

    private static void collect(View view, List<WebView> out) {
        if (view instanceof WebView) out.add((WebView) view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), out);
            }
        }
    }
}
