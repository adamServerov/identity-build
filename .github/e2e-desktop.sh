#!/bin/sh
# The real Windows-app code (Electron, on Linux here) against the real Sobran app in the emulator.
export PYTHONIOENCODING=utf-8
SIZE=$(adb shell wm size | tail -1 | sed 's/.*: //')
W=${SIZE%x*}; H=${SIZE#*x}
dumpui() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > ui.xml; }
echo "===== E2E: Windows app code vs real phone app ====="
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
PIN=$PIN ADDR=127.0.0.1:8765 DOWN_CMD='adb forward --remove tcp:8765' UP_CMD='adb forward tcp:8765 tcp:8765' \
  xvfb-run -a node e2e.js > e2e.log 2>&1
echo "exit $?"
grep -v "^SHOT" e2e.log | head -80
grep "^SHOT" e2e.log | cut -c1-30
cd ..
