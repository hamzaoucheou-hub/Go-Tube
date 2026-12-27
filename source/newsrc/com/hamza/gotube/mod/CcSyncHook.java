package com.hamza.gotube.mod;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import androidx.compose.runtime.Composer;
import androidx.compose.runtime.MutableState;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import kotlin.Unit;
import kotlin.jvm.functions.Function1;

/**
 * Bidirectional CC sync between YouTube's own captions and GoTube's
 * dual subtitles (GoTube 1.9).
 *
 * YouTube -> app: a 1s poller evaluates JS in visible youtube.com
 * WebViews reading the player caption state (subtitles-button
 * aria-pressed, player getOption('captions','track'), rendered
 * caption window). Transitions and (2.0) the initial state of a
 * newly opened video are acted on; when the user turns YouTube CC off, the
 * app lines hide (gate() below, read from showOriginal/
 * showTranslation), and turning it back on brings them back.
 *
 * App -> YouTube: the same poller watches the captured
 * DualSubUiState; when the user sets both subtitle lines to
 * «بدون» (NEVER/NEVER) or closes subtitles, JS turns YouTube CC
 * off, and reopening a line turns it back on (restoring the last
 * caption track the JS remembered, or clicking the CC button).
 *
 * A guard timestamp suppresses reacting to our own JS toggle, and
 * the app-side signal (visibility prefs/state) is separate from the
 * gate flag, so the two directions cannot loop.
 *
 * Settings toggle «مزامنة CC مع يوتيوب» (default ON) is injected
 * under the caption-visibility settings. Turning it off restores
 * the app subtitles immediately.
 *
 * Limits (best-effort): Shorts has no CC button to sync; on the
 * mobile web player the caption state is inferred from the CC
 * button / player API / rendered captions. 2.0 also applies the
 * initial state of a newly opened video.
 */
public final class CcSyncHook {
    private CcSyncHook() {}

    private static final String PREFS = "gotube_prefs";
    private static final String KEY = "cc_sync";
    private static final long TICK_MS = 500L;
    private static final long GUARD_MS = 3000L;

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static boolean running = false;

    /** App subtitles allowed by YouTube CC state (snapshot state so
     *  composables reading showOriginal/showTranslation recompose). */
    private static final MutableState<Boolean> allowed = newState(true);
    private static MutableState<Boolean> syncState;

    private static volatile Object lastState; // DualSubUiState
    private static String lastYtCc;           // "1" / "0" / null
    private static boolean lastAd = false;
    private static String lastPath;
    private static Boolean lastAppOff;
    private static long guardUntil = 0L;
    static volatile boolean ytFullscreen = false;
    static volatile boolean ytShorts = false;
    static volatile boolean ytVisible = false;
    static volatile boolean pipHidden = false;

    static void setPipHidden(boolean hidden) {
        pipHidden = hidden;
        // Force recomposition of caption visibility readers.
        try {
            if (allowed != null) {
                boolean v = allowed.getValue().booleanValue();
                allowed.setValue(Boolean.valueOf(!v));
                allowed.setValue(Boolean.valueOf(v));
            }
        } catch (Throwable ignored) {}
    }

    // ------------------------------------------------------------------
    // Gate used by CaptionVisibilityKt.showOriginal/showTranslation
    // ------------------------------------------------------------------

    public static boolean gate(Object state, boolean visible) {
        try {
            if (state != null) lastState = state;
            if (!visible || pipHidden) return false;
            return allowed == null
                    || allowed.getValue().booleanValue();
        } catch (Throwable ignored) {
            return visible;
        }
    }

