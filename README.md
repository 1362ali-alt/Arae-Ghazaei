# آرای قضایی — Arae-Ghazaei

سامانه آفلاین جستجو و مطالعه **۴۶٬۸۳۹ رای قضایی** (دیوان عالی کشور) برای اندروید.

نسخه ۲.۰ — بازنویسی کامل برنامه قبلی.

---

## دریافت نسخه نصبی (APK)

فایل نصبی به‌صورت خودکار با GitHub Actions ساخته و در بخش **Releases** منتشر می‌شود:

**https://github.com/1362ali-alt/Arae-Ghazaei/releases/latest/download/Arae-Ghazaei.apk**

نصب: فایل را روی گوشی اندروید (نسخه ۷ یا بالاتر) کپی کنید، روی آن بزنید و اگر پیام آمد
«نصب برنامه‌های ناشناس» را برای مرورگر/فایل‌منیجر فعال کنید.

## امکانات

- **جستجوی آنی در کل متن** همه آرا (نه فقط عنوان) + شماره پرونده، طرفین، مرجع رسیدگی، قاضی
- **جستجو بر اساس ماده قانونی**: انتخاب یک یا چند ماده و دیدن آرای مرتبط
- **دسته‌بندی خودکار** به هفت گروه: کیفری، مدنی، خانواده، ثبتی، اداری، کار، متفرقه
- **آرای مرتبط**: پیشنهاد آرا با مواد قانونی مشترک
- علاقه‌مندی‌ها (ستاره)، کپی و اشتراک‌گذاری متن رای
- نمایش خلاصه/متن کامل، رابط کامل فارسی و راست‌به‌چپ، کاملاً آفلاین

## ساختار پروژه

```
app/src/main/java/com/araeghazaei/app/
  SplashActivity.kt        آماده‌سازی یک‌بارهٔ پایگاه داده
  MainActivity.kt          جستجو + فیلتر دسته + فهرست بی‌نهایت
  JudgmentDetailActivity.kt جزئیات رای، ستاره، کپی، اشتراک، آرای مرتبط
  ResultsActivity.kt       نتایج جستجو (متن / دسته / مواد)
  CategoriesActivity.kt    دسته‌بندی‌ها با شمارش
  ArticlesActivity.kt      جستجو بر اساس ماده قانونی
  FavoritesActivity.kt     علاقه‌مندی‌ها
  Db.kt / Repo.kt          دسترسی به پایگاه داده (فقط‌خواندنی) و علاقه‌مندی‌ها
  JudgmentAdapter.kt / Ui.kt / Judgment.kt
app/src/main/assets/judgments.db.gz   پایگاه داده آماده (۴۱ مگابایت)
data/judgments_data.json.gz           داده خام ورودی (۲۹ مگابایت)
tools/build_database.py               سازندهٔ پایگاه داده از داده خام
```

## بازسازی پایگاه داده

```bash
python3 tools/build_database.py
# خروجی: app/src/main/assets/judgments.db.gz
```

استخراج خودکار از هر رای: شماره پرونده/دادنامه، طرفین، موضوع، مرجع رسیدگی، قاضی/هیئت،
مواد قانونی، قوانین استنادی، دسته‌بندی و خلاصه.

## ساخت APK

```bash
# نیازمندی: JDK 17 + Android SDK 34
gradle assembleRelease     # یا ./gradlew
# خروجی: app/build/outputs/apk/release/app-release.apk
```

یا به‌صورت خودکار: هر push به این شاخه، ورک‌فلوی
`.github/workflows/android.yml` را اجرا می‌کند؛ APK در بخش Actions (artifact) و در
Releases (فایل `Arae-Ghazaei.apk`) قرار می‌گیرد.

## فنی

- Kotlin، minSdk 24، targetSdk 34، Material 3
- پایگاه داده SQLite از پیش ساخته‌شده؛ در اولین اجرا فقط از حالت فشرده خارج می‌شود
  (بدون پردازش سنگین در گوشی) و سپس جستجو با ایندکس روی کل متن انجام می‌شود.
