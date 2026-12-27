package com.hamza.gotube.mod;

import android.app.Activity;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Fix (GoTube 1.6): after adding a word to AnkiDroid and returning to the
 * video, the sound stopped. On return we now:
 *   - WebView.onResume() for every WebView (not only Shorts),
 *   - request audio focus back (AnkiDroid/TTS may have taken it),
 *   - resume the player/video and restore mute/volume, but only when the
 *     playback-intent tracker (YtAdBlockHook) says the user had it playing,
 *     so a video the user paused themselves is not restarted.
 * Shorts keep their previous behaviour (pause on leaving, no auto-resume).
 */
public final class ResumeHook {
    private ResumeHook() {}

    private static WeakReference<Activity> activityRef;
    private static AudioFocusRequest focusRequest;

    private static final String RESUME_JS =
            "(function(){try{window.__gtLeaving=false;"
            + "if(!window.__gtIntent)return;"
            + "var vs=document.querySelectorAll('video');"
            + "for(var i=0;i<vs.length;i++){var v=vs[i];"
            + "try{if(v.muted&&window.__gtMuted===false)v.muted=false;"
            + "if(window.__gtVol>0&&v.volume===0)v.volume=window.__gtVol;"
            + "if(v.paused&&!v.ended){var p=v.play();if(p&&p.catch)p.catch(function(){});}"
            + "}catch(e){}}"
            + "try{var mp=document.getElementById('movie_player');"
            + "if(mp&&mp.playVideo)mp.playVideo();}catch(e){}"
            + "}catch(e){}})();";

    private static final String LEAVING_JS =
            "(function(){try{window.__gtLeaving=true;}catch(e){}})();";

    public static void init(Activity activity) {
        if (activity == null) return;
        activityRef = new WeakReference<>(activity);
        FeedbackHook.appContext = activity.getApplicationContext();
    }

    /** MainActivity.onPause: mark leaving so tracker keeps user intent. */
    public static void onPause(Activity activity) {
        init(activity);
        for (WebView wv : webViews(activity)) {
            try { wv.evaluateJavascript(LEAVING_JS, null); } catch (Throwable ignored) {}
        }
    }

    /** MainActivity.onResume: resume video+sound if it was playing. */
    public static void onResume(Activity activity) {
        init(activity);
        schedule(350);
        schedule(1200);
    }

    /** After an in-app Anki/favourite add completes (dialog may still be open). */
    public static void resumeNow() {
        schedule(500);
        schedule(1500);
    }

    private static void schedule(long delayMs) {
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() { resumeAll(); }
        }, delayMs);
    }

    private static void resumeAll() {
        Activity activity = activityRef == null ? null : activityRef.get();
        if (activity == null || activity.isFinishing()) return;
        requestAudioFocus(activity);
        for (WebView wv : webViews(activity)) {
            try {
                String url = wv.getUrl();
                if (url != null && url.contains("/shorts/")) continue;
                wv.onResume();
                // Ensure tracker/pruning exist even on pages loaded earlier,
                // then resume if the user had playback running.
                YtAdBlockHook.install(wv);
                wv.evaluateJavascript(RESUME_JS, null);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void requestAudioFocus(Context context) {
        try {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build();
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(false)
                    .build();
            am.requestAudioFocus(focusRequest);
        } catch (Throwable ignored) {
        }
    }

    private static List<WebView> webViews(Activity activity) {
        List<WebView> out = new ArrayList<>();
        try {
            collect(activity.getWindow().getDecorView(), out);
        } catch (Throwable ignored) {
        }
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
