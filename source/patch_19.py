#!/usr/bin/env python3
"""GoTube 1.9 patches (run from mod/ on the apktool-out tree in 1.8 state).

User requests:
  1. Streak flame pill at the top of the YouTube interface,
     Duolingo-style (FlameHook native overlay; drawer streak kept).
  2. CC sync: turning YouTube's original CC off hides the app dual
     subtitles and vice versa (CcSyncHook poller + gate in
     showOriginal/showTranslation + «مزامنة CC مع يوتيوب» settings
     toggle, default ON).
  3. ⭐ «المفضلة» button in the word/sentence tap bar
     (FavoriteHook action after the Anki action, forced into the
     bar by the shownIn patch; saves via ControllerWords.getSave,
     existing favourites toast + streak).
  4. Upstream DualSub Replay new features since base 4f970f3a:
     feasible small ports only (see CHANGES_AR.md 1.9 section);
     large subsystems (Explore, Mods, My transcript, motion
     redesign...) are not portable via APK patching.
Plus version 1.9 / versionCode 56, drawer «GoTube 1.9», shake (1.9).
New hook classes ship in the rebuilt classes13.dex placed in
apktool-out/unknown/ before apktool b.
"""
import pathlib

ROOT = pathlib.Path(__file__).parent / "apktool-out"
UI = "smali_classes4/com/kienhoang/dualsubreplay/ui/"


def patch(path, old, new, count=1):
    p = ROOT / path
    s = p.read_text(encoding="utf-8", errors="surrogateescape")
    if new in s and old in new:
        print("already patched", path)
        return True
    if old not in s:
        if new in s:
            print("already patched", path)
            return True
        print("NOT FOUND in", path, ":", old[:120])
        return False
    if s.count(old) < count:
        print("COUNT MISMATCH in", path, ":", old[:120])
        return False
    p.write_text(s.replace(old, new, count), encoding="utf-8",
                 errors="surrogateescape")
    print("patched", path)
    return True


ok = True

# --- version + drawer header + shake subject ---
ok &= patch("apktool.yml", "versionCode: 55", "versionCode: 56")
ok &= patch("apktool.yml", "versionName: 1.8", "versionName: 1.9")
ok &= patch(UI + "AppNavigationKt.smali", '"GoTube 1.8"', '"GoTube 1.9"')
ok &= patch(UI + "ShakeReportKt.smali", "(1.8)", "(1.9)")

# --- CC sync gate in showOriginal / showTranslation ---
CAP = UI + "CaptionVisibilityKt.smali"
# showOriginal tail (.line 57) and showTranslation tail (.line 60)
# share the same final instructions; replace both occurrences.
tail = """    invoke-virtual {v0, v1}, Lcom/kienhoang/dualsubreplay/ui/CaptionVisibility;->visible(Z)Z

    move-result v0

    return v0
.end method"""
gated = """    invoke-virtual {v0, v1}, Lcom/kienhoang/dualsubreplay/ui/CaptionVisibility;->visible(Z)Z

    move-result v0

    invoke-static {p0, v0}, Lcom/hamza/gotube/mod/CcSyncHook;->gate(Ljava/lang/Object;Z)Z

    move-result v0

    return v0
.end method"""
s = (ROOT / CAP).read_text(encoding="utf-8", errors="surrogateescape")
n = s.count(tail)
print("caption gate tails found:", n)
if n == 0 and s.count("CcSyncHook;->gate") == 2:
    print("already patched", CAP)
elif n == 2:
    (ROOT / CAP).write_text(s.replace(tail, gated), encoding="utf-8",
                            errors="surrogateescape")
    print("patched", CAP)
else:
    ok = False

# --- settings toggle «مزامنة CC مع يوتيوب» under caption visibility ---
ok &= patch(UI + "SubtitleSettingsDialogKt.smali",
    """    invoke-static {v12, v14}, Lcom/kienhoang/dualsubreplay/ui/CaptionVisibilityKt;->CaptionVisibilitySettings(Landroidx/compose/runtime/Composer;I)V
""",
    """    invoke-static {v12, v14}, Lcom/kienhoang/dualsubreplay/ui/CaptionVisibilityKt;->CaptionVisibilitySettings(Landroidx/compose/runtime/Composer;I)V

    invoke-static {v12}, Lcom/hamza/gotube/mod/CcSyncHook;->settingsRow(Landroidx/compose/runtime/Composer;)V
""")

