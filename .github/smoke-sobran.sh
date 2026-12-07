#!/bin/sh
# Walks through «Папка» on the emulator and prints the text of each screen.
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

adb shell pm grant app.sobran android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell am start -W -n app.sobran/app.sobran.MainActivity >/dev/null
sleep 8
show "Сегодня"
tap "Сделано";   show "Отмечен первый якорь (ждём В процессе)"
tap "Миссии";    show "Миссии"
tap "Начать первую миссию"; show "Новая миссия"
tap "Добавить цель"; show "Цель добавлена"
back
show "Миссии с миссией"
tap "Архив";     show "Архив: документы"
tap "Места";     show "Места"
tap "Платежи";   show "Платежи"
tap "Ещё";       show "Ещё"
tap "Привычки";  show "Привычки"; back
tap "Статистика"; show "Статистика"; back
tap "Правила";   show "Правила"; back
tap "Сегодня";   show "Сегодня снова"
# ---- PC version: switch it on, then talk to it like the PC browser would ----
tap "Ещё"; tap "ПК-версия"; tap "Включить"; sleep 3
adb shell input swipe $((W/2)) $((H*7/10)) $((W/2)) $((H*3/10)) 300; sleep 1
show "ПК-версия включена"
PIN=$(python3 -c "import re;x=open('ui.xml',encoding='utf-8').read();m=re.search(r'text=\"(\d{6})\"',x);print(m.group(1) if m else '')")
echo "PIN=$PIN"
adb forward tcp:8765 tcp:8765
echo "===== PC: page =====";  curl -s -m 10 http://localhost:8765/ | head -c 120; echo
TOKEN=$(curl -s -m 10 -X POST -H 'Content-Type: application/json' -d "{\"pin\":\"$PIN\"}" http://localhost:8765/api/login | python3 -c "import sys,json;print(json.load(sys.stdin).get('token',''))")
echo "TOKEN length: $(printf %s "$TOKEN" | wc -c)"
echo "===== PC: wrong pin =====";  curl -s -m 10 -X POST -d '{"pin":"000000"}' http://localhost:8765/api/login; echo
echo "===== PC: state ====="
curl -s -m 10 -H "X-Token: $TOKEN" http://localhost:8765/api/state | python3 -c "import sys,json;j=json.load(sys.stdin);print('version',j['version'],'habits',len(j['store']['habits']),'days',len(j['computed']['days']),'missions',len(j['store']['missions']))"
TODAY=$(date +%F)
echo "===== PC: write focus minutes for today ====="
curl -s -m 10 -X POST -H "X-Token: $TOKEN" -H 'Content-Type: application/json' -d "{\"op\":\"saveDay\",\"value\":{\"date\":\"$TODAY\",\"type\":\"NORMAL\",\"marks\":{\"h_wake\":\"DONE\",\"h_sport\":\"DONE\"},\"focusMin\":47,\"phoneMin\":0,\"breach\":false,\"note\":\"с компьютера\"}}" http://localhost:8765/api/op; echo
echo "===== PC: new record + upload a file ====="
RID=$(curl -s -m 10 -X POST -H "X-Token: $TOKEN" -H 'Content-Type: application/json' -d '{"op":"newRec","kind":"DOCUMENT","category":"Налоги и госпошлины"}' http://localhost:8765/api/op | python3 -c "import sys,json;print(json.load(sys.stdin)['id'])")
echo "%PDF-1.4 test" > t.pdf
curl -s -m 10 -X POST -H "X-Token: $TOKEN" -H 'Content-Type: application/pdf' --data-binary @t.pdf "http://localhost:8765/api/upload?rec=$RID&name=test.pdf"; echo
curl -s -m 10 -H "X-Token: $TOKEN" http://localhost:8765/api/state | python3 -c "
import sys,json;j=json.load(sys.stdin);r=[x for x in j['store']['records'] if x['id']=='$RID'][0]
print('record files',len(r['files']),r['files'][0]['path'] if r['files'] else '')
d=[x for x in j['store']['days'] if x['date']=='$TODAY'];print('today focus',d[0]['focusMin'] if d else None)"
echo "===== PC: live wait (should return after a change) ====="
V=$(curl -s -m 10 -H "X-Token: $TOKEN" http://localhost:8765/api/state | python3 -c "import sys,json;print(json.load(sys.stdin)['version'])")
( sleep 2; curl -s -m 10 -X POST -H "X-Token: $TOKEN" -H 'Content-Type: application/json' -d '{"op":"addCategory","name":"Тест"}' http://localhost:8765/api/op >/dev/null ) &
START=$(date +%s); curl -s -m 30 -H "X-Token: $TOKEN" "http://localhost:8765/api/state?since=$V" | python3 -c "import sys,json;print('woke with version',json.load(sys.stdin)['version'])"; echo "waited $(( $(date +%s) - START )) s (about 2 expected)"
echo "===== PC: hello (no login) + CORS ====="
curl -s -m 10 http://localhost:8765/api/hello; echo
curl -s -m 10 -i -X OPTIONS http://localhost:8765/api/state | grep -i "access-control" | head -3
echo "===== PC: timer through the API ====="
curl -s -m 10 -X POST -H "X-Token: $TOKEN" -H 'Content-Type: application/json' -d '{"op":"timerStart","habit":"h_core","target":"25"}' http://localhost:8765/api/op; echo
curl -s -m 10 -H "X-Token: $TOKEN" http://localhost:8765/api/state | python3 -c "import sys,json;print('timer',json.load(sys.stdin)['store']['tracker'].get('timer'))"
curl -s -m 10 -X POST -H "X-Token: $TOKEN" -H 'Content-Type: application/json' -d '{"op":"timerCancel"}' http://localhost:8765/api/op; echo
adb shell input keyevent 4; sleep 2
tap "Сегодня"; show "Сегодня после записи с ПК (ждём 47 мин)"
top
tap "Старт"; sleep 3; show "Таймер идёт (ждём Пауза, Готово, +5)"
tap "Пауза"; show "Таймер на паузе"
tap "Готово"; show "Таймер сохранён"
back
tap "▶ 0/30"; show "Таймер задачи (ждём Главный навык, 30)"
back
echo "===== pairing survives an app restart ====="
adb shell am force-stop app.sobran; sleep 2
adb shell am start -W -n app.sobran/app.sobran.MainActivity >/dev/null; sleep 6
tap "Ещё"; tap "ПК-версия"; tap "Включить"; sleep 3
show "ПК-версия после перезапуска (ждём Подключённых компьютеров: 1)"
adb forward tcp:8765 tcp:8765
curl -s -m 10 -o /dev/null -w "old token after restart -> HTTP %{http_code} (200 expected)\n" -H "X-Token: $TOKEN" http://localhost:8765/api/state
echo "===== CRASHES ====="
adb logcat -d -b crash
echo "===== language switch renames built-in sections (checked in the phone's data) ====="
api() { curl -s -m 10 -X POST -H "X-Token: $TOKEN" -H 'Content-Type: application/json' -d "$1" http://localhost:8765/api/op >/dev/null; }
state() { curl -s -m 10 -H "X-Token: $TOKEN" http://localhost:8765/api/state; }
api '{"op":"setLanguage","lang":"en"}'; sleep 1
state | python3 -c "import sys,json;c=json.load(sys.stdin)['store']['categories'];print('EN sections:',c[:3]);print('LANG-EN', 'OK' if 'Utilities and bills' in c and not any('ЖКХ' in x for x in c) else 'FAIL')"
api '{"op":"setLanguage","lang":"ru"}'; sleep 1
state | python3 -c "import sys,json;c=json.load(sys.stdin)['store']['categories'];print('RU sections:',c[:3]);print('LANG-RU', 'OK' if any('ЖКХ' in x for x in c) and 'Utilities and bills' not in c else 'FAIL')"
echo "===== ticking a coding task adds its minutes ====="
state > st.json
python3 - <<'PY'
import json,datetime
s=json.load(open('st.json'))['store']
today=datetime.date.today().isoformat()
d=next((x for x in s['days'] if x['date']==today),{'date':today})
h=next(h for h in s['habits'] if h.get('countsFocus') and h.get('minutes',0)>0)
print('task:',h['name'],h['minutes'],'min; focus before:',d.get('focusMin',0),'timed:',d.get('taskMin',{}).get(h['id'],0))
d['marks']={**d.get('marks',{}),h['id']:'DONE'}
json.dump({'op':'saveDay','value':d},open('tick.json','w'))
open('hid','w').write(h['id'])
PY
curl -s -m 10 -X POST -H "X-Token: $TOKEN" -H 'Content-Type: application/json' --data-binary @tick.json http://localhost:8765/api/op >/dev/null; sleep 1
state > st2.json
python3 - <<'PY'
import json,datetime
s=json.load(open('st2.json'))['store']; hid=open('hid').read()
today=datetime.date.today().isoformat()
d=next(x for x in s['days'] if x['date']==today)
print('after tick: focus',d['focusMin'],'task',d['taskMin'].get(hid),'auto',d.get('autoMin'))
d['marks'].pop(hid,None)
json.dump({'op':'saveDay','value':d},open('untick.json','w'))
open('f_after','w').write(str(d['focusMin']))
PY
curl -s -m 10 -X POST -H "X-Token: $TOKEN" -H 'Content-Type: application/json' --data-binary @untick.json http://localhost:8765/api/op >/dev/null; sleep 1
state | python3 -c "
import sys,json,datetime
s=json.load(sys.stdin)['store'];hid=open('hid').read();today=datetime.date.today().isoformat()
d=next(x for x in s['days'] if x['date']==today)
print('after untick: focus',d['focusMin'],'task',d['taskMin'].get(hid),'auto',d.get('autoMin'))"
adb shell am start -W -n app.sobran/app.sobran.MainActivity >/dev/null; sleep 3
tap "Сегодня"; top; show "Сегодня: карточка фокуса после проверки"
echo "===== journal: month calendar ====="
tap "Дневник"; sleep 2
show "Дневник: календарь месяца (ждём название месяца и числа)"
adb exec-out screencap -p > cal.png && python3 -c "
import base64;from PIL import Image;im=Image.open('cal.png').convert('RGB');im.thumbnail((540,1200));im.save('cal.jpg',quality=60);print('CALSHOT '+base64.b64encode(open('cal.jpg','rb').read()).decode())" 2>/dev/null || echo "no screenshot"
D=$(adb shell date +%d | tr -d '\r' | sed 's/^0//')
tap "$D"; sleep 2
show "Нажали на сегодня $D (ждём Работа за день)"
