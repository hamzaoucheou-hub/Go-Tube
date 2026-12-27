#!/usr/bin/env python3
"""GoTube 1.4-beta smali/manifest patches. Run from mod/."""
import pathlib
ROOT = pathlib.Path(__file__).parent / "apktool-out"

def patch(path, old, new, count=1):
    p = ROOT / path
    s = p.read_text(encoding="utf-8", errors="surrogateescape")
    if new in s and old not in s:
        print("already patched", path); return True
    if old not in s:
        print("NOT FOUND in", path, ":", old[:100].replace("\n", "\\n"))
        return False
    p.write_text(s.replace(old, new, count), encoding="utf-8",
                 errors="surrogateescape")
    print("patched", path)
    return True

# version
patch("apktool.yml", "versionCode: 46", "versionCode: 47")
patch("apktool.yml", "versionName: 1.3-beta", "versionName: 1.4-beta")

# manifest: native Instagram/TikTok activity
patch("AndroidManifest.xml",
      '<service android:exported="false" android:foregroundServiceType="mediaPlayback"',
      '<activity android:configChanges="keyboard|keyboardHidden|orientation|screenLayout|screenSize|smallestScreenSize" android:exported="false" android:label="GoTube" android:name="com.hamza.gotube.mod.PlatformActivity" android:theme="@android:style/Theme.Material.NoActionBar" android:windowSoftInputMode="adjustResize"/>\n'
      '        <service android:exported="false" android:foregroundServiceType="mediaPlayback"')

# drawer header version
patch("smali_classes4/com/kienhoang/dualsubreplay/ui/AppNavigationKt.smali",
      '"GoTube 1.3-beta"', '"GoTube 1.4-beta"')

# capture translateBrowserCue early (DualSubExperience p56)
patch("smali_classes4/com/kienhoang/dualsubreplay/ui/DualSubAppKt.smali",
      "    move-object/from16 v5, p56\n",
      "    move-object/from16 v5, p56\n\n"
      "    invoke-static/range {p56 .. p56}, Lcom/hamza/gotube/mod/PlatformHook;->setTranslateCue(Ljava/lang/Object;)V\n")

# capture preferred/target languages + translator at SeriesBrowserScreen call
patch("smali_classes4/com/kienhoang/dualsubreplay/ui/DualSubAppKt.smali",
      "    invoke-static/range {p36 .. p42}, Lcom/kienhoang/dualsubreplay/ui/SeriesBrowserKt;->SeriesBrowserScreen(",
      "    invoke-static/range {p36 .. p38}, Lcom/hamza/gotube/mod/PlatformHook;->setBrowserTranslation(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Object;)V\n\n"
      "    invoke-static/range {p36 .. p42}, Lcom/kienhoang/dualsubreplay/ui/SeriesBrowserKt;->SeriesBrowserScreen(")

# CC-found notice in the series browser bridge
BRIDGE = ("smali_classes4/com/kienhoang/dualsubreplay/ui/"
          "SeriesBrowserKt$SeriesBrowserScreen$bridge$1$1.smali")
patch(BRIDGE,
      '.method public final onCue(Ljava/lang/String;)V\n    .locals 6\n'
      '    .param p1, "json"    # Ljava/lang/String;\n'
      '    .annotation runtime Landroid/webkit/JavascriptInterface;\n'
      '    .end annotation\n',
      '.method public final onCue(Ljava/lang/String;)V\n    .locals 6\n'
      '    .param p1, "json"    # Ljava/lang/String;\n'
      '    .annotation runtime Landroid/webkit/JavascriptInterface;\n'
      '    .end annotation\n\n'
      '    invoke-static {p1}, Lcom/hamza/gotube/mod/CcNotice;->onCcFound(Ljava/lang/String;)V\n')
patch(BRIDGE,
      '.method public final onSubtitleFile(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V\n'
      '    .locals 9\n',
      '.method public final onSubtitleFile(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V\n'
      '    .locals 9\n'
      '    invoke-static {p3}, Lcom/hamza/gotube/mod/CcNotice;->onCcFound(Ljava/lang/String;)V\n')
# onSubtitleFile: .param directives must precede instructions; move call after them
p = ROOT / BRIDGE
s = p.read_text(encoding="utf-8", errors="surrogateescape")
bad = ('    .locals 9\n'
       '    invoke-static {p3}, Lcom/hamza/gotube/mod/CcNotice;->onCcFound(Ljava/lang/String;)V\n'
       '    .param p1, "language"')
if bad in s:
    s = s.replace(bad, '    .locals 9\n    .param p1, "language"', 1)
    anchor = ('    .annotation runtime Landroid/webkit/JavascriptInterface;\n'
              '    .end annotation\n\n    const-string v0, "language"')
    s = s.replace(anchor,
                  '    .annotation runtime Landroid/webkit/JavascriptInterface;\n'
                  '    .end annotation\n\n'
                  '    invoke-static {p3}, Lcom/hamza/gotube/mod/CcNotice;->onCcFound(Ljava/lang/String;)V\n\n'
                  '    const-string v0, "language"', 1)
    p.write_text(s, encoding="utf-8", errors="surrogateescape")
    print("fixed onSubtitleFile param order")
patch(BRIDGE,
      '.method public final onTracks(Ljava/lang/String;)V\n    .locals 29\n'
      '    .param p1, "json"    # Ljava/lang/String;\n'
      '    .annotation runtime Landroid/webkit/JavascriptInterface;\n'
      '    .end annotation\n',
      '.method public final onTracks(Ljava/lang/String;)V\n    .locals 29\n'
      '    .param p1, "json"    # Ljava/lang/String;\n'
      '    .annotation runtime Landroid/webkit/JavascriptInterface;\n'
      '    .end annotation\n\n'
      '    invoke-static/range {p1 .. p1}, Lcom/hamza/gotube/mod/CcNotice;->onCcFound(Ljava/lang/String;)V\n')
print("done")
