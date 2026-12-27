#!/usr/bin/env python3
"""GoTube 1.6 patches (run from mod/ on the apktool-out tree in 1.5.1 state).

1. Resume video+sound after AnkiDroid / word dialog (ResumeHook hooks in
   MainActivity.onResume/onPause + after Anki/favourite add completes).
2. Bottom Toast confirmations: copy / add word / add sentence
   (FeedbackHook call sites in phrase copy, word save, Anki send).
3. Brave-style YouTube ad blocker (YtAdBlockHook: network intercept +
   script install in the YouTube WebViewClient; tracker install in the
   series browser too).
4. Remove Twitter/X from About (UI block, lambda, URL field, strings).
5. Never show «في انتظار الترجمة المرئية التالية…» (skip waiting branch
   in CaptionPresentationKt + blank the string in every locale).
6. Shake report: gotube2005ox@gmail.com + open directly in Gmail
   (ShakeMailHook), mailto chooser fallback.
Plus version 1.6 / versionCode 50 and drawer header «GoTube 1.6».
New Java classes live in newsrc/com/hamza/gotube/mod/ and ship in
classes13.dex (placed in apktool-out/unknown/ before `apktool b`).
"""
import pathlib, re, sys
ROOT = pathlib.Path(__file__).parent / "apktool-out"
UI = "smali_classes4/com/kienhoang/dualsubreplay/ui/"

def patch(path, old, new, count=1):
    p = ROOT / path
    s = p.read_text(encoding="utf-8", errors="surrogateescape")
    if old not in s:
        print("NOT FOUND in", path, ":", old[:120])
        return False
    p.write_text(s.replace(old, new, count), encoding="utf-8",
                 errors="surrogateescape")
    print("patched", path)
    return True

ok = True

# --- version + drawer header ---
ok &= patch("apktool.yml", "versionCode: 49", "versionCode: 50")
ok &= patch("apktool.yml", "versionName: 1.5.1", "versionName: 1.6")
ok &= patch(UI + "AppNavigationKt.smali", '"GoTube 1.5.1"', '"GoTube 1.6"')

# --- 1) MainActivity onResume/onPause -> ResumeHook ---
MAIN = "smali_classes3/com/kienhoang/dualsubreplay/MainActivity.smali"
ok &= patch(MAIN, """.method protected onStart()V
    .locals 0

    invoke-super {p0}, Landroidx/activity/ComponentActivity;->onStart()V

    invoke-static {p0}, Lcom/hamza/gotube/mod/PauseHook;->onAppStart(Landroid/app/Activity;)V

    return-void
.end method""",
""".method protected onStart()V
    .locals 0

    invoke-super {p0}, Landroidx/activity/ComponentActivity;->onStart()V

    invoke-static {p0}, Lcom/hamza/gotube/mod/PauseHook;->onAppStart(Landroid/app/Activity;)V

    return-void
.end method

.method protected onResume()V
    .locals 0

    invoke-super {p0}, Landroidx/activity/ComponentActivity;->onResume()V

    invoke-static {p0}, Lcom/hamza/gotube/mod/ResumeHook;->onResume(Landroid/app/Activity;)V

    return-void
.end method

.method protected onPause()V
    .locals 0

    invoke-static {p0}, Lcom/hamza/gotube/mod/ResumeHook;->onPause(Landroid/app/Activity;)V

    invoke-super {p0}, Landroidx/activity/ComponentActivity;->onPause()V

    return-void
.end method""")

# --- 2a) copy confirmation (phrase action bar) ---
COPY = UI + "PhraseSelectionKt$PhraseActionBar$3$1$1$actions$1$1$1.smali"
ok &= patch(COPY, """    :cond_0
    :goto_0
    sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;""",
"""    :cond_0
    :goto_0
    invoke-static {}, Lcom/hamza/gotube/mod/FeedbackHook;->copied()V

    sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;""")

# --- 2b) favourite confirmation + resume after word save ---
SAVE = UI + "WordLearningSheetKt$WordLearningDialog$save$1$1$1.smali"
ok &= patch(SAVE, """    invoke-virtual {v0, v2}, Lcom/kienhoang/dualsubreplay/ui/WordSaving;->setSaved(Z)V
""",
"""    invoke-virtual {v0, v2}, Lcom/kienhoang/dualsubreplay/ui/WordSaving;->setSaved(Z)V

    iget-object v4, v1, Lcom/kienhoang/dualsubreplay/ui/WordLearningSheetKt$WordLearningDialog$save$1$1$1;->$selection:Lcom/kienhoang/dualsubreplay/data/LearningWordSelection;

    invoke-virtual {v4}, Lcom/kienhoang/dualsubreplay/data/LearningWordSelection;->getToken()Lcom/kienhoang/dualsubreplay/data/AnalyzedToken;

    move-result-object v4

    invoke-virtual {v4}, Lcom/kienhoang/dualsubreplay/data/AnalyzedToken;->getText()Ljava/lang/String;

    move-result-object v4

    invoke-static {v4}, Lcom/hamza/gotube/mod/FeedbackHook;->addedFavorite(Ljava/lang/String;)V

    invoke-static {}, Lcom/hamza/gotube/mod/ResumeHook;->resumeNow()V
""")

