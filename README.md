<!-- TANA-LAB-BRAND-V2-START -->
<p align="center">
  <img src="https://raw.githubusercontent.com/tareknahas85-star/tareknahas85-star/main/assets/banners/hush.png" alt="Hush — TaNa Lab" width="100%">
</p>

<p align="center">
  <a href="https://github.com/tareknahas85-star"><img src="https://img.shields.io/badge/TaNa_Lab-Open_Source-0B192C?style=for-the-badge&logo=github&logoColor=00B4D8" alt="TaNa Lab"></a>
  <a href="https://www.youtube.com/playlist?list=PLSWzjjKqjh0U"><img src="https://img.shields.io/badge/YouTube-Playlist-F15A24?style=for-the-badge&logo=youtube&logoColor=white" alt="YouTube Playlist"></a>
  <a href="https://github.com/tareknahas85-star/Hush/releases/latest"><img src="https://img.shields.io/badge/Download-Latest_Release-00B4D8?style=for-the-badge&logo=github&logoColor=white" alt="Latest Release"></a>
</p>
<!-- TANA-LAB-BRAND-V2-END -->

<div align="center">

# Hush

**حاجب مكالمات لأندرويد: اللي بتعرفو بيرن، والغريب بيرجع.**

*Call blocker for Android: the people you know ring, strangers bounce.*

