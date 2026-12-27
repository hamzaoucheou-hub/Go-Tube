#!/usr/bin/env python3
"""Sublingo 2.3 (run from mod/ on apktool-out in 2.2 state).

Rename GoTube -> Sublingo everywhere user-visible, preserving
every feature/removal exactly. Kept deliberately (data/compat):
Anki deck/note-type/tag names and the strings naming them,
GoTube:: subdeck prefix, GoTubeCC/GoTubeExplore JS bridges,
export filenames (GoTube-Backup-/Flashcards/Anki.tsv),
package com.hamza.ox3ospanish, report e-mail, internal class
names. Upstream Linami 1.13.2 ports live in newsrc hooks
(progress calendar, Explore level/topic, captions after ad).
"""
import pathlib, re
ROOT = pathlib.Path(__file__).parent / "apktool-out"
UI = "smali_classes4/com/kienhoang/dualsubreplay/ui/"
DATA = "smali_classes3/com/kienhoang/dualsubreplay/data/"

def patch(path, old, new, count=1):
    p = ROOT / path
    s = p.read_text(encoding="utf-8", errors="surrogateescape")
    if old not in s:
        if new in s:
            print("already patched", path); return True
        print("NOT FOUND in", path, ":", old[:100]); return False
    p.write_text(s.replace(old, new, count),
                 encoding="utf-8", errors="surrogateescape")
    print("patched", path); return True

ok = True
ok &= patch("apktool.yml", "versionCode: 62", "versionCode: 63")
ok &= patch("apktool.yml", "versionName: 2.2", "versionName: 2.3")

# --- string resources, all locales ---
# Strings naming the actual Anki deck/note type keep "GoTube"
# so the text still matches the user's existing deck.
KEEP = {"anki_connected_message", "study_ankiconnect_deck_automatic",
        "study_ankiconnect_description", "study_ankidroid_description"}
total = 0
for f in sorted((ROOT / "res").glob("values*/strings.xml")):
    lines = f.read_text(encoding="utf-8").split("\n")
    changed = 0
    for i, line in enumerate(lines):
        if "GoTube" not in line:
            continue
        m = re.search(r'name="([^"]+)"', line)
        if m and m.group(1) in KEEP:
            continue
        # never touch the report e-mail
        lines[i] = line.replace("gotube2005ox@gmail.com", "\x00MAIL\x00") \
                       .replace("GoTube", "Sublingo") \
                       .replace("\x00MAIL\x00", "gotube2005ox@gmail.com")
        changed += 1
    if changed:
        f.write_text("\n".join(lines), encoding="utf-8")
        print("strings", f.parent.name, changed)
        total += changed
print("string lines renamed:", total)

# --- smali user-visible strings ---
ok &= patch(UI + "AppNavigationKt.smali",
            '"GoTube 2.2"', '"Sublingo 2.3"')
ok &= patch(UI + "ShakeReportKt.smali",
            '"GoTube \\u2014 ', '"Sublingo \\u2014 ')
ok &= patch(UI + "ShakeReportKt.smali", "(2.2)\"", "(2.3)\"")
ok &= patch(DATA + "ProblemLogKt.smali",
            '"GoTube problem report ("', '"Sublingo problem report ("')
ok &= patch("smali_classes7/com/kienhoang/dualsubreplay/assistant/"
            "AiActionsKt.smali",
            "from the GoTube team", "from the Sublingo team")
ok &= patch(DATA + "AnkiDroidNotesKt.smali",
            '";end\\">GoTube "', '";end\\">Sublingo "')
ok &= patch(DATA + "SyncedLyricsSource.smali",
            '"GoTube/1.0"', '"Sublingo/1.0"')
ok &= patch(UI + "AppNoticesKt$ReportProblemDialog$copy$1$1$1.smali",
            'const-string v4, "GoTube"',
            'const-string v4, "Sublingo"')
# AI answer report subject (find its file)
hits = [p for p in ROOT.glob("smali_classes*/**/*.smali")
        if "GoTube AI answer report" in
        p.read_text(encoding="utf-8", errors="ignore")]
for p in hits:
    ok &= patch(str(p.relative_to(ROOT)),
                '"GoTube AI answer report ("',
                '"Sublingo AI answer report ("')
print("ai-report files:", len(hits))

print("OK" if ok else "FAILED")
raise SystemExit(0 if ok else 1)
