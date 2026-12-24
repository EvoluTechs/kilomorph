#!/bin/sh
# Widget sur la version publiée (alpha-latest : R8, clé d'envoi, non débogable) :
# ajout depuis Profil, rendu dans le lanceur, toucher, mise à jour jour/nuit.
set -x
PKG=com.evolutechs.kilomorph
OUT=$PWD/emu-out
mkdir -p $OUT
curl -sSL -o $OUT/alpha.apk https://github.com/EvoluTechs/kilomorph/releases/download/alpha-latest/kilomorph-alpha.apk
adb root; sleep 3; adb wait-for-device
adb shell settings put global hide_error_dialogs 1
adb shell settings put global auto_time 0
adb shell settings put global auto_time_zone 0
adb shell cmd alarm set-timezone Europe/Paris || adb shell setprop persist.sys.timezone Europe/Paris
adb install $OUT/alpha.apk
adb shell dumpsys package $PKG | grep -E "versionCode|versionName|DEBUGGABLE" > $OUT/version.txt
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
at() { TZ=Europe/Paris date -d "$1" +%s; }
# Préférences écrites en root (run-as impossible sur une version non débogable).
prefs() {
  {
    echo '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map>'
    echo "<string name=\"species\">$1</string>"
    echo '<boolean name="notif_asked" value="true" />'
    echo "<string name=\"strava_runs\">$(echo "$2" | tr ' ' '\n')</string>"
    echo '</map>'
  } > $OUT/p.xml
  adb shell am force-stop $PKG
  adb push $OUT/p.xml /data/local/tmp/p.xml
  U=$(adb shell stat -c %u /data/data/$PKG | tr -d '\r')
  adb shell "mkdir -p /data/data/$PKG/shared_prefs && cp /data/local/tmp/p.xml /data/data/$PKG/shared_prefs/kilomorph.xml && chown -R $U:$U /data/data/$PKG/shared_prefs && chmod 660 /data/data/$PKG/shared_prefs/kilomorph.xml && restorecon -R /data/data/$PKG/shared_prefs"
}
clock() { adb shell "TZ=Europe/Paris date $1"; adb shell am broadcast -a android.intent.action.TIME_SET > /dev/null; }
shot() { adb exec-out screencap -p > $OUT/$1.png; }
touche() {
  adb shell uiautomator dump /sdcard/ui.xml; adb pull /sdcard/ui.xml $OUT/ui-$2.xml
  B=$(tr '>' '\n' < $OUT/ui-$2.xml | grep -i "text=\"$1" | head -1 | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/')
  [ -n "$B" ] || { echo "ABSENT : $1"; return 1; }
  set -- $B; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2))
}
UNE="1;$(at '2026-12-22 18:30');Run;8.40;95;2850;0"
DEUX="$UNE 2;$(at '2026-12-23 07:15');Run;6.10;40;2100;0"

adb logcat -c
clock 122412002026
adb shell am start -n $PKG/.MainActivity; sleep 15; adb shell am force-stop $PKG
prefs coureuse_route "$UNE"
adb shell am start -n $PKG/.MainActivity --ei kilomorph.tab 4; sleep 15; shot profil-0
for i in 1 2 3 4 5 6 7 8; do
  touche "Ajouter le widget" p$i && break
  adb shell input swipe 540 1700 540 900 400; sleep 2
done
sleep 4; shot ajout-demande
touche "Add to home" a || touche "Add auto" a || touche "Ajouter" a; sleep 5
adb shell input keyevent HOME; sleep 15; shot lanceur-1
adb shell dumpsys appwidget > $OUT/appwidget.txt
touche "Défi" t; sleep 12; shot lanceur-touche
adb shell input keyevent HOME
prefs coureur_trail "$DEUX"
adb shell am start -n $PKG/.MainActivity; sleep 12; adb shell input keyevent HOME; sleep 12; shot lanceur-2
clock 122422002026; sleep 15; shot lanceur-nuit
adb logcat -d > $OUT/logcat.txt
grep -E "FATAL|AndroidRuntime|KilomorphWidget|ClassNotFound|NoSuchMethod" $OUT/logcat.txt | head -60 > $OUT/erreurs.txt
cat $OUT/erreurs.txt
exit 0
