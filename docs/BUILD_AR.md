# مصدر تعديلات GoTube 1.5.1

- `newsrc/com/hamza/gotube/mod/`: كلاسات Java الجديدة (ColorWheelHook,
  PlatformHook, ComposeUi, BrowserSeed, PauseHook) تُجمَّع بـjavac ضد
  android.jar وstubs Compose/kotlin ثم d8 إلى classes13.dex يُضاف إلى APK.
  حُذفت AiCaptionHook نهائياً في 1.2-beta.
- رقع smali الجراحية موثقة في CHANGES_AR.md وpatch_smali.py (جزئي)، وطُبقت على:
  SubtitleColorsKt (قبول custom:FFRRGGBB)، AppearanceCustomizationSettingsKt
  (زر عجلة الألوان الصريح أسفل ألوان التمييز)، AppNavigationKt (عنصرا
  Instagram/TikTok في القائمة الجانبية، حذف تراخيص المصادر المفتوحة منها،
  حفظ دالة فتح المتصفح)، ThemeKt وSeriesBrowserKt (خطّافات التهيئة، حذف زر
  AI)، SeriesBrowserScreen$3$1 (حذف إشارات Instagram/TikTok المرجعية)،
  SeriesBrowserKt (إخفاء ترجمة الموقع + انتهاء الجملة)، MainActivity
  (onStop/onStart لإيقاف Shorts).
- البناء: apktool b ثم إعادة حزم (resources.arsc بلا ضغط STORED) ثم
  zipalign -p 4 ثم apksigner v1+v2+v3 بمفتاح debug نفسه الخاص بـbeta2.
- الأصل DualSub Replay برخصة MIT (ملف LICENSE).
- 1.3-beta: إصلاح ComposeUi (اختيار Text/Icon الصحيحين بأنواع المعاملات)،
  نقل Instagram/TikTok لأعلى القائمة الجانبية، عنوان «GoTube 1.3-beta» في
  رأس القائمة، وعجلة ألوان للخيارات الستة كلها (SubtitleColorsKt وThemeKt
  يفهمان custom:FFRRGGBB في كل المفاتيح، وسمة التطبيق تُلوَّن بدرجة اللون).
- 1.4-beta: شاشتا Instagram/TikTok أصليتان (`PlatformActivity`) بشريط علوي
  وتنقل سفلي أصليين وإخفاء أشرطة الموقع وبنرات «افتح في التطبيق»، مع
  استخراج CC والترجمة فوق الفيديو وحظر الإعلانات، وبطاقة إشعار CC
  (`CcNotice`) قابلة للسحب للإخفاء في المتصفح والشاشتين. رقعها في
  patch_14.py (التقاط دالة الترجمة ولغتيها، إشعار CC من جسر GoTubeCC،
  عنوان القائمة 1.4-beta، نشاط جديد في المانيفست).
- 1.5: حذف Instagram وTikTok نهائياً (القائمة الجانبية و`PlatformActivity` و`PlatformHook` و`BrowserSeed`)، وحذف إشعار CC (`CcNotice`) من كل مكان مع بقاء استخراج الترجمة، وحذف اسم «بيتا» (versionName 1.5، رأس القائمة «GoTube 1.5»، وكلمة Beta من النصوص الظاهرة). رقعها في patch_15.py، وclasses13.dex يُبنى من ColorWheelHook وComposeUi وPauseHook فقط.
- 1.5.1: إتمام حذف اسم «بيتا» بالعربية واليابانية والكورية والصينية (قسم الإعدادات «إضافات» ومقابلاته، وحذف «تجريبي» من رسالة العرض وعنواني رمز الصفحة وتخطيط التلفاز). رقعها في patch_151.py. ملاحظة: classes13.dex النهائي هو dexout15/classes.dex (بُني من ColorWheelHook وComposeUi وPauseHook فقط) ويجب وضعه في apktool-out/unknown/ قبل apktool b، وإلا عاد classes13 القديم الخاص بـ1.4.
- 1.7: إعلانات Start.io SDK 6.0.0 (App ID (محذوف)) — إعلان كامل عند
  الفتح البارد وآخر عند فتح متصفح المسلسلات (تهدئة دقيقتين)، بلا بانر
  بطلب المستخدم. `AdsHook.java` في classes13.dex وSDK وتبعياته الناقصة
  في classes14.dex (كلاهما في apktool-out/unknown/ قبل apktool b)،
  ورقعها في patch_17.py. تهيئة بالكود، فلا مزوّد تهيئة تلقائية في
  المانيفست؛ موافقة «pas» غير ممنوحة (إعلانات غير مخصصة).

