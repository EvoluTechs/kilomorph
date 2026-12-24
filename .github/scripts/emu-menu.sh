#!/bin/sh
# Menu du bas dans l'émulateur : chaque onglet, balayage, touchers rapprochés, vidéos à vitesse normale et ralentie.
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.evolutechs.kilomorph
OUT=emu-out
mkdir -p $OUT
adb install -r $APK
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell settings put global hide_error_dialogs 1
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher || true
cat > $OUT/p.xml <<XML
<?xml version="1.0" encoding="utf-8" standalone="yes" ?>
<map>
<string name="species">coureuse_route</string>
<string name="strava">DEMO</string>
<boolean name="debug_demo" value="true" />
<string name="demo_runs3">8.0;60;330,10.0;140;315</string>
</map>
XML
adb push $OUT/p.xml /data/local/tmp/p.xml
adb shell chmod 644 /data/local/tmp/p.xml
start() {
  adb shell am force-stop $PKG
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat /data/local/tmp/p.xml > shared_prefs/kilomorph.xml'"
  adb shell am start -n $PKG/.MainActivity; sleep 10
}
shot() { adb exec-out screencap -p > $OUT/$1.png; }
tap() { adb shell input tap $1 2200; }
start
shot tab0
i=1; for x in 340 540 740 960; do tap $x; sleep 4; shot tab$i; i=$((i+1)); done
adb shell input swipe 540 1700 540 300 300; adb shell input swipe 540 1700 540 300 300; adb shell input swipe 540 1700 540 300 300
adb shell input swipe 540 1700 540 300 300; adb shell input swipe 540 1700 540 300 300; adb shell input swipe 540 1700 540 300 300; sleep 3
shot bas_profil
# Balayage de l'écran : le menu suit.
adb shell input swipe 200 1500 950 1500 250; sleep 3; shot apres_balayage
rec() {
  adb shell "screenrecord --time-limit $2 --bit-rate 12000000 /sdcard/$1.mp4" & R=$!
  sleep 2
  for x in $3; do tap $x; sleep $4; done
  wait $R; adb pull /sdcard/$1.mp4 $OUT/$1.mp4
}
tap 340; sleep 3
rec normal 14 "540 740 120 960 540" 1.8
# Touchers rapprochés : l'animation est interrompue sans se bloquer.
tap 120; sleep 0.1; tap 740; sleep 0.1; tap 340; sleep 4; shot touchers_rapides
adb shell settings put global animator_duration_scale 6
start; tap 340; sleep 8
rec ralenti 26 "540 120 960" 7
adb logcat -d > $OUT/logcat.txt
# Seuls les plantages de l'app comptent : ceux du système de l'émulateur sont affichés sans faire échouer.
grep -A 12 "FATAL EXCEPTION" $OUT/logcat.txt
if grep -A 2 "FATAL EXCEPTION" $OUT/logcat.txt | grep "Process: $PKG" || grep "ANR in $PKG" $OUT/logcat.txt; then exit 1; fi
exit 0
