package com.hamza.gotube.mod;

import android.app.Activity;
import android.content.Intent;
import androidx.compose.material3.ButtonKt;
import androidx.compose.runtime.Composer;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function3;

/**
 * Drawer entry for Explore (GoTube 2.1), ported in spirit from
 * upstream DualSub Replay's "Explore (beta)" side-menu item:
 * local videos with dual subtitles + web browsing with dual
 * subtitles. Rendered right under the drawer title/streak line,
 * plainly labelled, one tap opens ExploreActivity.
 */
public final class ExploreHook {
    private ExploreHook() {}

    public static void drawerExplore(Composer composer) {
        try {
            ButtonKt.FilledTonalButton(
                    new Function0() {
                        public Object invoke() {
                            open();
                            return Unit.INSTANCE;
                        }
                    },
                    null, false, null, null, null, null, null, null,
                    new Function3() {
                        public Object invoke(Object rowScope, Object c, Object changed) {
                            ComposeUi.text("🧭 استكشاف Explore", (Composer) c);
                            return Unit.INSTANCE;
                        }
                    },
                    composer, 805306416, 510);
        } catch (Throwable ignored) {}
    }

    public static void open() {
        Activity activity = StreakHook.activityRef.get();
        if (activity == null || activity.isFinishing()) return;
        try {
            activity.startActivity(new Intent(activity, ExploreActivity.class));
        } catch (Throwable ignored) {}
    }
}
