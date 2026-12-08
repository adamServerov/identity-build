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


PKG=$(adb shell pm list packages | tr -d '\r' | sed 's/package://' | grep -E '^app\.sobran\.me\.ultra$|^app\.sobran\.ultra\.me$' | head -1)
echo "===== SOBRAN ULTRA · МОЙ ($PKG): scan-and-fill, full text, timer ====="
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell am start -W -n $PKG/app.sobran.MainActivity >/dev/null; sleep 8
skipob() {
  dumpui
  for w in "Пропустить" "Skip"; do xy=$(find "$w"); [ -n "$xy" ] && { adb shell input tap $xy; sleep 3; }; done
  dumpui
  for w in "Начать с примером" "Start with an example" "Начать" "Start"; do xy=$(find "$w"); [ -n "$xy" ] && { adb shell input tap $xy; sleep 3; break; }; done
}
skipob
tap "(?:Сегодня|Today)"; sleep 1
show "Сегодня (ждём: … сегодня, цель …, кнопка ▶)"

echo "===== TIMER ====="
tap "▶"; sleep 2
tap "(?:Старт|Start)"; sleep 2
show "Таймер идёт (ждём −15 −5 −1 +1 +5 +15, Своё время…)"
adb exec-out screencap -p > lab-timer.png
tap "\+5"; sleep 1
tap "(?:Своё время|Custom)"; sleep 1
tap "(?:Минуты|Minutes)"; adb shell input text 7; sleep 1
tap "(?:Уже сделано ровно 7|Exactly 7 min done)"; sleep 2
show "После «сделано ровно 7 мин» (ждём 0:07:xx или оставшееся время)"
tap "(?:Готово|Done)"; sleep 2
show "Таймер остановлен (ждём в круге сегодняшнее время, «сегодня · цель»)"
back; sleep 1
show "Главная после таймера (ждём «7 мин сегодня» или больше, кнопка ▶ с остатком)"
adb exec-out screencap -p > lab-home.png

echo "===== SCAN-AND-FILL ====="
top
tap "(?:Ещё|More)"; show "Ещё / More"
tap "(?:ПК-версия|PC version)"; show "ПК-версия (до включения)"
tap "(?:Включить ПК|Turn on the PC)"; sleep 4
show "ПК-версия после включения (ждём код из 6 цифр)"
adb logcat -d | grep -iE "PcServer|SyncService|BindException|SecurityException|ForegroundService" | tail -15
adb shell input swipe $((W/2)) $((H*7/10)) $((W/2)) $((H*3/10)) 300; sleep 1
dumpui
PIN=$(python3 -c "import re;x=open('ui.xml',encoding='utf-8').read();m=re.search(r'text=\"(\d{6})\"',x);print(m.group(1) if m else '')")
[ -z "$PIN" ] && { top; dumpui; PIN=$(python3 -c "import re;x=open('ui.xml',encoding='utf-8').read();m=re.search(r'text=\"(\d{6})\"',x);print(m.group(1) if m else '')"); }
[ -z "$PIN" ] && PIN=$(adb shell dumpsys notification --noredact | python3 -c "import sys,re;m=re.search(r'(?:код|code)\s+(\d{6})',sys.stdin.read());print(m.group(1) if m else '')")
echo "PIN=$PIN"
adb forward tcp:8765 tcp:8765
TOKEN=$(curl -s -m 10 -X POST -H 'Content-Type: application/json' -d "{\"pin\":\"$PIN\"}" http://localhost:8765/api/login | python3 -c "import sys,json;print(json.load(sys.stdin).get('token',''))")
echo "token: ${TOKEN:+yes}"
mk() {  # kind title file
  RID=$(curl -s -m 10 -X POST -H "X-Token: $TOKEN" -H 'Content-Type: application/json' -d "{\"op\":\"newRec\",\"kind\":\"$1\",\"title\":\"$2\"}" http://localhost:8765/api/op | python3 -c "import sys,json;print(json.load(sys.stdin).get('id',''))")
  curl -s -m 30 -X POST -H "X-Token: $TOKEN" -H 'Content-Type: image/jpeg' --data-binary @.github/testdata/$3 "http://localhost:8765/api/upload?rec=$RID&name=$3" >/dev/null
  echo "$2 → $RID"
  echo "$2|$RID" >> /tmp/rids
}
waitocr() {  # rid: wait until the record has recognised text (max 90 s)
  for i in $(seq 1 45); do
    n=$(curl -s -m 10 -H "X-Token: $TOKEN" http://localhost:8765/api/state | python3 -c "
import sys,json
s=json.load(sys.stdin)['store']
print(sum(len(r.get('ocr') or '') for r in s['records'] if r['id']=='$1'))")
    [ "${n:-0}" -gt 0 ] && return
    sleep 2
  done
  echo "!! no text after 90 s"
}
rm -f /tmp/rids
mk DOCUMENT "Тест паспорт" passport_exif.jpg
mk DOCUMENT "Тест права" licence_side.jpg
mk CONTRACT "Тест договор" contract.jpg
mk WARRANTY "Тест чек" receipt.jpg
sleep 2
adb shell am force-stop $PKG; sleep 1
adb shell am start -W -n $PKG/app.sobran.MainActivity >/dev/null; sleep 5
skipob
for t in "Тест паспорт" "Тест права" "Тест договор" "Тест чек"; do
  tap "(?:Архив|Archive)"; sleep 1
  tap "$t"; sleep 2
  T0=$(date +%s)
  tap "(?:Заполнить поля из скана|Fill fields from the scan)"
  waitocr "$(grep "^$t|" /tmp/rids | cut -d'|' -f2)"
  echo "read in $(( $(date +%s) - T0 ))s"
  sleep 2
  top
  show "$t после «Заполнить поля» (ждём номер, даты, кем выдан / организацию)"
  adb exec-out screencap -p > "lab-$(echo "$t" | tr ' ' '_').png"
  tap "(?:Весь текст|Full text)"; sleep 2
  show "$t: весь текст (ждём чистые строки без мусора)"
  back; back; sleep 1
done
curl -s -m 10 -H "X-Token: $TOKEN" http://localhost:8765/api/state | python3 -c "
import sys,json
s=json.load(sys.stdin)['store']
want={'Тест паспорт':{'number':'45 15 123456','date':'2015-05-20','dueDate':'2035-05-12'},
      'Тест права':{'number':'99 12 345678','date':'2020-06-10','dueDate':'2030-06-10'},
      'Тест договор':{'number':'47/2026','date':'2026-03-01','dueDate':'2026-12-31','amountKop':18500000},
      'Тест чек':{'date':'2026-12-08','amountKop':68280}}
allok=True
for r in s['records']:
    if r['title'] not in want: continue
    print('---', r['title'])
    for k in ['number','counterparty','date','dueDate','amountKop','notes']: print('  ', k, '=', repr(r.get(k)))
    print('   ocr:', (r.get('ocr') or '')[:260].replace(chr(10),' / '))
    for k,v in want[r['title']].items():
        ok = r.get(k)==v; allok &= ok
        print('   CHECK', k, 'OK' if ok else 'FAIL (want %r)'%v)
print('LAB-CHECK', 'OK' if allok else 'FAIL')"
echo "===== CRASHES (lab) ====="
adb logcat -d | grep -E "FATAL|AndroidRuntime" -A6 | head -30
