# Persian Poem

**Android 8.0+ · Kotlin · Jetpack Compose · Material 3 · 0.1.0**

<p align="center">
  <img src="docs/home.png" alt="Home" width="23%">
  <img src="docs/library.png" alt="Library" width="23%">
  <img src="docs/fortune.png" alt="Hafez fortune" width="23%">
  <img src="docs/dark.png" alt="Night reading" width="23%">
</p>

<div dir="rtl">

## شعر فارسی، برای خواندن آفلاین

Persian Poem رایگان و بدون تبلیغات است. حساب کاربری، همگام‌سازی، پرداخت و انتشار شعر ندارد. اتصال اینترنت فقط هنگام درخواست دانلود مجموعه‌های بیشتر به کار می‌رود. در اولین اجرا، برنامه پنج مجموعه را روی گوشی آماده می‌کند و به اینترنت نیاز ندارد.

### راهنمای استفاده

- **خانه** — بیت روز، شعر تصادفی، شاعران محبوب و ادامهٔ مطالعه.
- **کتابخانه** — روی نام شاعر بزنید تا زندگی‌نامه، کتاب‌ها و بخش‌های آن را ببینید. قلب کنار نام شاعر، او را به ابتدای فهرست می‌آورد. با نماد دریافت در بالای صفحه، بسته‌های اختیاری را مدیریت کنید.
- **مطالعه** — برای انتخاب بیت، آن را لمس کنید. سپس می‌توانید آن را نشان کنید، به علاقه‌مندی‌ها اضافه کنید یا برایش یادداشت بنویسید. با کشیدن انگشت به چپ یا راست بین آثار حرکت کنید. از بالای صفحه، قلم، فاصله، شمارهٔ ابیات و نمایش دو مصرع کنار هم را تنظیم کنید.
- **فال حافظ** — دیوان را لمس کنید یا روی آن دست بکشید. غزل‌های فال از میان ۴۹۵ غزل انتخاب می‌شوند. در پایان غزل خلاصهٔ ادبی گنجور آمده است. این متن تعبیر اختصاصی فال نیست.
- **جست‌وجو** — نام شاعر را از نوار فیلتر انتخاب کنید یا در تمام آثار نصب‌شده جست‌وجو کنید. با لمس نتیجه، بیت پیدا‌شده برجسته می‌شود.
- **نشان‌ها** — علاقه‌مندی‌ها، نشانک‌ها، یادداشت‌ها، آخرین مطالعات و فال‌ها در این بخش نگهداری می‌شوند. حذف بسته، یادداشت‌ها و نشان‌های آن را حذف نمی‌کند. حذف برنامه یا پاک‌کردن دادهٔ آن، اطلاعات محلی را پاک می‌کند.

### مجموعه‌های همراه برنامه

| شاعر | آثار | تعداد مدخل |
|---|---|---:|
| حافظ | غزلیات، قطعات، رباعیات، قصاید و منسوبات | ۶۹۵ |
| سعدی | دیوان، بوستان و گلستان | ۱٬۳۵۶ |
| مولانا | دیوان شمس و مثنوی | ۶٬۲۴۲ |
| خیام | رباعیات | ۱۷۸ |
| فردوسی | شاهنامه | ۸۵۷ |

مجموعه‌های باباطاهر، پروین اعتصامی، رودکی، عطار، نظامی، صائب، وحشی بافقی، شبستری، فایز، هاتف اصفهانی، سنایی، عراقی، مهستی گنجوی و ناصرخسرو جداگانه قابل دریافت هستند. تعداد مدخل‌ها شامل بخش‌های کتاب‌ها و متن‌های منثور نیز می‌شود.

</div>

## Android developer guide

The app ships with **9,328 entries**. Fourteen optional downloads bring the total to **27,147 entries**. The first launch needs about 35 MiB of internal storage for extracted SQLite databases, plus temporary space. No server, credentials or account are required.

### Build and verify

Use JDK 17, Android SDK platform 35 and build tools 35.0.0. Set ANDROID_HOME or configure the SDK in Android Studio. The first Gradle build downloads build and test dependencies.

```sh
./gradlew assembleDebug testDebugUnitTest
python3 tools/check.py app/build/outputs/apk/debug/app-debug.apk
```

On Windows use `gradlew.bat` and `py`. The development APK is generated in `app/build/outputs/apk/debug/`. A local debug keystore is created by Android tooling. Signing keys must stay out of Git. Install updates using the same signing key to keep local data.

### Architecture and privacy

- Native Compose UI in Persian and English with light, dark, black, sepia and system themes. Literary texts are in Persian.
- Read-only SQLite by poet. Queries run off the main thread. The normalized Persian search field ignores spacing, punctuation, common letter variants and vowel marks. The reader keeps the source text.
- Android private preferences hold local settings, history, verse notes and bookmarks. Cloud backup is disabled. No analytics, ads, accounts or user-generated publishing.
- Only an explicit download fetches an HTTPS file from this repository's public `packs/` directory on raw.githubusercontent.com. GitHub receives the normal request metadata, including the requested filename. Search queries, history and notes never leave the app. Downloading requires access to that host. Interrupted downloads can be retried from the beginning. Every file is checked against the bundled size and SHA-256 before installation.
- The catalog is fixed per app version. When revising books, retain the published files for existing versions or introduce a new versioned path. A fork must update the download URL in Library.kt to serve its own catalog.

### Data and licensing

Application code and tools © 2026 Mehrshad Matinfar, [GPL-3.0-only](LICENSE). Adapted Ganjoor data uses **CC BY-NC-SA 4.0**. Fonts use the SIL Open Font License. See [NOTICE.md](NOTICE.md) for attribution, source snapshot and separate licenses.

Prebuilt volumes are committed. To regenerate them with Python 3.11, use a clean checkout of the snapshot in NOTICE.md. The order of the first five keys in tools/volumes.json determines the bundled volumes.

```sh
python3 tools/pack.py /path/to/ganjoor-data
python3 tools/check.py
```

Rebuild the APK with the matching catalog after regenerating data. SQLite and compression versions may change file hashes. The files under assets with suffix .db.pp are gzip streams named to prevent Android packaging tools from transparently unpacking them. Optional packs retain the .db.gz suffix.
