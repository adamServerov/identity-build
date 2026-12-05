#!/bin/sh
# Walks through the app on the emulator and prints the text of each screen.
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

adb shell am start -W -n com.identity.build/.MainActivity >/dev/null
sleep 8
show "Today"
tap "Log";        show "Log"
tap "Operations"; show "Operations"
tap "Operation Rise"; show "Rise detail"; back
tap "Things";     show "Things - items"
tap "Documents";  show "Things - documents"
tap "Items";      tap "Items"
tap "More";       show "More"
tap "Stats";      show "Stats"; back
tap "Rules";      show "Rules"; back
tap "Today";      show "Today again"
echo "===== CRASHES ====="
adb logcat -d -b crash
