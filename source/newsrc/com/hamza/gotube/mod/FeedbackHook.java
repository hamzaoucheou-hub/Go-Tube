package com.hamza.gotube.mod;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/**
 * Small bottom-of-screen confirmations (Toast) for copy / add actions,
 * requested in GoTube 1.6:
 *   copy              -> «تم النسخ»
 *   add one word      -> «تمت إضافة الكلمة»   (…إلى المفضلة for favourites)
 *   add 2+ words      -> «تمت إضافة الجملة»   (…إلى المفضلة for favourites)
 * The application Context is stored by ResumeHook from MainActivity.
 */
public final class FeedbackHook {
    private FeedbackHook() {}

    static volatile Context appContext;
    private static String lastMessage;
    private static long lastShownAt;

    public static void copied() {
        show("تم النسخ");
    }

    public static void addedAnki(String text) {
        show(isSentence(text) ? "تمت إضافة الجملة" : "تمت إضافة الكلمة");
        // Learning action: counts toward today's streak (1.8).
        StreakHook.recordActivity(appContext);
    }

    public static void addedFavorite(String text) {
        show(isSentence(text)
                ? "تمت إضافة الجملة إلى المفضلة"
                : "تمت إضافة الكلمة إلى المفضلة");
        // Learning action: counts toward today's streak (1.8).
        StreakHook.recordActivity(appContext);
    }

    public static void favoriteUnavailable() {
        show("تعذّرت الإضافة إلى المفضلة هنا");
    }

    static boolean isSentence(String text) {
        if (text == null) return false;
        String t = text.trim();
        if (t.isEmpty()) return false;
        return t.split("\\s+").length >= 2;
    }

    private static void show(final String message) {
        final Context ctx = appContext;
        if (ctx == null) return;
        long now = System.currentTimeMillis();
        synchronized (FeedbackHook.class) {
            // Avoid stacking the same confirmation twice in a row
            // (e.g. save-to-favourites that also sends to AnkiDroid).
            if (message.equals(lastMessage) && now - lastShownAt < 1500) return;
            lastMessage = message;
            lastShownAt = now;
        }
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override public void run() {
                try {
                    Toast.makeText(ctx, message, Toast.LENGTH_SHORT).show();
                } catch (Throwable ignored) {
                }
            }
        });
    }
}
