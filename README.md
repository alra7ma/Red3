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
| ملف البناء الناتج محلياً | `app/build/outputs/apk/debug/` (وفي AI Studio: `.build-outputs/app-debug.apk` بحجم ~8.7 MB) | Gradle / AI Studio |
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
- **الزر العائم (Floating Overlay):**
  - خدمة `FloatingCounterOverlayService` (`foregroundServiceType="specialUse"`).
  - تم نقل مفتاح تفعيل/تعطيل الزر العائم إلى **أقصى أسفل مربع «فودافون ريد»** داخل الإعدادات (`SettingsMonitoringSection.kt`).
  - **حُذف** مربع معاينة الزر العائم وتعليمات الضغط (`FloatingOverlayCustomizerCard`) من قائمة الإعدادات، ويظهر محتواه فقط **كإشعار مؤقت لمدة 3 ثوانٍ** (`floating_overlay_hint_notice`) أعلى الشاشة عند الضغط لتفعيل الزر العائم.
- **اللوحة السريعة والويدجت:**
  - زر `MonitorQuickTileService` في شريط الإعدادات السريعة.
  - 5 ويدجت رئيسية: `CounterCompactWidgetProvider`, `CounterLargeWidgetProvider`, `CounterExtraLargeWidgetProvider`, `CounterRateWidgetProvider`, `CounterMultiBoardWidgetProvider` مع `WidgetActionReceiver`.
- **ملخص الصباح:** `MorningSummaryReceiver` + `MonitorMorningSummaryHelper`.
- **النسخ الاحتياطي التلقائي واليدوي:**
  - عند تشغيل التطبيق، ينفذ `RedCounterApp.attemptAutoRestoreOnLaunch()` فحص استرجاع تلقائي من `auto_backup_snapshot.json` أو من أحدث نسخة احتياطية داخل المجلد الداخلي.
  - يتم جدولة نسخة احتياطية تلقائية مؤجلة (`AUTO_BACKUP_DEBOUNCE_MS = 10_000L`) عند تغيّر البيانات، وفورية عند إغلاق الواجهة إلى الخلفية.
  - زر **«استيراد كل النسخ في المجلد»** يدمج السجلات والبيانات المستوردة مباشرة داخل التطبيق **بدون فتح شاشة معاينة**.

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
   - عند الضغط: ينسخ الرقم إلى الحافظة، يفتح تبويب الصفحة الحية داخل التطبيق (`LiveWebViewScreen.kt`)، ثم يحقن `VodafoneReserveScript.buildReserveNumberJs(...)` لإلصاق الرقم في حقل البحث/الفلتر (يدعم حقول 8 أرقام وحقول 11 رقماً باستخدام native value setter) ثم يضغط تلقائياً على **«اختر هذا الخط»**.
   - تظهر رسالة حالة الحجز ويتم مسحها تلقائياً بعد 3.5 ثانية عبر `LaunchedEffect` مرتبط بـ `reserveClearToken` لتجنّب إلغائها المبكر.

2. **قسم العائلات (`FamiliesTabScreen.kt` + `FamilyExplorerSection.kt`):**
   - تعرض كل سلسلة أو زوج داخل **مربع مستقل** (`FamilyGroupCard` بمؤشر `*_box`)، وكل رقم بداخله يُعرض ببطاقة `AnalyzedNumberCard` مطابقة تماماً لقسم السجل مع جميع الأزرار (التحليل الشرائحي، النجمة، النسخ، وحجز).
   - **إخفاء `(0)` في العناوين الفارغة:** إذا لم توجد سلاسل أو أزواج في خطوة معينة، يُعرض العنوان بدون `(0)` وتكفي كلمة «لا يوجد» بالأسفل؛ أما عند وجود عناصر فيُعرض العدد بين قوسين مثل `(2)`.
   - **أزرار الفلتر العلوية (صفان مطابقان لتصميم الرسم البياني في الصفحة الرئيسية):**
     - الصف الأول: `الكل` • `+1` • `+10` • `+100` • `+1000` باستخدام `CenteredChartChip` بدون تمرير أفقي أو قصّ على الشاشات الصغيرة (الأوزان: `0.95f`, `0.95f`, `0.98f`, `1.02f`, `1.10f`).
     - الصف الثاني (بعرض الصف الكامل): زر تبديل فوري بين:
       - **`من المقبولة فقط`** (الافتراضي — يفرز السلاسل والأزواج من الأرقام المقبولة فقط).
       - **`من كل الأرقام`** (مفعّل — يفرز السلاسل والأزواج من **جميع** الأرقام الفريدة المستخرجة عند الفرز، بما فيها المستبعدة).

3. **قسم الإحصاءات (`StatsTabScreen.kt`):**
   - عند الضغط على **أي بند سلسلة أو زوج** (الحالية بفارق `1`, `10`, `100`, `1000` وأي بنود سلاسل/أزواج تُضاف مستقبلاً بنفس البنية عبر `StatNumberGroup` و`groupsByRowIndex`)، يُعرض كل زوج أو سلسلة داخل **مربع مستقل** باستخدام نفس `FamilyGroupCard`.
   - تعرض شارة العدد في أعلى شاشة التفاصيل **عدد الأزواج/السلاسل** (`detail.groups.size`) وليس عدد الأرقام المنفردة (مثلاً `2` بدلاً من `4` لزوجين).
   - قاعدة محرك العائلات (`VipMetricsCalculator.computeFamilyStepBuckets`): أي رقم يدخل في أي سلسلة (طول ≥ 3) بأي فارق، يُستبعد تماماً من جميع الأزواج (طول = 2) في جميع الفوارق.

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
- `MainActivity`: `launchMode="singleTop"`, `exported="true"`, `configChanges="orientation|screenSize|screenLayout|smallestScreenSize"`.