    @SuppressWarnings("unchecked")
    private static MutableState<Boolean> newState(boolean value) {
        try {
            Class<?> kt = Class.forName(
                    "androidx.compose.runtime.SnapshotStateKt");
            Class<?> policy = Class.forName(
                    "androidx.compose.runtime.SnapshotMutationPolicy");
            Method m = kt.getMethod("mutableStateOf$default",
                    Object.class, policy, int.class, Object.class);
            return (MutableState<Boolean>) m.invoke(null,
                    Boolean.valueOf(value), null,
                    Integer.valueOf(2), null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static boolean syncEnabled(Context ctx) {
        try {
            if (ctx == null) return true;
            return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getBoolean(KEY, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static void setAllowed(boolean value) {
        try {
            if (allowed != null
                    && allowed.getValue().booleanValue() != value) {
                allowed.setValue(Boolean.valueOf(value));
            }
        } catch (Throwable ignored) {}
    }

    // ------------------------------------------------------------------
    // Settings row: «مزامنة CC مع يوتيوب»
    // ------------------------------------------------------------------

    public static void settingsRow(Composer composer) {
        try {
            final Context ctx = FeedbackHook.appContext;
            if (syncState == null) {
                syncState = newState(syncEnabled(ctx));
            }
            boolean checked = syncState == null
                    ? syncEnabled(ctx)
                    : syncState.getValue().booleanValue();
            Class<?> kt = Class.forName(
                    "com.kienhoang.dualsubreplay.ui.SubtitleSettingsDialogKt");
            Method row = kt.getMethod("SettingsSwitchRow",
                    String.class, String.class, boolean.class,
                    Function1.class, String.class, boolean.class,
                    Composer.class, int.class, int.class);
            row.invoke(null,
                    "مزامنة CC مع يوتيوب",
                    "إيقاف CC الأصلي في يوتيوب يخفي ترجمة التطبيق، "
                            + "وتشغيله يعيدها، والعكس عند إخفاء أسطر "
                            + "الترجمة من إعدادات التطبيق.",
                    Boolean.valueOf(checked),
                    new Function1() {
                        public Object invoke(Object value) {
                            boolean on = Boolean.TRUE.equals(value);
                            if (syncState != null) {
                                syncState.setValue(Boolean.valueOf(on));
                            }
                            Context c = FeedbackHook.appContext;
                            if (c != null) {
                                c.getSharedPreferences(PREFS,
                                                Context.MODE_PRIVATE)
                                        .edit().putBoolean(KEY, on).apply();
                            }
                            if (!on) setAllowed(true);
                            lastYtCc = null;
                            lastAppOff = null;
                            return Unit.INSTANCE;
                        }
                    },
                    "gotube_cc_sync", Boolean.TRUE, composer,
                    Integer.valueOf(0), Integer.valueOf(0));
        } catch (Throwable ignored) {}
    }

    // ------------------------------------------------------------------
    // Poller
    // ------------------------------------------------------------------

    private static int failures = 0;
    private static boolean disabled = false;

    static void start() {
        try {
            if (running || disabled) return;
            running = true;
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, 600L);
        } catch (Throwable ignored) { running = false; }
    }

    static void stop() {
        try {
            running = false;
            handler.removeCallbacks(tick);
            ytVisible = false;
        } catch (Throwable ignored) {}
    }

    // 2.0 detection fix: the CC button state is authoritative.
    // In 1.9 getOption('captions','track') ran AFTER aria-pressed
    // and unconditionally set cc='1' whenever a track object
    // existed -- on the mobile player the selected track persists
    // after the user turns CC off, so "off" was always overwritten
    // back to "on" and app subtitles never hid. Now: aria-pressed /
    // aria-checked first, then button label/class, then a visible
    // rendered caption window, and the track object only as a
    // last-resort "unknown" (never proof of on by itself; an empty
    // track {} is proof of off).
    private static final String STATE_JS =
            "(function(){try{"
            + "var p=document.querySelector('#movie_player')"
            + "||document.querySelector('.html5-video-player');"
            + "var cc='u';"
            + "var b=document.querySelector('.ytp-subtitles-button')"
            + "||document.querySelector('.ytmClosedCaptioningButtonButton')"
            + "||document.querySelector('[class*=\\\"ClosedCaptioningButton\\\"]')"
            + "||document.querySelector('button[aria-label*=\\\"caption\\\" i]')"
            + "||document.querySelector('button[aria-label*=\\\"subtitle\\\" i]');"
            + "if(b){var ap=b.getAttribute('aria-pressed');"
            + "if(ap===null)ap=b.getAttribute('aria-checked');"
            + "if(ap==='true')cc='1';else if(ap==='false')cc='0';"
            + "if(cc==='u'){var lb=(b.getAttribute('aria-label')||'')"
            + ".toLowerCase();"
            + "if(lb.indexOf('turn off')>=0||lb.indexOf('disable')>=0"
            + "||lb.indexOf('hide caption')>=0)cc='1';"
            + "else if(lb.indexOf('turn on')>=0||lb.indexOf('enable')>=0"
            + "||lb.indexOf('show caption')>=0)cc='0';}"
            + "if(cc==='u'&&b.className&&typeof b.className==='string'"
            + "&&b.className.indexOf('ytp-subtitles-button-active')>=0)"
            + "cc='1';}"
            + "if(cc==='u'&&p){"
            + "var w=document.querySelector('.ytp-caption-window-container')"
            + "||document.querySelector('.caption-window')"
            + "||document.querySelector('.ytp-caption-segment');"
            + "if(w&&w.offsetParent!==null&&w.textContent"
            + "&&w.textContent.trim())cc='1';}"
            + "if(p&&p.getOption){try{var t=p.getOption('captions','track');"
            + "if(t&&(t.languageCode||t.name)){window.__gotubeCcTrack=t;"
            + "if(cc==='u'&&window.__gotubeCcWasOn)cc='1';}"
            + "else if(cc==='u')cc='0';}catch(e){}}"
            + "if(cc==='1')window.__gotubeCcWasOn=true;"
            + "else if(cc==='0')window.__gotubeCcWasOn=false;"
            + "var fs=document.fullscreenElement?'1':'0';"
            + "var sh=location.pathname.indexOf('/shorts/')===0?'1':'0';"
            // Upstream Linami 1.13.2 (#556): report ad state so
            // caption state is re-read from scratch after an ad.
            + "var ad=(p&&p.classList&&p.classList.contains('ad-showing'))"
            + "||document.querySelector('.ytp-ad-player-overlay')?'1':'0';"
            + "var vid='';try{vid=new URLSearchParams(location.search)"
            + ".get('v')||'';}catch(e){}"
            + "return cc+fs+sh+ad+'|'+location.pathname+'|'+vid;"
            + "}catch(e){return 'u000||';}})()";

    private static String toggleJs(boolean on) {
        return "(function(){try{"
                + "var p=document.querySelector('#movie_player')"
                + "||document.querySelector('.html5-video-player');"
                + "if(!p)return 'no';"
                + "var want=" + (on ? "true" : "false") + ";"
                + "var b=document.querySelector('.ytp-subtitles-button,"
                + ".ytmClosedCaptioningButtonButton,"
                + "[class*=\"ClosedCaptioningButton\"]');"
                + "var cur=null;"
                + "if(b){var ap=b.getAttribute('aria-pressed');"
                + "if(ap==='true')cur=true;else if(ap==='false')cur=false;}"
                + "if(cur===null&&p.getOption){try{"
                + "var t=p.getOption('captions','track');"
                + "cur=!!(t&&(t.languageCode||t.name));"
                + "if(cur)window.__gotubeCcTrack=t;}catch(e){}}"
                + "if(cur===want)return 'same';"
                + "if(p.setOption){try{"
                + "if(want){var tr=window.__gotubeCcTrack;"
                + "if(!tr&&p.getOption){var list="
                + "p.getOption('captions','tracklist');"
                + "if(list&&list.length)tr=list[0];}"
                + "if(tr){p.setOption('captions','track',tr);"
                + "return 'set';}}"
                + "else{p.setOption('captions','track',{});"
                + "return 'set';}}catch(e){}}"
                + "if(b){b.click();return 'click';}"
                + "return 'none';"
                + "}catch(e){return 'err';}})()";
    }

    private static final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            try {
                poll();
                failures = 0;
            } catch (Throwable ignored) {
                // Crash guard: disable for the session after repeats.
                if (++failures >= 5) { disabled = true; stop(); return; }
            }
            if (running) handler.postDelayed(this, TICK_MS);
        }
    };

    private static void poll() {
        Activity activity = StreakHook.activityRef.get();
        Context ctx = FeedbackHook.appContext;
        if (activity == null || activity.isFinishing() || ctx == null) {
            ytVisible = false;
            return;
        }
        List<WebView> tubes = new ArrayList<>();
        for (WebView wv : webViews(activity)) {
            String url = wv.getUrl();
            if (wv.isShown() && url != null
                    && (url.contains("youtube.com")
                            || url.contains("youtu.be"))) {
                tubes.add(wv);
            }
        }
        ytVisible = !tubes.isEmpty();
        if (tubes.isEmpty()) {
            ytFullscreen = false;
            ytShorts = false;
            lastPath = null;
            lastYtCc = null;
            if (!pipHidden) setAllowed(true);
            return;
        }
        final boolean sync = syncEnabled(ctx);
        for (final WebView wv : tubes) {
            try {
                wv.evaluateJavascript(STATE_JS, new ValueCallback<String>() {
                    @Override public void onReceiveValue(String value) {
                        try { onYtState(wv, value, sync); }
                        catch (Throwable ignored) {}
                    }
                });
            } catch (Throwable ignored) {}
        }
        if (sync) checkAppSide(tubes);
    }

    private static void onYtState(WebView wv, String raw, boolean sync) {
        if (raw == null) return;
        String v = raw.replace("\"", "").trim();
        if (v.length() < 3) return;
        String cc = v.substring(0, 1);
        ytFullscreen = v.charAt(1) == '1';
        ytShorts = v.charAt(2) == '1';
        boolean ad = v.length() > 3 && v.charAt(3) == '1';
        String path = v.length() > 5 ? v.substring(5) : ""; // path|vid
        if (!sync || ytShorts) return;
        // Captions restart right after an ad (upstream #556):
        // state read during the ad may belong to the ad, so
        // forget it and re-apply the video's own CC state.
        if (lastAd && !ad) lastYtCc = null;
        lastAd = ad;
        if (ad) return;
        if (!path.equals(lastPath)) {
            // New video (2.0): apply its initial CC state too, so
            // entering a video with YouTube CC off hides the app
            // subtitles immediately, and CC on shows them.
            lastPath = path;
            lastYtCc = "u".equals(cc) ? null : cc;
            if (!"u".equals(cc)
                    && System.currentTimeMillis() >= guardUntil) {
                setAllowed("1".equals(cc));
            }
            return;
        }
        if ("u".equals(cc)) return;
        if (lastYtCc == null) {
            lastYtCc = cc;
            if (System.currentTimeMillis() >= guardUntil) {
                setAllowed("1".equals(cc));
            }
            return;
        }
        if (!cc.equals(lastYtCc)) {
            lastYtCc = cc;
            if (System.currentTimeMillis() < guardUntil) return;
            setAllowed("1".equals(cc));
        }
    }

    private static void checkAppSide(List<WebView> tubes) {
        Object state = lastState;
        if (state == null) return;
        try {
            String original = enumName(state, "getOriginalVisibility");
            String translated = enumName(state, "getTranslatedVisibility");
            boolean closed = Boolean.TRUE.equals(
                    call(state, "getSubtitlesClosedByUser"));
            boolean appOff = closed
                    || ("NEVER".equals(original)
                            && "NEVER".equals(translated));
            boolean apply = lastAppOff == null
                    ? appOff
                    : appOff != lastAppOff.booleanValue();
            if (apply) {
                lastAppOff = Boolean.valueOf(appOff);
                guardUntil = System.currentTimeMillis() + GUARD_MS;
                setAllowed(!appOff);
                String js = toggleJs(!appOff);
                for (WebView wv : tubes) {
                    try {
                        wv.evaluateJavascript(js, null);
                    } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable ignored) {}
    }

    private static Object call(Object target, String method) throws Exception {
        return target.getClass().getMethod(method).invoke(target);
    }

    private static String enumName(Object target, String method)
            throws Exception {
        Object value = call(target, method);
        return value == null ? "" : ((Enum<?>) value).name();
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
