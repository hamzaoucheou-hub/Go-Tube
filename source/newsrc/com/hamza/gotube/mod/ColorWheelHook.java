package com.hamza.gotube.mod;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.SweepGradient;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.compose.material3.ButtonKt;
import androidx.compose.runtime.Composer;
import java.lang.ref.WeakReference;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function3;

/** Color wheel for GoTube accent color. Saved as custom:FFRRGGBB in app_theme_accent. */
public final class ColorWheelHook {
    private static WeakReference<Context> ctxRef = new WeakReference<>(null);
    private static long lastLavenderTap = 0L;

    private ColorWheelHook() {}

    public static void init(Context ctx) {
        if (ctx != null) ctxRef = new WeakReference<>(ctx);
    }

    private static Activity activityOf(Context c) {
        while (c instanceof ContextWrapper) {
            if (c instanceof Activity) return (Activity) c;
            c = ((ContextWrapper) c).getBaseContext();
        }
        return null;
    }

    /**
     * Called from swatch click lambda with the tapped option key.
     * Returns true if the tap was consumed by opening the wheel.
     * Logic: tapping "lavender" when it is already the selected accent opens the wheel,
     * so the lavender preset itself is not lost.
     */
    public static boolean onSwatchTap(String optionKey) {
        try {
            Context ctx = ctxRef.get();
            if (ctx == null || !"lavender".equals(optionKey)) return false;
            SharedPreferences prefs = ctx.getSharedPreferences("dual_sub_preferences", Context.MODE_PRIVATE);
            String current = prefs.getString("app_theme_accent", "cyan");
            long now = System.currentTimeMillis();
            boolean alreadyLavender = "lavender".equals(current);
            boolean doubleTap = now - lastLavenderTap < 600;
            lastLavenderTap = now;
            if (alreadyLavender || doubleTap) {
                open(ctx, optionFor("theme_accent"));
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    /** One color option in the Colors & theme screen. */
    private static final class Option {
        final String prefKey;
        final String title;
        final int defaultArgb;
        final String neutralKey;
        final String neutralLabel;
        Option(String prefKey, String title, int defaultArgb, String neutralKey, String neutralLabel) {
            this.prefKey = prefKey;
            this.title = title;
            this.defaultArgb = defaultArgb;
            this.neutralKey = neutralKey;
            this.neutralLabel = neutralLabel;
        }
    }

    private static Option optionFor(String testTagPrefix) {
        if (testTagPrefix == null) return null;
        switch (testTagPrefix) {
            case "original_color":
                return new Option("subtitle_original_color", "\u0644\u0648\u0646 \u0627\u0644\u062A\u0631\u062C\u0645\u0629 \u0627\u0644\u0623\u0635\u0644\u064A\u0629",
                        0xFFF3FAFA, "ice_white", "\u0623\u0628\u064A\u0636");
            case "translated_color":
                return new Option("subtitle_translated_color", "\u0644\u0648\u0646 \u0627\u0644\u062A\u0631\u062C\u0645\u0629 \u0627\u0644\u0645\u062A\u0631\u062C\u0645\u0629",
                        0xFFF3FAFA, "ice_white", "\u0623\u0628\u064A\u0636");
            case "highlight_color":
                return new Option("subtitle_highlight_color", "\u062A\u0645\u064A\u064A\u0632 \u0627\u0644\u0643\u0644\u0645\u0629 \u0627\u0644\u0645\u0646\u0637\u0648\u0642\u0629",
                        0xFF75E7C1, "mint", "\u0646\u0639\u0646\u0627\u0639\u064A");
            case "box_background":
                return new Option("subtitle_box_background", "\u062E\u0644\u0641\u064A\u0629 \u0645\u0631\u0628\u0639 \u0627\u0644\u062A\u0631\u062C\u0645\u0629 \u0627\u0644\u0645\u0632\u062F\u0648\u062C\u0629",
                        0xFF061719, "deep_teal", "\u0627\u0644\u0627\u0641\u062A\u0631\u0627\u0636\u064A");
            case "app_colors":
                return new Option("app_color_theme", "\u0623\u0644\u0648\u0627\u0646 \u0627\u0644\u062A\u0637\u0628\u064A\u0642",
                        0xFF0C2023, "deep_teal", "\u0627\u0644\u0627\u0641\u062A\u0631\u0627\u0636\u064A");
            case "theme_accent":
                return new Option("app_theme_accent", "\u0644\u0648\u0646 \u0627\u0644\u062A\u0645\u064A\u064A\u0632",
                        0xFFB08CFF, "lavender", "\u0644\u0648\u0646 \u0644\u0627\u0641\u0646\u062F\u0631");
            default:
                return null;
        }
    }

    /** Approximate ARGB of the preset keys, used as the wheel's starting color. */
    private static int presetArgb(String key, int fallback) {
        if (key == null) return fallback;
        switch (key) {
            case "ice_white": return 0xFFF3FAFA;
            case "sky_blue": return 0xFF9EDCE4;
            case "mint": return 0xFF75E7C1;
            case "amber": return 0xFFFFD54F;
            case "rose": return 0xFFFF8A80;
            case "lavender": return 0xFFC5A3FF;
            case "cyan": return 0xFF13C6D7;
            case "blue": return 0xFF4FA3FF;
            case "deep_teal": return 0xFF0C2023;
            case "black": return 0xFF000000;
            case "navy": return 0xFF0E1A30;
            case "slate": return 0xFF1C2228;
            case "plum": return 0xFF22132B;
            case "forest": return 0xFF0D2219;
            case "light": return 0xFFF4F8F8;
            default: return fallback;
        }
    }

    /**
     * Explicit, always-visible button under every color-swatch row in the
     * Colors & theme screen (subtitle colors, box background, app colors,
     * accent). Inserted from ColorChoiceSetting / SubtitleColorSwatchRow
     * callers with the row's testTagPrefix.
     */
    public static void composeButton(Composer composer, String testTagPrefix) {
        final Option option = optionFor(testTagPrefix);
        if (option == null) return;
        ButtonKt.FilledTonalButton(
                new Function0() {
                    public Object invoke() {
                        Context ctx = ctxRef.get();
                        if (ctx != null) open(ctx, option);
                        return Unit.INSTANCE;
                    }
                },
                null, false, null, null, null, null, null, null,
                new Function3() {
                    public Object invoke(Object rowScope, Object c, Object changed) {
                        ComposeUi.text("\uD83C\uDFA8 \u0639\u062C\u0644\u0629 \u0627\u0644\u0623\u0644\u0648\u0627\u0646 \u2014 \u0644\u0648\u0646 \u0645\u062E\u0635\u0635", (Composer) c);
                        return Unit.INSTANCE;
                    }
                },
                composer, 805306416, 510);
    }

    // ---- Custom app-color theme (app_color_theme = custom:FFRRGGBB) ----
    // ThemeKt.dualSubColorScheme calls prepareCustomTheme(themeKey); when a
    // custom theme is active, retint() is patched to ask overrideHue /
    // overrideSaturation so the whole dark palette is tinted to the chosen
    // hue. Very light colors use the light scheme instead.
    private static boolean customThemeActive = false;
    private static float customThemeHue = 0f;
    private static float customThemeSaturation = 1f;

    /** Returns -1 = not custom, 0 = custom dark, 1 = custom light. */
    public static int prepareCustomTheme(String themeKey) {
        customThemeActive = false;
        if (themeKey == null || !themeKey.startsWith("custom:")) return -1;
        try {
            int argb = (int) Long.parseLong(themeKey.substring(7), 16);
            float[] hsv = new float[3];
            Color.colorToHSV(argb, hsv);
            double luminance = (0.299 * Color.red(argb) + 0.587 * Color.green(argb)
                    + 0.114 * Color.blue(argb)) / 255.0;
            if (luminance > 0.65) return 1;
            customThemeHue = hsv[0];
            customThemeSaturation = Math.max(0.25f, Math.min(1.4f, 0.3f + hsv[1]));
            customThemeActive = true;
            return 0;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    public static Float overrideHue(Float original) {
        return customThemeActive ? Float.valueOf(customThemeHue) : original;
    }

    public static float overrideSaturation(float original) {
        return customThemeActive ? customThemeSaturation : original;
    }

    public static void open(final Context ctxIn, final Option option) {
        final Activity act = activityOf(ctxIn);
        if (act == null) return;
        new Handler(Looper.getMainLooper()).post(() -> {
            try { showDialog(act, option); } catch (Throwable ignored) {}
        });
    }

    private static void showDialog(final Activity act, final Option option) {
        final SharedPreferences prefs =
                act.getSharedPreferences("dual_sub_preferences", Context.MODE_PRIVATE);
        String current = prefs.getString(option.prefKey, null);
        int initial = presetArgb(current, option.defaultArgb);
        if (current != null && current.startsWith("custom:")) {
            try { initial = (int) Long.parseLong(current.substring(7), 16); } catch (Throwable ignored) {}
        }
        final float[] hsv = new float[3];
        Color.colorToHSV(initial, hsv);
        if (hsv[1] < 0.05f) hsv[1] = 0.65f;
        if (hsv[2] < 0.05f) hsv[2] = 0.9f;

        int pad = (int) (16 * act.getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        TextView hint = new TextView(act);
        hint.setText("اسحب داخل الدائرة لاختيار اللون، وحرّك المنزلق للسطوع. سيُطبق اللون على هذا الخيار فوراً بعد الحفظ.");
        root.addView(hint);

        final WheelView wheel = new WheelView(act, hsv);
        int size = (int) (280 * act.getResources().getDisplayMetrics().density);
        root.addView(wheel, new LinearLayout.LayoutParams(size, size));

        final TextView preview = new TextView(act);
        preview.setPadding(pad, pad / 2, pad, pad / 2);
        root.addView(preview);

        final SeekBar bright = new SeekBar(act);
        bright.setMax(100);
        bright.setProgress((int) (hsv[2] * 100));
        root.addView(bright);

        final Runnable updatePreview = () -> {
            int c = Color.HSVToColor(hsv);
            preview.setText(String.format("اللون المختار: #%06X", c & 0xFFFFFF));
            preview.setBackgroundColor(c);
            preview.setTextColor(hsv[2] > 0.6f ? Color.BLACK : Color.WHITE);
        };
        wheel.setOnChange(updatePreview);
        bright.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                hsv[2] = Math.max(0.05f, p / 100f);
                wheel.invalidate();
                updatePreview.run();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        updatePreview.run();

        new AlertDialog.Builder(act)
                .setTitle("🎨 عجلة الألوان — " + option.title)
                .setView(root)
                .setPositiveButton("حفظ وتطبيق", (d, w) -> {
                    int c = Color.HSVToColor(hsv);
                    if ("subtitle_box_background".equals(option.prefKey)) {
                        c = (c & 0x00FFFFFF) | 0xE6000000;
                    }
                    String value = String.format("custom:%08X", c);
                    prefs.edit().putString(option.prefKey, value).apply();
                    Toast.makeText(act, "تم تطبيق اللون الجديد", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton(option.neutralLabel, (d, w) ->
                        prefs.edit().putString(option.prefKey, option.neutralKey).apply())
                .setNegativeButton("إلغاء", null)
                .show();
    }

    static final class WheelView extends View {
        private final float[] hsv;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint marker = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Runnable onChange;

        WheelView(Context c, float[] hsv) {
            super(c);
            this.hsv = hsv;
            marker.setStyle(Paint.Style.STROKE);
            marker.setStrokeWidth(4f);
            marker.setColor(Color.WHITE);
        }

        void setOnChange(Runnable r) { onChange = r; }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Math.min(cx, cy) - 8f;
            int[] colors = new int[13];
            for (int i = 0; i <= 12; i++) {
                colors[i] = Color.HSVToColor(new float[]{i * 30f, 1f, hsv[2]});
            }
            paint.setShader(new SweepGradient(cx, cy, colors, null));
            canvas.drawCircle(cx, cy, r, paint);
            paint.setShader(null);
            // saturation: white center overlay fading out
            for (int i = 10; i >= 1; i--) {
                paint.setColor(Color.argb((int) (22 * (1f - i / 10f)) + 8, 255, 255, 255));
                canvas.drawCircle(cx, cy, r * i / 10f, paint);
            }
            double ang = Math.toRadians(hsv[0]);
            float mx = cx + (float) Math.cos(ang) * r * hsv[1];
            float my = cy + (float) Math.sin(ang) * r * hsv[1];
            marker.setColor(Color.BLACK);
            canvas.drawCircle(mx, my, 16f, marker);
            marker.setColor(Color.WHITE);
            canvas.drawCircle(mx, my, 12f, marker);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE) {
                float cx = getWidth() / 2f, cy = getHeight() / 2f;
                float r = Math.min(cx, cy) - 8f;
                float dx = e.getX() - cx, dy = e.getY() - cy;
                double dist = Math.hypot(dx, dy);
                hsv[1] = (float) Math.max(0.05, Math.min(1.0, dist / r));
                double deg = Math.toDegrees(Math.atan2(dy, dx));
                if (deg < 0) deg += 360;
                hsv[0] = (float) deg;
                invalidate();
                if (onChange != null) onChange.run();
                return true;
            }
            return super.onTouchEvent(e);
        }
    }
}
