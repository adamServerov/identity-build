#!/bin/sh
# Walks through the sale app (free, then Ultra with a test key) on the emulator and prints the text of each screen.
export PYTHONIOENCODING=utf-8
SIZE=$(adb shell wm size | tail -1 | sed 's/.*: //')
W=${SIZE%x*}; H=${SIZE#*x}
echo "screen ${W}x${H}"
dumpui() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > ui.xml; }
show() { dumpui; echo "===== SCREEN: $1 ====="; python3 -c "import re;x=open('ui.xml',encoding='utf-8').read();print(' | '.join(t for t in re.findall(r'(?:text|content-desc)=\"([^\"]+)\"',x))[:1800])"; }
find() { python3 -c "
import re
x=open('ui.xml',encoding='utf-8').read()
m=re.search(r'text=\"$1[^\"]*\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x)
print('%d %d'%((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2) if m else '')"; }
# tap a text; scroll down up to 6 times to find it
tap() {
  for i in 1 2 3 4 5 6 7; do
    dumpui; xy=$(find "$1")
    if [ -n "$xy" ]; then adb shell input tap $xy; sleep 3; return; fi
    adb shell input swipe $((W/2)) $((H*7/10)) $((W/2)) $((H*3/10)) 300; sleep 1
  done
  echo "!! could not find '$1'"
}
top() { for i in 1 2 3 4 5 6; do adb shell input swipe $((W/2)) $((H*3/10)) $((W/2)) $((H*8/10)) 200; done; sleep 1; }
back() { adb shell input keyevent 4; sleep 2; }


PKG=app.sobran
echo "===== SALE APP: free version ====="
adb shell pm clear $PKG >/dev/null
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell am start -W -n $PKG/app.sobran.MainActivity >/dev/null; sleep 8
tap "Пропустить"; sleep 2
tap "Ещё"; show "Ещё в бесплатной версии (ждём 🔒 Собран Ultra у ПК-версии, Собран Ultra · Бесплатная версия)"
tap "ПК-версия"; show "ПК-версия в бесплатной (ждём экран Собран Ultra, 290 ₽ в год или 690 ₽ навсегда, Программа для Windows)"; back
tap "Замок и скрытые"; show "Замок в бесплатной (ждём экран Собран Ultra)"; back
tap "Отдано на время"; show "Ultra-функция в бесплатной версии (ждём экран Собран Ultra, Что даёт Ultra)"; back
tap "Статистика"; show "Статистика в бесплатной (ждём 🔒 Траектория … Доступно в Собран Ultra)"; back
tap "Собран Ultra"; sleep 2
tap "SOBRAN"; sleep 1
adb shell input text "SOBRAN-PRO-eyJlIjoiY2ktdGVzdEBzb2JyYW4ubG9jYWwiLCJwIjoicHJvIiwieCI6IjIwMzAtMTItMzEiLCJpIjoiMjAyNi0xMi0wOCJ9.MEUCIQCclIXxh-k9urRov48-dowRy5cePYhUelzkV8QLjlMZmQIgcyS11DTj3IPM5qxXYH0aoNRdU1ilOtUWu0Une4uSnuI"; sleep 1
adb shell input keyevent 4; sleep 1
tap "Активировать"; sleep 2
show "После ключа (ждём Собран Ultra включён, ci-test@sobran.local, до 31.12.2030)"
back
tap "Отдано на время"; show "Ultra открыт (ждём Отдано на время, Ничего не отдано)"; back
tap "ПК-версия"; show "ПК-версия с ключом (ждём экран ПК-версии: Включить)"; back
tap "Статистика"; show "Статистика с ключом (ждём Траектория)"; back
echo "===== CRASHES (sale) ====="
adb logcat -d | grep -E "FATAL EXCEPTION" -A8 | head -30