- 1.7.1: إصلاح ظهور إعلانات Start.io (شاشة تحميل وانتظار 10/8 ثوانٍ، إعادة تحميل بتراجع، meta-data، تشخيص في رسالة الهز) والفتح البارد على واجهة يوتيوب لا آخر فيديو؛ رقعها في patch_171.py.
- 1.7.2-test/1.7.2: تشخيص Start.io (إعلانات اختبار/حقيقية عبر meta-data TEST_ADS، استثناء نطاقات SDK من الحجب وcleartext)؛ رقعها في patch_172.py وتُشغَّل بـtest ثم prod.
- 1.8: حذف Start.io وكل إعلانات المستخدم نهائياً (SDK وAdsHook
  والمانيفست والموارد)، وإضافة نظام ستريك يومي وتذكير قبل فقدانه
  (`StreakHook.java` و`StreakReceiver.java` في classes13.dex،
  رقعها في patch_18.py). حظر إعلانات يوتيوب/المتصفح باقٍ.
- 1.9: شعلة ستريك عائمة فوق واجهة يوتيوب (`FlameHook.java`)، مزامنة CC ثنائية الاتجاه مع يوتيوب ومفتاح «مزامنة CC مع يوتيوب» (`CcSyncHook.java`، بوابة في showOriginal/showTranslation)، زر ⭐ «المفضلة» دائم الظهور في شريط النقر (`FavoriteHook.java`)، ونقل إصلاح فقاعة RTL وحذف وصف «أقل دقة» من الأصل الجديد؛ رقعها في patch_19.py وclasses13.dex يُبنى من كل newsrc ضد android.jar وstubs ثم d8 (الخطافات فقط، بلا stubs).
- 1.9.1: إصلاح انهيار الفتح — حماية try/catch لكل نقاط دخول الخطافات، تأخير بدء الشعلة/مزامنة CC ‏1.5 ثانية بعد الاستئناف، تعطيل الميزة بعد 5 إخفاقات، وإصلاح منشئ PhraseAction لزر المفضلة؛ رقعها في patch_191.py وclasses13.dex يُبنى من كل newsrc ضد android.jar وstubs ثم d8 (الخطافات فقط).

- 1.9.2: بناء تشخيصي (قاعدة 1.8 + الشعلة فقط)؛ رقعها في patch_192.py.
- 1.9.3: كل ميزات 1.9 مع إصلاح VerifyError (رقعة زر المفضلة كانت تكتب فوق مسجلات حية v2/v3/v4 في PhraseSelectionKt؛ الآن v36-v39)؛ رقعها في patch_193.py وclasses13.dex يُبنى من كل newsrc ضد android.jar وstubs ثم d8 (الخطافات فقط، بلا stubs).

- 2.0: إصلاح مزامنة CC (حالة زر CC مرجع، تطبيق الحالة الابتدائية)، شعلة Duolingo مرسومة، PiP (`PipHook.java` + مانيفست + ثلاث دوال MainActivity جديدة)، إيقاف الإعلانات المتسللة (كتم/إخفاء/تخطي/تقديم للنهاية، سرعة 1 دائماً بلا ×2)؛ رقعها في patch_20.py وclasses13.dex يُبنى من كل newsrc ضد android.jar وstubs ثم d8 (الخطافات فقط، بلا stubs).
