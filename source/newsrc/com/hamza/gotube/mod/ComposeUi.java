package com.hamza.gotube.mod;

import androidx.compose.runtime.Composer;
import androidx.compose.ui.graphics.vector.ImageVector;
import java.lang.reflect.Method;

/**
 * Calls Compose Text/Icon whose JVM names contain '-' (not valid Java identifiers).
 *
 * The exact overload must be selected by parameter types: TextKt has several
 * "Text-*" overloads (AnnotatedString/String, with/without TextAutoSize and
 * ColorProducer). Picking the first one with a given arity silently failed in
 * 1.2-beta (21-param overloads are synthetic bridges whose 4th parameter is a
 * long, so reflection threw and the label never rendered). The real String
 * overload used by the app itself is Text-Nvy7gAk with 22 parameters and a
 * TextAutoSize 4th parameter; likewise Icon-ww6aTOc has ImageBitmap, Painter
 * and ImageVector variants with the same arity.
 */
final class ComposeUi {
    private ComposeUi() {}

    static void text(String value, Composer composer) {
        try {
            Class<?> textKt = Class.forName("androidx.compose.material3.TextKt");
            for (Method m : textKt.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (m.getName().startsWith("Text-") && p.length == 22
                        && p[0] == String.class
                        && p[3].getName().equals("androidx.compose.foundation.text.TextAutoSize")) {
                    m.setAccessible(true);
                    // defaults mask 0x3fffe: every parameter except the text itself
                    // (modifier, color, autoSize, fontSize, style, ...) is defaulted.
                    m.invoke(null, value, null, 0L, null, 0L, null, null, null, 0L, null, null,
                            0L, 0, false, 0, 0, null, null, composer, 0, 0, 0x3fffe);
                    return;
                }
            }
        } catch (Throwable ignored) {}
    }

    static void icon(ImageVector vector, Composer composer) {
        try {
            Class<?> iconKt = Class.forName("androidx.compose.material3.IconKt");
            for (Method m : iconKt.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (m.getName().startsWith("Icon-") && p.length == 7
                        && p[0] == ImageVector.class) {
                    m.setAccessible(true);
                    m.invoke(null, vector, null, null, 0L, composer, 48, 12);
                    return;
                }
            }
        } catch (Throwable ignored) {}
    }
}
