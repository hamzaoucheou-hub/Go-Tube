<p align="center">
  <img src="assets/banner.svg" alt="GoTube — تعلّم اللغات من الفيديو" width="100%">
</p>

<p align="center">
  <img src="assets/icon.svg" alt="أيقونة GoTube" width="120">
</p>

<h1 align="center">GoTube</h1>

<p align="center">
  <img src="https://img.shields.io/badge/version-1.1-e8252c" alt="الإصدار 1.1">
  <img src="https://img.shields.io/badge/Android-8.0%2B-3ddc84?logo=android&logoColor=white" alt="أندرويد 8.0 أو أحدث">
  <img src="https://img.shields.io/badge/licence-MIT-113a48" alt="رخصة MIT">
  <img src="https://img.shields.io/badge/الواجهة-عربية-35c4e8" alt="واجهة عربية">
</p>

تطبيق أندرويد لتعلّم اللغات من الفيديو: ترجمة مزدوجة عائمة فوق فيديوهات يوتيوب والمسلسلات، مع حفظ الكلمات ومزامنتها مع AnkiDroid وستريك يومي.

An Android app for learning languages from video: floating dual subtitles over YouTube and series videos, word saving with AnkiDroid sync, and a daily learning streak.

<p align="center">
  <img src="assets/features/dual-subtitles.svg" alt="ترجمة مزدوجة" width="160">
  <img src="assets/features/ankidroid.svg" alt="مزامنة AnkiDroid" width="160">
  <img src="assets/features/streak.svg" alt="ستريك يومي" width="160">
  <img src="assets/features/pip.svg" alt="نافذة منبثقة PiP" width="160">
  <img src="assets/features/ad-blocking.svg" alt="حظر الإعلانات" width="160">
  <img src="assets/features/arabic.svg" alt="واجهة عربية" width="160">
</p>

> **تنبيه:** GoTube مشروع مستقل، غير تابع ليوتيوب أو غوغل وغير معتمد منهما.
> **Disclaimer:** GoTube is an independent project, not affiliated with or endorsed by YouTube or Google.

## الميزات / Features

- **جديد في 1.1:** رجوع لنسخة 2.2 كما هي بكل ميزاتها، مع أيقونة تطبيق جديدة فقط. أُلغي اسم Sublingo ودمج Linami الخاص بنسخة 2.3.

- **ترجمة مزدوجة عائمة** فوق الفيديو مع اختيار سطر الترجمة (الأصلي/المترجم/كلاهما) وألوان قابلة للتخصيص بعجلة ألوان.
- **مزامنة CC مع يوتيوب** في الاتجاهين: إيقاف ترجمة يوتيوب يخفي ترجمة التطبيق وتشغيلها يعيدها (مفتاح «مزامنة CC مع يوتيوب» في الإعدادات).
- **متصفح مسلسلات وفيديو** مع ترجمة عائمة مترجمة، بحث عن الكلمات وإعادة الجملة.
- **حظر الإعلانات** في يوتيوب والمتصفح (إعلانات مدمجة داخل بث يوتيوب نفسه قد لا تُزال كلها).
- **ستريك يومي** بشعلة على طراز Duolingo أعلى واجهة يوتيوب وتذكير قبل فقدانه.
- **نافذة منبثقة PiP**: الفيديو المشغّل يكمل في نافذة عائمة عند الخروج من التطبيق أو الرجوع للوراء.
- **حفظ الكلمات** في المفضلة و**مزامنة AnkiDroid**، وزر ⭐ في شريط النقر على الكلمة.
- **استكشاف Explore**: فيديوهات جهازك بترجمة مزدوجة من ملف ترجمة، وتصفح الويب بترجمة مزدوجة وترجمة الصفحات.
- **واجهة عربية كاملة**، وإبلاغ عن المشاكل بهزّ الهاتف.

## التثبيت / Install

يوزَّع GoTube كملف APK خارج Google Play:

1. حمّل أحدث `gotube-*.apk` من صفحة **Releases** في هذا المستودع.
2. اسمح بتثبيت التطبيقات من مصدر التحميل عند طلب أندرويد ذلك.
3. ثبّت الملف؛ التحديثات تثبّت فوق النسخة الحالية دون حذف بياناتك.

النسخة الحالية: **1.1** (versionCode 64)، تتطلب أندرويد 8.0 أو أحدث.

## الكود والبناء / Source & build

هذا المستودع يحتوي كود الإضافات (hooks) وسكربتات التصحيح (patch scripts) التي تُبنى بها نسخ GoTube، لا مشروع Gradle الأصلي الكامل: GoTube بُني بتعديل تطبيق مفتوح المصدر، والنسخ الحالية تُنتج بتصحيح APK قائم وإضافة كلاسات جديدة. تفاصيل البناء في [docs/BUILD_AR.md](docs/BUILD_AR.md)، وسجل التغييرات في [CHANGELOG.md](CHANGELOG.md).

This repository contains the hook sources and patch scripts used to build GoTube releases, not a complete original Gradle project: current builds are produced by patching an existing APK and adding new classes.

## الأصل والفضل / Credits

GoTube مشتق من مشروع **DualSub Replay** مفتوح المصدر برخصة MIT:
https://github.com/hoangkien1703/dual-sub-replay

GoTube is derived from the open-source **DualSub Replay** (MIT licence), with a series browser, Arabic localization, streak, CC sync, PiP and other additions.

## الخصوصية / Privacy

انظر [PRIVACY.md](PRIVACY.md). باختصار: لا إعلانات خاصة بالتطبيق، ولا تتبّع، وبياناتك (الكلمات والتقدم والإعدادات) تبقى على جهازك.

## الرخصة / Licence

MIT — انظر [LICENSE](LICENSE)، مع الحفاظ على إسناد DualSub Replay الأصلي.

## التواصل / Contact

للإبلاغ عن مشكلة: هزّ الهاتف داخل التطبيق، أو راسل gotube2005ox@gmail.com
