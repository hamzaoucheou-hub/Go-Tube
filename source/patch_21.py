#!/usr/bin/env python3
"""GoTube 2.1 (run from mod/ on apktool-out in 2.0 state).

Adds Explore (upstream DualSub Replay side-menu feature) as own
classes in classes13.dex: ExploreHook (drawer button) +
ExploreActivity (local videos + subtitle file + dual Arabic
translation, web browsing with dual captions/page translation).

Smali insertion audit: one invoke-static after drawerStreak in
AppNavigationKt, passing v2 (Composer) read-only; no register is
written, so no live register can be clobbered (1.9 lesson).
Manifest: one new exported=false activity. Version 2.1/61,
drawer «GoTube 2.1», shake subject (2.1).
"""
import pathlib

ROOT = pathlib.Path(__file__).parent / "apktool-out"
UI = "smali_classes4/com/kienhoang/dualsubreplay/ui/"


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
ok &= patch("apktool.yml", "versionCode: 60", "versionCode: 61")
ok &= patch("apktool.yml", "versionName: 2.0", "versionName: 2.1")
ok &= patch(UI + "AppNavigationKt.smali", '"GoTube 2.0"', '"GoTube 2.1"')
ok &= patch(UI + "ShakeReportKt.smali", "(2.0)", "(2.1)")

# Drawer: Explore button right under the streak line.
# v2 holds the Composer and is only read by the invoke.
ok &= patch(
    UI + "AppNavigationKt.smali",
    "    invoke-static {v2}, Lcom/hamza/gotube/mod/StreakHook;"
    "->drawerStreak(Landroidx/compose/runtime/Composer;)V\n",
    "    invoke-static {v2}, Lcom/hamza/gotube/mod/StreakHook;"
    "->drawerStreak(Landroidx/compose/runtime/Composer;)V\n\n"
    "    invoke-static {v2}, Lcom/hamza/gotube/mod/ExploreHook;"
    "->drawerExplore(Landroidx/compose/runtime/Composer;)V\n")

# Manifest: ExploreActivity next to MainActivity.
ok &= patch(
    "AndroidManifest.xml",
    '        <activity android:configChanges="keyboard|keyboardHidden|'
    'orientation|screenLayout|screenSize|smallestScreenSize|density"',
    '        <activity android:configChanges="keyboard|keyboardHidden|'
    'orientation|screenLayout|screenSize|smallestScreenSize|density" '
    'android:exported="false" '
    'android:name="com.hamza.gotube.mod.ExploreActivity" '
    'android:windowSoftInputMode="adjustResize"/>\n'
    '        <activity android:configChanges="keyboard|keyboardHidden|'
    'orientation|screenLayout|screenSize|smallestScreenSize|density"')

print("OK" if ok else "FAILED")
raise SystemExit(0 if ok else 1)
