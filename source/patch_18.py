#!/usr/bin/env python3
"""GoTube 1.8 patches (run from mod/ on the apktool-out tree in 1.7.2 state).

User cancelled ALL own-ads work and asked for a streak system with a
reminder before losing the streak.

REMOVED (own ads, completely):
  - Start.io SDK: classes14.dex deleted, SDK manifest activities/
    services/boot receiver, APPLICATION_ID + TEST_ADS meta-data,
    AD_ID / ACCESS_WIFI_STATE / BIND_GET_INSTALL_REFERRER_SERVICE
    permissions, wifi uses-feature, SDK <queries> MAIN intent,
    io_start_* ids, io_start_info drawable, VAST endcard asset,
    cleartext whitelist for startapp/start.io domains, AdsHook
    (deleted from newsrc; hooks in MainActivity/AppNavigationKt
    removed or replaced), ad diagnostics in shake-report e-mail,
    Start.io whitelist in YtAdBlockHook.
  - RECEIVE_BOOT_COMPLETED is kept: now used by the streak reminder.
  - Kept: YouTube/series ad BLOCKING (incl. adblock_domains.txt,
    which lists startapp domains as blocked), YouTube-home cold
    start, all 1.6 features, no banner/Instagram/TikTok/CC notice/
    AI button/beta.

ADDED (streak + reminder, logic in newsrc StreakHook/StreakReceiver,
shipped in the rebuilt classes13.dex placed in apktool-out/unknown/):
  - Day counts on: add to AnkiDroid/favourites (FeedbackHook),
    flashcard review (FsrsScheduler.review hook below), or ~60s of
    playing video (StreakHook watcher). Opening the app alone does
    not count. Upstream immersion streak in Progress is untouched.
  - Drawer header: «🔥 ستريك: N يوم» line + «تفاصيل الستريك
    والتذكير» button (current/best/today/last-7-days dialog with
    reminder toggle + first-reminder hour choice).
  - Reminder: inexact alarms ~20:00 (adjustable 18-21) and ~22:30
    when the streak is at risk; StreakReceiver reschedules after
    reboot/app update; POST_NOTIFICATIONS requested with an Arabic
    explanation dialog on first launch (Android 13+).
Plus version 1.8 / versionCode 55, drawer «GoTube 1.8», shake (1.8).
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

# --- version + drawer header + shake subject ---
ok &= patch("apktool.yml", "versionCode: 54", "versionCode: 55")
ok &= patch("apktool.yml", "versionName: 1.7.2", "versionName: 1.8")
NAV = UI + "AppNavigationKt.smali"
ok &= patch(NAV, '"GoTube 1.7.2"', '"GoTube 1.8"')
shake = ROOT / (UI + "ShakeReportKt.smali")
s = shake.read_text(encoding="utf-8", errors="surrogateescape")
if "(1.7.2)" in s:
    shake.write_text(s.replace("(1.7.2)", "(1.8)"), encoding="utf-8",
                     errors="surrogateescape")
    print("shake subject -> 1.8")
else:
    print("shake subject (1.7.2) not found"); ok = False

# --- MainActivity: AdsHook hooks -> StreakHook hooks ---
MAIN = "smali_classes3/com/kienhoang/dualsubreplay/MainActivity.smali"
ok &= patch(MAIN,
    "invoke-static {p0, p1}, Lcom/hamza/gotube/mod/AdsHook;->onMainCreate(Landroid/app/Activity;Landroid/os/Bundle;)V",
    "invoke-static {p0, p1}, Lcom/hamza/gotube/mod/StreakHook;->onMainCreate(Landroid/app/Activity;Landroid/os/Bundle;)V")
ok &= patch(MAIN,
    "invoke-static {p0}, Lcom/hamza/gotube/mod/AdsHook;->onResume(Landroid/app/Activity;)V",
    "invoke-static {p0}, Lcom/hamza/gotube/mod/StreakHook;->onResume(Landroid/app/Activity;)V")
ok &= patch(MAIN,
    "invoke-static {p0}, Lcom/hamza/gotube/mod/AdsHook;->onPause(Landroid/app/Activity;)V",
    "invoke-static {p0}, Lcom/hamza/gotube/mod/StreakHook;->onPause(Landroid/app/Activity;)V")

# --- series-browser click: unwrap the interstitial wrapper ---
ok &= patch(NAV, """    move-object/from16 v2, p2

    invoke-static {v2}, Lcom/hamza/gotube/mod/AdsHook;->wrapBrowser(Lkotlin/jvm/functions/Function0;)Lkotlin/jvm/functions/Function0;

    move-result-object v2

    move-object/from16 v0, p5""",
"""    move-object/from16 v2, p2

    move-object/from16 v0, p5""")

# --- drawer header: streak line + details button under the title ---
ok &= patch(NAV, """    invoke-static {v2, v0}, Lcom/kienhoang/dualsubreplay/ui/AppNavigationKt;->MenuTitle(Landroidx/compose/runtime/Composer;I)V

    .line 283""",
"""    invoke-static {v2, v0}, Lcom/kienhoang/dualsubreplay/ui/AppNavigationKt;->MenuTitle(Landroidx/compose/runtime/Composer;I)V

    invoke-static {v2}, Lcom/hamza/gotube/mod/StreakHook;->drawerStreak(Landroidx/compose/runtime/Composer;)V

    .line 283""")

# --- flashcard review counts toward the streak ---
FSRS = "smali_classes3/com/kienhoang/dualsubreplay/data/FsrsScheduler.smali"
ok &= patch(FSRS, """.method public final review(Lcom/kienhoang/dualsubreplay/data/SavedWord;Lcom/kienhoang/dualsubreplay/data/ReviewRating;J)Lcom/kienhoang/dualsubreplay/data/FsrsReviewResult;
    .locals 8
    .param p1, "word"    # Lcom/kienhoang/dualsubreplay/data/SavedWord;
    .param p2, "rating"    # Lcom/kienhoang/dualsubreplay/data/ReviewRating;
    .param p3, "now"    # J
