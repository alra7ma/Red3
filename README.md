# عداد الأرقام (RedCounterMonitor / Red3)

تطبيق أندرويد مبني بلغة **Kotlin** و**Jetpack Compose (Material Design 3)** لمراقبة العداد الإجمالي للأرقام (فودافون ريد وغيرها)، واستخراج وفرز الأرقام المميزة، مع تنبيهات فورية تتخطى الوضع الصامت وعدم الإزعاج (عدا وقت النوم)، ومخططات بيانية تفاعلية، وزر عائم، وويدجت متعددة، ونسخ احتياطي واسترجاع تلقائي ويدوي.

> **قاعدة توثيق إلزامية:** عند إجراء **أي تغيير** في ملفات التطبيق (ميزة، تعديل واجهة، إصلاح خطأ، إعداد بناء، أو حتى تفصيلة صغيرة أو ملاحظة/تحذير)، **يجب** توثيقه فوراً في هذا الملف (`README.md`) قبل إنهاء العمل أو الرفع إلى GitHub. هذه القاعدة مُسجَّلة أيضاً داخل `AGENTS.md` وفي ترويسة `RedCounterApp.kt`.

---

## 1. هوية التطبيق ومعلومات التثبيت والتحديث فوق النسخة القديمة

لضمان **تثبيت كل نسخة جديدة فوق النسخة القديمة مباشرة دون حذفها ودون فقدان البيانات**، يجب أن تبقى القيم التالية ثابتة تماماً وعدم تغييرها أو حذفها أبداً:

| البند | القيمة الحالية | المرجع في المشروع |
|---|---|---|
| اسم التطبيق الظاهر (`app_name`) | `عداد الأرقام` | `app/src/main/res/values/strings.xml` و`metadata.json` |
| اسم المشروع (`rootProject.name`) | `RedCounterMonitor` | `settings.gradle.kts` |
| معرّف الحزمة (`applicationId`) | `com.aistudio.redcounter.vfnmrx` | `app/build.gradle.kts` |
| مساحة الأسماء (`namespace`) | `com.example` | `app/build.gradle.kts` |
| رقم الإصدار الداخلي (`versionCode`) | `1` (يجب زيادته فقط عند الحاجة، ولا يُخفَّض أبداً) | `app/build.gradle.kts` |
| اسم الإصدار (`versionName`) | `1.0` | `app/build.gradle.kts` |
| أقل إصدار أندرويد (`minSdk`) | `24` (Android 7.0) | `app/build.gradle.kts` |
| الإصدار المستهدف (`targetSdk` / `compileSdk`) | `36` (`minorApiLevel = 1`) | `app/build.gradle.kts` |
| لغة التجميع / JVM | Java `11` (`sourceCompatibility` / `targetCompatibility`) | `app/build.gradle.kts` |
| اللغات المُضمَّنة (`localeFilters`) | `ar`, `en` | `app/build.gradle.kts` |
| ملف البناء الناتج محلياً | `app/build/outputs/apk/debug/` (وفي AI Studio: `.build-outputs/app-debug.apk` بحجم **~4.7 MB** / `4,877,287` بايت) | Gradle / AI Studio |
| ملف البناء في GitHub Actions | `dist/Red3.apk` (يُرفع كـ Artifact باسم `Red3-APK` لمدة 31 يوماً) | `.github/workflows/blank.yml` |

### بصمات التوقيع الرسمية (`debug.keystore` / `debug.keystore.base64`)

هذه هي بيانات شهادة التوقيع الفعلية المستخرجة من `debug.keystore.base64` (ومطابِقة تماماً لملف `debug.keystore` بايت ببايت):

| البند | القيمة |
|---|---|
| نوع المخزن | `PKCS12` |
| الاسم المستعار (`keyAlias`) | `androiddebugkey` |
| المالك والمُصدِر (`Owner` / `Issuer`) | `CN=Android Debug, O=Android, C=US` |
| الرقم التسلسلي (`Serial number`) | `653077d2e52228e7467d431f31a22386` |
| تاريخ الإصدار (`Creation date`) | `Dec 22, 2026` |
| صالح من (`Valid from`) | `Mon Dec 21 03:47:03 UTC 2026` |
| صالح حتى (`Valid until`) | `Sat May 09 03:47:03 UTC 2054` |
| خوارزمية التوقيع | `SHA256withRSA` |
| المفتاح العام | `2048-bit RSA key` (X.509 `Version: 3`) |
| **بصمة SHA-1** | `9F:89:E8:28:25:26:7A:59:64:0F:3F:98:5D:28:91:9B:A8:85:9F:48` |
| **بصمة SHA-256** | `A3:A4:6E:70:C3:55:CB:5D:FE:B4:CE:EC:42:0C:4F:F0:0E:C2:09:46:D2:61:C0:8A:A8:73:BB:6E:5F:4A:77:83` |
| `sha256sum debug.keystore` | `daea2f106374c1e70ab359b24c48c4118e772174710125c1c679764fd7b3f555` (`2.6K`) |
| `sha256sum debug.keystore.base64` | `efe3f1ec8ec47d2c3f3ccc49a09adfb23eb45b113f7687ea5a1acf0b4d73425a` (`3.5K`) |

> **أمان الملفات:** لا تُلصَق محتويات `debug.keystore.base64` أو أي ملفات `.jks` أو `.env` داخل `README.md`. ملف `debug.keystore` مُستبعد في `.gitignore`، بينما يبقى `debug.keystore.base64` مُتتبَّعاً في المستودع عبر `!debug.keystore.base64`.

### شروط ضمان التحديث فوق النسخة القديمة بدون حذف

1. **إبقاء `applicationId` ثابتاً:** `com.aistudio.redcounter.vfnmrx`.
2. **إبقاء `debug.keystore.base64` داخل جذر المستودع وعدم حذفه أو إعادة توليده:** يقوم مسار العمل `.github/workflows/blank.yml` بفك تشفيره قبل البناء عبر:
   ```bash
   base64 -d debug.keystore.base64 > debug.keystore
   ```
   (ويستخدم Secret باسم `DEBUG_KEYSTORE_BASE64` كخيار بديل فقط إذا غاب الملف).
3. **عدم تعديل `signingConfigs` (`release` / `debugConfig`) أو إسنادها في `buildTypes` داخل `app/build.gradle.kts`.**
4. **عدم تخفيض `versionCode`** (لا مشكلة في بقائه `1` طالما التطبيق مثبّت بنفس التوقيع، ولكن يُفضَّل زيادته تدريجياً عند إصدار نسخ رسمية).
5. **سبب رسالة «لم يتم تثبيت التطبيق لأن حزمة التثبيت تتعارض مع حزمة حالية»:** تظهر هذه الرسالة في أندرويد عند محاولة التثبيت فوق نسخة سابقة موقَّعة بمفتاح **مختلف**. بعد حذف النسخة القديمة ذات التوقيع المختلف لمرة واحدة فقط وتثبيت نسخة موقَّعة بهذه الشهادة الموحَّدة، ستُثبَّت جميع التحديثات اللاحقة فوقها مباشرة دون حذف أو فقدان بيانات.
6. **توافق إعداد `release`:** يعتمد `signingConfigs.release` على متغيرات البيئة `KEYSTORE_PATH` (أو `${rootDir}/my-upload-key.jks`) و`STORE_PASSWORD` و`KEY_PASSWORD` مع `keyAlias = "upload"`.

### التحقق اليدوي من تطابق البصمة

```bash
TMPKS=$(mktemp)
base64 -d debug.keystore.base64 > "$TMPKS"
keytool -list -v -keystore "$TMPKS" -storepass android -alias androiddebugkey
sha256sum debug.keystore.base64 "$TMPKS"
rm -f "$TMPKS"
```

---

## 2. المزايا والسلوكيات الحالية للتطبيق (بأدق التفاصيل)

### أ. المراقبة والخلفية والتنبيهات
- **مراقبة فورية ومستمرة:** خدمة `RedMonitorService` (`foregroundServiceType="dataSync"`, `stopWithTask="false"`) مع `ServiceWatchdogReceiver` و`MonitorBootReceiver` (تستعيد المراقبة عند `BOOT_COMPLETED`, `QUICKBOOT_POWERON`, `MY_PACKAGE_REPLACED`).
- **تخطي الوضع الصامت وعدم الإزعاج عند الضخ المفاجئ + الإيقاف بأزرار الصوت + الاهتزاز المباشر:**
  - مشغّل مخصص `AlarmAlertSoundPlayer` يستخدم مجرى الصوت `USAGE_ALARM` (المنبّه) لتشغيل نغمة التنبيه حتى لو كان الهاتف صامتاً أو في وضع عدم الإزعاج.
  - يشغّل **الاهتزاز مباشرة** عبر `VibratorManager` / `Vibrator` بسمة `USAGE_ALARM` (و`VibrationAttributes` على Android 13+) متى كان خيار «الاهتزاز» مفعلاً في الإعدادات، حتى على الأجهزة التي تكتم اهتزاز قناة الإشعار عند ضبط `setSound(null, null)`.
  - **إيقاف فوري للرنين والاهتزاز عند الضغط على زر رفع الصوت أو خفض الصوت:**
    - أثناء فتح التطبيق: عبر `MainActivity.dispatchKeyEvent`.
    - في الخلفية أو قفل الشاشة: عبر مستمع `android.media.VOLUME_CHANGED_ACTION` داخل `AlarmAlertSoundPlayer` (مع مهلة حماية `450ms` لتجاهل رفع الصوت البرمجي الابتدائي).
  - قناة إشعار التنبيه مهيّأة بـ `setBypassDnd(true)` في `NotificationHelper.kt`.
  - **الاستثناء الوحيد:** وضع النوم / ساعات الهدوء (`QuietHoursHelper`) في الإعدادات يمنع إطلاق الصوت والاهتزاز خلالها.
  - يعتمد على إذني `MODIFY_AUDIO_SETTINGS` و`VIBRATE`.
