set -x
BT=$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)
keytool -genkeypair -keystore /tmp/t.jks -alias t -keyalg RSA -validity 10 -dname CN=t -storepass testtest -keypass testtest
"$BT/zipalign" -c -v 4 out/Sobran-free-1.0.1-UNSIGNED.apk | tail -1 > check.txt
"$BT/apksigner" sign --ks /tmp/t.jks --ks-pass pass:testtest --out /tmp/t.apk out/Sobran-free-1.0.1-UNSIGNED.apk
"$BT/aapt" dump badging /tmp/t.apk | head -40 >> check.txt
"$BT/aapt" dump permissions /tmp/t.apk >> check.txt
adb install -r /tmp/t.apk >> check.txt 2>&1
adb logcat -c
adb shell monkey -p app.sobran -c android.intent.category.LAUNCHER 1 >> check.txt 2>&1
sleep 15; adb exec-out screencap -p > shot1.png
adb shell input keyevent BACK; sleep 2; adb shell monkey -p app.sobran -c android.intent.category.LAUNCHER 1; sleep 6; adb exec-out screencap -p > shot2.png
echo "pid $(adb shell pidof app.sobran)" >> check.txt
adb logcat -d | grep -A15 "FATAL EXCEPTION" >> check.txt || echo "no crash" >> check.txt
