#!/usr/bin/env python3
"""GoTube 2.2 (run from mod/ on apktool-out in 2.1 state).

«🧭 استكشاف Explore» item at the top of the series browser
three-dot menu (user-supplied BrowserExploreHook adapted per
correction: menu item, NOT floating) opens the current
non-YouTube page in ExploreActivity via the "url" extra.
One read-only smali invoke (composer register) in the menu
content lambda; rest in classes13.dex (own hooks).
Only version bumps here: 2.2/62, drawer «GoTube 2.2», shake (2.2).
"""
import pathlib
ROOT = pathlib.Path(__file__).parent / "apktool-out"
UI = "smali_classes4/com/kienhoang/dualsubreplay/ui/"
def patch(path, old, new, count=1):
    p = ROOT / path
    s = p.read_text(encoding="utf-8", errors="surrogateescape")
    if old not in s:
        if new in s:
            print("already patched", path); return True
        print("NOT FOUND in", path, ":", old[:120]); return False
    p.write_text(s.replace(old, new, count), encoding="utf-8", errors="surrogateescape")
    print("patched", path); return True
ok = True
ok &= patch("apktool.yml", "versionCode: 61", "versionCode: 62")
ok &= patch("apktool.yml", "versionName: 2.1", "versionName: 2.2")
ok &= patch(UI + "AppNavigationKt.smali", '"GoTube 2.1"', '"GoTube 2.2"')
ok &= patch(UI + "ShakeReportKt.smali", "(2.1)", "(2.2)")

# «🧭 استكشاف Explore» as first item of the browser three-dot
# DropdownMenu: one range invoke just before the first existing
# DropdownMenuItem (.line 754), inside shouldExecute; p24 is the
# Composer (v56 with .locals 32), read-only, no register written.
ok &= patch(
    UI + "SeriesBrowserKt.smali",
    "    .line 754\n    move/from16 v12, v16\n",
    "    invoke-static/range {v56 .. v56}, "
    "Lcom/hamza/gotube/mod/BrowserExploreHook;"
    "->menuItem(Landroidx/compose/runtime/Composer;)V\n\n"
    "    .line 754\n    move/from16 v12, v16\n")

print("OK" if ok else "FAILED")
raise SystemExit(0 if ok else 1)