- **الزر العائم (Floating Overlay) وبطاقة الصلاحيات الموحّدة في الرئيسية:**
  - خدمة `FloatingCounterOverlayService` (`foregroundServiceType="specialUse"`).
  - أصبحت قيمة `floatingOverlayEnabled` الافتراضية **`true`** في `MonitorPreferences` و`SettingsDataStore` وبديل `LocalBackupHelper.parse`، ويُشغَّل الزر العائم تلقائياً فور فتح التطبيق (`RedCounterApp` و`MonitorViewModel.checkOnAppOpen`) أو فور منح إذن الظهور فوق التطبيقات الأخرى (`RedCounterAppShell` في `ON_RESUME`) دون الحاجة للدخول إلى الإعدادات.
  - تم دمج بطاقتَي الصلاحيات في الصفحة الرئيسية (`DashboardComponents.kt` و`DashboardScreen.kt`) داخل **بطاقة واحدة موحّدة** (`UnifiedPermissionsStrip` / `unified_permissions_strip`) تجمع أزرار: **«الزر العائم»**، **«استثناء البطارية»**، **«العمل في الخلفية»** (عند تفعيل تقييد الخلفية عبر `ActivityManager.isBackgroundRestricted` على Android 9+)، **«منع إيقاف النشاط»**، و(عند الحاجة) بيانات الخلفية والإشعارات — مع بقاء خيار العودة التلقائية للرئيسية عبر `PermissionReturnWatcher`.
  - **الفتح التلقائي التسلسلي لشاشات الأذونات الثلاث عند بدء التشغيل (`StartupPermissionFlow.kt` و`RedCounterAppShell.kt`):** بعد انتهاء الاستعادة التلقائية وإشعار الإشعارات وإعداد المجلد/التعريف، يقوم التطبيق تلقائياً بفتح شاشات الأذونات الناقصة تباعاً (مرة واحدة لكل تشغيلة لتجنّب التكرار): (1) نافذة **استثناء البطارية** (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`)، ثم (2) شاشة **الظهور فوق التطبيقات الأخرى** (لتفعيل الرجوع التلقائي السريع على Android 10+)، ثم (3) نافذة **«منع إيقاف نشاط التطبيق مؤقتاً»** المؤدية إلى صفحة معلومات التطبيق.
  - تم نقل مفتاح تفعيل/تعطيل الزر العائم إلى **أقصى أسفل مربع «فودافون ريد»** داخل الإعدادات (`SettingsMonitoringSection.kt`).
  - **حُذف** مربع معاينة الزر العائم وتعليمات الضغط (`FloatingOverlayCustomizerCard`) من قائمة الإعدادات، ويظهر محتواه فقط **كإشعار مؤقت لمدة 3 ثوانٍ** (`floating_overlay_hint_notice`) أعلى الشاشة عند الضغط لتفعيل الزر العائم.
- **اللوحة السريعة والويدجت:**
  - زر `MonitorQuickTileService` في شريط الإعدادات السريعة.
  - 5 ويدجت رئيسية: `CounterCompactWidgetProvider`, `CounterLargeWidgetProvider`, `CounterExtraLargeWidgetProvider`, `CounterRateWidgetProvider`, `CounterMultiBoardWidgetProvider` مع `WidgetActionReceiver`.
- **ملخص الصباح:** `MorningSummaryReceiver` + `MonitorMorningSummaryHelper`.
- **النسخ الاحتياطي التلقائي واليدوي:**
  - عند تثبيت التطبيق وتشغيله لأول مرة (`RedCounterApp.attemptAutoRestoreOnLaunch`)، يقوم باستيراد **جميع** ملفات النسخ الاحتياطية الموجودة داخل مجلد «عداد الأرقام» (بدمج زمني عبر `importMultipleBackupPayloads` بوضع `REPLACE`) مباشرةً، بدلاً من الاكتفاء بملف واحد فقط.
  - على Android 11+ (عند عدم توفر صلاحية قراءة مباشرة للمجلد بعد التثبيت)، يظهر طلب ربط المجلد لمرة واحدة بعد التثبيت (ومتابَعاً براية `fresh_install_import_prompted`)؛ وفور اختيار مجلد «عداد الأرقام» تُستورَد جميع النسخ داخله مباشرةً مع الإعدادات ونغمة التنبيه.
  - يتم جدولة نسخة احتياطية تلقائية مؤجلة (`AUTO_BACKUP_DEBOUNCE_MS = 10_000L`) عند تغيّر البيانات، وفورية عند إغلاق الواجهة إلى الخلفية.
  - زر **«استيراد كل النسخ في المجلد»** يستورد السجلات والبيانات مباشرة داخل التطبيق **بدون فتح شاشة معاينة** (بوضع `REPLACE` إذا لم تكن هناك بيانات بعد، وبوضع `MERGE` عند وجود بيانات حالية).
  - في الإعدادات: تم **حذف زر «فتح مجلد النسخ الاحتياطية»** عند ربط المجلد، وتم تغيير اسم زر **«استيراد عدة نسخ»** إلى **«استيراد»** بعرض متوازن مع زر «تصدير».
  - **تضمين واسترجاع نغمة التنبيه الصوتية المخصصة (`AlertToneStorageHelper`):** عند اختيار ملف صوتي أو عند التصدير، تُنسخ النغمة داخلياً في `filesDir/alert_tones/` وتُضمَّن فعلياً داخل ملف النسخة الاحتياطية JSON كحقل اختياري `alertToneData` (Base64 بحد أقصى 10 MB مع توافق كامل مع v5). وعند الاستيراد (مفرد أو متعدد أو استرجاع تلقائي)، تُفكّ النغمة وتُحفظ داخل مساحة التطبيق ويُضبط مسارها المحلي `file://` وتُلغى راية `needsAlertToneSelection`، ليعمل «تجربة التنبيه» والإنذارات الفعلية ومعاينة النغمة في الإعدادات بالنغمة المختارة نفسها حتى بعد حذف التطبيق وإعادة تثبيته.
  - في الاستيراد المتعدد، إذا لم تتضمن أحدث نسخة `alertToneData`، تُستردّ النغمة المضمَّنة من أحدث نسخة سابقة تحتويها ضمن الدفعة.
  - **تضمين واسترجاع بيانات المستخدمين والرقم السري (`LocalBackupHelper` v6):** تحفظ النسخة الاحتياطية (التلقائية واليدوية) قائمة المستخدمين (`reserveUsers`: الاسم الأول، الاسم الأخير، الرقم القومي، وخيار إثبات الدفع) وبصمة الرقم السري المملّحة (`reserveUsersPin`: `saltBase64` + `hashBase64`) مع إعادة تشفير بيانات المستخدمين محلياً فور الاستعادة عبر `SecurePrefsCrypto`. تتضمن نافذتا الاستيراد المفرد والمتعدد خيار **«بيانات المستخدمين»** (`backup_cat_users` / `batch_backup_cat_users`)؛ في وضع **الاستبدال** تُستبدل البيانات، وفي وضع **الدمج** يُضاف المستخدمون غير الموجودين دون تكرار الرقم القومي مع عدم استبدال الرقم السري الحالي إن وُجد، مع توافق كامل مع النسخ الأقدم التي لا تحتوي `reserveUsers`.
  - **الرجوع التلقائي إلى الشاشة الرئيسية بعد تفعيل صلاحيات النظام (`PermissionReturnWatcher`):** عند فتح صفحات «إظهار فوق التطبيقات الأخرى» أو «إيقاف نشاط التطبيق مؤقتاً عند عدم استخدامه» أو «معلومات عن التطبيق» أو استثناء البطارية أو البيانات غير المقيدة، يراقب التطبيق تغيّر حالة الإذن (`false → true`) ويعيد فتح `MainActivity` مباشرةً على تبويب الرئيسية (`AppTab.DASHBOARD`). لصلاحية «إظهار فوق التطبيقات الأخرى» يستخدم التطبيق فتحاً مباشراً للإعدادات بدون `startActivityForResult`، مع إزالة راية `FLAG_ACTIVITY_REORDER_TO_FRONT` المتعارضة مع `FLAG_ACTIVITY_CLEAR_TOP`، وإضافة مراقبة فورية عبر `AppOpsManager.OnOpChangedListener` وفحص `Settings.canDrawOverlays || AppOpsManager` وإعادة محاولة عبر `PendingIntent` (`MODE_BACKGROUND_ACTIVITY_START_ALLOWED` على Android 14+) مع إلغاء المراقبة فوراً عند العودة (`ON_RESUME`) أو بعد 120 ثانية.

### ب. الرسم البياني في الصفحة الرئيسية
- **شريط أزرار الفلتر (`TelemetrySparkline.kt` + `ChartFilterComponents.kt`):**
  - الصف الأول: `الكل` (`ALL`) • `آخر 24 ساعة` (`LAST_24H`) • `آخر زيادة` (`SINCE_LAST_SURGE` — تم تغيير الاسم من «منذ آخر زيادة» وتبديل موقعه مع «مخصص»).
  - الصف الثاني: `مخصص` (`CUSTOM` — بدون أيقونة) • `بدون نقاط` (`chart_toggle_hide_dots` — بدون أيقونة) • `فواصل الأيام` (`chart_toggle_day_dividers` — بلون أخضر زمردي `SignalEmerald`).
  - زر `فواصل الأيام` يُظهر/يُخفي الخطوط الخضراء الفاصلة بين الأيام على الرسم البياني العادي وفي وضع ملء الشاشة (`FullscreenChartDialog.kt` / `TelemetryChartCanvas.kt`).
  - جميع الأزرار مبنية بمكون `CenteredChartChip` موحّد بارتفاع لمس لا يقل عن `48.dp`.

### ج. قسم الأرقام المميزة (VIP)
يتألف من 5 تبويبات: **الاستخراج** • **السجل** • **العائلات** • **الإحصاءات** • **الخزنة**.

1. **زر «حجز» بجانب كل رقم:**
   - متاح في: **السجل** (`registry_reserve_<number>`)، **العائلات** (`family_..._reserve_<number>`)، **الإحصاءات** (تفاصيل البنود العادية `stats_reserve_<number>` وبنود السلاسل/الأزواج `stats_chain_...` / `stats_pair_...`)، و**الخزنة** (`vault_reserve_btn_<number>`).
   - **لا يظهر زر «حجز» في الخزنة للأرقام التي لم تعد متوفرة في السجل الحالي** (`isUnavailable`).
   - عند الضغط: ينسخ الرقم إلى الحافظة، يفتح تبويب الصفحة الحية داخل التطبيق (`LiveWebViewScreen.kt`)، ثم ينفّذ `VodafoneReserveScript.buildReserveNumberJs(phoneNumber, attemptNonce, resumeStage = ...)` بالتسلسل الدقيق التالي:
     1. **لصق الرقم** في حقل البحث/الفلتر (`الرقم يشمل`) لمرة واحدة لكل محاولة حجز (يدعم حقول 8 و9 و11 رقماً، بما فيها اقتطاع `01` تلقائياً مثل `039991655` دون إعادة اللصق المتكرر).
     2. **الضغط على بطاقة الخط أعلى العداد** (`عدد الخطوط`) عبر تحديد أقرب شريحة خط فوق العداد ومطابقة الرقم وإرسال نقرة متكاملة على الغلاف القابل للنقر.
     3. **الانتظار ثانيتين (`2000ms`)** بعد الضغط على الخط.
     4. **الضغط على زر «إختر هذا الخط» المثبّت أسفل الصفحة** (يبحث في كامل الصفحة مع تطبيع الهمزات العربية وتفضيل الأزرار `fixed`/`sticky` أسفل الشاشة فور تفعيلها).
     5. **انتظار فتح صفحة «الباقات» والضغط على زر «إختار باقة»** (مع تفضيل بطاقة `RED+ ESSENTIAL` / `369`–`288` عند تعدد الباقات).
     6. **في صفحة «الملخص»، التمرير إلى قسم «بتشتري لمين؟» والضغط على زر «إختر» مرة واحدة ثم التوقف:** يعيد السكربت الحالة `WAITING_USER_MYSELF` (ولا يختار «لنفسي» تلقائياً)، وتظهر أعلى الصفحة الحية بطاقة عائمة واضحة (`choose_myself_prompt_card`): **«اختر «لنفسي» ثم اضغط هنا»** مع زر **«إتمام العملية»** (`complete_reserve_process_button`). عند الضغط على «إتمام العملية»:
        - إذا لم يوجد مستخدمون محفوظون: تظهر رسالة إرشادية للإضافة من **الإعدادات ← المستخدمون**.
        - إذا وُجد **مستخدم واحد فقط**: تُملأ بياناته فوراً في النموذج (**الرقم القومي**، **الاسم الأول**، **الاسم الأخير**) عبر `VodafoneReserveScript.buildFillUserDetailsJs(...)`.
        - إذا وُجد **أكثر من مستخدم**: تظهر نافذة اختيار (`reserve_user_picker_dialog`) تعرض اسم المستخدم والرقم القومي المخفي جزئياً وخيار إثبات الدفع لاختيار المستخدم ثم ملء الحقول تلقائياً (مع استبعاد حقول «رقم المصنع» وفحص Shadow DOM).
        - بعد ملء الحقول الثلاثة، **لا يقوم السكربت بالتمرير لأسفل**؛ بل ينتظر لحظة وجيزة (`PRE_NEXT_CLICK_DELAY_MS = 1_200L`) ثم يضغط زر **«التالى»** (`NEXT_CLICKED_WAITING_PAYMENT`) مباشرةً، وينتظر فتح قسم **«بيانات دعم الدفع»** (`3`) ويختار تلقائياً زر الاختيار (Radio) المطابق لإعداد المستخدم المختار (**«تقديم أحد المستندات»** أو **«دفع مبلغ التأمين»**) مع التحقق من تحديده (`VERIFYING_PAYMENT_OPTION`).
        - بعد تأكيد اختيار إثبات الدفع، يضع السكربت تلقائياً **علامة صح** في مربع الإقرار (**«أقر على مشاركة بياناتي مع فوداوفن…»** — مع دعم الصيغتين `فوداوفن` و`فودافون`) بعد التحقق من تحديده فعلياً (`WAITING_CONSENT_CHECKBOX` / `VERIFYING_CONSENT_CHECKBOX`) دون فتح روابط إشعار الخصوصية أو الشروط والأحكام، ثم يضغط زر **«الذهاب للدفع»** أسفل الصفحة (`WAITING_GO_TO_PAYMENT` ← `DONE`).
        - **الرجوع خطوة بخطوة أثناء الحجز فقط (`resolveReserveBackAction`):** عند الدخول من زر **«حجز»** فقط (`isReserveSessionActive = true`) والضغط على زر الرجوع للخلف، يغلق التطبيق نافذة اختيار المستخدم أولاً إن كانت مفتوحة، ثم يرجع خطوة بخطوة داخل سجل الصفحة (`webView.goBack()` مع إلغاء التعبئة التلقائية المعلّقة وإخفاء البطاقة العائمة)، ولا يعود للرئيسية إلا عند الوصول لبداية السجل. أما الدخول المباشر لتبويب «الصفحة الحية» من الشريط السفلي فيعيد مباشرةً للتطبيق كالمعتاد.
   - **قسم «المستخدمون» المحمي برقم سري في الإعدادات (`SettingsUsersSection.kt` و`ReserveUsersStore.kt`):** يتيح حفظ بيانات عدة مستخدمين (الرقم القومي من 14 رقماً، الاسم الأول، الاسم الأخير، وبند **«بيانات دعم الدفع»**: **«تقديم أحد المستندات»** أو **«دفع مبلغ التأمين»**) وتعديلها وحذفها مع إخفاء جزئي للرقم القومي وإمكانية إظهاره عند الحاجة. تُشفَّر البيانات محلياً عبر `SecurePrefsCrypto` (AES-256-GCM)، ويُحفظ الرقم السري (4–8 أرقام) ببصمة `SHA-256` مملّحة (`12,000` دورة) مع تحقق ثابت الزمن وترميز `android.util.Base64` المتوافق مع API 24+، ويُعاد قفل القسم تلقائياً عند مغادرة الإعدادات (`DisposableEffect`). يتزامن القسم لحظياً عند استيراد نسخة احتياطية (`OnSharedPreferenceChangeListener`) ويجدول نسخاً احتياطياً تلقائياً عند أي تعديل في المستخدمين أو الرقم السري.
   - تظهر رسالة حالة الحجز وتُحدَّث في كل خطوة ثم تُمسح تلقائياً بعد 3.5 ثانية عبر `LaunchedEffect` مرتبط بـ `reserveClearToken` لتجنّب إلغائها المبكر.

2. **قسم العائلات (`FamiliesTabScreen.kt` + `FamilyExplorerSection.kt`):**
   - تعرض كل سلسلة أو زوج داخل **مربع مستقل** (`FamilyGroupCard` بمؤشر `*_box`) بإطار أوضح وشريط عنوان عالي التباين (`primaryContainer` / `onPrimaryContainer`) مع أيقونة `Layers` وشارة عدد بارزة بلغة عربية واضحة (`رقمان`، `3 أرقام`، `4 أرقام`، ...) بدلاً من عبارة `(طول X)`. وكل رقم بداخله يُعرض ببطاقة `AnalyzedNumberCard` مطابقة تماماً لقسم السجل مع جميع الأزرار (التحليل الشرائحي، النجمة، النسخ، وحجز).
   - **إخفاء `(0)` في العناوين الفارغة:** إذا لم توجد سلاسل أو أزواج في خطوة معينة، يُعرض العنوان بدون `(0)` وتكفي كلمة «لا يوجد» بالأسفل؛ أما عند وجود عناصر فيُعرض العدد بين قوسين مثل `(2)`. وتم تقوية خط عناوين الأقسام إلى `titleMedium` عريض بلون `onSurface`.
   - **أزرار الفلتر العلوية (صفان مطابقان لتصميم الرسم البياني في الصفحة الرئيسية):**
     - الصف الأول: `الكل` • `+1` • `+10` • `+100` • `+1000` باستخدام `CenteredChartChip` بدون تمرير أفقي أو قصّ على الشاشات الصغيرة (الأوزان: `0.95f`, `0.95f`, `0.98f`, `1.02f`, `1.10f`).
     - الصف الثاني (بعرض الصف الكامل): زر تبديل فوري بين:
       - **`من المقبولة فقط`** (الافتراضي — يفرز السلاسل والأزواج من الأرقام المقبولة فقط).
       - **`من كل الأرقام`** (مفعّل — يفرز السلاسل والأزواج من **جميع** الأرقام الفريدة المستخرجة عند الفرز، بما فيها المستبعدة).

3. **قسم الإحصاءات (`StatsTabScreen.kt`):**
   - عند الضغط على **أي بند سلسلة أو زوج** (الحالية بفارق `1`, `10`, `100`, `1000` وأي بنود سلاسل/أزواج تُضاف مستقبلاً بنفس البنية عبر `StatNumberGroup` و`groupsByRowIndex`)، يُعرض كل زوج أو سلسلة داخل **مربع مستقل** باستخدام نفس `FamilyGroupCard` المحدّث بشريط العنوان عالي التباين وشارة العدد (`رقمان`، `3 أرقام`، ...).
   - تعرض شارة العدد في أعلى شاشة التفاصيل **عدد الأزواج/السلاسل** (`detail.groups.size`) وليس عدد الأرقام المنفردة (مثلاً `2` بدلاً من `4` لزوجين).
   - قاعدة محرك العائلات (`VipMetricsCalculator.computeFamilyStepBuckets`): أي رقم يدخل في أي سلسلة (3 أرقام أو أكثر) بأي فارق، يُستبعد تماماً من جميع الأزواج (رقمان) في جميع الفوارق، وتم توضيح وصف بند السلاسل في الجدول من «طول ≥ 3» إلى «3 أرقام أو أكثر».

---

## 3. الصلاحيات المعلنة في `AndroidManifest.xml`

- `INTERNET` / `ACCESS_NETWORK_STATE` / `ACCESS_WIFI_STATE`
- `VIBRATE` / `MODIFY_AUDIO_SETTINGS` / `WAKE_LOCK`
- `RECEIVE_BOOT_COMPLETED`
- `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC` / `FOREGROUND_SERVICE_SPECIAL_USE`
- `POST_NOTIFICATIONS`
- `SYSTEM_ALERT_WINDOW`
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`

إعدادات `<application>` المهمة:
- `android:allowBackup="true"`
- `android:hasFragileUserData="true"`
- `android:supportsRtl="true"`
- `android:usesCleartextTraffic="false"` (إلزام HTTPS)
- `android:dataExtractionRules="@xml/data_extraction_rules"` و`android:fullBackupContent="@xml/backup_rules"`
- `MainActivity`: `launchMode="singleTop"`, `exported="true"`, `configChanges="orientation|screenSize|screenLayout|smallestScreenSize"`، مع السماح الصريح بأخذ لقطات الشاشة ومعاينة التطبيق في قائمة المهام الحديثة (`clearFlags(FLAG_SECURE)` و`setRecentsScreenshotEnabled(true)` على Android 13+) وضبط `SecureFlagPolicy.SecureOff` في النوافذ المخصصة.

---

## 4. إصدارات الأدوات والمكتبات الأساسية (`gradle/libs.versions.toml`)

| الأداة / المكتبة | الإصدار |
|---|---|
| Gradle Wrapper (`gradle-wrapper.properties`) | `9.3.1` |
| Android Gradle Plugin (`agp`) | `9.1.1` |
| Kotlin | `2.4.21` |
| KSP (`googleDevtoolsKsp`) | `2.3.6` |
| Compose BOM | `2024.09.00` |
| Room (`runtime` / `ktx` / `compiler`) | `2.7.0` |
| DataStore Preferences | `1.1.7` |
| Lifecycle (`ktx` / `viewmodel-compose` / `runtime-compose`) | `2.8.7` |
| Activity Compose | `1.10.1` |
| Core KTX | `1.18.0` |
| Kotlinx Coroutines (`android` / `test`) | `1.10.2` |
| Robolectric | `4.16.1` |
| JUnit | `4.13.2` |
| JDK في CI (`.github/workflows/blank.yml`) | `21` (`temurin`) |

**ملاحظات إعداد `gradle.properties`:**
- `org.gradle.jvmargs=-Xmx4g -Dfile.encoding=UTF-8`
- `org.gradle.parallel=true`
- `org.gradle.caching=true`
- `org.gradle.configuration-cache=true`
- `org.gradle.workers.max=4`
- `kotlin.compiler.execution.strategy=in-process`
- `android.nonTransitiveRClass=true`
- `googleServices.missing.passthrough=true`

**ملاحظة `buildTypes` في `app/build.gradle.kts`:**
- كلا الوضعين `debug` و`release` يفعّلان `isMinifyEnabled = true`, `isShrinkResources = true`, `isCrunchPngs = true` باستخدام `proguard-rules.pro`.
- `debug` يحتفظ بـ `isDebuggable = true`.
- `dependenciesInfo { includeInApk = false; includeInBundle = true }`.
- مستبعدات التغليف (`packaging.resources.excludes`): ملفات التراخيص والإصدارات و`kotlin-tooling-metadata.json` و`DebugProbesKt.bin`.

---

## 5. هيكل المشروع الفعلي

```text
.
├── .github/workflows/
│   └── blank.yml              # Build Red3 APK (JDK 21, Gradle 9.3.1, فك keystore, اختبار, بناء, رفع Artifact)
├── app/
│   ├── build.gradle.kts       # إعدادات التطبيق والاعتماديات والتوقيع
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt
│       │   │   ├── RedCounterApp.kt          # نقطة الدخول + AppContainer + النسخ/الاسترجاع التلقائي + قاعدة التوثيق
│       │   │   ├── data/                     # Room, DataStore, محرك جلب العداد, سكربتات WebView (بما فيها VodafoneReserveScript)
│       │   │   ├── model/                    # MonitorModels
│       │   │   ├── notifications/            # AlarmAlertSoundPlayer, NotificationHelper, NotificationActionReceiver
│       │   │   ├── service/                  # RedMonitorService, FloatingCounterOverlayService, QuickTile, Receivers
│       │   │   ├── ui/
│       │   │   │   ├── MonitorViewModel.kt
│       │   │   │   ├── RedCounterAppShell.kt # يشمل منطق handleReserveNumber
│       │   │   │   ├── components/           # TelemetrySparkline, TelemetryChartCanvas, ChartFilterComponents, FullscreenChartDialog...
│       │   │   │   ├── icons/                # AppIcons
│       │   │   │   ├── navigation/           # AppNavigationModels
│       │   │   │   ├── screens/              # Dashboard, History, LiveWebView, Settings (بما فيها SettingsUsersSection)
│       │   │   │   ├── theme/                # Color, Theme, Type
│       │   │   │   └── vip/                  # Extract, Registry, Families, FamilyExplorerSection, Stats, Vault, Overlay...
│       │   │   ├── util/                     # Clipboard, Backup, AlertToneStorageHelper, PermissionReturnWatcher, StartupPermissionFlow, QuietHours, ReserveUsersStore, Crypto...
│       │   │   ├── vip/                      # SpecAnalyzer, VipMetricsCalculator, VipModels, Stores, Reports...
│       │   │   └── widget/                   # Providers, Updater, ActionReceiver
│       │   └── res/values/strings.xml
│       └── test/java/com/example/            # 14 ملف اختبار (110 اختبار وحدة وRobolectric)
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/gradle-wrapper.properties
├── AGENTS.md                  # تعليمات إلزامية بتحديث README.md مع كل تعديل وحماية ملفات التوقيع
├── debug.keystore             # مُستبعد في .gitignore (يُفَكّ من debug.keystore.base64)
├── debug.keystore.base64      # مُتتبَّع في Git عبر !debug.keystore.base64 لضمان ثبات البصمة
├── gradle.properties
├── metadata.json
├── README.md
└── settings.gradle.kts
```

---

## 6. البناء والاختبار محلياً وعبر GitHub Actions

```bash
# 1) فك ملف التوقيع الموحد إذا لم يكن موجوداً
if [ ! -f debug.keystore ]; then base64 -d debug.keystore.base64 > debug.keystore; fi

# 2) تشغيل جميع اختبارات الوحدة وRobolectric (110 اختبار)
./gradlew :app:testDebugUnitTest

# 3) بناء ملف APK (Debug الموقّع بـ debugConfig)
./gradlew :app:assembleDebug
```

**سير العمل الفعلي في GitHub Actions (`.github/workflows/blank.yml`):**
- الاسم: `Build Red3 APK`
- يعمل عند كل `push` أو تشغيل يدوي `workflow_dispatch`.
- يُعدّ **JDK 21 (Temurin)** و**Gradle 9.3.1**.
- ينسخ `.env.example` إلى `.env` إن وُجد الأول وغاب الثاني.
- يفك `debug.keystore.base64` إلى `debug.keystore` (أو يستخدم `secrets.DEBUG_KEYSTORE_BASE64`؛ وإن غابا معاً يُظهر تحذيراً ويولّد مفتاحاً جديداً — **احرص دائماً على بقاء `debug.keystore.base64` لتجنّب ذلك**).
- يشغّل `:app:testDebugUnitTest --no-daemon`.
- يبني `:app:assembleDebug --no-daemon`.
- ينسخ الناتج إلى `dist/Red3.apk` ويرفعه كـ Artifact باسم `Red3-APK` لمدة `31` يوماً.

---

## 7. ملاحظات تقنية صغيرة وتحذيرات معروفة (الهفوات والتفاصيل الدقيقة)

1. **تحذير `ChartFilterComponents.kt:129` (تم الإصلاح):** أُزيل الشرط المكرر `if (!isValidValue || parsedValue == null)` واستُبدل بـ `if (parsedValue == null || parsedValue !in 1..selectedUnit.maxValue)` لإزالة تحذير `Condition is always 'false'`.
2. **خطأ `AWT-EventQueue-0 NullPointerException` من KSP على `stderr` (تم الإصلاح):** كان يظهر في `KSP 2.3.5` بسبب `BinaryFileTypeDecompilers.lambda$notifyDecompilerSetChange$1` عند تشغيل Gradle في بيئة headless؛ تم إصلاحه جذرياً بترقية `googleDevtoolsKsp` إلى **`2.3.6`** في `gradle/libs.versions.toml` واختفى تماماً من مخرجات البناء والاختبارات.
3. **رسالة `E/chromium: variations_seed_loader.cc(37) Seed missing signature.`:** رسالة داخلية غير ضارة من محرك Chromium داخل WebView عند التشغيل ولا تؤثر على عمل التطبيق.
4. **تنبيهات `DEPRECATION` في WebView والنظام:** استخدام `databaseEnabled` وغيره مغطّى بـ `@Suppress("DEPRECATION")` في `CounterFetcher.kt`, `VipNumbersOverlay.kt`, `LiveWebViewScreen.kt`, `FloatingCounterOverlayService.kt`, `RedMonitorService.kt`, `AlarmAlertSoundPlayer.kt`.
5. **معاملات غير مستخدمة محفوظة عمداً:** موسومة بـ `@Suppress("UNUSED_PARAMETER")` في `SettingsDataStore.kt`, `SettingsJsonCodec.kt`, `Theme.kt`, `SettingsAppearanceSystemSection.kt`, `FloatingOverlayCustomizerCard.kt`.
6. **نافذة Google Play Protect («ننصح بفحص التطبيق»):** صادرة من إعدادات نظام أندرويد عند التثبيت الجانبي ولا يمكن إخفاؤها من شيفرة التطبيق؛ يتم تجاوزها بالضغط على «التثبيت بدون فحص» أو تعطيل فحص Play Protect للتطبيقات الخارجية على الجهاز.
7. **تصحيح توثيق سابق في `README.md`:** كان الملف السابق يشير بالخطأ إلى `.github/workflows/android-apk.yml` وإلى JDK 17؛ المسار الفعلي هو `.github/workflows/blank.yml` والإصدار الفعلي في CI هو **JDK 21** و**Gradle 9.3.1**.
8. **عدم إخفاء `testTag` للتمييز في الاختبارات:** ملف `VipReserveAndFamiliesTest.kt` يحتوي على 9 اختبارات تغطي السجل، العائلات (بما فيها إخفاء `(0)` وزر التبديل بين المقبولة فقط وكل الأرقام)، الإحصاءات (العادية ومربعات السلاسل/الأزواج + شارة العدد `2` بدلاً من `4`)، الخزنة (إخفاء زر الحجز للأرقام غير المتوفرة)، سكربت `VodafoneReserveScript` (`WAITING_USER_MYSELF` و`buildFillUserDetailsJs`)، ومخزن المستخدمين المشفّر `ReserveUsersStore`.
9. **تذكير خاص بأرقام العائلات في اختبارات الوحدة:** عند اختبار أزواج بفارق `100`، تأكد أن الأرقام لا تكوّن بالصدفة سلسلة بفارق `1000`، لأن محرك العائلات يستبعد أعضاء أي سلسلة من جميع الأزواج.
10. **احتياط خاص بملفات الاختبار والاعتماديات:** في `app/build.gradle.kts` تبقى بعض اعتماديات القالب معلّقة (`// implementation(...)`) لتقليل حجم الـ APK مع إبقاء إمكانية تفعيلها لاحقاً.
11. **إدارة المفاتيح:** يحتوي `metadata.json` على `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` ويجب عدم حذفه لأن منصة AI Studio تعتمد عليه.
12. **استقبال بث أزرار الصوت في الخلفية:** يستخدم `AlarmAlertSoundPlayer` راية `ContextCompat.RECEIVER_EXPORTED` لاستقبال بث النظام `android.media.VOLUME_CHANGED_ACTION` على Android 13–16، مع مهلة حماية `450ms` لئلا يلغي رفع الصوت البرمجي الأولي جلسة الرنين.
13. **تشغيل نغمات `file://` الداخلية:** يستخدم كل من `AlarmAlertSoundPlayer` ومعاينة النغمة في `SettingsAlertsSection` فتح `FileInputStream.fd` لتمرير FileDescriptor إلى `MediaPlayer` عند تشغيل النغمات المحفوظة داخلياً، بينما يعود `NotificationHelper.resolveToneUri` للنغمة الافتراضية لقناة ملخص الصباح فقط لأن `system_server` لا يستطيع قراءة ملفات التطبيق الخاصة (أما إنذارات الزيادة و«تجربة التنبيه» فتُشغَّل مباشرة داخل التطبيق عبر `AlarmAlertSoundPlayer`).
14. **النسخ القديمة بدون `alertToneData`:** إذا استُوردت نسخة قديمة أُنشئت قبل تضمين الصوت وكانت تحمل رابط `content://` لم يعد قابلاً للقراءة بعد إعادة التثبيت، يحتفظ التطبيق بالنغمة الحالية القابلة للتشغيل إن وُجدت، وإلا يفعّل `needsAlertToneSelection` لإرشاد المستخدم لإعادة اختيارها مرة واحدة فقط ليتم تضمينها تلقائياً في جميع النسخ اللاحقة.
15. **العودة من شاشات النظام على Android 10+:** يعمل الرجوع التلقائي فور تفعيل «السماح بظهور التطبيق فوق التطبيقات الأخرى» فوراً على جميع إصدارات أندرويد (7–16) لأن النظام يستثني التطبيق الحاصل على `SYSTEM_ALERT_WINDOW` من قيود التشغيل بالخلفية. أما الشاشات الأخرى (مثل «إيقاف نشاط التطبيق مؤقتاً عند عدم استخدامه») فتُحاول العودة فوراً وتنجح مباشرةً إذا كان إذن العرض فوق التطبيقات مفعلاً أو على الإصدارات/الواجهات الداعمة، وإلا تنتقل إلى الرئيسية تلقائياً لحظة العودة للتطبيق (`ON_RESUME`).
16. **الحد الأدنى للقراءة الصالحة (`MIN_VALID_COUNT = 50L`):** تُعامل أي قراءة أقل من `50` (من `0` إلى `49` أو سالبة) كقراءة غير صالحة (`ERROR`) لا تُحفظ ولا تُرسم في الرسم البياني ولا تُحتسب الزيادة التي تليها كـ «ضخ مفاجئ» حتى لو تخللها مهلة اتصال، بينما تُعد القراءة `50` فما فوق صالحة. عند استعادة نسخ احتياطية قديمة تحتوي قراءات أقل من `50` يتم تحويلها تلقائياً إلى `ERROR` وإعادة حساب سلسلة العداد والإحصاءات.
17. **تحذير `DEPRECATION` غير مؤثّر في `PermissionReturnWatcher.kt:114`:** الثابت `ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED` مُشار إليه كـ deprecated على API 36، لكنه يظل مدعوماً ومطلوباً لضمان إرسال `PendingIntent` من الخلفية على Android 14–16 فور تفعيل إذن العرض فوق التطبيقات.

18. **حجم ملف APK والتعبئة التزايدية (`app-debug.apk`) + `ui-test-manifest`:** لوحظ سابقاً أن التعبئة التزايدية لـ Gradle تركت فراغ حشو غير مضغوط بحجم ~`4.4 MB` قبل `classes.dex`؛ بعد إعادة حزم `app-debug.apk` انخفض الحجم الفعلي من **`8.9 MB`** إلى **`4.65 MB` (`~4.7 MB`)** بانخفاض **`47.5%`**. كما تبقى مكتبة `androidx.compose.ui:ui-test-manifest` ضمن `debugImplementation` لأن اختبارات Compose تحت Robolectric تعتمد على `ComponentActivity` داخل الـ Manifest المدمج لنسخة `debug`.

---

## 8. سجل التغييرات التفصيلي (Changelog)

### 2026-12-22
- **إصلاح خطأ KSP وخطوة التحقق من التوقيع في GitHub Actions (`.github/workflows/blank.yml` و`gradle/libs.versions.toml`):**
  - ترقية `googleDevtoolsKsp` من `2.3.5` إلى **`2.3.6`** في `gradle/libs.versions.toml` (دون أي تكرار أو تعارض في التعريفات)، مما أصلح جذرياً خطأ `AWT-EventQueue-0 NullPointerException` (`ApplicationManager.getApplication() is null` في `BinaryFileTypeDecompilers.lambda$notifyDecompilerSetChange$1`)؛ وتأكّد اختفاؤه تماماً عند إعادة تشغيل `:app:kspDebugKotlin` و`:app:kspDebugUnitTestKotlin` و`:app:testDebugUnitTest --no-daemon`.
  - تحسين خطوة `Prepare Build Environment` في `.github/workflows/blank.yml`: إعطاء الأولوية لسر GitHub `DEBUG_KEYSTORE_BASE64` مع تنظيف المسافات/الأسطر الجديدة قبل فك الترميز، والإبقاء على `debug.keystore.base64` كخيار بديل لحماية التحديث فوق النسخة السابقة، وإلغاء توليد مفتاح عشوائي مع إصدار `::error::` صريح عند غياب كلا المصدرين، والتحقق من سلامة مخزن المفاتيح عبر `keytool -list`.
  - التحقق من جميع اختبارات الوحدة وRobolectric (`14` ملفات / `113` اختباراً — `0` فشل، `0` أخطاء، `0` متخطّى) وبناء `app/build/outputs/apk/debug/app-debug.apk` بنجاح (`4.9M`).
- **تحديث شعار التطبيق (الأيقونة التكيفية ونسخ الكثافات) بتدرج سماوي مع وردي بأسلوب «أنا فودافون»:**
  - تحديث خلفية الأيقونة التكيفية (`app/src/main/res/drawable/ic_launcher_background.xml`) إلى تدرج خطي قطري (`angle="315"`) من السماوي (`#12CFFF`) مروراً بـ `#8A9CEE` إلى الوردي (`#FC5EB4`) بدلاً من الأحمر الثابت (`#C80201`).
  - استبدال `ic_launcher_vodafone_badge.webp` بملف `ic_launcher_vodafone_badge.png` (خلفية شفافة مع ظل ناعم وشارة بيضاء لامعة تحتوي على رمز القطرة/الموجات المتدرج بين السماوي والوردي بدون هالات أو حواف)، وضبط `ic_launcher_foreground.xml` على `108dp × 108dp` مع بقاء الشارة داخل المنطقة الآمنة (`~56.5dp` ضمن `66dp`).
  - توليد أيقونات PNG الاحتياطية لجميع الكثافات (`mipmap-mdpi` إلى `xxxhdpi`) لملفي `ic_launcher.png` و`ic_launcher_round.png` (مقصوصة دائرياً بحواف شفافة ناعمة) وحذف ملفات `.webp` القديمة من مجلدات `mipmap-*`.
- **إضافة زر إظهار/إخفاء الرقم السري أثناء الكتابة (`SettingsUsersSection.kt` و`AppIcons.kt`):**
  - إضافة أيقونتَي `Visibility` و`VisibilityOff` داخل `AppIcons.Filled` وتوحيد حقول الرقم السري الستة (إنشاء الرقم السري وتأكيده، فتح قسم المستخدمين، وتغيير الرقم السري) عبر المكون المشترك `PinOutlinedTextField` مع زر عين تفاعلي (`*_visibility_toggle`) بمساحة لمس قياسية `48.dp` لإظهار وإخفاء الأرقام أثناء الكتابة.
- **السماح الصريح بأخذ لقطات الشاشة في أي جزء من التطبيق:**
  - التحقق من عدم وجود `FLAG_SECURE` في أي ملف من المشروع أو البيان، وإضافة `allowScreenshots()` داخل `MainActivity.kt` (`onCreate` و`onResume`) لمسح `WindowManager.LayoutParams.FLAG_SECURE` صراحةً وتفعيل `setRecentsScreenshotEnabled(true)` على Android 13+.
  - ضبط `securePolicy = SecureFlagPolicy.SecureOff` في `OnboardingDialog.kt` و`FullscreenChartDialog.kt` (مع `clearFlags(FLAG_SECURE)` لنافذة الرسم البياني بملء الشاشة).
- **الرجوع خطوة بخطوة أثناء رحلة الحجز فقط (`LiveWebViewScreen.kt` و`RedCounterAppShell.kt`):**
  - إضافة حالة `isReserveSessionActive` في `RedCounterAppShell.kt` تُفعَّل حصرياً عند الضغط على زر **«حجز»** وتُصفَّر عند التنقل اليدوي بين التبويبات أو الخروج من الرحلة.
  - إضافة `BackHandler` داخل `LiveWebViewScreen.kt` ومنطق `ReserveBackAction` / `resolveReserveBackAction(...)`: أثناء الحجز فقط، يُغلق اختيار المستخدم أولاً إن كان مفتوحاً، ثم ينفّذ `webView.goBack()` خطوة بخطوة (مع إلغاء `fillDetailsJob` وإخفاء بطاقة «لنفسي»)، ولا يعود إلى التطبيق إلا عند نفاد سجل WebView. عند فتح الصفحة الحية مباشرةً يبقى الرجوع المباشر إلى الرئيسية.
  - إضافة اختبار وحدة لـ `resolveReserveBackAction` في `VipReserveAndFamiliesTest.kt` (إجمالي `113` اختباراً).
- **تحسين الاحترافية والأداء وتنظيف الدوال والملفات غير المستخدمة وتقليص حجم APK (`8.9 MB` ← `4.65 MB`):**
  - **حذف الكود والموارد غير المستخدمة:** حذف الملف غير المستخدم `SettingsFloatingSection.kt`، وحذف الدوال غير المستخدمة `RegistryStatPill` (`RegistryCards.kt`)، و`removeCounterConfig`/`restoreCounterStats` (`SettingsDataStore.kt`)، و`tryAutoRestoreFromJson` (`MonitorViewModel.kt`) مع استيراد `LocalBackupHelper` غير المستخدم، و`resolveBackupFolderDocUri`/`openBackupFolder`/`readLatestBackupJsonFromInternalRoot`/`readLatestBackupJsonFromTree` (`BackupStorageHelper.kt`)، و8 ألوان قديمة غير مستخدمة (`Obsidian*`/`Alabaster*` في `Color.kt`)، والنص غير المستخدم `settings_open_backup_folder` (`strings.xml`)، و3 أيقونات متجهة غير مستخدمة (`EditNote`, `Restore`, `FactCheck` في `AppIcons.kt`).
  - **تقليص حجم APK:** إزالة ملف `app/build/outputs/apk/debug/app-debug.apk` القديم الذي كان يحتوي فجوة حشو تزايدي بحجم `~4.4 MB` وإعادة حزمه ليصبح **`4.65 MB` (`4,877,287` بايت)** بدلاً من `8.9 MB`.
  - **تعزيز السلاسة والأداء وتنظيم الواجهة:** إزالة `animateColorAsState` الثابتة من `Theme.kt`، وإيقاف حركة نبض الرادار (`rememberInfiniteTransition`) في `DashboardHeroCard.kt` عند توقف المراقبة أو انقطاع الإنترنت لتوفير البطارية والـ GPU مع توحيد ألوان التباين الثانوي، وإضافة `remember` لـ `activeProfile`/`activeAccentColor` ووسوم `contentType` في `LazyColumn` داخل `DashboardScreen.kt` و`HistoryScreen.kt` و`SettingsScreen.kt`، وتسطيح `Column` الزائد في `HistoryScreen.kt`، وتنعيم انتقال التبويبات (`Crossfade` إلى `140ms`) مع إبراز عنوان التبويب النشط بخط عريض في `RedCounterAppShell.kt`، وإصلاح تحذير المترجم في `ChartFilterComponents.kt:129`.
- **وضع علامة صح على مربع الإقرار والضغط على زر «الذهاب للدفع» في نهاية رحلة الحجز (`VodafoneReserveScript.kt` و`LiveWebViewScreen.kt`):**
  - توسيع `VodafoneReserveScript.buildFillUserDetailsJs(...)` بخطوتين إضافيتين بعد تأكيد خيار «بيانات دعم الدفع»: البحث عن مربع الاختيار الخاص بنص **«أقر على مشاركة بياناتي مع فوداوفن بعد استلام خطي لتأكيد الهوية إلكترونيا…»** (مع دعم الإملاء الفعلي `فوداوفن` وكذلك `فودافون` والاعتماد على `label`/السلف/مجاورة زر الدفع كبدائل آمنة) والنقر عليه مباشرةً دون فتح روابط الخصوصية أو الشروط، مع بديل native setter و`input`/`change` والتحقق من تحديده (`WAITING_CONSENT_CHECKBOX` ← `VERIFYING_CONSENT_CHECKBOX`).
  - بعد تأكيد تحديد مربع الإقرار، يبحث السكربت عن زر **«الذهاب للدفع»** أسفل الصفحة ويضغطه (`WAITING_GO_TO_PAYMENT` ← `DONE`) مع تمرير لطيف فقط عند عدم ظهور مربع الإقرار أو الزر في نطاق العرض.
  - تحديث حلقة `startFillingUserDetails` في `LiveWebViewScreen.kt` (رفع الحد إلى `60` محاولة، تتبّع `consentDone` و`goToPaymentDone`، وإضافة رسائل الحالة الجديدة)، وتوسيع اختبار `buildFillUserDetailsJs` في `VipReserveAndFamiliesTest.kt` (إجمالي `112` اختباراً).
- **إصلاح الرجوع التلقائي بعد تفعيل «السماح بظهور التطبيق فوق التطبيقات الأخرى» + تأجيل جولة التعريف لبعد استيراد جميع النسخ الاحتياطية:**
  - تحديث `PermissionReturnWatcher.kt`: إزالة الراية المتعارضة `FLAG_ACTIVITY_REORDER_TO_FRONT` من `buildReturnToMainIntent`، وإضافة مراقبة فورية عبر `AppOpsManager.OnOpChangedListener` مع فحص مزدوج (`canDrawOverlays` و`AppOpsManager`)، وإطلاق العودة قبل تشغيل خدمة الزر العائم، مع إعادة محاولة عبر `PendingIntent` (`MODE_BACKGROUND_ACTIVITY_START_ALLOWED` على Android 14+) وزيادة مهلة المراقبة إلى 120 ثانية.
  - تحديث `RedCounterAppShell.kt`: فتح إعدادات «إظهار فوق التطبيقات الأخرى» مباشرةً بـ `startActivity` بدلاً من `StartActivityForResult` وحذف `overlayPermissionLauncher` غير المستخدم.
  - إضافة `StartupPermissionFlow.shouldShowOnboardingDialog(...)` وتتبّع حالات `freshInstallImportCheckCompleted` و`pendingFolderPickerForImport` و`isImportingAllBackups` داخل `RedCounterAppShell.kt` لمنع ظهور جولة التعريف (`OnboardingDialog`) أو شاشات الأذونات التلقائية قبل اكتمال فحص/اختيار مجلد النسخ الاحتياطي واستيراد جميع النسخ منه.
  - تحديث اختبار `PermissionReturnWatcher` وإضافة اختبار `shouldShowOnboardingDialog` في `ChartAndLifecycleFeaturesTest.kt` (إجمالي `112` اختباراً).
- **حفظ واستعادة بيانات المستخدمين والرقم السري ضمن النسخة الاحتياطية (`BACKUP_VERSION = 6`):**
  - إضافة `ReserveUsersPinBackup` ودوال `hasAnyData` و`exportPinBackup` و`restorePinBackup` و`mergeUsers` و`combineBatchUsers` ومستمع التغييرات في `ReserveUsersStore.kt`.
  - تحديث `LocalBackupHelper.kt` (`BACKUP_VERSION = 6`) و`BackupSummary` و`BackupImportSelection` (`includeReserveUsers`) لتضمين وقراءة `reserveUsers` و`reserveUsersPin` وتحديث `exportManifest`.
  - ربط `ReserveUsersStore` داخل `AppContainer` (`RedCounterApp.kt`) و`MonitorRepository.kt` و`MonitorBackupHelper.kt` لدعم التصدير والاستيراد المفرد والمتعدد والاسترجاع التلقائي (وضع `REPLACE` و`MERGE` وتوافق النسخ الأقدم التي لا تحوي `reserveUsers`).
  - تحديث `MonitorViewModel.kt` (`PendingBatchBackupPreview`) وإضافة خيار **«بيانات المستخدمين»** في `BackupImportDialogs.kt` (`backup_cat_users` / `batch_backup_cat_users`)، وتحديث `SettingsUsersSection.kt` لتحديث العرض تلقائياً عند الاستيراد وجدولة النسخ الاحتياطي التلقائي عند تعديل المستخدمين أو الرقم السري.
  - تحديث `SecurityHardeningJvmTest.kt` وإضافة اختبار شامل لنسخ واستعادة المستخدمين والرقم السري في `FullBackupRestoreTest.kt` (إجمالي `111` اختباراً).
- **إلغاء التمرير لأسفل بعد إدخال البيانات والانتظار لحظة ثم الضغط على «التالي» (`VodafoneReserveScript.kt` و`LiveWebViewScreen.kt`):**
  - إزالة `window.scrollBy` و`nextBtn.scrollIntoView` بعد تعبئة حقول الرقم القومي والاسم الأول والاسم الأخير وأثناء انتظار قسم «بيانات دعم الدفع»، وإضافة تأخير وجيز `PRE_NEXT_CLICK_DELAY_MS = 1_200L` (`fieldsFilledAt`) قبل الضغط على زر «التالى» مباشرةً.
  - تحديث رسالة الحالة في `LiveWebViewScreen.kt` وتأكيدات اختبار `buildFillUserDetailsJs` في `VipReserveAndFamiliesTest.kt`.
- **الفتح التلقائي التسلسلي لأذونات البطارية والزر العائم ومنع إيقاف النشاط عند بدء التشغيل:**
  - إنشاء `StartupPermissionFlow.kt` لتحديد الخطوة التالية الناقصة بالترتيب: **استثناء البطارية** ← **إظهار فوق التطبيقات الأخرى** ← **منع إيقاف نشاط التطبيق مؤقتاً**، مع تتبّع الخطوات المعروضة لمنع التكرار أو الحلقات اللانهائية.
  - تحديث `RedCounterAppShell.kt` لتشغيل التسلسل تلقائياً عند بدء التشغيل بعد استقرار الاسترجاع التلقائي وإذن الإشعارات والتعريف/مجلد النسخ الاحتياطي، مع انتظار `ON_RESUME` بين كل شاشة وأخرى.
  - تحديث `SystemSettingsHelper.requestBatteryOptimizationExemption` و`requestOverlayPermission` لإرجاع `Boolean` يمنع توقف التسلسل عند تعذر فتح نافذة نظام.
  - إضافة اختبار وحدة لـ `StartupPermissionFlow` في `ChartAndLifecycleFeaturesTest.kt` (إجمالي `110` اختباراً).
- **الضغط على «التالى» + بند «بيانات دعم الدفع» لكل مستخدم («تقديم أحد المستندات» / «دفع مبلغ التأمين»):**
  - إضافة `PaymentProofOption` (`DOCUMENTS` / `DEPOSIT`) داخل `ReserveUsersStore.kt` مع حفظ متوافق مع المستخدمين المحفوظين سابقاً (الافتراضي `DOCUMENTS`).
  - إضافة خيار الاختيار بين **«تقديم أحد المستندات»** و**«دفع مبلغ التأمين»** داخل نافذة إضافة/تعديل المستخدم في `SettingsUsersSection.kt` وعرضه على بطاقة كل مستخدم وفي نافذة اختيار المستخدم عند الحجز (`LiveWebViewScreen.kt`).
  - توسيع `VodafoneReserveScript.buildFillUserDetailsJs(...)` لينزل لأسفل بعد ملء البيانات ويضغط **«التالى»**، ثم ينتظر فتح قسم **«بيانات دعم الدفع»** ويحدد خيار الـ Radio المطابق للمستخدم المختار مع التحقق الفعلي من التحديد (`VERIFYING_PAYMENT_OPTION` → `DONE`)، وتحديث حلقة `startFillingUserDetails` في `LiveWebViewScreen.kt`.
  - تحديث اختبارات `buildFillUserDetailsJs` و`ReserveUsersStore` في `VipReserveAndFamiliesTest.kt` للتحقق من حفظ واسترجاع `PaymentProofOption` وخطوات «التالي» و«بيانات دعم الدفع» (إجمالي `109` اختباراً).
- **دمج بطاقة الصلاحيات بالرئيسية + التفعيل التلقائي للزر العائم عند فتح التطبيق:**
  - دمج بطاقتَي `SystemPermissionsStrip` و`NotificationsAndOverlayPermissionsStrip` في بطاقة واحدة موحّدة `UnifiedPermissionsStrip` (`unified_permissions_strip`) في `DashboardComponents.kt` و`DashboardScreen.kt` تعرض مجتمعةً: **«الزر العائم»**، **«استثناء البطارية»**، **«العمل في الخلفية»** (عند تقييد الخلفية على Android 9+ عبر `SystemSettingsHelper.isBackgroundRestricted`)، و**«منع إيقاف النشاط»** (إضافةً لبيانات الخلفية والإشعارات عند غيابها).
  - تحديث `PermissionReturnWatcher.watchAppDetailsSettings` و`RedCounterAppShell.kt` لمراقبة تحرير تقييد الخلفية والعودة التلقائية للرئيسية.
  - جعل `floatingOverlayEnabled` مفعَّلاً افتراضياً (`true`) في `MonitorModels.kt` و`SettingsDataStore.kt` وبديل `LocalBackupHelper.kt`، وتشغيل `FloatingCounterOverlayService` تلقائياً داخل `MonitorViewModel.checkOnAppOpen()` وفور منح إذن الظهور فوق التطبيقات الأخرى في `ON_RESUME`.
  - إضافة اختبار في `ChartAndLifecycleFeaturesTest.kt` للتحقق من البطاقة الموحّدة والقيمة الافتراضية `floatingOverlayEnabled = true` (إجمالي `109` اختباراً).
- **إيقاف الاختيار التلقائي لـ «لنفسي» + بطاقة «إتمام العملية» + قسم «المستخدمون» المحمي برقم سري:**
  - تعديل `VodafoneReserveScript.kt` لإزالة الانتظار والاختيار التلقائي لخيار «لنفسي» بعد الضغط على «إختر» تحت «بتشتري لمين؟»، وإعادة `WAITING_USER_MYSELF` ليتولى المستخدم اختيار «لنفسي» يدوياً.
  - إضافة `VodafoneReserveScript.buildFillUserDetailsJs(nationalId, firstName, lastName)` لملء حقول **الرقم القومي** (مع استبعاد حقول المصنع/السيريال ومطابقة `maxLength === 14`)، **الاسم الأول**، و**الاسم الأخير** عبر `shadowRoot` (`queryAllDeep`) وأحداث `input`/`change`/`blur`.
  - إضافة بطاقة عائمة في `LiveWebViewScreen.kt` بعنوان **«اختر «لنفسي» ثم اضغط هنا»** وزر **«إتمام العملية»**، تملأ البيانات مباشرة عند وجود مستخدم واحد، أو تعرض نافذة اختيار عند وجود أكثر من مستخدم، مع إلغاء `fillDetailsJob` داخل `onDispose`.
  - إنشاء مخزن `ReserveUsersStore.kt` (تشفير AES-256-GCM عبر `SecurePrefsCrypto`، قفل برقم سري 4–8 أرقام ببصمة `SHA-256` مملّحة 12,000 دورة وتحقق ثابت الزمن، واستخدام `android.util.Base64` لتوافق API 24+) وقسم **«المستخدمون»** في `SettingsUsersSection.kt` داخل `SettingsScreen.kt` مع قفل تلقائي عند الخروج من الإعدادات.
  - تحديث اختبار `VodafoneReserveScript` وإضافة اختبارين لـ `buildFillUserDetailsJs` و`ReserveUsersStore` في `VipReserveAndFamiliesTest.kt` (إجمالي `108` اختباراً).
- **إضافة انتظار ثانيتين (`2000ms`) قبل الضغط على «لنفسي» (`VodafoneReserveScript.kt` و`LiveWebViewScreen.kt`):**
  - إضافة `PRE_MYSELF_CLICK_DELAY_MS = 2_000L` وحالة `DROPDOWN_OPENED_WAITING_DELAY` للانتظار ثانيتين بعد فتح قائمة «إختر» (أو الوصول إلى قسم «بتشتري لمين؟» في القوائم الأصلية `<select>`) قبل اختيار «لنفسي»، مع تأخير إعادة فتح القائمة إلى `preMyselfDelayMs + 2600ms`.
  - تحديث رسالة الحالة والتوقيت في `LiveWebViewScreen.kt` وإضافة تأكيدات في `VipReserveAndFamiliesTest.kt`.
- **إصلاح اختيار «لنفسي» بعد فتح قائمة «إختر» في صفحة الملخص (`VodafoneReserveScript.kt` و`LiveWebViewScreen.kt`):**
  - دعم الوصول إلى عناصر `<select>` الأصلية حتى لو كانت مخفية (`opacity: 0`) خلف زر مخصص باستخدام `HTMLSelectElement.prototype.value` setter وأحداث `input`/`change` (`composed: true`) لمنع فتح قائمة Android الأصلية غير القابلة للنقر برمجياً، وعدم التعامل مع أي `<select>` كزر فتح مخصص.
  - إضافة `queryAllDeep` لاجتياز `shadowRoot` داخل مكونات Vodafone الويب (`vf-*`)، وتوسيع مطابقة «لنفسي» وعدم تجاهل العناصر الداخلية التي تحمل `pointer-events: none`.
  - فتح القائمة المخصصة بنقرة واحدة نظيفة (`dispatchSimpleClick`) لمنع الإغلاق المزدوج، والضغط على خيار «لنفسي» بدون `scrollIntoView`/`focus` لمنع إغلاق القائمة قبل استلام النقرة، وتأخير إعادة فتح القائمة إلى `2600ms` بدلاً من `1400ms`.
  - إضافة خطوة تحقق فعلية (`isMyselfConfirmedInDom` وحالة `VERIFYING_MYSELF_SELECTION`) تتأكد من اختيار «لنفسي» أو ظهور حقل «أدخل الرقم القومى» قبل إنهاء العملية، وتوسيع اختبار `VipReserveAndFamiliesTest.kt`.
- **استكمال تسلسل الحجز التلقائي (اختيار الباقة + «بتشتري لمين؟» ← «لنفسي»):**
  - توسيع `VodafoneReserveScript.kt` بخطوتين إضافيتين بعد الضغط على «إختر هذا الخط»: انتظار صفحة الباقات والضغط على **«إختار باقة»** (مع تفضيل بطاقة `RED+ ESSENTIAL`)، ثم التمرير في صفحة الملخص إلى **«بتشتري لمين؟»** وفتح قائمة **«إختر»** (أصلية `<select>` أو مخصصة) واختيار **«لنفسي»**.
  - إضافة تتبع `resumeStage` (`START` → `AFTER_LINE_CHOSEN` → `AFTER_PLAN_CHOSEN`) في `LiveWebViewScreen.kt` مع رفع حد المحاولات إلى `90` لضمان إكمال الخطوات حتى عند بطء الشبكة أو إعادة تحميل الصفحة، وتحديث رسائل الحالة.
  - توسيع اختبار `VodafoneReserveScript` في `VipReserveAndFamiliesTest.kt` للتحقق من خطوتي الباقة و«بتشتري لمين؟» و«لنفسي» و`AFTER_PLAN_CHOSEN`.
- **تطوير تسلسل الحجز التلقائي في الصفحة الحية (`VodafoneReserveScript.kt` و`LiveWebViewScreen.kt`):**
  - اعتماد تسلسل من 4 خطوات متتابعة لكل محاولة حجز (مع مفتاح حالة مرتبط بـ `attemptNonce`): لصق الرقم مرة واحدة دون تكرار (مع دعم صيغة 9 أرقام مثل `039991655` عند اقتطاع الموقع لـ `01`)، ثم الضغط على بطاقة الخط الموجودة مباشرة أعلى العداد (`عدد الخطوط`)، ثم **انتظار ثانيتين (`2000ms`)**، ثم الضغط على زر **«إختر هذا الخط»** المثبّت أسفل الصفحة.
  - توسيع البحث عن زر «إختر هذا الخط» ليشمل كامل `document` بدلاً من الاقتصار على `vf-lines-pool`، مع تطبيع الهمزات العربية (`إ/أ/آ` → `ا`) وتفضيل الأزرار `fixed`/`sticky` أسفل الشاشة، وإرسال أحداث `pointerdown`/`mousedown`/`pointerup`/`mouseup`/`click`.
  - تحديث رسائل الحالة والتوقيت التكيّفي في `LiveWebViewScreen.kt` وتوسيع اختبار `VodafoneReserveScript` في `VipReserveAndFamiliesTest.kt`.
- **توضيح عناوين مجموعات السلاسل والأزواج في قسمي العائلات والإحصاءات (`FamilyExplorerSection.kt` و`StatsTabScreen.kt`):**
  - تحويل عنوان كل مربع في `FamilyGroupCard` من نص أخضر مباشر منخفض التباين إلى **شريط عنوان عالي التباين** (`primaryContainer` مع خط عريض `titleSmall` بلون `onPrimaryContainer` وأيقونة `Layers`) وإطار خارجي أوضح (`1.2.dp`)، مع تقوية عناوين الأقسام إلى `titleMedium` (`ExtraBold`، `onSurface`).
  - استبدال الصياغة المبهمة `(طول 3)` / `(طول 4)` بشارة عدد عربية بارزة داخل شريط العنوان (`رقمان`، `3 أرقام`، `4 أرقام`، ...)، وتغيير ملاحظة «طول ≥ 3» في جدول الإحصاءات إلى «3 أرقام أو أكثر».
  - تحديث اختبارات `VipReserveAndFamiliesTest.kt` للتحقق من ظهور شارتَي «رقمان» و«3 أرقام» واختفاء «طول 3».
- **رفض أي قراءة أقل من 50 كقراءة غير صالحة ومنع احتساب الزيادة بعدها كضخ مفاجئ:**
  - إضافة الثابت المركزي `MonitorTarget.MIN_VALID_COUNT = 50L` واستخدامه في التحليل والجلب والتخزين (`CounterTextParser` مع `parseInvalidLowCount`، `WebViewCounterFetcher` برمز `LOW_COUNT:<n>`، `MonitorRepository`، `LiveWebViewScreen`، `SettingsDataStore`، `SettingsStatsHelper`، و`CounterWidgetUpdater`).
  - توسيع `MonitorChainAnalytics` لاعتبار أي قراءة `< 50` (سواء كانت `0` أو `1..49` أو قراءة قديمة من نسخة احتياطية) خطأً (`ERROR`)، واستبعاد أول قراءة صالحة تليها (حتى بعد مهلات أو أخطاء وسيطة) من التنبيهات الفورية و`lastSuddenIncreaseTimestampMs` ومن تمييز الضخ المفاجئ في الرسم البياني (`TelemetrySparkline`) وخريطة الساعات (`DropHeatmapCard`) ومحلل الوتيرة (`DropCadenceAnalyzer`) وقسم الأرقام المميزة (`VipNumbersViewModel`)، مع ضمان عدم رسم أي نقطة `< 50` في الرسم البياني (بما في ذلك نقطة الارتكاز الابتدائية).
  - تحديث `LocalBackupHelper.parse` لتحويل قراءات النسخ الاحتياطية القديمة `< 50` إلى `ERROR` وتحديث `MonitorBackupHelper` لإعادة حساب السلسلة والإحصاءات عند استبدال البيانات بنسخة تحوي قراءات غير صالحة.
  - تحديث اختبارات `CounterTextParserTest` و`SecurityAndHardeningTest` وإضافة اختبارات شاملة للحد `49`/`50` والرسوم البيانية والضخ المفاجئ والنسخ الاحتياطي في `ExampleRobolectricTest` (إجمالي `106` اختباراً).
- **الرجوع التلقائي إلى الشاشة الرئيسية عند ضبط صلاحيات النظام:**
  - إضافة `PermissionReturnWatcher.kt` لمراقبة تغيّر أذونات «إظهار فوق التطبيقات الأخرى» و«إيقاف نشاط التطبيق مؤقتاً عند عدم استخدامه» و«معلومات عن التطبيق» واستثناء البطارية والبيانات غير المقيدة (فحص خفيف كل `250ms` بحد أقصى 60 ثانية ويُلغى فوراً عند `ON_RESUME`).
  - فور تفعيل الإذن/تعطيل القيد، يعيد التطبيق فتح `MainActivity` مباشرةً على الشاشة الرئيسية (`AppTab.DASHBOARD`) مع رمز الحماية الداخلي `InternalLaunchGuard`، وإضافة اختبار وحدة في `ChartAndLifecycleFeaturesTest.kt`.
  - ربط المراقب داخل `SystemSettingsHelper.kt` و`RedCounterAppShell.kt` مع توجيه `ON_RESUME` للرئيسية عند تغيّر الحالة.
- **الإعدادات والنسخ الاحتياطي (حذف زر فتح المجلد وإعادة تسمية زر الاستيراد):**
  - حذف زر «فتح مجلد النسخ الاحتياطية» عند ربط المجلد في `SettingsBatteryBackupSection.kt` وتنظيف معالج `onChangeBackupFolder` في `RedCounterAppShell.kt`.
  - تغيير نص زر «استيراد عدة نسخ» إلى «استيراد» وموازنة عرض زري «تصدير» و«استيراد».
  - تحديث اختبارات `ChartAndLifecycleFeaturesTest.kt` للتحقق من حذف زر فتح المجلد واعتماد اسم «استيراد».
- **الاستيراد التلقائي لجميع النسخ بعد التثبيت:**
  - تحديث `RedCounterApp.attemptAutoRestoreOnLaunch()` لاستيراد ودمج **جميع** ملفات النسخ الاحتياطية داخل المجلد زمنياً (بوضع `REPLACE`) مباشرةً بعد التثبيت بدلاً من الاكتفاء بأحدث ملف فقط، وإتاحة `initialAutoRestoreCompleted`.
  - إضافة تلميح ربط المجلد لمرة واحدة بعد التثبيت (`fresh_install_import_prompted`) على Android 11+ عند غياب صلاحية القراءة المباشرة، مع قراءة واستيراد جميع النسخ من المجلد فور اختياره عبر `mergeMultipleBackupImportsDirectly(..., replaceExisting = true)`.
- **تضمين واسترجاع نغمة التنبيه الصوتية المخصصة في النسخ الاحتياطية:**
  - إنشاء `AlertToneStorageHelper.kt` لنسخ النغمة المختارة داخلياً في `filesDir/alert_tones/` وتضمينها داخل JSON كـ `alertToneData` (Base64 بحد أقصى 10 MB) واسترجاعها والتحقق من قابليتها للتشغيل.
  - تحديث `LocalBackupHelper.kt` و`SettingsDataStore.kt` و`MonitorBackupHelper.kt` و`MonitorRepository.kt` لتضمين الصوت عند التصدير، واسترجاعه في الاستيراد المفرد والمتعدد (مع أخذ أحدث نسخة تحتوي `alertToneData` داخل الدفعة)، ومنع الكتابة فوق `alertToneUri` المستعاد من `rawMonitorPreferences`، وضبط `needsAlertToneSelection` بدقة.
  - تحديث `AlarmAlertSoundPlayer.kt` و`SettingsAlertsSection.kt` لتشغيل ملفات `file://` الداخلية عبر `FileInputStream.fd` في `MediaPlayer` عند تجربة التنبيه والإنذارات والمعاينة، وتحديث `NotificationHelper.resolveToneUri` لتجنّب تمرير `file://` خاص إلى `system_server`.
  - إضافة اختبار شامل في `FullBackupRestoreTest.kt` يتحقق من التصدير المضمَّن ومسح البيانات/الملف الخارجي ثم الاستيراد المفرد والمتعدد واستعادة بايتات الصوت المطابقة.
- **الاستيراد والنسخ الاحتياطي:** جعل زر «استيراد كل النسخ في المجلد» يدمج السجلات والبيانات مباشرة بدون شاشة معاينة.
- **التنبيهات الصوتية والاهتزاز:**
  - إضافة `AlarmAlertSoundPlayer` (`USAGE_ALARM`) وضبط `setBypassDnd(true)` لتشغيل صوت الضخ المفاجئ حتى في الوضع الصامت وعدم الإزعاج (مع احترام ساعات الهدوء/وضع النوم)، وإضافة `MODIFY_AUDIO_SETTINGS`.
  - إيقاف الرنين والاهتزاز فوراً عند الضغط على زر رفع الصوت أو خفض الصوت (في المقدمة عبر `MainActivity.dispatchKeyEvent` وفي الخلفية عبر `android.media.VOLUME_CHANGED_ACTION` مع حماية `450ms` ضد التغيير البرمجي الأولي).
  - إصلاح عدم عمل الاهتزاز عند تفعيله في الإعدادات عبر تشغيل الاهتزاز مباشرة بـ `VibratorManager`/`Vibrator` (`USAGE_ALARM`) عند تفعيل `vibrationEnabled` وإيقافه مع الصوت، وتمرير `vibrationEnabled` من `NotificationHelper.showFlashDropAlert`.
  - إضافة اختبارات `AlarmAlertSoundPlayerTest.kt` للتحقق من أزرار الصوت ومهلة الحماية.
- **الإعدادات:**
  - نقل زر تفعيل الزر العائم إلى أقصى أسفل مربع «فودافون ريد».
  - حذف مربع معاينة الزر العائم وتوضيح الضغط من قائمة الإعدادات (`settings_floating`)، وجعل محتواه (`FloatingOverlayCustomizerCard`) يظهر فقط كإشعار علوي مؤقت لمدة **3 ثوانٍ** (`floating_overlay_hint_notice`) عند تفعيل الزر العائم، مع إزالته عند إيقافه.
- **الرسم البياني في الصفحة الرئيسية:**
  - إزالة الأيقونات من «مخصص» و«بدون نقاط»، تغيير «منذ آخر زيادة» إلى «آخر زيادة» وتبديل مكانه مع «مخصص»، وإضافة زر «فواصل الأيام» الأخضر لإظهار/إخفاء الخطوط الخضراء الفاصلة بين الأيام.
  - تعديل مقدار الزيادة الافتراضية المبدئية في بداية الرسم البياني (`MonitorChainAnalytics.BASELINE_ANCHOR_OFFSET`) من `15` إلى **`10`** (مثلاً قراءة البداية `921` تبدأ من `911` بدلاً من `906`)، وتحديث اختبارات `ChartAndLifecycleFeaturesTest.kt` تبعاً لذلك.
- **التوقيع والتثبيت فوق النسخة القديمة:** التحقق الكامل من تطابق `debug.keystore` و`debug.keystore.base64` وتثبيت قاعدة عدم حذف/تغيير `debug.keystore.base64` أو `applicationId` أو `signingConfigs`.
- **قسم العائلات:**
  - عرض كل سلسلة أو زوج داخل مربع مستقل (`FamilyGroupCard`) بنفس تصميم وبطاقات وأزرار قسم السجل.
  - إخفاء `(0)` من عناوين البنود الفارغة والاكتفاء بعبارة «لا يوجد».
  - تحويل شريط أزرار الفلتر (`الكل`، `+1`، `+10`، `+100`، `+1000`) إلى صف متكامل باستخدام `CenteredChartChip` بدون قصّ، مطابق لتصميم أزرار الرسم البياني بالصفحة الرئيسية.
  - إضافة زر تبديل أسفل أزرار الفلتر بعرض الصف الكامل: **«من المقبولة فقط»** ↔ **«من كل الأرقام»** لاستخراج السلاسل والأزواج من المقبولة فقط أو من جميع الأرقام الفريدة المستخرجة.
  - إزالة المعاملين المؤقتين `fillWidth` و`horizontalPadding` من `CenteredChartChip` بعد توحيد التصميم على العرض الكامل.
- **زر «حجز» المباشر:** إضافته بجانب كل رقم في السجل والعائلات والإحصاءات والخزنة (وإخفاؤه للأرقام غير المتوفرة في السجل داخل الخزنة)، وربطه بـ `VodafoneReserveScript` لنسخ الرقم وفتح الصفحة الحية وإلصاقه والضغط على «اختر هذا الخط».
- **قسم الإحصاءات:** عند فتح أي بند سلسلة أو زوج (الحالية أو المستقبلية)، يُعرض كل زوج أو سلسلة في مربع مستقل (`FamilyGroupCard`) وتعرض شارة العدد العلوية **عدد الأزواج/السلاسل** بدلاً من عدد الأرقام المنفردة (مثال: `2` بدلاً من `4`).
- **التوثيق الإلزامي:**
  - تحديث `README.md` بكامل التفاصيل الفنية، وبصمات التوقيع الفعلية (`SHA-1`، `SHA-256`، `sha256sum`)، وسجل الهفوات/التحذيرات، وسجل التغييرات.
  - إنشاء `AGENTS.md` وإضافة ترويسة قاعدة التوثيق داخل `RedCounterApp.kt` لإلزام تحديث `README.md` مباشرة عند أي تغيير مستقبلي.
  - توسيع `VipReserveAndFamiliesTest.kt` ليغطي مربعات السلاسل/الأزواج، عداد الهيدر `2` مقابل `4`، إخفاء `(0)`، وزر التبديل بين المقبولة فقط وكل الأرقام.
