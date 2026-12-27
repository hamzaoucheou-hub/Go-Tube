package com.hamza.gotube.mod;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Streak reminder alarms + rescheduling after reboot / app update
 * (GoTube 1.8). Declared exported in the manifest so the system
 * BOOT_COMPLETED broadcast reaches it; the reminder action itself is
 * only ever sent by our own PendingIntents.
 */
public final class StreakReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            String action = intent == null ? null : intent.getAction();
            if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                    || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
                StreakHook.scheduleAll(context);
            } else {
                boolean fin = intent != null && intent.getBooleanExtra("final", false);
                StreakHook.onReminderAlarm(context, fin);
            }
        } catch (Throwable ignored) {}
    }
}
