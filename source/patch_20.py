#!/usr/bin/env python3
"""GoTube 2.0 (run from mod/ on apktool-out in 1.9.3 state).

1) CC sync fix is in CcSyncHook.java (button state authoritative;
   the 1.9 track check overwrote "off" back to "on").
2) Duolingo flame redesign is in FlameHook.java (drawn gradient
   flame, white pill, grey frozen state).
3) Picture-in-Picture: PipHook.java + manifest flags + three new
   MainActivity methods below. New methods only -- no existing
   method body is touched, so no live register can be clobbered:
   onUserLeaveHint/onPictureInPictureModeChanged use p0/p1/p2
   read-only; onBackPressed uses fresh v0 for the boolean result.
4) Ad stopping (mute/hide/skip/seek-to-end, rate forced to 1,
   never x2) is in YtAdBlockHook.java.

Plus version 2.0 / versionCode 60, drawer «GoTube 2.0», shake
subject (2.0). New classes13.dex (all newsrc incl. PipHook, no
stubs) goes in apktool-out/unknown/.
"""
import pathlib

ROOT = pathlib.Path(__file__).parent / "apktool-out"
UI = "smali_classes4/com/kienhoang/dualsubreplay/ui/"
MAIN = "smali_classes3/com/kienhoang/dualsubreplay/MainActivity.smali"


def patch(path, old, new, count=1):
    p = ROOT / path
    s = p.read_text(encoding="utf-8", errors="surrogateescape")
    if old not in s:
        if new in s:
            print("already patched", path)
            return True
        print("NOT FOUND in", path, ":", old[:120])
        return False
    p.write_text(s.replace(old, new, count), encoding="utf-8",
                 errors="surrogateescape")
    print("patched", path)
    return True


ok = True

# --- version + drawer header + shake subject ---
ok &= patch("apktool.yml", "versionCode: 59", "versionCode: 60")
ok &= patch("apktool.yml", "versionName: 1.9.3", "versionName: 2.0")
ok &= patch(UI + "AppNavigationKt.smali", '"GoTube 1.9.3"',
            '"GoTube 2.0"')
ok &= patch(UI + "ShakeReportKt.smali", "(1.9.3)", "(2.0)")

# --- manifest: PiP support on MainActivity ---
ok &= patch(
    "AndroidManifest.xml",
    '<activity android:configChanges="keyboard|keyboardHidden|'
    'orientation|screenLayout|screenSize|smallestScreenSize" '
    'android:exported="true" android:launchMode="singleTask" '
    'android:name="com.kienhoang.dualsubreplay.MainActivity" '
    'android:windowSoftInputMode="adjustResize">',
    '<activity android:configChanges="keyboard|keyboardHidden|'
    'orientation|screenLayout|screenSize|smallestScreenSize|density" '
    'android:exported="true" android:launchMode="singleTask" '
    'android:name="com.kienhoang.dualsubreplay.MainActivity" '
    'android:resizeableActivity="true" '
    'android:supportsPictureInPicture="true" '
    'android:windowSoftInputMode="adjustResize">')

# --- MainActivity: new PiP lifecycle methods (appended) ---
# Register audit: these are brand-new methods; .locals 1 with v0
# written by move-result before any read; p0/p1/p2 never written.
PIP_METHODS = '''
.method protected onUserLeaveHint()V
    .locals 0

    invoke-static {p0}, Lcom/hamza/gotube/mod/PipHook;->onUserLeaveHint(Landroid/app/Activity;)V

    invoke-super {p0}, Landroidx/activity/ComponentActivity;->onUserLeaveHint()V

    return-void
.end method

.method public onPictureInPictureModeChanged(ZLandroid/content/res/Configuration;)V
    .locals 0

    invoke-static {p0, p1, p2}, Lcom/hamza/gotube/mod/PipHook;->onModeChanged(Landroid/app/Activity;ZLandroid/content/res/Configuration;)V

    invoke-super {p0, p1, p2}, Landroidx/activity/ComponentActivity;->onPictureInPictureModeChanged(ZLandroid/content/res/Configuration;)V

    return-void
.end method

.method public onBackPressed()V
    .locals 1

    invoke-static {p0}, Lcom/hamza/gotube/mod/PipHook;->onBack(Landroid/app/Activity;)Z

    move-result v0

    if-nez v0, :cond_gotube_pip20

    invoke-super {p0}, Landroidx/activity/ComponentActivity;->onBackPressed()V

    :cond_gotube_pip20
    return-void
.end method
'''

p = ROOT / MAIN
s = p.read_text(encoding="utf-8", errors="surrogateescape")
if "PipHook;->onUserLeaveHint" in s:
    print("already patched", MAIN)
else:
    p.write_text(s.rstrip() + "\n" + PIP_METHODS, encoding="utf-8",
                 errors="surrogateescape")
    print("patched", MAIN)

print("ALL OK" if ok else "SOME PATCHES FAILED")
raise SystemExit(0 if ok else 1)