""",
""".method public final review(Lcom/kienhoang/dualsubreplay/data/SavedWord;Lcom/kienhoang/dualsubreplay/data/ReviewRating;J)Lcom/kienhoang/dualsubreplay/data/FsrsReviewResult;
    .locals 8
    .param p1, "word"    # Lcom/kienhoang/dualsubreplay/data/SavedWord;
    .param p2, "rating"    # Lcom/kienhoang/dualsubreplay/data/ReviewRating;
    .param p3, "now"    # J

    invoke-static {}, Lcom/hamza/gotube/mod/StreakHook;->recordFromReview()V
""")

# --- manifest: strip SDK, add streak receiver + notification permission ---
MAN = ROOT / "AndroidManifest.xml"
m = MAN.read_text(encoding="utf-8")
for line in [
    '    <uses-permission android:name="android.permission.ACCESS_WIFI_STATE"/>\n',
    '    <uses-permission android:name="com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE"/>\n',
    '    <uses-permission android:name="com.google.android.gms.permission.AD_ID"/>\n',
    '    <uses-feature android:name="android.hardware.wifi" android:required="false"/>\n',
    '        <meta-data android:name="com.startapp.sdk.APPLICATION_ID" android:value="REMOVED_APP_ID"/>\n',
    '        <meta-data android:name="com.hamza.gotube.TEST_ADS" android:value="false"/>\n',
    '        <meta-data android:name="com.hamza.gotube.TEST_ADS" android:value="true"/>\n',
]:
    if line in m:
        m = m.replace(line, "", 1)
        print("manifest removed:", line.strip()[:70])
    elif "TEST_ADS" not in line:
        print("manifest line NOT FOUND:", line.strip()[:70]); ok = False

queries_main = """        <intent>
            <action android:name="android.intent.action.MAIN"/>
        </intent>
"""
if queries_main in m:
    m = m.replace(queries_main, "", 1)
    print("manifest queries MAIN intent removed")
else:
    print("manifest queries MAIN intent NOT FOUND"); ok = False

sdk_components = """            <activity android:configChanges="orientation|screenSize|screenLayout|keyboardHidden" android:name="com.startapp.sdk.adsbase.consent.ConsentActivity" android:theme="@android:style/Theme.Translucent"/>
        <activity android:name="com.startapp.sdk.ads.list3d.List3DActivity" android:theme="@android:style/Theme"/>
        <activity android:configChanges="orientation|screenSize|screenLayout|keyboardHidden" android:name="com.startapp.sdk.ads.interstitials.OverlayActivity" android:theme="@android:style/Theme.Translucent"/>
        <service android:name="com.startapp.sdk.cachedservice.BackgroundService"/>
        <service android:name="com.startapp.sdk.jobs.SchedulerService" android:permission="android.permission.BIND_JOB_SERVICE"/>
        <receiver android:exported="true" android:name="com.startapp.sdk.adsbase.remoteconfig.BootCompleteListener">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED"/>
            </intent-filter>
        </receiver>
"""
if sdk_components in m:
    m = m.replace(sdk_components, "", 1)
    print("manifest SDK components removed")
else:
    print("manifest SDK components NOT FOUND"); ok = False

if "POST_NOTIFICATIONS" not in m:
    anchor = '    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED"/>\n'
    assert anchor in m
    m = m.replace(anchor, anchor +
                  '    <uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>\n', 1)
    print("manifest POST_NOTIFICATIONS added")

receiver = """        <receiver android:exported="true" android:name="com.hamza.gotube.mod.StreakReceiver">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED"/>
                <action android:name="android.intent.action.MY_PACKAGE_REPLACED"/>
            </intent-filter>
        </receiver>
"""
if "StreakReceiver" not in m and "</application>" in m:
    m = m.replace("</application>", receiver + "    </application>", 1)
    print("manifest StreakReceiver added")
else:
    print("manifest StreakReceiver state unexpected"); ok = False
MAN.write_text(m, encoding="utf-8")

# --- network security: drop Start.io cleartext whitelist ---
NSC = ROOT / "res/xml/network_security_config.xml"
n = NSC.read_text(encoding="utf-8")
block = """    <domain-config cleartextTrafficPermitted="true">
        <domain includeSubdomains="true">startappnetwork.com</domain>
        <domain includeSubdomains="true">startapp.com</domain>
        <domain includeSubdomains="true">start.io</domain>
    </domain-config>
"""
if block in n:
    NSC.write_text(n.replace(block, "", 1), encoding="utf-8")
    print("network_security_config: Start.io whitelist removed")
else:
    print("network_security_config whitelist NOT FOUND"); ok = False

# --- SDK resources: io_start ids, drawable, asset, SDK dex ---
ids = ROOT / "res/values/ids.xml"
lines = ids.read_text(encoding="utf-8").splitlines(keepends=True)
kept = [l for l in lines if "io_start" not in l]
print("ids.xml: removed", len(lines) - len(kept), "io_start ids")
ids.write_text("".join(kept), encoding="utf-8")
for rel in ["res/drawable/io_start_info.xml",
            "assets/io_start_sdk_vast_endcard_smart.html",
            "unknown/classes14.dex"]:
    f = ROOT / rel
    if f.exists():
        f.unlink()
        print("deleted", rel)
    else:
        print("already absent", rel)

print("done" if ok else "FAILED")
sys.exit(0 if ok else 1)