# --- 2c) Anki confirmation + resume after successful send ---
ANKI = UI + "WordCardSend$send$1.smali"
ok &= patch(ANKI, """    invoke-static {v1, v2}, Lcom/kienhoang/dualsubreplay/ui/WordCardSend;->access$setSentNow(Lcom/kienhoang/dualsubreplay/ui/WordCardSend;Ljava/util/Set;)V

    goto :goto_3""",
"""    invoke-static {v1, v2}, Lcom/kienhoang/dualsubreplay/ui/WordCardSend;->access$setSentNow(Lcom/kienhoang/dualsubreplay/ui/WordCardSend;Ljava/util/Set;)V

    iget-object v1, p0, Lcom/kienhoang/dualsubreplay/ui/WordCardSend$send$1;->$word:Lcom/kienhoang/dualsubreplay/data/SavedWord;

    invoke-virtual {v1}, Lcom/kienhoang/dualsubreplay/data/SavedWord;->getWord()Ljava/lang/String;

    move-result-object v1

    invoke-static {v1}, Lcom/hamza/gotube/mod/FeedbackHook;->addedAnki(Ljava/lang/String;)V

    invoke-static {}, Lcom/hamza/gotube/mod/ResumeHook;->resumeNow()V

    goto :goto_3""")

# --- 3) YouTube ad blocker: intercept + install ---
YT = UI + "YouTubeBrowserScreenKt$SingleYouTubePage$webView$1$2$3.smali"
ok &= patch(YT, """    :cond_0
    invoke-super {p0, p1, p2}, Landroid/webkit/WebViewClient;->shouldInterceptRequest(Landroid/webkit/WebView;Landroid/webkit/WebResourceRequest;)Landroid/webkit/WebResourceResponse;

    move-result-object v0""",
"""    :cond_0
    invoke-static {p1, p2}, Lcom/hamza/gotube/mod/YtAdBlockHook;->intercept(Landroid/webkit/WebView;Landroid/webkit/WebResourceRequest;)Landroid/webkit/WebResourceResponse;

    move-result-object v0

    if-nez v0, :goto_0

    invoke-super {p0, p1, p2}, Landroid/webkit/WebViewClient;->shouldInterceptRequest(Landroid/webkit/WebView;Landroid/webkit/WebResourceRequest;)Landroid/webkit/WebResourceResponse;

    move-result-object v0""")
ok &= patch(YT, """    .line 631
    invoke-super {p0, p1, p2}, Landroid/webkit/WebViewClient;->onPageFinished(Landroid/webkit/WebView;Ljava/lang/String;)V
""",
"""    .line 631
    invoke-super {p0, p1, p2}, Landroid/webkit/WebViewClient;->onPageFinished(Landroid/webkit/WebView;Ljava/lang/String;)V

    invoke-static {p1}, Lcom/hamza/gotube/mod/YtAdBlockHook;->install(Landroid/webkit/WebView;)V
""")
ok &= patch(YT, """    .line 623
    invoke-super {p0, p1, p2, p3}, Landroid/webkit/WebViewClient;->onPageStarted(Landroid/webkit/WebView;Ljava/lang/String;Landroid/graphics/Bitmap;)V
""",
"""    .line 623
    invoke-super {p0, p1, p2, p3}, Landroid/webkit/WebViewClient;->onPageStarted(Landroid/webkit/WebView;Ljava/lang/String;Landroid/graphics/Bitmap;)V

    invoke-static {p1}, Lcom/hamza/gotube/mod/YtAdBlockHook;->install(Landroid/webkit/WebView;)V
""")

# tracker (and pruning) in the series browser too, for resume there
SERIES = UI + "SeriesBrowserKt$SeriesBrowserScreen$6$1$1$4$1$1$1$6.smali"
ok &= patch(SERIES, """    const-string v0, "url"

    invoke-static {p2, v0}, Lkotlin/jvm/internal/Intrinsics;->checkNotNullParameter(Ljava/lang/Object;Ljava/lang/String;)V

    .line 1230""",
"""    const-string v0, "url"

    invoke-static {p2, v0}, Lkotlin/jvm/internal/Intrinsics;->checkNotNullParameter(Ljava/lang/Object;Ljava/lang/String;)V

    invoke-static {p1}, Lcom/hamza/gotube/mod/YtAdBlockHook;->install(Landroid/webkit/WebView;)V

    .line 1230""")

