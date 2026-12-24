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
# Positions fixes (Pixel 6) : l'écran bouge toujours, uiautomator n'y trouve pas d'instant de repos.
tap() { adb shell input tap $1 $2; }
down() { adb shell input swipe 1060 2000 1060 1400 600; sleep 2; }
prefs 3000; start; start; shot 01_ouverture
tap 870 330; sleep 3; shot 02_surprise
down; tap 800 1700; sleep 3; shot 03_tenue
tap 860 870; sleep 0.6; shot 04_achat_a; sleep 0.5; shot 04_achat_b
i=0; while [ $i -lt 9 ]; do down; i=$((i+1)); done; shot 05_bas
# Vidéo de la visite.
start; adb shell "screenrecord --time-limit 24 --bit-rate 10000000 /sdcard/v.mp4" & R=$!
sleep 2; tap 870 330; sleep 5; adb shell input swipe 900 1500 300 1500 500; sleep 1
tap 540 1500; sleep 3; down; down; adb shell input swipe 900 1500 200 1500 500; sleep 1; tap 540 1500; wait $R
adb pull /sdcard/v.mp4 $OUT/visite.mp4
# Familier caché : il dépasse au-dessus de l'étal du jour ; ailleurs, ce toucher ne fait rien.
for s in CHAPEAU DECO ILE EMOTE; do start $s; tap 880 1150; sleep 1; shot 06_cachette_$s; done
tap 250 2000; sleep 1.5; shot 07_celebration
# Au bout d'une rangée, on reste dans la boutique.
start; for k in 1 2 3 4 5; do adb shell input swipe 900 1500 200 1500 300; done; sleep 2; shot 09_bout_de_rangee
prefs 40; start CHAPEAU; tap 250 1600; sleep 2; shot 10_pas_assez
prefs 3000
adb shell wm size 720x1280; adb shell wm density 320; start; shot 11_petit_ecran
adb shell wm size reset; adb shell wm density reset
adb logcat -d > $OUT/logcat.txt
grep -A 12 "FATAL EXCEPTION" $OUT/logcat.txt
if grep -A 2 "FATAL EXCEPTION" $OUT/logcat.txt | grep "Process: $PKG" || grep "ANR in $PKG" $OUT/logcat.txt; then exit 1; fi
exit 0
