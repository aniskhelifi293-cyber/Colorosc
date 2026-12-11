# TecnoCC (مركز تحكم بنمط ColorOS لـ HiOS)

## 1) الرفع إلى GitHub
1. أنشئ مستودعا جديدا على github.com (Private يكفي).
2. ارفع محتوى هذا المجلد كما هو (مع المجلدات المخفية .github).
   - من الموبايل: الطريقة الأسهل Termux (انظر الأسفل)، أو Add file ← Create new file وكتابة المسار كاملا لكل ملف.

### عبر Termux
    pkg install git unzip
    unzip TecnoCC.zip && cd TecnoCC
    git init && git add -A && git commit -m init
    git branch -M main
    git remote add origin https://github.com/USER/REPO.git
    git push -u origin main
(كلمة السر = Personal Access Token من GitHub ← Settings ← Developer settings)

## 2) تنزيل الـ APK
تبويب Actions ← آخر build (خضراء) ← Artifacts ← TecnoCC-debug-apk ← فك الضغط وثبّت.

## 3) التفعيل في Vector
1. Vector ← Modules ← فعّل TecnoCC.
2. Scope: System UI فقط.
3. افتح تطبيق TecnoCC مرة واحدة (ينشئ ملف الإعدادات).
4. su -c pkill -f com.android.systemui
5. اسحب الإشعارات حتى تفتح لوحة الإعدادات السريعة كاملة.

## 4) إذا انهارت واجهة النظام
- عطّل الموديول من Vector، أو: su -c pm uninstall com.anis.tecnocc
- أو Safe Mode.
- الموديول يوقف نفسه بعد 3 انهيارات. لإعادة تفعيله:
  su -c rm /data/user/0/com.android.systemui/files/tecnocc_crash.txt

## 5) التصحيح
    su -c "logcat -d | grep -E 'TecnoCC|LSPosed|Vector|AndroidRuntime|FATAL' > /sdcard/tecnocc.log"
    su -c "sleep 6; uiautomator dump /sdcard/qs.xml"   (افتح اللوحة خلال 6 ثوانٍ)
أرسل الملفين.
