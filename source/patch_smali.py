#!/usr/bin/env python3
"""Surgical smali patches for GoTube mod. Run from apktool-out dir parent (mod/)."""
import pathlib, re, sys
ROOT = pathlib.Path(__file__).parent / "apktool-out"

def patch(path, old, new, count=1):
    p = ROOT / path
    s = p.read_text(encoding="utf-8", errors="surrogateescape")
    if old not in s:
        print("NOT FOUND in", path, ":", old[:120].replace("\n", "\\n"))
        return False
    s = s.replace(old, new, count)
    p.write_text(s, encoding="utf-8", errors="surrogateescape")
    print("patched", path)
    return True

# 1) storedAppThemeAccentKey: accept custom:FFRRGGBB
patch("smali_classes4/com/kienhoang/dualsubreplay/ui/SubtitleColorsKt.smali",
""".method public static final storedAppThemeAccentKey(Ljava/lang/String;)Ljava/lang/String;
    .locals 7
    .param p0, "raw"    # Ljava/lang/String;
""",
""".method public static final storedAppThemeAccentKey(Ljava/lang/String;)Ljava/lang/String;
    .locals 7
    .param p0, "raw"    # Ljava/lang/String;

    if-eqz p0, :gt_not_custom_key

    const-string v0, "custom:"

    invoke-virtual {p0, v0}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z

    move-result v0

    if-eqz v0, :gt_not_custom_key

    return-object p0

    :gt_not_custom_key
""")

# 2) appThemeAccentColor: parse custom:FFRRGGBB
patch("smali_classes4/com/kienhoang/dualsubreplay/ui/SubtitleColorsKt.smali",
"""    invoke-static {p0, v0}, Lkotlin/jvm/internal/Intrinsics;->checkNotNullParameter(Ljava/lang/Object;Ljava/lang/String;)V

    .line 128
    invoke-static {}, Lcom/kienhoang/dualsubreplay/ui/AppThemeAccentOption;->getEntries()Lkotlin/enums/EnumEntries;""",
"""    invoke-static {p0, v0}, Lkotlin/jvm/internal/Intrinsics;->checkNotNullParameter(Ljava/lang/Object;Ljava/lang/String;)V

    const-string v0, "custom:"

    invoke-virtual {p0, v0}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z

    move-result v0

    if-eqz v0, :gt_not_custom_color

    :try_gt_custom_start
    const/4 v0, 0x7

    invoke-virtual {p0, v0}, Ljava/lang/String;->substring(I)Ljava/lang/String;

    move-result-object v0

    const/16 v1, 0x10

    invoke-static {v0, v1}, Ljava/lang/Long;->parseLong(Ljava/lang/String;I)J

    move-result-wide v0

    invoke-static {v0, v1}, Landroidx/compose/ui/graphics/ColorKt;->Color(J)J

    move-result-wide v0

    return-wide v0
    :try_gt_custom_end
    .catch Ljava/lang/Exception; {:try_gt_custom_start .. :try_gt_custom_end} :gt_not_custom_color

    :gt_not_custom_color
    .line 128
    invoke-static {}, Lcom/kienhoang/dualsubreplay/ui/AppThemeAccentOption;->getEntries()Lkotlin/enums/EnumEntries;""")

# 3) Swatch click lambda: open color wheel on lavender re-tap
# Find lambda body first via regex print in caller; patch inserted at method start.
p = ROOT / "smali_classes4/com/kienhoang/dualsubreplay/ui/AppearanceCustomizationSettingsKt.smali"
s = p.read_text(encoding="utf-8", errors="surrogateescape")
m = re.search(r"\.method private static final SettingsColorSwatchRow\$lambda\$0\$0\$0\$0\(Lkotlin/jvm/functions/Function1;Lcom/kienhoang/dualsubreplay/ui/ColorSettingOption;\)Lkotlin/Unit;\n(.*?)\n\.end method", s, re.S)
print("swatch lambda found:", bool(m))
if m:
    print(m.group(0)[:1500])