# --- 4) remove Twitter/X from About ---
ABOUT = UI + "AboutSettingsKt.smali"
p = ROOT / ABOUT
s = p.read_text(encoding="utf-8", errors="surrogateescape")
# whole AboutLink block for X: from its .line 55 sget to the AboutLink
# invoke with "about_x", stopping before the Instagram block (.line 56).
pat = re.compile(
    r"\n    \.line 55\n    sget v2, Lcom/kienhoang/dualsubreplay/R\$string;"
    r"->about_x_twitter:I\n.*?"
    r'const-string v3, "about_x"\n\n    const/16 v6, 0x30\n\n'
    r"    invoke-static \{v2, v3, v7, v4, v6\}, "
    r"Lcom/kienhoang/dualsubreplay/ui/AboutSettingsKt;->AboutLink"
    r"\(ILjava/lang/String;Lkotlin/jvm/functions/Function0;"
    r"Landroidx/compose/runtime/Composer;I\)V\n",
    re.S)
s, n = pat.subn("\n", s, count=1)
print("removed X AboutLink block:", n)
ok &= n == 1
# its click lambda method
pat = re.compile(
    r"\n\.method private static final AboutSettingsSection\$lambda\$0\$1\$0"
    r"\(Landroidx/compose/ui/platform/UriHandler;\)Lkotlin/Unit;\n.*?"
    r"\n\.end method\n", re.S)
s, n = pat.subn("\n", s, count=1)
print("removed X lambda method:", n)
ok &= n == 1
# URL field
s, n = re.subn(r'\.field private static final HAMZA_X_URL:Ljava/lang/String;'
               r' = "https://x\.com/HOucheou"\n', "", s, count=1)
print("removed HAMZA_X_URL field:", n)
ok &= n == 1
p.write_text(s, encoding="utf-8", errors="surrogateescape")
# synthetic lambda class file (only referenced by the removed block)
lam = ROOT / (UI + "AboutSettingsKt$$ExternalSyntheticLambda5.smali")
if lam.exists():
    lam.unlink()
    print("deleted AboutSettingsKt$$ExternalSyntheticLambda5.smali")
else:
    print("lambda5 file missing (already gone?)")

# --- 5) hide waiting-for-next-caption text ---
CAP = UI + "CaptionPresentationKt.smali"
ok &= patch(CAP, """    .line 193
    if-eqz v21, :cond_15
""",
"""    .line 193
    goto :cond_15
""")

# --- 6) shake report email + Gmail direct ---
SHAKE = UI + "ShakeReportKt.smali"
p = ROOT / SHAKE
s = p.read_text(encoding="utf-8", errors="surrogateescape")
n = s.count("old-report@example.com")
s = s.replace("old-report@example.com", "gotube2005ox@gmail.com")
print("shake email replacements in smali:", n)
ok &= n == 3
s = s.replace("(1.0)", "(1.6)")
p.write_text(s, encoding="utf-8", errors="surrogateescape")
ok &= patch(SHAKE, """    invoke-static {v7, v1}, Landroid/content/Intent;->createChooser(Landroid/content/Intent;Ljava/lang/CharSequence;)Landroid/content/Intent;

    move-result-object v1

    invoke-virtual {p0, v1}, Landroid/content/Context;->startActivity(Landroid/content/Intent;)V
""",
"""    invoke-static {p0, v7}, Lcom/hamza/gotube/mod/ShakeMailHook;->open(Landroid/content/Context;Landroid/content/Intent;)Z

    move-result v6
""")

# --- strings: blank about_x_twitter + waiting text everywhere;
#     shake email in EN/AR notes ---
for strings in sorted(ROOT.glob("res/values*/strings.xml")):
    s = strings.read_text(encoding="utf-8", errors="surrogateescape")
    orig = s
    for name in ("about_x_twitter", "player_waiting_next_caption"):
        s = re.sub(r'(<string name="' + name + r'"[^>]*>)[^<]*(</string>)',
                   r"\g<1>\g<2>", s)
    s = s.replace("old-report@example.com", "gotube2005ox@gmail.com")
    if s != orig:
        strings.write_text(s, encoding="utf-8", errors="surrogateescape")
        print("strings updated", strings.relative_to(ROOT))

print("done" if ok else "FAILED")
sys.exit(0 if ok else 1)
