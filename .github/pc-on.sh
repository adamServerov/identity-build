#!/bin/sh
# Opens Sobran on the emulator and turns the PC version on (used to bring the "phone" back in the e2e test).
export PYTHONIOENCODING=utf-8
SIZE=$(adb shell wm size | tail -1 | sed 's/.*: //')
W=${SIZE%x*}; H=${SIZE#*x}
dumpui() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > /tmp/ui-on.xml; }
find() { python3 -c "
import re
x=open('/tmp/ui-on.xml',encoding='utf-8').read()
m=re.search(r'text=\"$1[^\"]*\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',x)
print('%d %d'%((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2) if m else '')"; }
tap() {
  for i in 1 2 3 4 5 6 7; do
    dumpui; xy=$(find "$1")
    if [ -n "$xy" ]; then adb shell input tap $xy; sleep 3; return; fi
    adb shell input swipe $((W/2)) $((H*7/10)) $((W/2)) $((H*3/10)) 300; sleep 1
  done
  echo "!! could not find '$1'"
}
adb shell am start -W -n app.sobran/app.sobran.MainActivity >/dev/null; sleep 5
tap "Ещё"; tap "ПК-версия"; tap "Включить"; sleep 3
adb forward tcp:8765 tcp:8765 >/dev/null
echo "PC version back on"
