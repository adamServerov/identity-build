#!/bin/sh
# The real Windows-app code (Electron, on Linux here) against the real Sobran app in the emulator.
export PYTHONIOENCODING=utf-8
SIZE=$(adb shell wm size | tail -1 | sed 's/.*: //')
W=${SIZE%x*}; H=${SIZE#*x}
dumpui() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > ui.xml; }
echo "===== E2E: Windows app code vs real phone app ====="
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

adb shell am force-stop app.sobran; sleep 1
adb shell am start -W -n app.sobran/app.sobran.MainActivity >/dev/null; sleep 5
tap "Ещё"; tap "ПК-версия"
dumpui; xy=$(find "Включить"); [ -n "$xy" ] && adb shell input tap $xy && sleep 3
show "ПК-версия для теста ПК (ждём код из 6 цифр)"
PIN=""
for i in 1 2 3 4 5; do
  dumpui
  PIN=$(python3 -c "import re;x=open('ui.xml',encoding='utf-8').read();m=re.search(r'text=\"(\d{6})\"',x);print(m.group(1) if m else '')")
  [ -n "$PIN" ] && break
  adb shell input swipe $((W/2)) $((H*7/10)) $((W/2)) $((H*3/10)) 300; sleep 1
done
echo "PIN=$PIN"
adb forward tcp:8765 tcp:8765
curl -s -m 5 http://127.0.0.1:8765/api/hello; echo
cd desktop
PIN=$PIN ADDR=127.0.0.1:8765 DOWN_CMD='adb shell am force-stop app.sobran' UP_CMD='sh ../.github/pc-on.sh' \
  xvfb-run -a node e2e.js > e2e.log 2>&1
echo "exit $?"
grep -v "^SHOT" e2e.log | head -80
grep "^SHOT" e2e.log | cut -c1-30
cd ..
