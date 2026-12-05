# ANES TV Native — تطبيق Android بـ Kotlin

تطبيق IPTV أصلي (Native) مبني بـ **Kotlin + Jetpack Compose + Media3 (ExoPlayer)**، منقول من نسخة Flutter المحفوظة في `legacy_flutter_reference/`. يعمل على الهاتف والتابلت وAndroid TV (تنقّل بالـ D-pad).

## الميزات المنقولة
- **Xtream Codes**: بث مباشر، أفلام، مسلسلات (مواسم وحلقات)، تصنيفات، شعارات، التحقق من الدخول.
- **M3U**: من رابط، من ملف على الجهاز، ورابط GitHub (يتحوّل `blob` تلقائياً إلى `raw`).
- **سيرفرات محفوظة** (حتى 200) مع إعادة الاتصال تلقائياً عند فتح التطبيق.
- **المفضلة** (ضغط مطوّل) و**البحث** عبر كل الأقسام المحمّلة.
- **المشغّل (Media3)**: HLS/DASH/TS/MP4، تبديل القنوات بالأسهم، تقديم/تأخير، سرعة التشغيل، اختيار مسار الصوت والترجمة، نسب العرض، إعادة المحاولة التلقائية للبث، **استكمال المشاهدة** للأفلام والحلقات، تشغيل الحلقة التالية تلقائياً.
- **EPG** (الآن/التالي) لقنوات Xtream عبر `get_short_epg`.
- **ذاكرة مؤقتة** على القرص لمدة 6 ساعات، وإعدادات: User-Agent، صيغة البث (ts/m3u8)، حجم التخزين المؤقت.
- واجهة عربية (RTL) وإنجليزية.

## غير منقول بعد (موجود في مرجع Flutter)
Stalker Portal، التحكم الأبوي، التنزيلات، أدوات FFmpeg، ترجمة الترجمات تلقائياً وجلبها، LibVLC، Radio Garden، النسخ الاحتياطي، التحقق من التحديثات وإعدادات GitHub الذكية.

## البناء
يتطلب JDK 17 وAndroid SDK (compileSdk 35):

```bash
gradle testDebugUnitTest assembleDebug
```
ثم: `app/build/outputs/apk/debug/app-debug.apk`. (أو افتح المجلد في Android Studio؛ سيُنشئ الـ Gradle wrapper تلقائياً.)

### على GitHub
ارفع محتويات المجلد إلى جذر مستودع، وشغّل workflow **ANES TV Native Android** من تبويب Actions، ثم نزّل الـ APK من Artifacts.

## الهيكل
```
app/src/main/java/com/anes/tv/
  MainActivity.kt, MainViewModel.kt   نقطة الدخول وحالة التطبيق
  PlayerActivity.kt, PlaybackQueue.kt المشغّل
  data/   Models, M3uParser, XtreamApi/Parsers, Store, DiskCache, Repository
  ui/     App (تنقل), Home, Servers, Search, Series, Settings, Components, Theme
app/src/test/                         اختبارات الوحدة (JUnit)
```

## الأمان والاستخدام
- بيانات الدخول تُحفظ محلياً في SharedPreferences الخاصة بالتطبيق، ولا يوجد أي إرسال لجهة ثالثة.
- لا ترفع بيانات IPTV أو مفاتيح التوقيع (`*.keystore`) إلى GitHub؛ استخدم Secrets لتوقيع Release.
- استخدم فقط خدمات وبيانات لديك تصريح بالوصول إليها؛ التطبيق لا يوفّر قنوات أو اشتراكات.