# --- favourite button in the tap bar ---
# Insert after the Anki action is added to the SpreadBuilder (v9),
# before the outside-lookups actions. v1=scope, p13=controllerWords,
# p19=phrase, p8=meaning; v2/v3/v4/v5 are dead scratch here.
ok &= patch(UI + "PhraseSelectionKt.smali",
    """    :goto_5
    invoke-virtual {v9, v5}, Lkotlin/jvm/internal/SpreadBuilder;->add(Ljava/lang/Object;)V

    .line 1163""",
    """    :goto_5
    invoke-virtual {v9, v5}, Lkotlin/jvm/internal/SpreadBuilder;->add(Ljava/lang/Object;)V

    move-object/from16 v2, p13

    move-object/from16 v3, p19

    move-object/from16 v4, p8

    invoke-static {v1, v2, v3, v4}, Lcom/hamza/gotube/mod/FavoriteHook;->action(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;

    move-result-object v5

    invoke-virtual {v9, v5}, Lkotlin/jvm/internal/SpreadBuilder;->add(Ljava/lang/Object;)V

    .line 1163""")

# Force the favourite action into the bar in shownIn (it has no
# TapBarButton enum entry, so it is always visible, not configurable).
ok &= patch(UI + "PhraseSelectionKt.smali",
    """    :goto_2
    invoke-virtual {v6, v15}, Lcom/kienhoang/dualsubreplay/ui/PhraseAction;->setInBar(Z)V""",
    """    :goto_2
    invoke-virtual {v6}, Lcom/kienhoang/dualsubreplay/ui/PhraseAction;->getTag()Ljava/lang/String;

    move-result-object v10

    const-string v11, "favorite"

    invoke-virtual {v11, v10}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v10

    if-eqz v10, :cond_gotube_fav19

    const/4 v15, 0x1

    :cond_gotube_fav19
    invoke-virtual {v6, v15}, Lcom/kienhoang/dualsubreplay/ui/PhraseAction;->setInBar(Z)V""")


# --- upstream ports (DualSub Replay since base 4f970f3a) ---
# v1.12.2 #485 RTL floating-bubble fix: pin the collapsed-CC bubble
# container to physical top-left (BiasAbsoluteAlignment -1,-1)
# instead of TopStart, which is top-right in Arabic RTL and pushed
# the bubble off-screen with its positive translationX.
ok &= patch(UI + "MovableSubtitleFabKt.smali",
    """    const/16 v6, 0xc00

    const/4 v7, 0x6

    const/4 v2, 0x0

    const/4 v3, 0x0""",
    """    const/16 v6, 0xc00

    const/4 v7, 0x4

    new-instance v2, Landroidx/compose/ui/BiasAbsoluteAlignment;

    const v3, -0x40800000

    invoke-direct {v2, v3, v3}, Landroidx/compose/ui/BiasAbsoluteAlignment;-><init>(FF)V

    const/4 v3, 0x0""")

# v1.12.5 #520: drop the "Less accurate" label from the on-device
# translator description (all locales).
less_accurate = {
    "res/values/strings.xml":
        ("Works offline and sends nothing online. Less accurate.",
         "Works offline and sends nothing online."),
    "res/values-ar/strings.xml":
        ("يعمل دون اتصال ولا يرسل أي شيء عبر الإنترنت. أقل دقة.",
         "يعمل دون اتصال ولا يرسل أي شيء عبر الإنترنت."),
    "res/values-zh-rCN/strings.xml":
        ("离线可用，不会在线发送任何内容。准确度较低。",
         "离线可用，不会在线发送任何内容。"),
    "res/values-vi/strings.xml":
        ("Hoạt động ngoại tuyến và không gửi gì lên mạng. Kém chính xác hơn.",
         "Hoạt động ngoại tuyến và không gửi gì lên mạng."),
    "res/values-pt-rBR/strings.xml":
        ("Funciona offline e não envia nada online. Menos preciso.",
         "Funciona offline e não envia nada online."),
    "res/values-ja/strings.xml":
        ("オフラインで動作し、オンラインには何も送信しません。精度は下がります。",
         "オフラインで動作し、オンラインには何も送信しません。"),
    "res/values-ko/strings.xml":
        ("오프라인으로 작동하며 온라인으로 아무것도 보내지 않습니다. 정확도가 낮습니다.",
         "오프라인으로 작동하며 온라인으로 아무것도 보내지 않습니다."),
    "res/values-in/strings.xml":
        ("Berfungsi offline dan tidak mengirim apa pun secara online. Kurang akurat.",
         "Berfungsi offline dan tidak mengirim apa pun secara online."),
    "res/values-es/strings.xml":
        ("Funciona sin conexión y no envía nada en línea. Menos preciso.",
         "Funciona sin conexión y no envía nada en línea."),
    "res/values-az/strings.xml":
        ("İnternetsiz işləyir və heç nəyi onlayn göndərmir. Daha az dəqiqdir.",
         "İnternetsiz işləyir və heç nəyi onlayn göndərmir."),
}
for path, (old, new) in less_accurate.items():
    ok &= patch(path, old, new)

print("ALL OK" if ok else "SOME PATCHES FAILED")
raise SystemExit(0 if ok else 1)
