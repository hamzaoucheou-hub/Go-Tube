package com.hamza.gotube.mod;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;

/**
 * Shake-to-report (GoTube 1.6): open the report e-mail directly in Gmail
 * (package com.google.android.gm) addressed to gotube2005ox@gmail.com,
 * keeping subject/body/screenshot attachment. Falls back to the normal
 * mailto chooser when Gmail is not installed or refuses the intent.
 */
public final class ShakeMailHook {
    private ShakeMailHook() {}

    public static final String REPORT_EMAIL = "gotube2005ox@gmail.com";
    private static final String GMAIL_PACKAGE = "com.google.android.gm";

    /** Returns true when an e-mail app was opened. */
    public static boolean open(Context context, Intent intent) {
        if (context == null || intent == null) return false;
        try {
            Intent gmail = new Intent(intent);
            gmail.setPackage(GMAIL_PACKAGE);
            if (!gmail.hasExtra(Intent.EXTRA_EMAIL)) {
                gmail.putExtra(Intent.EXTRA_EMAIL, new String[]{REPORT_EMAIL});
            }
            gmail.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (!(context instanceof Activity)) {
                gmail.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(gmail);
            return true;
        } catch (Throwable ignored) {
            // Gmail missing/disabled: fall through to the chooser.
        }
        try {
            Intent chooser = Intent.createChooser(intent, null);
            if (!(context instanceof Activity)) {
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(chooser);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
