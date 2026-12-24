#!/bin/sh
# Fond de l'accueil : l'horloge de l'émulateur est réglée en plein jour, juste avant le coucher
# du soleil, puis de nuit ; captures de l'accueil, du défilement et des onglets voisins.
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.evolutechs.kilomorph
OUT=$PWD/emu-out
mkdir -p $OUT
adb root; sleep 3; adb wait-for-device
adb shell settings put global hide_error_dialogs 1
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher || true
adb shell settings put global auto_time 0
adb shell settings put global auto_time_zone 0
adb shell cmd alarm set-timezone Europe/Paris || adb shell setprop persist.sys.timezone Europe/Paris
adb install -r $APK
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
prefs() {
  cat > $OUT/p.xml <<XML
<?xml version="1.0" encoding="utf-8" standalone="yes" ?>
<map>
<string name="species">$1</string>
<string name="strava">DEMO</string>
<boolean name="debug_demo" value="true" />
<string name="demo_runs3">8.0;60;330,10.0;140;315</string>
</map>
XML
  adb push $OUT/p.xml /data/local/tmp/p.xml
  adb shell chmod 644 /data/local/tmp/p.xml
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat /data/local/tmp/p.xml > shared_prefs/kilomorph.xml'"
}
clock() { adb shell "TZ=Europe/Paris date $1"; adb shell am broadcast -a android.intent.action.TIME_SET > /dev/null; }
start() { adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity "$@"; sleep 12; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1; }
shot() { adb exec-out screencap -p > $OUT/$1.png; }
up() { adb shell input swipe 540 1700 540 600 500; sleep 3; }

adb logcat -c
prefs coureur_trail
# Midi, le 24 décembre.
clock 122412002026
start; shot jour_accueil
adb shell input swipe 950 1900 150 1900 3000 & sleep 1.8; shot jour_glissement; wait; sleep 3
shot jour_defis
start; up; shot jour_defile
# 17 h 07 : le soleil se couche vers 17 h 08, le fond doit changer sans relancer l'app.
clock 122417072026
start; shot coucher_avant
sleep 150; shot coucher_apres
# Nuit.
clock 122422002026
start; shot nuit_accueil
up; shot nuit_defile
prefs taureau
start; shot nuit_taureau
clock 062120002026
start; shot ete_20h
adb logcat -d > $OUT/logcat.txt
# Seuls les plantages de l'app comptent : l'interface système plante parfois quand on désactive le lanceur.
if grep -A40 "AndroidRuntime: Process: $PKG" $OUT/logcat.txt; then exit 1; fi
exit 0
