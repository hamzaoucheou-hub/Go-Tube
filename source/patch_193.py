#!/usr/bin/env python3
"""GoTube 1.9.3 (run from mod/ on apktool-out in 1.9.2 state).

All 1.9 features back -- flame pill (already in 1.9.2), bidirectional
CC sync + settings toggle, favourite tap-bar button, RTL bubble fix,
"less accurate" label removal -- with the launch VerifyError fixed.

Root cause of the 1.9/1.9.1 crash (user log: VerifyError at
LearningPlayerRootKt.LearningPlayerRoot line 642): that line calls
PhraseSelectionKt.getLocalPhraseSelection(), which loads/verifies
PhraseSelectionKt. The 1.9 favourite insertion in
PhraseActionBar$lambda$10$0 clobbered live registers v2/v3/v4
(QuickMeaning / boolean / boolean, still used later for
BindControllerWordActions) with ControllerWords/String/QuickMeaning
objects, so the class failed ART verification on first load.
LearningPlayerRootKt itself was byte-identical in 1.8-1.9.2.

Fix: build the favourite action in dead high registers v36-v39
(reassigned before any later use) via invoke-static/range, and skip
SpreadBuilder.add when FavoriteHook returns null. Every other 1.9
hunk was re-audited register-by-register and writes no live register:
CC gate (p0/v0 only, inside CaptionVisibilityKt), settings row
(reads v12 Composer), shownIn (dead v10/v11, int v15), RTL bubble
(v2 Alignment param := BiasAbsoluteAlignment, v3/v7 ints).
Hooks stay guarded; flame/CC pollers start 1.5s after resume
(StreakHook) and self-disable after repeated failures.

Plus version 1.9.3 / versionCode 59, drawer «GoTube 1.9.3»,
shake subject (1.9.3). New classes13.dex (all newsrc incl.
CcSyncHook/FavoriteHook, no stubs) goes in apktool-out/unknown/.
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
    if s.count(old) < count:
        print("COUNT MISMATCH in", path, ":", old[:120])
        return False
    p.write_text(s.replace(old, new, count), encoding="utf-8",
                 errors="surrogateescape")
    print("patched", path)
    return True


ok = True

# --- version + drawer header + shake subject (from 1.9.2 state) ---
ok &= patch("apktool.yml", "versionCode: 58", "versionCode: 59")
ok &= patch("apktool.yml", "versionName: 1.9.2", "versionName: 1.9.3")
ok &= patch(UI + "AppNavigationKt.smali", '"GoTube 1.9.2"', '"GoTube 1.9.3"')
ok &= patch(UI + "ShakeReportKt.smali", "(1.9.2)", "(1.9.3)")

# --- CC sync gate in showOriginal / showTranslation ---
# Verifier-safe: p0 is DualSubUiState (Object), v0 is boolean;
# no other register is written.
CAP = UI + "CaptionVisibilityKt.smali"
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
# Verifier-safe: reads v12 (Composer, as the adjacent calls prove),
# writes nothing.
ok &= patch(UI + "SubtitleSettingsDialogKt.smali",
    """    invoke-static {v12, v14}, Lcom/kienhoang/dualsubreplay/ui/CaptionVisibilityKt;->CaptionVisibilitySettings(Landroidx/compose/runtime/Composer;I)V
""",
    """    invoke-static {v12, v14}, Lcom/kienhoang/dualsubreplay/ui/CaptionVisibilityKt;->CaptionVisibilitySettings(Landroidx/compose/runtime/Composer;I)V

    invoke-static {v12}, Lcom/hamza/gotube/mod/CcSyncHook;->settingsRow(Landroidx/compose/runtime/Composer;)V
""")

# --- favourite button in the tap bar (FIXED registers) ---
# v1=scope, p13=controllerWords, p19=phrase, p8=meaning.
# v2/v3/v4 are LIVE here (QuickMeaning/Z/Z for the later
# BindControllerWordActions call) -- the 1.9 patch clobbered them,
# which is the VerifyError. v36-v39 are dead scratch (PhraseAction
# construction registers, reassigned before any later use).
ok &= patch(UI + "PhraseSelectionKt.smali",
    """    :goto_5
    invoke-virtual {v9, v5}, Lkotlin/jvm/internal/SpreadBuilder;->add(Ljava/lang/Object;)V

    .line 1163""",
    """    :goto_5
    invoke-virtual {v9, v5}, Lkotlin/jvm/internal/SpreadBuilder;->add(Ljava/lang/Object;)V

    move-object/from16 v36, v1

    move-object/from16 v37, p13

    move-object/from16 v38, p19

    move-object/from16 v39, p8

    invoke-static/range {v36 .. v39}, Lcom/hamza/gotube/mod/FavoriteHook;->action(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;

    move-result-object v5

    if-eqz v5, :cond_gotube_fav193

    invoke-virtual {v9, v5}, Lkotlin/jvm/internal/SpreadBuilder;->add(Ljava/lang/Object;)V

    :cond_gotube_fav193
    .line 1163""")

# Force the favourite action into the bar in shownIn (tag "favorite"
# has no TapBarButton entry). v10/v11 are dead at :goto_2 (original
# code already merges int/Iterator in v10 and leaves v11 to be
# reassigned every iteration); v15 stays int on both paths.
ok &= patch(UI + "PhraseSelectionKt.smali",
    """    :goto_2
    invoke-virtual {v6, v15}, Lcom/kienhoang/dualsubreplay/ui/PhraseAction;->setInBar(Z)V""",
    """    :goto_2
    invoke-virtual {v6}, Lcom/kienhoang/dualsubreplay/ui/PhraseAction;->getTag()Ljava/lang/String;

    move-result-object v10

    const-string v11, "favorite"

    invoke-virtual {v11, v10}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v10

    if-eqz v10, :cond_gotube_fav193

    const/4 v15, 0x1

    :cond_gotube_fav193
    invoke-virtual {v6, v15}, Lcom/kienhoang/dualsubreplay/ui/PhraseAction;->setInBar(Z)V""")

# --- RTL floating-bubble fix (BiasAbsoluteAlignment -1,-1) ---
# v2 is the Alignment parameter of BoxWithConstraints (was null +
# default-mask bit); BiasAbsoluteAlignment implements Alignment.
# v3/v7 stay int. No branch merges inside the block.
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

# --- drop the "Less accurate" label (all locales) ---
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
