package com.hamza.gotube.mod;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import java.util.ArrayList;
import java.util.List;

/** Pauses Shorts playback when the user leaves the app (MainActivity.onStop). */
public final class PauseHook {
    private PauseHook() {}

    private static void collect(View v, List<WebView> out) {
        if (v instanceof WebView) out.add((WebView) v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out);
        }
    }

    public static void onAppStop(Activity act) {
        try {
            if (PipHook.inPip) return; // PiP playback continues
            List<WebView> views = new ArrayList<>();
            collect(act.getWindow().getDecorView(), views);
            for (WebView wv : views) {
                String url = wv.getUrl();
                if (url != null && url.contains("/shorts/")) {
                    wv.evaluateJavascript(
                        "(function(){var vs=document.querySelectorAll('video');"
                        + "for(var i=0;i<vs.length;i++){try{vs[i].pause();}catch(e){}}"
                        + "try{var p=document.getElementById('movie_player');"
                        + "if(p&&p.pauseVideo)p.pauseVideo();}catch(e){}})()",
                        null);
                    wv.onPause();
                }
            }
        } catch (Throwable ignored) {}
    }

    public static void onAppStart(Activity act) {
        try {
            List<WebView> views = new ArrayList<>();
            collect(act.getWindow().getDecorView(), views);
            for (WebView wv : views) {
                String url = wv.getUrl();
                if (url != null && url.contains("/shorts/")) wv.onResume();
            }
        } catch (Throwable ignored) {}
    }
}