[![License: MIT](https://img.shields.io/badge/license-MIT-D84A32.svg)](LICENSE)

[بالعربي](#arabic) &nbsp;·&nbsp; [English](#english) &nbsp;·&nbsp; [للمطورين · Development](#development) &nbsp;·&nbsp; [📋 لستة السبام · Spam list](https://github.com/tareknahas85-star/block-number-data)

| الحماية<br>Protection | سجل المكالمات المحظورة<br>Blocked calls | القائمة السوداء<br>Blacklist | جرّب رقم<br>Test a number |
|:---:|:---:|:---:|:---:|
| ![Hush: Protection](docs/screenshots/home.png) | ![Hush: Blocked calls](docs/screenshots/log.png) | ![Hush: Blacklist](docs/screenshots/lists.png) | ![Hush: Test a number](docs/screenshots/test.png) |

<sub>لقطات حقيقية من التطبيق، والأرقام وهمية.</sub>

<sub>Real screenshots of the app, with made-up numbers.</sub>

</div>

---

## ⚡ التحميل · Download

| Item · الملف | Link · الرابط |
|---|---|
| 📘 Interactive guide, works offline · الدليل التفاعلي، بيشتغل بلا نت | [Hush-Guide.html](https://github.com/tareknahas85-star/Hush/releases/download/v1.0.0/Hush-Guide.html) |
| 📱 APK (debug build) · ملف التطبيق (نسخة تجريبية) | [block-number.apk](https://github.com/tareknahas85-star/Hush/releases/download/latest/block-number.apk) |

> [!IMPORTANT]
> **عندك Hush 3.0.0 أو أقدم؟** النسخة الجديدة ما بتتثبّت فوقها، ولازم تحذف القديمة مرة وحدة بس. قبل الحذف: الإعدادات ← النسخ الاحتياطي ← **تصدير JSON**، وبعد التثبيت **استيراد JSON**. من 3.0.1 وطالع، التحديثات بتتثبّت عادي.
>
> **On Hush 3.0.0 or older?** The new version cannot install over it, so you need to uninstall the old one, once only. Before that: Settings → Backup & Restore → **Export JSON**, then **Import JSON** after installing. From 3.0.1 on, updates install normally.

---

<a id="arabic"></a>

## 🇸🇾 بالعربي

تطبيق أندرويد مفتوح المصدر لحجب المكالمات باستخدام الواجهة الرسمية `CallScreeningService` — بلا روت، بلا تغيير تطبيق الاتصال، بلا إعلانات، وخصوصيتك أوّلاً. معاد تصميمه بالكامل بالإصدار **v3.0** بهوية **TaNa Lab Brand Kit** (وضع داكن وفاتح + خط **Cairo** مدمج) بالعربي (اللهجة الشامية RTL) والإنكليزي.

### شو الجديد بالإصدار v3.0

- **أوضاع حماية بضغطة وحدة**: **هدوء تام** (بس جهات الاتصال والقائمة البيضاء)، **ذكي** (بيحظر السبام والمخفي والسوداء وبيعرض معلومات الغريب)، و**السوداء بس**
- **القائمة البيضاء (السماح دائماً)**: لأرقام مهمة ما بدك تحفظها بجهات اتصالك (مندوب، بنك، طبيب…)
- **استثناء المتصل الملحّ (طوارئ)**: لو نفس الرقم الغريب دقّلك مرتين خلال 3 دقايق، المكالمة التانية بتمرق
- **ساعات الهدوء التلقائية**: جدولة زمنية بتشغّل وضع «هدوء تام» لحالها (بتشتغل حتى لو عبرت نص الليل متل `23:00–07:00`)
- **رفض أو كتم**: اختار رفض فوري للمكالمة أو كتم الرنين بصمت + خيار إخفائها من سجل الهاتف
- **محاكي فحص المكالمات (جرّب رقم)**: اكتب أي رقم وشوف فوراً شو رح يصير معو وليش
- **مطابقة أرقام ذكية**: بتدعم الأرقام العربية، ورموز الاتجاه الخفية، وتحويل `00` ↔ `+`، ومطابقة المحلي (`09...`) مع الدولي (`+9639...`)
- **تحديث تلقائي بالخلفية (`WorkManager`)**: قاعدة السبام بتتحدّث لحالها كل يوم + إمكانية تعديل رابط القاعدة
- **سجل محسّن وإجراءات سريعة**: إحصائيات (اليوم / 7 أيام / الإجمالي)، بحث، فلاتر، وقائمة إجراءات (القائمة البيضاء، السوداء، نسخ، Truecaller، واتساب، اتصال، حذف)
- **نسخ احتياطي واستعادة (JSON)**: صدّر واستورد القوائم والإعدادات بسهولة
- **تحديث مباشر من GitHub**: افحص ونزّل وثبّت آخر إصدار APK مباشرةً من داخل الإعدادات
- **اختيار اللغة أول فتح**: اختار العربية (اللهجة الشامية RTL) أو الإنكليزية أول ما تفتح التطبيق
- **دعم شريحتين (SIM) وإعداد أوّلي**: تحكم لكل شريحة وقائمة إعداد سريعة من 3 خطوات أول ما يفتح التطبيق

### شو بتحتاج

- أندرويد 10 (API 29) أو أحدث
- الأذونات: جهات الاتصال، حالة الهاتف، الإشعارات (أندرويد 13+)، الإنترنت، وصلاحية **فحص المكالمات**

### كيف بيقرّر

لما تجي مكالمة، وقبل ما التلفون يرن، `ScreeningEngine` بيفحصها خطوة خطوة:

1. مكالمة صادرة، الحماية موقّفة، أو الشريحة مستثناة ← **سماح**
2. ساعات الهدوء شغّالة ← بيفعّل وضع هدوء تام تلقائياً
3. رقم مخفي / خاص ← **حظر** إذا مفعّل
4. مطابق **للقائمة البيضاء** ← **سماح** دايماً
5. موجود **بجهات الاتصال** (مع الإذن) ← **سماح**
6. مطابق **للقائمة السوداء** ← **حظر** (حتى لو ما في إذن جهات اتصال)
7. تقييمو سلبي بـ **قاعدة السبام** ← **حظر** إذا مفعّل
8. مو بجهات الاتصال (إذا مفعّل) ← **سماح** لو متصل ملحّ أو ناقص إذن جهات الاتصال، وإلا **حظر**
9. غير هيك ← **سماح** + إشعار معلومات المتصل إذا مفعّل

---

<a id="english"></a>

## 🇬🇧 In English

An open-source Android call blocker using the official `CallScreeningService` API — no root, no dialer replacement, no ads, privacy-first. Redesigned in **v3.0** with the **TaNa Lab Brand Kit** (Dark & Light themes + bundled **Cairo** font) in English and Levantine Arabic (RTL).

### What's new in v3.0

- **Protection Modes**: switch in one tap between **Hush** (contacts & whitelist only), **Smart** (blocks spam, hidden & blacklist; shows caller info for others), and **Blacklist Only**
- **Whitelist ("Always Allow")**: keep important unsaved numbers or wildcard prefixes ringing through
- **Repeat Caller Bypass**: if the same unknown caller rings twice within 3 minutes, the second call goes through
- **Quiet Hours Schedule**: automatically enforce Hush Mode during chosen hours (supports midnight-crossing ranges like `23:00–07:00`)
- **Reject or Silence**: reject blocked calls immediately or silently mute ringing, plus optional hide-from-call-log
- **Call Simulator ("Test Call")**: test any number before it calls and see the exact decision & matched rule
- **Smart Number Matching**: handles Arabic-Indic digits, invisible BiDi marks, `00` ↔ `+`, and indexed 9-digit suffix fallback so local (`09...`) matches international (`+9639...`)
- **Background Sync (`WorkManager`)**: keeps the offline spam database updated daily automatically, with custom database URL support
- **Activity Log & Quick Actions**: stats (Today / 7 Days / Total), search, reason filters, and action sheet (Whitelist, Blacklist, Copy, Truecaller, WhatsApp, Call Back, Delete)
- **JSON Backup & Restore**: export and import your blacklist, whitelist, and settings
- **Direct GitHub Updates**: check, download, and install newer APK releases directly from inside Settings
- **First-Launch Language Picker**: choose Arabic (Levantine RTL) or English on first open, changeable anytime in Settings
- **Dual-SIM Control & Onboarding**: per-SIM switches and a quick 3-step first-run setup checklist

### What you need

- Android 10 (API 29) or newer
- Permissions: Contacts, Phone state, Notifications (Android 13+), Internet + the **Call Screening role**

### How it decides

When an incoming call arrives, `ScreeningEngine` checks it step by step before the phone rings:

1. Outgoing call, blocking paused, or SIM excluded → **Allow**
2. Quiet Hours active → enforces strict Hush Mode rules
3. Hidden / private number → **Block** if enabled
4. Matches **Whitelist** → **Allow** (always wins)
5. Saved in **Contacts** (with permission) → **Allow**
6. Matches **Blacklist** → **Block** (works even without contacts permission)
7. Negative rating in **Offline Spam DB** → **Block** if enabled
8. Not in contacts (if enabled) → **Allow** on repeat caller or missing contacts permission; otherwise **Block**
9. Otherwise → **Allow** + optional caller-info notification

---

## 🎬 الفيديوهات · Videos

- 🎬 Full walkthrough · الشرح الكامل: [youtube.com/playlist?list=PLSWzjjKqjh0U](https://www.youtube.com/playlist?list=PLSWzjjKqjh0U)
- 🪜 Step by step · خطوة بخطوة (4 episodes · 4 حلقات): [youtube.com/playlist?list=PLdR28SFPkvhk](https://www.youtube.com/playlist?list=PLdR28SFPkvhk)

---

<a id="development"></a>

## Development · للمطورين

**عبر GitHub Actions (الأسهل):** ارفع تعديلاتك على `main` — الاختبارات والبناء بيشتغلوا لحالهم والملف بيننشر بـ[صفحة الإصدارات](https://github.com/tareknahas85-star/Hush/releases/tag/latest).

**عجهازك:**

```bash
gradle testDebugUnitTest assembleDebug
```

ملف التطبيق بيطلع بـ `app/build/outputs/apk/debug/app-debug.apk`. بتحتاج JDK 17 و Android SDK (`compileSdk 35`).

*In English:*

**With GitHub Actions (easier):** push your changes to `main` — CI runs unit tests and publishes the APK on the [releases page](https://github.com/tareknahas85-star/Hush/releases/tag/latest).

**On your computer:**

```bash
gradle testDebugUnitTest assembleDebug
```

The APK is output at `app/build/outputs/apk/debug/app-debug.apk`. Requires JDK 17 and Android SDK (`compileSdk 35`).

## Contribute · ساهم معنا

Want to help? Read [CONTRIBUTING.md](CONTRIBUTING.md). Issues labelled [`good first issue`](../../labels/good%20first%20issue) are an easy start, and questions or ideas are welcome in [Discussions](../../discussions).

بدك تساعد؟ اقرا [CONTRIBUTING.md](CONTRIBUTING.md). المهام اللي عليها [`good first issue`](../../labels/good%20first%20issue) بداية سهلة، وأي سؤال أو فكرة احكيها بـ [Discussions](../../discussions).

## ليش اسمو Hush؟ · Why "Hush"?

من العشرينات لحد الخمسينات، كان في قطعة اسمها **Hush-A-Phone**: كاسة صغيرة بتركّبها عسمّاعة التلفون مشان اللي حواليك ما يسمعو حكيك. شركة التلفونات قالت ممنوع حدا يركّب شي على تلفوناتها. بـ**1956** محكمة استئناف أمريكية حكمت لصالح Hush-A-Phone: من حقك تضيف شي لتلفونك طالما بيفيدك وما بيضرّ حدا. وهاد كان من أول الخطوات اللي خلّت الناس توصّل أجهزتها عشبكة التلفون.

وHush ماشي عنفس الفكرة: تلفونك، وقواعدك.

From the 1920s to the 1950s, the **Hush-A-Phone** was a small cup you clipped onto your phone's mouthpiece so people around you couldn't hear your call. The phone company said nobody could attach anything to *its* phones. In **1956** a US appeals court sided with Hush-A-Phone: you may add something to your own phone as long as it helps you and harms no one else. It was an early step toward letting people connect their own devices to the phone network.

Hush keeps the same idea: your phone, your rules.

## License · الرخصة

MIT © 2026 Tarek Nahas — see [LICENSE](LICENSE).
