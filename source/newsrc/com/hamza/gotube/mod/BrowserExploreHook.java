package com.hamza.gotube.mod;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;

import androidx.compose.material3.AndroidMenu_androidKt;
import androidx.compose.runtime.Composer;

import java.util.Locale;

import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function2;

/**
 * «🧭 استكشاف Explore» item inside the series browser's
 * three-dot (⋮) menu (GoTube 2.2). Adapted from the user's
 * BrowserExploreHook draft per their correction: NOT a floating
 * button — the entry lives in the existing DropdownMenu.
 *
 * Injected by one read-only smali invoke at the start of the
 * menu content lambda in SeriesBrowserKt (composer register
 * only read, no live register written). Tapping finds the
 * current visible non-YouTube WebView URL in the activity and
 * opens ExploreActivity with it as the "url" extra (dual
 * subtitles + page translation); if none, opens Explore home.
 * Host check is exact-or-subdomain (m.youtube.com excluded,
 * evil-youtube.com not treated as YouTube), null-host safe.
 */
public final class BrowserExploreHook {
    private BrowserExploreHook() {}

    public static void menuItem(Composer composer) {
        try {
            AndroidMenu_androidKt.DropdownMenuItem(
                    new Function2() {
                        public Object invoke(Object c, Object changed) {
                            ComposeUi.text("🧭 استكشاف Explore", (Composer) c);
                            return Unit.INSTANCE;
                        }
                    },
                    new Function0() {
                        public Object invoke() {
                            open();
                            return Unit.INSTANCE;
                        }
                    },
                    null, null, null, true, null, null, null,
                    composer, 0, 0x1fc);
        } catch (Throwable ignored) {}
    }

    private static void open() {
        Activity a = StreakHook.activityRef.get();
        if (a == null || a.isFinishing() || a instanceof ExploreActivity) return;
        try {
            Intent intent = new Intent(a, ExploreActivity.class);
            String url = findUrl(a.getWindow().getDecorView());
            if (url != null) intent.putExtra("url", url);
            a.startActivity(intent);
        } catch (Throwable ignored) {}
    }

    /** First visible web page that is not YouTube. */
    private static String findUrl(View view) {
        if (!view.isShown()) return null;
        if (view instanceof WebView) {
            String u = ((WebView) view).getUrl();
            if (u == null || !u.startsWith("http")) return null;
            String host = Uri.parse(u).getHost();
            if (host == null) return null;
            host = host.toLowerCase(Locale.ROOT);
            if (isHostOrSubdomain(host, "youtube.com")
                    || isHostOrSubdomain(host, "youtu.be")
                    || isHostOrSubdomain(host, "youtube-nocookie.com")) {
                return null;
            }
            return u;
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                String u = findUrl(g.getChildAt(i));
                if (u != null) return u;
            }
        }
        return null;
    }

    private static boolean isHostOrSubdomain(String host, String domain) {
        return host.equals(domain) || host.endsWith("." + domain);
    }
}
