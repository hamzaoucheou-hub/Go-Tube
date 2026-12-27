package com.hamza.gotube.mod;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.widget.Toast;
import androidx.compose.material3.ButtonKt;
import androidx.compose.runtime.Composer;
import java.lang.ref.WeakReference;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function3;

/**
 * Daily learning streak + at-risk reminder (GoTube 1.8, replacing the
 * removed Start.io own-ads work).
 *
 * A day counts on a real learning action, not on merely opening the app:
 *   - adding a word/sentence to AnkiDroid or to favourites
 *     (FeedbackHook.addedAnki / addedFavorite call recordActivity),
 *   - reviewing a flashcard (FsrsScheduler.review hook),
 *   - watching a playing video in the app for ~60 seconds in total
 *     that day (watcher below; same 60s minimum as the upstream
 *     immersion streak in Progress, which is left untouched).
 *
 * State lives in the "gotube_streak" SharedPreferences: current streak,
 * best streak, last active epoch-day, active-day history (last 60 days),
 * watched seconds today, reminder on/off + first reminder hour.
 *
 * Reminder: inexact alarms at ~reminderHour:00 (default 20:00) and
 * ~22:30 local time, only when a streak of >=1 day is at risk (active
 * yesterday, not yet today). Rescheduled on activity, on app start and
 * after reboot / app update (StreakReceiver). No exact-alarm permission.
 */
public final class StreakHook {
    private StreakHook() {}

    private static final String PREFS = "gotube_streak";
    private static final String CHANNEL_ID = "gotube_streak_reminder";
    private static final int REQ_FIRST = 1801;
    private static final int REQ_FINAL = 1802;
    private static final int NOTIF_ID = 1808;
    private static final int WATCH_TARGET_SECONDS = 60;
    private static final int TICK_SECONDS = 5;

    static WeakReference<Activity> activityRef = new WeakReference<>(null);
    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static boolean watcherRunning = false;
    private static boolean tickCounted = false;

    // ------------------------------------------------------------------
    // Lifecycle (MainActivity hooks, replacing the old AdsHook calls)
    // ------------------------------------------------------------------

    // 1.9.1 crash guard: no hook entry point may ever crash the app.
    private static final Runnable startOverlays = new Runnable() {
        @Override public void run() {
            try { FlameHook.start(); } catch (Throwable ignored) {}
            try { CcSyncHook.start(); } catch (Throwable ignored) {}
            try { PipHook.start(); } catch (Throwable ignored) {}
        }
    };

    public static void onMainCreate(Activity activity, android.os.Bundle saved) {
        try {
            init(activity);
            scheduleAll(activity);
            maybeExplainNotifications(activity);
        } catch (Throwable ignored) {}
    }

    public static void onResume(Activity activity) {
        try {
            init(activity);
            scheduleAll(activity);
            startWatcher();
            // Delay flame pill + CC sync poller until well
            // after first resume/composition, each guarded.
            handler.removeCallbacks(startOverlays);
            handler.postDelayed(startOverlays, 1500L);
        } catch (Throwable ignored) {}
    }

