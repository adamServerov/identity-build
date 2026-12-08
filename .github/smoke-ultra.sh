#!/bin/sh
# Walks through Sobran Ultra on the emulator and prints the text of each screen.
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


PKG=app.sobran.ultra
echo "===== SOBRAN ULTRA ====="
adb shell am force-stop app.sobran
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell am start -W -n $PKG/app.sobran.MainActivity >/dev/null
sleep 8
show "Ультра: первый запуск (ждём Все бумаги в одном месте)"
tap "Дальше"; tap "Дальше"
show "Третий экран (ждём Начать с примером)"
tap "Начать с примером"; sleep 2
show "После примера: Сегодня"
tap "Ещё"; show "Ещё (ждём Обзор недели, Графики платежей, Отдано на время, QR-наклейки, Замок)"
tap "Отдано на время"; show "Отдано на время (ждём Дрель, у Сергей)"; back
tap "Графики платежей"; show "Графики платежей (ждём Оплачено по месяцам)"; back
tap "Обзор недели"; show "Обзор недели (ждём Что получилось)"; back
tap "QR-наклейки мест"; show "QR-наклейки (ждём Найти место по наклейке)"; back
tap "Замок и скрытые записи"; show "Замок (ждём Замок при входе)"; back
echo "===== OCR: a picture of Russian text, read inside the app ====="
tap "ПК-версия"; tap "Включить"; sleep 3
adb shell input swipe $((W/2)) $((H*7/10)) $((W/2)) $((H*3/10)) 300; sleep 1
dumpui
PIN=$(python3 -c "import re;x=open('ui.xml',encoding='utf-8').read();m=re.search(r'text=\"(\d{6})\"',x);print(m.group(1) if m else '')")
echo "PIN=$PIN"
adb forward tcp:8765 tcp:8765
TOKEN=$(curl -s -m 10 -X POST -H 'Content-Type: application/json' -d "{\"pin\":\"$PIN\"}" http://localhost:8765/api/login | python3 -c "import sys,json;print(json.load(sys.stdin).get('token',''))")
RID=$(curl -s -m 10 -X POST -H "X-Token: $TOKEN" -H 'Content-Type: application/json' -d '{"op":"newRec","kind":"CONTRACT","title":"OCR тест"}' http://localhost:8765/api/op | python3 -c "import sys,json;print(json.load(sys.stdin).get('id',''))")
echo "record $RID"
convert -size 1400x500 xc:white -font DejaVu-Sans -pointsize 46 -fill black \
  -annotate +40+110 'ДОГОВОР № AB-12345' -annotate +40+200 'от 01.03.2026 г. Москва' \
  -annotate +40+290 'Сумма: 1500,00 руб.' -annotate +40+380 'Действует до 01.03.2027' ocr.png 2>/dev/null || echo "no imagemagick"
ls -la ocr.png
curl -s -m 30 -X POST -H "X-Token: $TOKEN" -H 'Content-Type: image/png' --data-binary @ocr.png "http://localhost:8765/api/upload?rec=$RID&name=scan.png"; echo
sleep 2
adb shell am force-stop $PKG; sleep 1
adb shell am start -W -n $PKG/app.sobran.MainActivity >/dev/null; sleep 5
tap "Архив"; sleep 1
tap "OCR тест"; sleep 2
tap "Распознать текст со сканов"
sleep 25
show "После распознавания (ждём ДОГОВОР, Номер: AB-12345, Сумма: 1 500, Дата: 01.03.2026, Срок: 01.03.2027)"
curl -s -m 10 -H "X-Token: $TOKEN" http://localhost:8765/api/state | python3 -c "
import sys,json
s=json.load(sys.stdin)['store']
r=[x for x in s['records'] if x['title']=='OCR тест'][0]
print('OCR TEXT:', r.get('ocr','')[:300].replace('\n',' / '))
ok=('12345' in r.get('ocr','')) and ('2026' in r.get('ocr',''))
print('OCR-CHECK', 'OK' if ok else 'FAIL')"
echo "===== CRASHES (ultra) ====="
adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -20
