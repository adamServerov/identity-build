"""Store screenshots from the emulator: two languages, two shapes (9:16 for most stores, 1:2 for Samsung)."""
import os, re, subprocess, sys, time
adb = lambda *a, **k: subprocess.run(['adb', *a], capture_output=True, **k).stdout
sh = lambda c: adb('shell', c).decode('utf8', 'replace')
here = os.path.dirname(os.path.abspath(__file__)); out = sys.argv[1]
def tap(*texts, last=False):
    for _ in range(6):
        sh('uiautomator dump /sdcard/ui.xml'); x = sh('cat /sdcard/ui.xml')
        for t in texts:
            m = re.findall(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(t), x)
            if m: a = [int(v) for v in m[-1 if last else 0]]; sh(f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}'); time.sleep(2.5); return
        time.sleep(1.5)
    raise SystemExit(f'not on screen: {texts}\n' + ' | '.join(re.findall(r'text="([^"]+)"', x)))
def shot(shape, lang, name):
    time.sleep(1); d = f'{out}/{shape}/{lang}'; os.makedirs(d, exist_ok=True); png = adb('exec-out', 'screencap', '-p'); assert png[:4] == b'\x89PNG'; open(f'{d}/{name}.png', 'wb').write(png); print(shape, lang, name, len(png))
sh('settings put global sysui_demo_allowed 1'); demo = 'am broadcast -a com.android.systemui.demo -e command '
for shape, size in (('9x16', '1080x1920'), ('1x2', '1080x2160')):
    sh(f'wm size {size}'); sh('wm density 400'); time.sleep(3)
    for lang in ('ru', 'en'):
        open('demo.json', 'wb').write(subprocess.check_output([sys.executable, f'{here}/demo.py', lang])); sh('am force-stop app.sobran'); sh('pm clear app.sobran'); sh('pm grant app.sobran android.permission.POST_NOTIFICATIONS')
        adb('push', 'demo.json', '/data/local/tmp/demo.json'); sh('chmod 644 /data/local/tmp/demo.json'); print(sh('run-as app.sobran sh -c "mkdir -p files && cp /data/local/tmp/demo.json files/sobran.json && ls -la files"'))
        for c in ('enter', 'clock -e hhmm 0930', 'battery -e level 100 -e plugged false', 'network -e wifi show -e level 4', 'notifications -e visible false'): sh(demo + c)
        T = (lambda r, e: r if lang == 'ru' else e); sh('am start -W -n app.sobran/app.sobran.MainActivity'); time.sleep(7)
        shot(shape, lang, '1-today'); tap(T('Дневник', 'Journal'), last=True); shot(shape, lang, '2-journal'); tap(T('Миссии', 'Missions'), last=True); shot(shape, lang, '3-missions')
        tap(T('Архив', 'Archive'), last=True); shot(shape, lang, '4-documents'); tap(T('Места', 'Places')); shot(shape, lang, '5-places')
        tap(T('Ещё', 'More'), last=True); tap(T('Конфиденциальность', 'Privacy')); shot('check', lang, 'privacy-' + shape); sh('input keyevent 4'); time.sleep(2); tap(T('Статистика', 'Stats')); shot(shape, lang, '6-stats')
        crash = sh('logcat -d -b crash'); assert 'app.sobran' not in crash, crash
sh('wm size reset'); sh('wm density reset')