    public static void onPause(Activity activity) {
        try {
            handler.removeCallbacks(startOverlays);
            init(activity);
            stopWatcher();
            try { FlameHook.stop(); } catch (Throwable ignored) {}
            try { CcSyncHook.stop(); } catch (Throwable ignored) {}
            // Keep PiP poller alive while in PiP; stop otherwise.
            try {
                if (!PipHook.inPip) PipHook.stop();
            } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
    }

    private static void init(Activity activity) {
        if (activity == null) return;
        activityRef = new WeakReference<>(activity);
        FeedbackHook.appContext = activity.getApplicationContext();
    }

    private static Context appContext() {
        Context ctx = FeedbackHook.appContext;
        if (ctx != null) return ctx;
        Activity a = activityRef.get();
        return a == null ? null : a.getApplicationContext();
    }

    // ------------------------------------------------------------------
    // Streak state
    // ------------------------------------------------------------------

    static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static long today() {
        return LocalDate.now().toEpochDay();
    }

    /** Streak as displayed: alive if active today or yesterday, else 0. */
    static int displayStreak(SharedPreferences p) {
        long last = p.getLong("last_day", -1L);
        long t = today();
        if (last == t || last == t - 1) return p.getInt("current", 0);
        return 0;
    }

    static boolean todayDone(SharedPreferences p) {
        return p.getLong("last_day", -1L) == today();
    }

    static boolean atRisk(SharedPreferences p) {
        return p.getLong("last_day", -1L) == today() - 1
                && p.getInt("current", 0) >= 1;
    }

    private static Set<Long> activeDays(SharedPreferences p) {
        Set<Long> out = new HashSet<>();
        String raw = p.getString("days", "");
        if (raw != null && !raw.isEmpty()) {
            for (String part : raw.split(",")) {
                try { out.add(Long.parseLong(part.trim())); }
                catch (NumberFormatException ignored) {}
            }
        }
        return out;
    }

    /** Entry point for the flashcard-review smali hook. */
    public static void recordFromReview() {
        try { recordActivity(appContext()); } catch (Throwable ignored) {}
    }

    /**
     * Records a learning action. First action of the day extends (or
     * restarts) the streak and celebrates; later actions the same day
     * are no-ops. Returns true when today was newly counted.
     */
    public static synchronized boolean recordActivity(Context ctxIn) {
        if (ctxIn == null) return false;
        final Context ctx = ctxIn.getApplicationContext();
        try {
            SharedPreferences p = prefs(ctx);
            long t = today();
            long last = p.getLong("last_day", -1L);
            if (last == t) return false;
            int streak = (last == t - 1) ? p.getInt("current", 0) + 1 : 1;
            int best = Math.max(p.getInt("best", 0), streak);
            Set<Long> days = activeDays(p);
            days.add(t);
            days.removeIf(d -> d < t - 59);
            StringBuilder sb = new StringBuilder();
            for (Long d : days) {
                if (sb.length() > 0) sb.append(',');
                sb.append(d);
            }
            p.edit()
                    .putInt("current", streak)
                    .putInt("best", best)
                    .putLong("last_day", t)
                    .putString("days", sb.toString())
                    .apply();
            // Today is safe now: move reminders to tomorrow.
            scheduleAll(ctx);
            celebrate(ctx, streak);
            FlameHook.refresh();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String daysWord(int n) {
        if (n == 1) return "يوم";
        if (n == 2) return "يومان";
        if (n >= 3 && n <= 10) return "أيام";
        return "يوم";
    }

    private static void celebrate(final Context ctx, final int streak) {
        final String message;
        if (streak == 7) {
            message = "🔥 أسبوع كامل! ستريك 7 أيام — رائع، واصل!";
        } else if (streak == 30) {
            message = "🔥 شهر كامل! ستريك 30 يوم — إنجاز عظيم!";
        } else if (streak == 100) {
            message = "🔥🔥 100 يوم ستريك! أسطوري!";
        } else {
            message = "🔥 ستريك " + streak + " " + daysWord(streak) + "! أحسنت";
        }
        // Slight delay so it does not clash with the «تمت إضافة…» toast.
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    Toast.makeText(ctx, message, Toast.LENGTH_LONG).show();
                } catch (Throwable ignored) {}
            }
        }, 1600);
    }

    // ------------------------------------------------------------------
    // Watching watcher: ~60s of playing video counts the day
    // ------------------------------------------------------------------

    private static final String PLAYING_JS =
            "(function(){var vs=document.querySelectorAll('video');"
            + "for(var i=0;i<vs.length;i++){var v=vs[i];"
            + "if(!v.paused&&!v.ended&&v.currentTime>0&&v.readyState>=2)"
            + "return '1';}return '0';})()";

    private static final Runnable tick = new Runnable() {
        @Override public void run() {
            watcherRunning = false;
            try {
                Activity activity = activityRef.get();
                Context ctx = appContext();
                if (activity == null || activity.isFinishing() || ctx == null) return;
                if (todayDone(prefs(ctx))) return;
                tickCounted = false;
                for (WebView wv : webViews(activity)) {
                    try {
                        wv.evaluateJavascript(PLAYING_JS, new ValueCallback<String>() {
                            @Override public void onReceiveValue(String value) {
                                if (value != null && value.contains("1") && !tickCounted) {
                                    tickCounted = true;
                                    addWatchedSeconds(TICK_SECONDS);
                                }
                            }
                        });
                    } catch (Throwable ignored) {}
                }
                watcherRunning = true;
                handler.postDelayed(this, TICK_SECONDS * 1000L);
            } catch (Throwable ignored) {}
        }
    };

    private static void startWatcher() {
        Context ctx = appContext();
        if (ctx != null && todayDone(prefs(ctx))) return;
        if (watcherRunning) return;
        watcherRunning = true;
        handler.postDelayed(tick, TICK_SECONDS * 1000L);
    }

    private static void stopWatcher() {
        watcherRunning = false;
        handler.removeCallbacks(tick);
    }

    private static synchronized void addWatchedSeconds(int seconds) {
        Context ctx = appContext();
        if (ctx == null) return;
        try {
            SharedPreferences p = prefs(ctx);
            long t = today();
            int total = (p.getLong("watch_day", -1L) == t)
                    ? p.getInt("watch_secs", 0) + seconds : seconds;
            p.edit().putLong("watch_day", t).putInt("watch_secs", total).apply();
            if (total >= WATCH_TARGET_SECONDS) {
                recordActivity(ctx);
            }
        } catch (Throwable ignored) {}
    }

    private static List<WebView> webViews(Activity activity) {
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

    // ------------------------------------------------------------------
    // Reminder alarms + notification
    // ------------------------------------------------------------------

    static boolean reminderOn(SharedPreferences p) {
        return p.getBoolean("reminder_on", true);
    }

    static int reminderHour(SharedPreferences p) {
        int h = p.getInt("reminder_hour", 20);
        return (h >= 12 && h <= 22) ? h : 20;
    }

    /** (Re)schedules both reminder alarms from current state. */
    public static void scheduleAll(Context ctxIn) {
        if (ctxIn == null) return;
        Context ctx = ctxIn.getApplicationContext();
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            PendingIntent first = reminderIntent(ctx, REQ_FIRST, false);
            PendingIntent fin = reminderIntent(ctx, REQ_FINAL, true);
            am.cancel(first);
            am.cancel(fin);
            SharedPreferences p = prefs(ctx);
            if (!reminderOn(p)) return;
            boolean done = todayDone(p);
            boolean risk = atRisk(p);
            // Nothing to protect and nothing done today: the next
            // activity (recordActivity) will schedule from scratch.
            if (!done && !risk) return;
            int hour = reminderHour(p);
            long now = System.currentTimeMillis();
            // Day offset: 0 = later today (only when at risk), else tomorrow.
            long firstAt = triggerAt(hour, 0, done ? 1 : 0);
            if (!done && firstAt <= now) firstAt = triggerAt(hour, 0, 1);
            long finalAt = triggerAt(22, 30, done ? 1 : 0);
            if (!done && finalAt <= now) finalAt = triggerAt(22, 30, 1);
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, firstAt, first);
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, finalAt, fin);
        } catch (Throwable ignored) {}
    }

    private static long triggerAt(int hour, int minute, int dayOffset) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, dayOffset);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static PendingIntent reminderIntent(Context ctx, int requestCode, boolean fin) {
        Intent intent = new Intent(ctx, StreakReceiver.class);
        intent.setAction("com.hamza.gotube.STREAK_REMIND");
        intent.putExtra("final", fin);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(ctx, requestCode, intent, flags);
    }

    /** Called by StreakReceiver when a reminder alarm fires. */
    static void onReminderAlarm(Context ctx, boolean fin) {
        try {
            SharedPreferences p = prefs(ctx);
            if (reminderOn(p) && atRisk(p)) {
                int streak = p.getInt("current", 0);
                String title = fin
                        ? "🔥 ستريكك على وشك الانتهاء!"
                        : "🔥 ستريكك في خطر!";
                String body = fin
                        ? "تبقّى وقت قصير قبل منتصف الليل. أضف كلمة أو راجع بطاقة "
                                + "أو شاهد دقيقة لتحافظ على ستريك " + streak
                                + " " + daysWord(streak) + "."
                        : "لم تتعلم اليوم بعد. نشاط صغير الآن يحافظ على ستريك "
                                + streak + " " + daysWord(streak) + ".";
                notify(ctx, title, body);
            }
        } catch (Throwable ignored) {}
        // Chain the next day's reminders even if the app is not opened.
        scheduleAll(ctx);
    }

    private static void notify(Context ctx, String title, String body) {
        try {
            NotificationManager nm =
                    (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID, "تذكير الستريك", NotificationManager.IMPORTANCE_DEFAULT);
                channel.setDescription("تنبيه قبل فقدان سلسلة التعلم اليومية");
                nm.createNotificationChannel(channel);
            }
            Intent open = ctx.getPackageManager()
                    .getLaunchIntentForPackage(ctx.getPackageName());
            PendingIntent tap = null;
            if (open != null) {
                open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                tap = PendingIntent.getActivity(ctx, NOTIF_ID, open,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            }
            Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(ctx, CHANNEL_ID)
                    : new Notification.Builder(ctx);
            builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(new Notification.BigTextStyle().bigText(body))
                    .setAutoCancel(true);
            if (tap != null) builder.setContentIntent(tap);
            nm.notify(NOTIF_ID, builder.build());
        } catch (Throwable ignored) {}
    }

    // ------------------------------------------------------------------
    // Notification permission (Android 13+)
    // ------------------------------------------------------------------

    private static boolean notificationsGranted(Context ctx) {
        if (Build.VERSION.SDK_INT < 33) return true;
        return ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                == PackageManager.PERMISSION_GRANTED;
    }

    private static void maybeExplainNotifications(final Activity activity) {
        try {
            if (Build.VERSION.SDK_INT < 33) return;
            if (notificationsGranted(activity)) return;
            SharedPreferences p = prefs(activity);
            if (p.getBoolean("asked_notif", false)) return;
            if (!reminderOn(p)) return;
            p.edit().putBoolean("asked_notif", true).apply();
            handler.postDelayed(new Runnable() {
                @Override public void run() {
                    try {
                        if (activity.isFinishing()) return;
                        new AlertDialog.Builder(activity)
                                .setTitle("🔥 تذكير الستريك")
                                .setMessage("حتى لا تفقد سلسلة تعلمك اليومية، "
                                        + "يرسل Sublingo تنبيهاً في المساء إذا لم "
                                        + "تتعلم بعد في ذلك اليوم. اسمح بالإشعارات "
                                        + "ليصلك التذكير. يمكنك إيقافه لاحقاً من "
                                        + "زر «تفاصيل الستريك والتذكير» في القائمة الجانبية.")
                                .setPositiveButton("السماح بالإشعارات",
                                        new DialogInterface.OnClickListener() {
                                            @Override public void onClick(
                                                    DialogInterface d, int which) {
                                                requestNotifications(activity);
                                            }
                                        })
                                .setNegativeButton("ليس الآن", null)
                                .show();
                    } catch (Throwable ignored) {}
                }
            }, 1500);
        } catch (Throwable ignored) {}
    }

    private static void requestNotifications(Activity activity) {
        try {
            if (Build.VERSION.SDK_INT >= 33 && !notificationsGranted(activity)) {
                activity.requestPermissions(
                        new String[]{"android.permission.POST_NOTIFICATIONS"}, 1801);
            }
        } catch (Throwable ignored) {}
    }

    // ------------------------------------------------------------------
    // Drawer UI: streak line + details button (DrawerHeader injection)
    // ------------------------------------------------------------------

    public static void drawerStreak(Composer composer) {
        try {
            Context ctx = appContext();
            String line = "🔥 ستريك: 0 يوم — ابدأ اليوم!";
            if (ctx != null) {
                SharedPreferences p = prefs(ctx);
                int streak = displayStreak(p);
                if (streak <= 0) {
                    line = "🔥 ستريك: 0 يوم — ابدأ اليوم!";
                } else if (todayDone(p)) {
                    line = "🔥 ستريك: " + streak + " " + daysWord(streak) + " ✓";
                } else {
                    line = "🔥 ستريك: " + streak + " " + daysWord(streak)
                            + " — أكمل اليوم حتى لا تفقده!";
                }
            }
            ComposeUi.text(line, composer);
            ButtonKt.FilledTonalButton(
                    new Function0() {
                        public Object invoke() {
                            openDetails();
                            return Unit.INSTANCE;
                        }
                    },
                    null, false, null, null, null, null, null, null,
                    new Function3() {
                        public Object invoke(Object rowScope, Object c, Object changed) {
                            ComposeUi.text("🔥 تفاصيل الستريك والتذكير", (Composer) c);
                            return Unit.INSTANCE;
                        }
                    },
                    composer, 805306416, 510);
        } catch (Throwable ignored) {}
    }

    public static void openDetails() {
        final Activity activity = activityRef.get();
        if (activity == null || activity.isFinishing()) return;
        try {
            final SharedPreferences p = prefs(activity);
            int streak = displayStreak(p);
            int best = p.getInt("best", 0);
            boolean done = todayDone(p);
            Set<Long> days = activeDays(p);
            long t = today();
            StringBuilder dots = new StringBuilder();
            for (int i = 6; i >= 0; i--) {
                dots.append(days.contains(t - i) ? "●" : "○");
                if (i > 0) dots.append(' ');
            }
            boolean on = reminderOn(p);
            int hour = reminderHour(p);
            StringBuilder msg = new StringBuilder();
            msg.append("الستريك الحالي: ").append(streak).append(' ')
                    .append(daysWord(streak)).append('\n');
            msg.append("أفضل ستريك: ").append(best).append(' ')
                    .append(daysWord(best)).append('\n');
            msg.append(done ? "اليوم: تم ✓" : "اليوم: لم يتم بعد")
                    .append('\n');
            msg.append("آخر 7 أيام: ").append(dots).append('\n');
            msg.append(monthCalendar(days)).append('\n');
            msg.append("يُحتسب اليوم عند: إضافة كلمة/جملة إلى AnkiDroid أو "
                    + "المفضلة، أو مراجعة بطاقة تعليمية، أو مشاهدة فيديو "
                    + "دقيقة كاملة.").append('\n');
            msg.append("تذكير الستريك: ").append(on ? "مفعّل" : "متوقف");
            if (on) {
                msg.append(" — تنبيه تقريبي ").append(hour)
                        .append(":00 وآخر 22:30 إن لم تتعلم بعد");
            }
            if (!notificationsGranted(activity)) {
                msg.append('\n').append("ملاحظة: الإشعارات غير مسموحة حالياً، "
                        + "فلن يصلك التذكير حتى تسمح بها.");
            }
            new AlertDialog.Builder(activity)
                    .setTitle("🔥 الستريك")
                    .setMessage(msg.toString())
                    .setPositiveButton(on ? "إيقاف التذكير" : "تفعيل التذكير",
                            new DialogInterface.OnClickListener() {
                                @Override public void onClick(DialogInterface d, int which) {
                                    boolean nowOn = !reminderOn(prefs(activity));
                                    prefs(activity).edit()
                                            .putBoolean("reminder_on", nowOn).apply();
                                    if (nowOn) requestNotifications(activity);
                                    scheduleAll(activity);
                                    Toast.makeText(activity,
                                            nowOn ? "تم تفعيل تذكير الستريك"
                                                    : "تم إيقاف تذكير الستريك",
                                            Toast.LENGTH_SHORT).show();
                                }
                            })
                    .setNeutralButton("وقت التذكير: " + hour + ":00",
                            new DialogInterface.OnClickListener() {
                                @Override public void onClick(DialogInterface d, int which) {
                                    int h = reminderHour(prefs(activity));
                                    int next = h >= 21 ? 18 : h + 1;
                                    prefs(activity).edit()
                                            .putInt("reminder_hour", next).apply();
                                    scheduleAll(activity);
                                    Toast.makeText(activity,
                                            "وقت التذكير الأول: " + next + ":00 تقريباً",
                                            Toast.LENGTH_SHORT).show();
                                }
                            })
                    .setNegativeButton("إغلاق", null)
                    .show();
        } catch (Throwable ignored) {}
    }

    /** Current-month study calendar (upstream Linami 1.13.2
     *  Progress calendar, adapted to the streak history):
     *  ● active day, ○ missed/past day, · future day. */
    private static String monthCalendar(Set<Long> days) {
        try {
            LocalDate now = LocalDate.now();
            LocalDate first = now.withDayOfMonth(1);
            int length = now.lengthOfMonth();
            String[] months = {"يناير", "فبراير", "مارس", "أبريل",
                    "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر",
                    "أكتوبر", "نوفمبر", "ديسمبر"};
            StringBuilder sb = new StringBuilder();
            sb.append("تقويم ").append(months[now.getMonthValue() - 1])
                    .append(' ').append(now.getYear())
                    .append(" (● تعلّمت):\n");
            // Weeks start Monday; pad before the 1st.
            int pad = first.getDayOfWeek().getValue() - 1;
            for (int i = 0; i < pad; i++) sb.append("   ");
            for (int d = 1; d <= length; d++) {
                long epoch = first.plusDays(d - 1).toEpochDay();
                String mark = days.contains(epoch) ? "●"
                        : (d > now.getDayOfMonth() ? "·" : "○");
                sb.append(mark).append(d);
                if (d < 10) sb.append(' ');
                if ((pad + d) % 7 == 0 && d < length) sb.append('\n');
                else if (d < length) sb.append(' ');
            }
            return sb.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }
}
