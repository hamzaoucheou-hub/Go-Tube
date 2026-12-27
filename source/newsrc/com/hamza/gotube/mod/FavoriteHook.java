package com.hamza.gotube.mod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.CoroutineContext;
import kotlin.coroutines.EmptyCoroutineContext;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function2;

/**
 * ⭐ «المفضلة» button in the word/sentence tap bar (GoTube 1.9).
 *
 * The action is built in PhraseSelectionKt's bar lambda (smali
 * patch) right after the Anki action and forced into the bar by
 * the shownIn patch (tag "favorite"), so it is always visible
 * next to copy/translate/pronounce/Anki rather than only in the
 * overflow list. It saves through the same path as the existing
 * save-to-practice/favourites flow: ControllerWords.getSave()
 * (tapFor + saveToPractice -> AppViewModel.saveFromTapBar), with
 * the meaning already shown in the bar (in-context meaning, else
 * dictionary meaning). On success it shows the existing toast
 * «تمت إضافة الكلمة/الجملة إلى المفضلة» and counts for the
 * streak via FeedbackHook.addedFavorite.
 *
 * If ControllerWords is unavailable (bar shown without a word
 * controller), the button still renders but tapping explains in
 * Arabic instead of silently doing nothing.
 */
public final class FavoriteHook {
    private FavoriteHook() {}

    // R.string.browser_bookmarks = «المفضلة»
    private static final int LABEL_RES = 0x7f0f0188;

    /**
     * Builds the PhraseAction for the tap bar.
     * scope: CoroutineScope (unused, kept for signature stability),
     * controllerWords: ControllerWords or null, phrase: tapped
     * word/sentence, meaning: QuickMeaning or null.
     */
    public static Object action(Object scope, final Object controllerWords,
                                final String phrase, final Object meaning) {
        try {
            Object icon = starIcon();
            if (icon == null) return null;
            Class<?> actionClass = Class.forName(
                    "com.kienhoang.dualsubreplay.ui.PhraseAction");
            Class<?> imageVector = Class.forName(
                    "androidx.compose.ui.graphics.vector.ImageVector");
            Class<?> marker = Class.forName(
                    "kotlin.jvm.internal.DefaultConstructorMarker");
            Constructor<?> ctor = actionClass.getDeclaredConstructor(
                    imageVector, int.class, String.class,
                    boolean.class, boolean.class, Function0.class,
                    int.class, marker);
            ctor.setAccessible(true);
            return ctor.newInstance(icon, Integer.valueOf(LABEL_RES),
                    "favorite", Boolean.TRUE, Boolean.TRUE,
                    new Function0() {
                        public Object invoke() {
                            try { save(controllerWords, phrase, meaning); }
                            catch (Throwable ignored) {}
                            return Unit.INSTANCE;
                        }
                    }, Integer.valueOf(0), null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object starIcon() {
        try {
            Class<?> icons = Class.forName(
                    "androidx.compose.material.icons.Icons");
            Object filled = icons.getMethod("getFilled").invoke(
                    icons.getField("INSTANCE").get(null));
            Class<?> starKt = Class.forName(
                    "androidx.compose.material.icons.filled.StarKt");
            for (Method m : starKt.getDeclaredMethods()) {
                if (m.getName().equals("getStar")
                        && m.getParameterTypes().length == 1) {
                    return m.invoke(null, filled);
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static void save(final Object controllerWords,
                             final String phrase, final Object meaning) {
        // The meaning may still be loading when the button is
        // tapped; wait briefly for it off the main thread so the
        // saved card carries its translation, like the Anki action.
        new Thread(new Runnable() {
            @Override public void run() {
                String text = meaningText(meaning);
                for (int i = 0; i < 30 && text.trim().isEmpty(); i++) {
                    try { Thread.sleep(100L); }
                    catch (InterruptedException ignored) { break; }
                    text = meaningText(meaning);
                }
                doSave(controllerWords, phrase, text);
            }
        }).start();
    }

    private static void doSave(Object controllerWords, final String phrase,
                               String text) {
        try {
            Object saveFn = null;
            if (controllerWords != null) {
                saveFn = controllerWords.getClass()
                        .getMethod("getSave").invoke(controllerWords);
            }
            if (!(saveFn instanceof Function2)) {
                FeedbackHook.favoriteUnavailable();
                return;
            }
            final boolean[] toasted = new boolean[1];
            Runnable success = new Runnable() {
                @Override public void run() {
                    synchronized (toasted) {
                        if (toasted[0]) return;
                        toasted[0] = true;
                    }
                    FeedbackHook.addedFavorite(phrase);
                    FlameHook.refresh();
                }
            };
            // Suspend function: fire with a minimal continuation;
            // the save itself runs in the view-model internally.
            Object result = ((Function2) saveFn).invoke(text,
                    new Continuation() {
                        public CoroutineContext getContext() {
                            return EmptyCoroutineContext.INSTANCE;
                        }
                        public void resumeWith(Object res) {
                            if (res != null && res.getClass().getName()
                                    .contains("Result$Failure")) {
                                FeedbackHook.favoriteUnavailable();
                            } else {
                                success.run();
                            }
                        }
                    });
            if (!isSuspended(result)) success.run();
        } catch (Throwable ignored) {
            FeedbackHook.favoriteUnavailable();
        }
    }

    private static boolean isSuspended(Object result) {
        try {
            Class<?> intrinsics = Class.forName(
                    "kotlin.coroutines.intrinsics.IntrinsicsKt");
            Object sentinel = intrinsics
                    .getMethod("getCOROUTINE_SUSPENDED").invoke(null);
            return result == sentinel;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String meaningText(Object meaning) {
        if (meaning != null) {
            try {
                Object inContext = meaning.getClass()
                        .getMethod("getInContext").invoke(meaning);
                if (inContext instanceof String
                        && !((String) inContext).trim().isEmpty()) {
                    return (String) inContext;
                }
                Object dictionary = meaning.getClass()
                        .getMethod("getDictionary").invoke(meaning);
                if (dictionary instanceof String) {
                    return (String) dictionary;
                }
            } catch (Throwable ignored) {}
        }
        return "";
    }
}
