#!/bin/sh
# Boutique dans l'émulateur : visite des étals, essayages, tenue, dé, achat, familier caché, éclats insuffisants, petit écran.
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.evolutechs.kilomorph
OUT=emu-out
mkdir -p $OUT
adb install -r $APK
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell settings put global hide_error_dialogs 1
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher || true
prefs() {
  cat > $OUT/p.xml <<XML
<?xml version="1.0" encoding="utf-8" standalone="yes" ?>
<map>
<string name="species">coureuse_route</string>
<string name="strava">DEMO</string>
<boolean name="debug_demo" value="true" />
<int name="shards" value="$1" />
</map>
XML
  adb push $OUT/p.xml /data/local/tmp/p.xml
  adb shell chmod 644 /data/local/tmp/p.xml
}
start() {
  adb shell am force-stop $PKG
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat /data/local/tmp/p.xml > shared_prefs/kilomorph.xml'"
  adb shell am start -n $PKG/.MainActivity --ei kilomorph.tab 3 ${1:+--es kilomorph.shop $1}; sleep 11
}
shot() { adb exec-out screencap -p > $OUT/$1.png; }
# Touche l'élément dont le texte (ou la description) contient $1.
tap() {
  # L'écran est toujours animé : uiautomator n'y trouve pas toujours un instant de repos, on insiste.
  for _ in 1 2 3 4 5; do adb shell uiautomator dump /sdcard/ui.xml 2>&1 | grep -q "dumped to" && break; done
  adb pull /sdcard/ui.xml $OUT/ui.xml >/dev/null 2>&1
  python3 - "$1" $OUT/ui.xml > $OUT/pos.txt <<'PY'
import re, sys
import xml.etree.ElementTree as ET
for n in ET.parse(sys.argv[2]).iter('node'):
    if sys.argv[1] in n.get('text', '') or sys.argv[1] in n.get('content-desc', ''):
        a, b, c, d = map(int, re.findall(r'\d+', n.get('bounds')))
        if (b + d) // 2 < 2080: print((a + c) // 2, (b + d) // 2); break
PY
  echo "touche $1 : $(cat $OUT/pos.txt)"
  [ -s $OUT/pos.txt ] && adb shell input tap $(cat $OUT/pos.txt)
}
down() { adb shell input swipe 1060 2000 1060 1400 600; sleep 2; }
prefs 3000; start; start; shot 01_ouverture
tap "Surprends-moi"; sleep 3; shot 02_surprise
tap "Capitaine pirate" || { down; tap "Banquise"; }; sleep 3; shot 03_tenue
tap "Tout prendre"; sleep 0.6; shot 04_achat_a; sleep 0.5; shot 04_achat_b; sleep 4; shot 04_achat_c
i=0; while [ $i -lt 9 ]; do down; shot 05_visite_$i; i=$((i+1)); done
start; adb shell "screenrecord --time-limit 24 --bit-rate 10000000 /sdcard/v.mp4" & R=$!
# Positions fixes (Pixel 6) : uiautomator serait trop lent pendant la vidéo.
sleep 2; adb shell input tap 870 330; sleep 5; adb shell input swipe 900 1500 300 1500 500; sleep 1
adb shell input tap 540 1500; sleep 3; down; down; adb shell input swipe 900 1500 200 1500 500; sleep 1; adb shell input tap 540 1500; wait $R
adb pull /sdcard/v.mp4 $OUT/visite.mp4
# Familier caché : on descend jusqu'à le voir, on le touche.
start; i=0; while [ $i -lt 9 ]; do tap "Familier caché" && { sleep 1; shot 06_trouve; break; }; adb shell input swipe 1060 1900 1060 1300 600; sleep 1; i=$((i+1)); done
for s in FAMILIER CHAPEAU DECO ILE EMOTE; do start $s; shot 07_$s; done
down; tap "Salto"; sleep 1.5; shot 08_salto_a; sleep 0.7; shot 08_salto_b
# Au bout d'une rangée, on reste dans la boutique.
start; for k in 1 2 3 4 5 6; do adb shell input swipe 900 1500 100 1500 150; done; sleep 2; shot 09_bout_de_rangee
prefs 40; start CHAPEAU; tap "Béret"; sleep 2; shot 10_pas_assez
adb shell wm size 720x1280; adb shell wm density 320; prefs 3000; start; shot 11_petit_ecran
adb shell wm size reset; adb shell wm density reset
adb logcat -d > $OUT/logcat.txt
grep -A 12 "FATAL EXCEPTION" $OUT/logcat.txt
if grep -A 2 "FATAL EXCEPTION" $OUT/logcat.txt | grep "Process: $PKG" || grep "ANR in $PKG" $OUT/logcat.txt; then exit 1; fi
exit 0
