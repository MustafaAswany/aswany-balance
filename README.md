# ميزان الاسواني · Aswany Balance

ميزان مياه للأندرويد: بيرن ويهتز أول ما السطح يبقى مستوي، ويقولك ترفع أنهي ناحية.

**التحميل:** من صفحة [Releases](https://github.com/MustafaAswany/aswany-balance/releases/latest). من غير إعلانات، والنت بيتستخدم للتحديث بس.

## بيعمل إيه

- **ميزان تلقائي:** سطح، حافة، أو سقف حسب مسكة الموبايل، والكتابة بتلف معاك.
- **صوت واهتزاز:** رنّة، حساس ركن بيسرّع كل ما تقرّب، أو صفارة. الاهتزاز بـ 3 درجات قوة.
- **توجيه بالكلام:** «ارفع الشمال شوية» من غير ما تبص للشاشة.
- **ظبّطلي الجهاز:** حط الموبايل فوق الغسالة، يقولك تعلّي أنهي رجل وتلفّها كام لفة.
- **خريطة السطح:** 9 نقط ويرسملك العالي والواطي والمية هتمشي فين.
- **ليزر على الكاميرا:** خط أفقي حقيقي، والصورة بتتعدل لوحدها والزاوية مكتوبة عليها.
- **مقياس الاهتزاز:** رجّة الغسالة وسرعة لفّها، ومقارنة قبل وبعد.
- **زاوية هدف وصفر نسبي:** ميول الصرف والرامبات، أو أي سطح تختاره يبقى هو الصفر.
- **تثبيت تلقائي، مسطرة، سجل قراءات، ومعايرة** بلفّة نص دورة.

## Build

Push to `main`: GitHub Actions runs the unit tests, builds and signs the APK, then drives it on a virtual phone.
A release is published when `appVersionName` in `app/build.gradle.kts` changes.

Signing needs two repository secrets: `KEYSTORE_B64` and `KEYSTORE_PASSWORD` (key alias `balance`).

Font: Alexandria, SIL Open Font License (`app/FONT_LICENSE.txt`).

صنع [Mustafa Alaswany](https://mustafaalaswany.com)
