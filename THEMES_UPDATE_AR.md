# تحديث الثيمات وتخصيص الواجهات – ANES TV Kotlin

## ما تمت إضافته

- توسيع مكتبة الألوان إلى 18 اختياراً جاهزاً، منها: Luxury Gold وCinema Red وCyber Neon وMidnight Blue وEmerald وPure Light وGlass Premium وSunset Orange وRoyal Purple وTitanium، مع الاحتفاظ بالألوان السابقة.
- إضافة ثيم مخصص: يختار المستخدم اللون الرئيسي ولون الخلفية بصيغة HEX، ثم يطبقه. تحفظ القيم في إعدادات التطبيق عبر SharedPreferences وتبقى بعد إعادة التشغيل.
- إضافة أنماط عامة للواجهة: Cinematic وModern وClassic وMinimal. تؤثر هذه الأنماط في استدارة البطاقات وعناصر القوائم التي تستخدم TvCard.
- ربط اختيار النمط بالحالة العامة للتطبيق وتطبيقه في الشاشات الرئيسية والمشغل عند إنشاء AnesTheme.
- إضافة دعم نظام ألوان فاتح لـ Pure Light وللثيم المخصص عندما تكون الخلفية المختارة فاتحة.
- تحديث بعض ألوان النصوص والخلفيات في الشاشة الرئيسية والإعدادات لتتبع MaterialTheme بدلاً من الألوان الثابتة.

## الملفات المعدلة

- `app/src/main/java/com/anes/tv/ui/Palette.kt`
- `app/src/main/java/com/anes/tv/ui/Theme.kt`
- `app/src/main/java/com/anes/tv/ui/SettingsScreen.kt`
- `app/src/main/java/com/anes/tv/ui/Components.kt`
- `app/src/main/java/com/anes/tv/ui/HomeScreen.kt`
- `app/src/main/java/com/anes/tv/MainActivity.kt`
- `app/src/main/java/com/anes/tv/MainViewModel.kt`
- `app/src/main/java/com/anes/tv/data/Store.kt`

## ملاحظات الاختبار

لم يتم تشغيل Gradle أو إنشاء APK في بيئة التحرير؛ لا يوجد Gradle wrapper داخل الأرشيف وأمر Gradle غير مثبت في بيئة العمل. يلزم فتح المشروع في Android Studio وتنفيذ Sync ثم `assembleDebug` واختبار الألوان على هاتف وجهاز Android TV، خصوصاً وضع Pure Light والثيم المخصص ذي الخلفية الفاتحة.
