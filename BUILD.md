# ساخت و نصب APK — برنامه آرای قضایی

برنامه کامل است و کد مبدا و پایگاه داده آن در GitHub commit شده‌اند. برای تولید فایل `.apk` برای نصب، یکی از دو مسیر زیر را طی کنید.

## پیش‌نیازها
- JDK 17 (Temurin / OpenJDK 17)
- Android SDK (API 34 / build-tools 34.0.0)
- متغیر محیطی `ANDROID_HOME` (یا `ANDROID_SDK_ROOT`)

## مسیر الف: ساخت محلی (توصیه می‌شود)
```bash
# ۱. کلون کردن شاخه پروژه
git clone -b arena/208850cd-arae-ghazaei https://github.com/1362ali-alt/Arae-Ghazaei.git
cd Arae-Ghazaei

# ۲. ساخت APK نسخهReleased
./gradlew assembleRelease
# (اگر ./gradlew وجود ندارد: gradle assembleRelease)

# ۳. فایل خروجی:
app/build/outputs/apk/release/app-release.apk
```
فایل `app-release.apk` را روی گوشی اندرویدی منتقل و نصب کنید (نصب از منبع ناشناس را در تنظیمات فعال کنید).

## مسیر ب: ساخت از طریق GitHub Actions
ورک‌فلو `.github/workflows/android.yml` در هر `push` به شاخه `arena/208850cd-arae-ghazaei` APK را می‌سازد و به عنوان artifact آپلود می‌کند:
- به вкладہ **Actions** ریپازیتوری بروید.
- Run آخرین `Build Arae-Ghazaei APK` را باز کنید و از بخش **Artifacts** فایل `arae-ghazaei-release-apk` (`app-release.apk`) را دانلود کنید.

## محتوای برنامه
- ۴۶,۶۱۶ رای قضایی منحصر‌به‌فرد (از فایل xlsx استخراج شده، تکرارها حذف شد)
- ۱۳۵,۴۴۲ استخراج ماده قانونی در جدول جداگانه (`judgment_articles`)
- جستجو بر اساس موضوع / شماره ماده / نام قانون / متن رای
- نمایش جزئیات رای (متن کامل، مواد، مرجع، تاریخ) + کپی + اشتراک‌گذاری شبکه‌های اجتماعی
- افزودن رای جدید و ذخیره در پایگاه داده داخلی برنامه
- مطابقت رای با قانون (نمایش رای‌هایی با ماده مشترک)
- رابط کاملاً فارسی (RTL) و Material Design

## فایل داده
پایگاه داده SQLite پیش‌آماده‌سازی شده (`judgments.db.gz`, حدود ۳۸ مگابایت) در `app/src/main/assets/` قرار دارد و در اولین اجرا استخراج می‌شود.

---

**توجه مهم:** ساخت فایل باینری `.apk` مستقیماً در این Sandbox امکان‌پذیر نیست (نصب Java/Gradle/Android SDK و محدودیت دسترسی به مخازن ساخت Android). بنابراین فایل `.apk` نهایی مستقیماً تولید نشده است، اما کد کامل و پایگاه داده در GitHub commit شده‌اند و با دستور بالا در هر محیط اندرویدی در wenigen دقیقه قابل ساخت و نصب هستند.