---

## 4. إصدارات الأدوات والمكتبات الأساسية (`gradle/libs.versions.toml`)

| الأداة / المكتبة | الإصدار |
|---|---|
| Gradle Wrapper (`gradle-wrapper.properties`) | `9.3.1` |
| Android Gradle Plugin (`agp`) | `9.1.1` |
| Kotlin | `2.4.21` |
| KSP (`googleDevtoolsKsp`) | `2.3.5` |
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
│       │   │   │   ├── screens/              # Dashboard, History, LiveWebView, Settings (وأقسامه الفرعية)
│       │   │   │   ├── theme/                # Color, Theme, Type
│       │   │   │   └── vip/                  # Extract, Registry, Families, FamilyExplorerSection, Stats, Vault, Overlay...
│       │   │   ├── util/                     # Clipboard, Backup, QuietHours, Time/Count/Duration formatters, Crypto...
│       │   │   ├── vip/                      # SpecAnalyzer, VipMetricsCalculator, VipModels, Stores, Reports...
│       │   │   └── widget/                   # Providers, Updater, ActionReceiver
│       │   └── res/values/strings.xml
│       └── test/java/com/example/            # 14 ملف اختبار (102 اختبار وحدة وRobolectric)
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

# 2) تشغيل جميع اختبارات الوحدة وRobolectric (102 اختبار)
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

1. **تحذير مترجم غير مؤثّر في `ChartFilterComponents.kt:129`:** `Condition is always 'false'` على `parsedValue == null` داخل شرط `if (!isValidValue || parsedValue == null)` لأن `isValidValue` يتحقق مسبقاً من `parsedValue != null`.
2. **خطأ `AWT-EventQueue-0 NullPointerException` من KSP على `stderr`:** يظهر أحياناً أثناء تشغيل Gradle في بيئة headless لكنه لا يمنع البناء أو الاختبارات (ينتهي الأمر بنجاح `exit code 0`).
3. **رسالة `E/chromium: variations_seed_loader.cc(37) Seed missing signature.`:** رسالة داخلية غير ضارة من محرك Chromium داخل WebView عند التشغيل ولا تؤثر على عمل التطبيق.
4. **تنبيهات `DEPRECATION` في WebView والنظام:** استخدام `databaseEnabled` وغيره مغطّى بـ `@Suppress("DEPRECATION")` في `CounterFetcher.kt`, `VipNumbersOverlay.kt`, `LiveWebViewScreen.kt`, `FloatingCounterOverlayService.kt`, `RedMonitorService.kt`, `AlarmAlertSoundPlayer.kt`.
5. **معاملات غير مستخدمة محفوظة عمداً:** موسومة بـ `@Suppress("UNUSED_PARAMETER")` في `SettingsDataStore.kt`, `SettingsJsonCodec.kt`, `Theme.kt`, `SettingsAppearanceSystemSection.kt`, `FloatingOverlayCustomizerCard.kt`.
6. **نافذة Google Play Protect («ننصح بفحص التطبيق»):** صادرة من إعدادات نظام أندرويد عند التثبيت الجانبي ولا يمكن إخفاؤها من شيفرة التطبيق؛ يتم تجاوزها بالضغط على «التثبيت بدون فحص» أو تعطيل فحص Play Protect للتطبيقات الخارجية على الجهاز.
7. **تصحيح توثيق سابق في `README.md`:** كان الملف السابق يشير بالخطأ إلى `.github/workflows/android-apk.yml` وإلى JDK 17؛ المسار الفعلي هو `.github/workflows/blank.yml` والإصدار الفعلي في CI هو **JDK 21** و**Gradle 9.3.1**.
8. **عدم إخفاء `testTag` للتمييز في الاختبارات:** ملف `VipReserveAndFamiliesTest.kt` يحتوي على 7 اختبارات تغطي السجل، العائلات (بما فيها إخفاء `(0)` وزر التبديل بين المقبولة فقط وكل الأرقام)، الإحصاءات (العادية ومربعات السلاسل/الأزواج + شارة العدد `2` بدلاً من `4`)، الخزنة (إخفاء زر الحجز للأرقام غير المتوفرة)، وسكربت `VodafoneReserveScript`.
9. **تذكير خاص بأرقام العائلات في اختبارات الوحدة:** عند اختبار أزواج بفارق `100`، تأكد أن الأرقام لا تكوّن بالصدفة سلسلة بفارق `1000`، لأن محرك العائلات يستبعد أعضاء أي سلسلة من جميع الأزواج.
10. **احتياط خاص بملفات الاختبار والاعتماديات:** في `app/build.gradle.kts` تبقى بعض اعتماديات القالب معلّقة (`// implementation(...)`) لتقليل حجم الـ APK مع إبقاء إمكانية تفعيلها لاحقاً.
11. **إدارة المفاتيح:** يحتوي `metadata.json` على `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` ويجب عدم حذفه لأن منصة AI Studio تعتمد عليه.
12. **استقبال بث أزرار الصوت في الخلفية:** يستخدم `AlarmAlertSoundPlayer` راية `ContextCompat.RECEIVER_EXPORTED` لاستقبال بث النظام `android.media.VOLUME_CHANGED_ACTION` على Android 13–16، مع مهلة حماية `450ms` لئلا يلغي رفع الصوت البرمجي الأولي جلسة الرنين.

---

## 8. سجل التغييرات التفصيلي (Changelog)

### 2026-12-22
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
