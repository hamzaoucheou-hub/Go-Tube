#!/usr/bin/env python3
"""GoTube 1.9.1 crash fix (run from mod/ on apktool-out in 1.9 state).

User report: 1.9 opens then exits (launch crash). Audit of the 1.9
diff found no single proven crasher; the new launch-time entry
points were StreakHook.onResume starting CcSyncHook/FlameHook
pollers immediately and unguarded, CcSyncHook.gate() read during
composition, and FavoriteHook.action() building a PhraseAction via
a non-existent 6-arg constructor (real ctor is the synthetic
default one), returning null into SpreadBuilder.add(null) on every
tap-bar build.

Fixes are in the hook Java (rebuilt classes13.dex in
apktool-out/unknown/ before apktool b):
  - every hook entry point wrapped in try/catch(Throwable);
  - flame/CC pollers delayed 1.5s after resume, started separately
    guarded, cancelled on pause;
  - poller failure counters disable the feature for the session
    after 5 repeated failures instead of crashing;
  - FavoriteHook uses the real synthetic PhraseAction constructor.
This script only bumps version 1.9.1 / versionCode 57, drawer
«GoTube 1.9.1», shake subject (1.9.1).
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
ok &= patch("apktool.yml", "versionCode: 56", "versionCode: 57")
ok &= patch("apktool.yml", "versionName: 1.9", "versionName: 1.9.1")
ok &= patch(UI + "AppNavigationKt.smali", '"GoTube 1.9"', '"GoTube 1.9.1"')
ok &= patch(UI + "ShakeReportKt.smali", "(1.9)", "(1.9.1)")

print("ALL OK" if ok else "SOME PATCHES FAILED")
raise SystemExit(0 if ok else 1)
