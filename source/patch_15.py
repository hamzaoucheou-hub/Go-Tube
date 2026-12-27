#!/usr/bin/env python3
"""GoTube 1.5 patches: remove Instagram/TikTok, CC notice, and 'beta' name.
Run from mod/."""
import pathlib, re
ROOT = pathlib.Path(__file__).parent / "apktool-out"

def patch(path, old, new, count=1):
    p = ROOT / path
    s = p.read_text(encoding="utf-8", errors="surrogateescape")
    if old not in s:
        print("NOT FOUND in", path, ":", old[:100].replace("\n", "\\n"))
        return False
    p.write_text(s.replace(old, new, count), encoding="utf-8",
                 errors="surrogateescape")
    print("patched", path)
    return True

def drop_lines(path, needle):
    p = ROOT / path
    lines = p.read_text(encoding="utf-8", errors="surrogateescape").split("\n")
    kept = [l for l in lines if needle not in l]
    print("dropped", len(lines) - len(kept), "lines from", path)
    p.write_text("\n".join(kept), encoding="utf-8", errors="surrogateescape")

# version: 1.5, no beta
patch("apktool.yml", "versionCode: 47", "versionCode: 48")
patch("apktool.yml", "versionName: 1.4-beta", "versionName: 1.5")

# manifest: remove native Instagram/TikTok activity
drop_lines("AndroidManifest.xml", "com.hamza.gotube.mod.PlatformActivity")

NAV = "smali_classes4/com/kienhoang/dualsubreplay/ui/AppNavigationKt.smali"
patch(NAV, '"GoTube 1.4-beta"', '"GoTube 1.5"')
drop_lines(NAV, "PlatformHook;->setBrowserOpener")
drop_lines(NAV, "PlatformHook;->composeDrawerItems")

APP = "smali_classes4/com/kienhoang/dualsubreplay/ui/DualSubAppKt.smali"
drop_lines(APP, "PlatformHook;->setTranslateCue")
drop_lines(APP, "PlatformHook;->setBrowserTranslation")

drop_lines("smali_classes9/com/kienhoang/dualsubreplay/ui/theme/ThemeKt.smali",
           "PlatformHook;->init")
drop_lines("smali_classes4/com/kienhoang/dualsubreplay/ui/SeriesBrowserKt.smali",
           "PlatformHook;->init")

BRIDGE = ("smali_classes4/com/kienhoang/dualsubreplay/ui/"
          "SeriesBrowserKt$SeriesBrowserScreen$bridge$1$1.smali")
drop_lines(BRIDGE, "CcNotice;->onCcFound")

# BrowserSeed bookmark cleanup no longer needed (bookmarks were stripped
# in 1.2-1.4); remove call + its move-result so no IG/TT trace remains.
SEED = ("smali_classes4/com/kienhoang/dualsubreplay/ui/"
        "SeriesBrowserKt$SeriesBrowserScreen$3$1.smali")
p = ROOT / SEED
s = p.read_text(encoding="utf-8", errors="surrogateescape")
old = ("    invoke-static {v4}, Lcom/hamza/gotube/mod/BrowserSeed;"
       "->mergeBookmarks(Ljava/lang/String;)Ljava/lang/String;\n\n"
       "    move-result-object v4\n")
assert old in s, "BrowserSeed call not found"
p.write_text(s.replace(old, "", 1), encoding="utf-8", errors="surrogateescape")
print("removed BrowserSeed call")

# Scrub the word Beta/beta from user-visible string values in every locale
# (resource names like beta_offer_title stay; they are not shown).
changed = 0
for f in sorted(ROOT.glob("res/values*/strings.xml")):
    s = f.read_text(encoding="utf-8", errors="surrogateescape")
    def fix(m):
        t = m.group(2)
        t = re.sub(r"\s*\([Bb]eta\)", "", t)
        t = t.replace("Beta site", "extra site").replace("beta site", "extra site")
        t = t.replace("Settings → Beta", "Settings → Extras")
        t = re.sub(r"\b[Bb]eta\b", "Extras", t)
        return m.group(1) + t + m.group(3)
    s2 = re.sub(r'(<string name="[^"]+"[^>]*>)([^<]*)(</string>)', fix, s)
    if s2 != s:
        f.write_text(s2, encoding="utf-8", errors="surrogateescape")
        changed += 1
        print("beta-scrubbed", f.parent.name)
print("string files changed:", changed)
print("done")
