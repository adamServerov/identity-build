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

adb shell pm grant app.sobran android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell am start -W -n app.sobran/app.sobran.MainActivity >/dev/null
sleep 8
show "Сегодня"
tap "Старт";     show "Таймер идёт"
tap "Стоп";      show "Таймер остановлен"
tap "Сделано";   show "Отмечен первый якорь"
tap "Дневник";   show "Дневник"
tap "Миссии";    show "Миссии"
tap "Новая миссия"; show "Новая миссия"
tap "Добавить цель"; show "Цель добавлена"
back
show "Миссии с миссией"
tap "Архив";     show "Архив: документы"
tap "Места";     tap "Создать";  show "Моя комната"
back
tap "Платежи";   show "Платежи"
tap "Ещё";       show "Ещё"
tap "Привычки";  show "Привычки"; back
tap "Статистика"; show "Статистика"; back
tap "Правила";   show "Правила"; back
tap "Сегодня";   show "Сегодня снова"
echo "===== CRASHES ====="
adb logcat -d -b crash
