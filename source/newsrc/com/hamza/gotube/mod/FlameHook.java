package com.hamza.gotube.mod;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.widget.FrameLayout;
import android.webkit.WebView;

import java.util.ArrayList;
import java.util.List;

/**
 * Duolingo-style streak flame pill over the YouTube interface
 * (GoTube 1.9): a native overlay added to the activity decor view,
 * top-left just below YouTube's app bar so it does not cover the
 * search/profile buttons. Orange gradient with a soft glow when
 * today is done; dim grey with «أكمل اليوم» and a gentle pulse
 * when the streak is at risk; grey «ابدأ اليوم» at zero. Tapping
 * opens the streak details dialog. The pill only shows while a
 * youtube.com WebView is visible and hides in fullscreen video
 * and Shorts (own WebView detection; no CC-sync dependency in
 * 1.9.2 bisect build). The drawer streak
 * line/button from 1.8 stays as well.
 */
public final class FlameHook {
    private FlameHook() {}

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static FlameView pill;
    private static String lastText;
    private static int lastStyle = -1;
    private static boolean running = false;

    private static int failures = 0;
    private static boolean disabled = false;

    static void start() {
        try {
            if (running || disabled) return;
            running = true;
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, 700L);
        } catch (Throwable ignored) { running = false; }
    }

    static void stop() {
        try {
            running = false;
            handler.removeCallbacks(tick);
            hide();
        } catch (Throwable ignored) {}
    }

    /** Immediate refresh after a learning action. */
    static void refresh() {
        try { handler.post(new Runnable() {
            @Override public void run() {
                try { update(); } catch (Throwable ignored) {}
            }
        }); } catch (Throwable ignored) {}
    }

    private static final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            try { update(); failures = 0; }
            catch (Throwable ignored) {
                if (++failures >= 5) { disabled = true; stop(); return; }
            }
            if (running) handler.postDelayed(this, 1000L);
        }
    };

    private static void update() {
        Activity activity = StreakHook.activityRef.get();
        Context ctx = FeedbackHook.appContext;
        if (activity == null || activity.isFinishing() || ctx == null
                || PipHook.inPip
                || (android.os.Build.VERSION.SDK_INT >= 24
                        && activity.isInPictureInPictureMode())
                || !youtubeVisible(activity) || fullscreen(activity)) {
            hide();
            return;
        }
        SharedPreferences p = StreakHook.prefs(ctx);
        int streak = StreakHook.displayStreak(p);
        boolean done = StreakHook.todayDone(p);
        boolean risk = StreakHook.atRisk(p);
        final String text;
        final int style; // 0 zero, 1 done, 2 at risk
        if (done && streak > 0) {
            text = streak + "|";
            style = 1;
        } else if (risk) {
            text = streak + "|أكمل اليوم";
            style = 2;
        } else {
            text = "0|ابدأ اليوم";
            style = 0;
        }
        FlameView view = ensurePill(activity);
        if (view == null) return;
        if (!text.equals(lastText)) {
            String[] parts = text.split("\\|", -1);
            view.setData(parts[0], parts.length > 1 ? parts[1] : "");
            lastText = text;
        }
        if (style != lastStyle) {
            applyStyle(view, style);
            lastStyle = style;
        }
        if (view.getVisibility() != View.VISIBLE) {
            view.setVisibility(View.VISIBLE);
        }
        view.bringToFront();
    }

    /** True while a youtube.com WebView (not Shorts) is shown. */
    private static boolean youtubeVisible(Activity activity) {
        try {
            List<WebView> out = new ArrayList<>();
            collect(activity.getWindow().getDecorView(), out);
            for (WebView wv : out) {
                String url = wv.getUrl();
                if (wv.isShown() && url != null
                        && (url.contains("youtube.com")
                                || url.contains("youtu.be"))
                        && !url.contains("/shorts/")) {
                    return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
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

    private static boolean fullscreen(Activity activity) {
        try {
            int flags = activity.getWindow().getAttributes().flags;
            if ((flags & android.view.WindowManager.LayoutParams
                    .FLAG_FULLSCREEN) != 0) return true;
            int vis = activity.getWindow().getDecorView()
                    .getSystemUiVisibility();
            return (vis & View.SYSTEM_UI_FLAG_FULLSCREEN) != 0
                    && (vis & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) != 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static FlameView ensurePill(final Activity activity) {
        if (pill != null && pill.getParent() != null) return pill;
        try {
            ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
            FlameView view = new FlameView(activity);
            view.setContentDescription("الستريك — اضغط للتفاصيل");
            view.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try { StreakHook.openDetails(); }
                    catch (Throwable ignored) {}
                }
            });
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.LEFT);
            lp.leftMargin = dp(activity, 12);
            // Below the status bar + YouTube app bar (~56dp), clear of
            // the search/profile buttons at the top end.
            lp.topMargin = statusBarHeight(activity) + dp(activity, 62);
            decor.addView(view, lp);
            pill = view;
            lastText = null;
            lastStyle = -1;
            return view;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void applyStyle(FlameView view, int style) {
        view.setStyle(style);
        view.clearAnimation();
        if (style == 2) {
            AlphaAnimation pulse = new AlphaAnimation(1f, 0.72f);
            pulse.setDuration(800L);
            pulse.setRepeatMode(Animation.REVERSE);
            pulse.setRepeatCount(Animation.INFINITE);
            view.startAnimation(pulse);
        } else {
            view.setAlpha(1f);
        }
    }

    private static void hide() {
        try {
            if (pill != null && pill.getVisibility() != View.GONE) {
                pill.clearAnimation();
                pill.setVisibility(View.GONE);
                lastStyle = -1;
            }
        } catch (Throwable ignored) {}
    }

    private static int dp(Context ctx, int value) {
        return Math.round(value
                * ctx.getResources().getDisplayMetrics().density);
    }

    private static int statusBarHeight(Activity activity) {
        int id = activity.getResources().getIdentifier(
                "status_bar_height", "dimen", "android");
        return id > 0
                ? activity.getResources().getDimensionPixelSize(id)
                : dp(activity, 24);
    }

    /**
     * Duolingo-style streak widget (2.0): white rounded pill with a
     * hand-drawn orange/yellow gradient flame and a bold count,
     * subtle border and shadow. Grey flame + grey count when today
     * is not done yet (frozen/at-risk), like Duolingo.
     */
    static final class FlameView extends View {
        private String count = "0";
        private String label = "";
        private int style = 0;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        FlameView(Context ctx) {
            super(ctx);
            setElevation(dp(ctx, 6));
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        }

        void setData(String count, String label) {
            this.count = count;
            this.label = label == null ? "" : label;
            requestLayout();
            invalidate();
        }

        void setStyle(int style) {
            this.style = style;
            invalidate();
        }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            Context ctx = getContext();
            textPaint.setTextSize(dp(ctx, 17));
            float countW = textPaint.measureText(count);
            float labelW = 0f;
            if (!label.isEmpty()) {
                textPaint.setTextSize(dp(ctx, 12));
                labelW = textPaint.measureText(label) + dp(ctx, 6);
            }
            int w = dp(ctx, 12) + dp(ctx, 22) + dp(ctx, 5)
                    + (int) Math.ceil(countW + labelW) + dp(ctx, 14);
            int h = dp(ctx, 38);
            setMeasuredDimension(w, h);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            Context ctx = getContext();
            float w = getWidth();
            float h = getHeight();
            boolean done = style == 1;
            // Pill surface + border (Duolingo widget look).
            RectF pillRect = new RectF(dp(ctx, 1), dp(ctx, 1),
                    w - dp(ctx, 1), h - dp(ctx, 1));
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(done ? Color.WHITE
                    : Color.argb(242, 245, 245, 247));
            canvas.drawRoundRect(pillRect, h / 2f, h / 2f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(ctx, 2));
            paint.setColor(done ? Color.rgb(255, 200, 120)
                    : Color.rgb(210, 210, 216));
            canvas.drawRoundRect(pillRect, h / 2f, h / 2f, paint);
            paint.setStyle(Paint.Style.FILL);

            drawFlame(canvas, dp(ctx, 11), dp(ctx, 6),
                    dp(ctx, 22), dp(ctx, 26), done);

            float x = dp(ctx, 11) + dp(ctx, 22) + dp(ctx, 5);
            float baseline = h / 2f + dp(ctx, 6);
            textPaint.setTextSize(dp(ctx, 17));
            textPaint.setColor(done ? Color.rgb(255, 130, 0)
                    : Color.rgb(150, 150, 158));
            canvas.drawText(count, x, baseline, textPaint);
            x += textPaint.measureText(count);
            if (!label.isEmpty()) {
                textPaint.setTextSize(dp(ctx, 12));
                textPaint.setColor(Color.rgb(140, 140, 148));
                canvas.drawText(label, x + dp(ctx, 6),
                        h / 2f + dp(ctx, 4), textPaint);
            }
        }

        private void drawFlame(Canvas canvas, float left, float top,
                               float fw, float fh, boolean lit) {
            // Outer flame: teardrop with a hooked tip.
            Path outer = new Path();
            outer.moveTo(left + fw * 0.52f, top);
            outer.cubicTo(left + fw * 0.60f, top + fh * 0.28f,
                    left + fw * 0.98f, top + fh * 0.42f,
                    left + fw * 0.94f, top + fh * 0.68f);
            outer.cubicTo(left + fw * 0.90f, top + fh * 0.92f,
                    left + fw * 0.72f, top + fh,
                    left + fw * 0.50f, top + fh);
            outer.cubicTo(left + fw * 0.26f, top + fh,
                    left + fw * 0.06f, top + fh * 0.88f,
                    left + fw * 0.08f, top + fh * 0.64f);
            outer.cubicTo(left + fw * 0.10f, top + fh * 0.44f,
                    left + fw * 0.34f, top + fh * 0.34f,
                    left + fw * 0.40f, top + fh * 0.16f);
            outer.cubicTo(left + fw * 0.44f, top + fh * 0.30f,
                    left + fw * 0.50f, top + fh * 0.34f,
                    left + fw * 0.52f, top);
            outer.close();
            if (lit) {
                paint.setShader(new LinearGradient(
                        left, top, left, top + fh,
                        new int[]{Color.rgb(255, 200, 0),
                                Color.rgb(255, 140, 0),
                                Color.rgb(255, 87, 34)},
                        null, Shader.TileMode.CLAMP));
            } else {
                paint.setShader(null);
                paint.setColor(Color.rgb(196, 196, 202));
            }
            canvas.drawPath(outer, paint);
            paint.setShader(null);
            // Inner flame.
            Path inner = new Path();
            float iw = fw * 0.46f;
            float ih = fh * 0.52f;
            float il = left + (fw - iw) / 2f;
            float it = top + fh - ih - dp(getContext(), 2);
            inner.moveTo(il + iw * 0.5f, it);
            inner.cubicTo(il + iw * 0.95f, it + ih * 0.45f,
                    il + iw * 0.92f, it + ih * 0.78f,
                    il + iw * 0.5f, it + ih);
            inner.cubicTo(il + iw * 0.08f, it + ih * 0.78f,
                    il + iw * 0.05f, it + ih * 0.45f,
                    il + iw * 0.5f, it);
            inner.close();
            paint.setColor(lit ? Color.rgb(255, 224, 130)
                    : Color.rgb(222, 222, 226));
            canvas.drawPath(inner, paint);
        }
    }
}
