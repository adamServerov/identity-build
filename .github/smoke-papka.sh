#!/bin/sh
# Walks through «Папка» on the emulator and prints the text of each screen.
export PYTHONIOENCODING=utf-8
SIZE=$(adb shell wm size | tail -1 | sed 's/.*: //')
W=${SIZE%x*}; H=${SIZE#*x}
echo "screen ${W}x${H}"
dumpui() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > ui.xml; }
show() { dumpui; echo "===== SCREEN: $1 ====="; python3 -c "import re;x=open('ui.xml',encoding='utf-8').read();print(' | '.join(t for t in re.findall(r'text=\"([^\"]+)\"',x))[:1500])"; }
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

adb shell pm grant app.papka.docs android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell am start -W -n app.papka.docs/app.papka.MainActivity >/dev/null
sleep 8
show "Главная"
tap "Вручную";        show "Новая запись"
tap "Договор";        show "Договор"
tap "Каждый месяц";   show "Договор: каждый месяц"
tap "Записать оплату"; show "Платёж, созданный из договора"
top; show "Платёж, верх"
back;  top; show "Договор после оплаты"
back;  show "Главная с записями"
tap "Места";     show "Места (пусто)"
tap "Создать";   show "Моя комната"
tap "Добавить внутрь"; tap "Ящик"; show "Ящик №1"
tap "Вещь сюда"; show "Новая вещь в ящике"
back; show "Ящик №1 с вещью"
back; top; show "Моя комната с ящиком"
back
tap "Места";     show "Места"
tap "Разделы";   show "Разделы"
tap "Платежи";   show "Платежи"
tap "Ещё";       show "Ещё"
tap "Главная";   show "Главная снова"
echo "===== CRASHES ====="
adb logcat -d -b crash
