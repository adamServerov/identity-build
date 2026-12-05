#!/bin/sh
# Walks through «Папка» on the emulator and prints the text of each screen.
export PYTHONIOENCODING=utf-8
dumpui() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > ui.xml; }
show() { dumpui; echo "===== SCREEN: $1 ====="; python3 -c "import re;x=open('ui.xml',encoding='utf-8').read();print(' | '.join(t for t in re.findall(r'text=\"([^\"]+)\"',x))[:1500])"; }
tap() {
  dumpui
  xy=$(python3 -c "
import re,sys
x=open('ui.xml',encoding='utf-8').read()
m=re.search(r'text=\"$1[^\"]*\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x)
print('%d %d'%((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2) if m else '')")
  if [ -n "$xy" ]; then adb shell input tap $xy; else echo "!! could not find '$1'"; fi
  sleep 3
}
back() { adb shell input keyevent 4; sleep 2; }
scroll() { for i in 1 2 3 4; do adb shell input swipe 540 1700 540 500 250; sleep 1; done; sleep 1; }

adb shell pm grant app.papka.docs android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell am start -W -n app.papka.docs/app.papka.MainActivity >/dev/null
sleep 8
show "Главная"
tap "Вручную";   show "Новая запись"
tap "Договор";   show "Договор"
tap "Название"; adb shell input text "Vodokanal"; sleep 1
adb shell input keyevent 4; sleep 1
tap "Сумма платежа"; adb shell input text "1250"; sleep 1
adb shell input keyevent 4; sleep 1
tap "Каждый месяц"
scroll; show "Договор, низ экрана"
tap "Записать оплату"; show "Платёж из договора"
back
show "Договор после оплаты"
back
show "Главная с записями"
tap "Папки";     show "Папки"
tap "ЖКХ"; show "Папка ЖКХ"; back
tap "Платежи";   show "Платежи"
tap "Ещё";       show "Ещё"
tap "Главная";   show "Главная снова"
echo "===== CRASHES ====="
adb logcat -d -b crash
