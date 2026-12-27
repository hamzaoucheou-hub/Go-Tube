#!/usr/bin/env python3
"""GoTube 1.1: revert to 2.2 exactly + new launcher icon only.

User cancelled the Sublingo rename / Linami merge of 2.3.
Built by decoding gotube-2.2.apk fresh (apktool-22), then:
- icon: user image -> mipmap-{mdpi..xxxhdpi}/ic_launcher{,_round}.png
  (48/72/96/144/192), drawable-nodpi/ic_launcher_foreground.png
  512 with art at 400px centred on black (plus existing 12% inset
  = safe zone), ic_launcher_background colour -> black.
  No monochrome icon exists in 2.2.
- versionName 1.1, versionCode 64 (installs over 2.2/2.3),
  drawer "GoTube 1.1", shake-report subject (1.1).
- resources.arsc re-stored STORED, zipalign -p 4, same debug key.
"""
