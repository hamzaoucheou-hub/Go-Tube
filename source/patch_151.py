#!/usr/bin/env python3
"""GoTube 1.5.1 patches: finish removing the 'beta' name.

patch_15.py scrubbed Latin "Beta" from string values, but the Arabic,
Japanese, Korean (and Chinese) equivalents stayed visible. This renames
the settings section to Extras-equivalents (Arabic «إضافات») and drops the
beta wording from the offer/study/TV strings. beta_section_hint is kept:
it warns early features may change, which is honest, not a beta name.
Run from mod/ on the apktool-out tree in its 1.5 state.
"""
import pathlib, re, sys
ROOT = pathlib.Path(__file__).parent / "apktool-out"

def patch(path, old, new, count=1):
    p = ROOT / path
    s = p.read_text(encoding="utf-8", errors="surrogateescape")
    if old not in s:
        print("NOT FOUND in", path, ":", old[:100])
        return False
    p.write_text(s.replace(old, new, count), encoding="utf-8",
                 errors="surrogateescape")
    print("patched", path)
    return True

ok = True
# version: 1.5.1, versionCode 49
ok &= patch("apktool.yml", "versionCode: 48", "versionCode: 49")
ok &= patch("apktool.yml", "versionName: 1.5", "versionName: 1.5.1")
NAV = "smali_classes4/com/kienhoang/dualsubreplay/ui/AppNavigationKt.smali"
ok &= patch(NAV, '"GoTube 1.5"', '"GoTube 1.5.1"')

STRINGS = {
    "res/values-ar/strings.xml": {
        "settings_section_beta_title": "إضافات",
        "beta_offer_message": ("هذا رابط %1$s. و%1$s موقع إضافي في GoTube: "
            "شغّله لمشاهدة هذا الفيديو مع ترجمة مرئية مزدوجة. يمكنك إيقافه "
            "مرة أخرى من الإعدادات ← إضافات."),
        "beta_offer_title": "تشغيل %1$s؟",
        "study_page_token_title": "تحميل الترجمة المرئية برمز الصفحة",
        "tv_layout_title": "تخطيط التلفاز",
    },
    "res/values-ja/strings.xml": {
        "settings_section_beta_title": "追加機能",
        "beta_offer_message": ("これは %1$s のリンクです。%1$s は GoTube の"
            "追加サイトです。オンにすると、この動画を二言語字幕で見られます。"
            "設定 → 追加機能 でいつでもオフにできます。"),
        "beta_offer_title": "%1$sをオンにしますか？",
        "study_page_token_title": "ページのトークンで字幕を読み込む",
        "tv_layout_title": "TVレイアウト",
    },
    "res/values-ko/strings.xml": {
        "settings_section_beta_title": "추가 기능",
        "beta_offer_message": ("%1$s 링크입니다. %1$s는 GoTube의 추가 "
            "사이트입니다. 켜면 이 동영상을 이중 자막으로 볼 수 있습니다. "
            "설정 → 추가 기능에서 다시 끌 수 있습니다."),
        "beta_offer_title": "%1$s를 켤까요?",
        "study_page_token_title": "페이지 토큰으로 자막 불러오기",
        "tv_layout_title": "TV 레이아웃",
    },
    "res/values-zh-rCN/strings.xml": {
        "settings_section_beta_title": "附加功能",
        "beta_offer_message": ("这是一个%1$s链接。%1$s是 GoTube 的附加网站："
            "打开后即可用双语字幕观看这个视频。之后可以在 设置 → 附加功能 里关闭。"),
        "beta_offer_title": "打开%1$s？",
        "study_page_token_title": "用页面令牌加载字幕",
        "tv_layout_title": "电视布局",
    },
}

for path, entries in STRINGS.items():
    p = ROOT / path
    s = p.read_text(encoding="utf-8", errors="surrogateescape")
    for name, value in entries.items():
        pat = re.compile(r'(<string name="' + re.escape(name) +
                         r'"[^>]*>)[^<]*(</string>)')
        s, n = pat.subn(lambda m: m.group(1) + value + m.group(2), s, count=1)
        if n != 1:
            print("NOT FOUND", path, name)
            ok = False
        else:
            print("set", path, name)
    p.write_text(s, encoding="utf-8", errors="surrogateescape")

# Prove no visible beta word remains in the fixed locales' string values.
for path in STRINGS:
    s = (ROOT / path).read_text(encoding="utf-8", errors="surrogateescape")
    for m in re.finditer(r'<string name="([^"]+)"[^>]*>([^<]*)</string>', s):
        if re.search(r"تجريبي|ベータ|베타|测试版|\b[Bb]eta\b", m.group(2)):
            print("STILL PRESENT", path, m.group(1), m.group(2)[:80])
            ok = False

print("done" if ok else "FAILED")
sys.exit(0 if ok else 1)
