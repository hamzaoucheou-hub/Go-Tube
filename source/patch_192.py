#!/usr/bin/env python3
"""GoTube 1.9.2 bisect build (run from mod/ on apktool-out in 1.9.1 state).

1.9 and guarded 1.9.1 crash on launch; 1.8 opened. Guards around the
hooks did not help, so this build returns every 1.9 smali hunk to the
exact 1.8 state (CaptionVisibility CC gate, settings-row injection,
tap-bar favourite + shownIn, BiasAbsoluteAlignment bubble, and the
"less accurate" string edits) and ships ONLY the flame pill overlay
(guarded, delayed, self-contained WebView detection in FlameHook;
CcSyncHook/FavoriteHook removed from classes13.dex).

CC sync / favourite / RTL bubble are OUT of 1.9.2 and will be
re-added one at a time after the user confirms this build opens.
Plus version 1.9.2 / versionCode 58, drawer «GoTube 1.9.2»,
shake subject (1.9.2). New classes13.dex (no CcSync/Favorite,
no duplicate AppIconsKt stub) goes in apktool-out/unknown/.
"""
import pathlib
import shutil

MOD = pathlib.Path(__file__).parent
ROOT = MOD / "apktool-out"
UI = "smali_classes4/com/kienhoang/dualsubreplay/ui/"
BACKUP18 = MOD / "backup-18" / UI

ok = True

# --- restore the four 1.9-patched smali files to exact 1.8 bytes ---
for name in ("CaptionVisibilityKt.smali", "MovableSubtitleFabKt.smali",
             "PhraseSelectionKt.smali", "SubtitleSettingsDialogKt.smali"):
    src = BACKUP18 / name
    dst = ROOT / UI / name
    if not src.exists():
        print("MISSING backup", src)
        ok = False
        continue
    shutil.copyfile(src, dst)
    print("restored 1.8", name)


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


# --- version + drawer header + shake subject (from 1.9.1 state) ---
ok &= patch("apktool.yml", "versionCode: 57", "versionCode: 58")
ok &= patch("apktool.yml", "versionName: 1.9.1", "versionName: 1.9.2")
ok &= patch(UI + "AppNavigationKt.smali", '"GoTube 1.9.1"', '"GoTube 1.9.2"')
ok &= patch(UI + "ShakeReportKt.smali", "(1.9.1)", "(1.9.2)")

# --- revert the "less accurate" string edits to 1.8 text ---
less_accurate = {
    "res/values/strings.xml":
        ("Works offline and sends nothing online.",
         "Works offline and sends nothing online. Less accurate."),
    "res/values-ar/strings.xml":
        ("يعمل دون اتصال ولا يرسل أي شيء عبر الإنترنت.",
         "يعمل دون اتصال ولا يرسل أي شيء عبر الإنترنت. أقل دقة."),
    "res/values-zh-rCN/strings.xml":
        ("离线可用，不会在线发送任何内容。",
         "离线可用，不会在线发送任何内容。准确度较低。"),
    "res/values-vi/strings.xml":
        ("Hoạt động ngoại tuyến và không gửi gì lên mạng.",
         "Hoạt động ngoại tuyến và không gửi gì lên mạng. Kém chính xác hơn."),
    "res/values-pt-rBR/strings.xml":
        ("Funciona offline e não envia nada online.",
         "Funciona offline e não envia nada online. Menos preciso."),
    "res/values-ja/strings.xml":
        ("オフラインで動作し、オンラインには何も送信しません。",
         "オフラインで動作し、オンラインには何も送信しません。精度は下がります。"),
    "res/values-ko/strings.xml":
        ("오프라인으로 작동하며 온라인으로 아무것도 보내지 않습니다.",
         "오프라인으로 작동하며 온라인으로 아무것도 보내지 않습니다. 정확도가 낮습니다."),
    "res/values-in/strings.xml":
        ("Berfungsi offline dan tidak mengirim apa pun secara online.",
         "Berfungsi offline dan tidak mengirim apa pun secara online. Kurang akurat."),
    "res/values-es/strings.xml":
        ("Funciona sin conexión y no envía nada en línea.",
         "Funciona sin conexión y no envía nada en línea. Menos preciso."),
    "res/values-az/strings.xml":
        ("İnternetsiz işləyir və heç nəyi onlayn göndərmir.",
         "İnternetsiz işləyir və heç nəyi onlayn göndərmir. Daha az dəqiqdir."),
}
for path, (old, new) in less_accurate.items():
    # Only revert if the longer 1.8 text is not already present
    # (the short text is a prefix of the long one).
    p = ROOT / path
    s = p.read_text(encoding="utf-8", errors="surrogateescape")
    if new in s:
        print("already 1.8 text", path)
    elif old in s:
        p.write_text(s.replace(old, new, 1), encoding="utf-8",
                     errors="surrogateescape")
        print("reverted", path)
    else:
        print("NOT FOUND in", path, ":", old[:80])
        ok = False

print("ALL OK" if ok else "SOME PATCHES FAILED")
raise SystemExit(0 if ok else 1)
