#!/bin/sh
# Bilan de la semaine dans l'émulateur : image avec et sans km, semaine passée, semaine vide, partage.
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.evolutechs.kilomorph
OUT=emu-out
FAILED=0
mkdir -p $OUT
adb install -r $APK
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell settings put global hide_error_dialogs 1
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher || true
sleep 25
fail() { echo "ECHEC : $1"; FAILED=1; }
shot() { adb exec-out screencap -p > $OUT/$1.png; }
up() { adb shell input swipe 1060 1800 1060 ${1:-600} 900; sleep 2; }
# start <préférences> <options d'ouverture> : app relancée avec ces préférences.
start() {
  adb shell am force-stop $PKG
  cat > $OUT/p.xml <<XML
<?xml version="1.0" encoding="utf-8" standalone="yes" ?>
<map>
<string name="species">coureuse_trail</string>
<string name="pseudo">Testeur</string>
$1
</map>
XML
  adb push $OUT/p.xml /data/local/tmp/p.xml
  adb shell chmod 644 /data/local/tmp/p.xml
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat /data/local/tmp/p.xml > shared_prefs/kilomorph.xml'"
  adb shell am start -n $PKG/.MainActivity $2
  sleep ${3:-10}
}
# tap <début du texte ou de la description> : touche le premier élément correspondant.
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > $OUT/ui.xml
  xy=$(python3 - "$OUT/ui.xml" "$1" <<'PY'
import re, sys
for n in re.findall(r'<node [^>]*>', open(sys.argv[1]).read()):
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
    if b and any(t.startswith(sys.argv[2]) for t in re.findall(r' (?:text|content-desc)="([^"]*)"', n)):
        print((int(b[1]) + int(b[3])) // 2, (int(b[2]) + int(b[4])) // 2)
        break
PY
)
  if [ -z "$xy" ]; then fail "« $1 » introuvable"; else adb shell input tap $xy; sleep 2; fi
}
# saved <nom> <motif> [absent] : contrôle ce que l'app a enregistré.
saved() {
  sleep 1
  adb shell run-as $PKG cat shared_prefs/kilomorph.xml > $OUT/$1.xml
  if [ "$3" = absent ]; then grep -q "$2" $OUT/$1.xml && fail "$2 présent ($1)"; else grep -q "$2" $OUT/$1.xml || fail "$2 absent ($1)"; fi
}
NOW=$(date +%s)
DEMO='<string name="strava">DEMO</string><boolean name="debug_demo" value="true" />'
RUNS="<string name=\"demo_runs3\">16.0;60;330,10.0;160;315,13.0;160;300</string><string name=\"demo_times\">$((NOW-9000)),$((NOW-6000)),$((NOW-3000))</string>"
CLUB='<boolean name="debug_pass" value="true" />'
adb logcat -c
adb root; sleep 3; adb wait-for-device
adb shell settings put global auto_time 0
adb shell cmd alarm set-timezone Europe/Paris || adb shell setprop persist.sys.timezone Europe/Paris
# Jeudi 24 décembre 2026, 18 h : deux semaines de sorties connues (3 cette semaine, 2 la précédente).
adb shell "TZ=Europe/Paris date 122418002026"; adb shell am broadcast -a android.intent.action.TIME_SET > /dev/null
T() { TZ=Europe/Paris date -d "$1" +%s; }
NOW=$(T "2026-12-24 18:00")
CONN="<string name=\"strava\">AUTHORIZED</string><string name=\"strava_refresh\">x</string><string name=\"strava_access\">x</string><long name=\"strava_expires\" value=\"$((NOW+90000))\" /><long name=\"strava_last_sync\" value=\"${NOW}000\" /><string name=\"debug_server\">http://127.0.0.1:9</string><string name=\"debug_strava_api\">http://127.0.0.1:9</string>"
OLD="1;$(T "2026-12-15 12:00");Run;6.00;40;2100;0
2;$(T "2026-12-19 10:00");Run;9.50;120;3300;0"
WEEK="3;$(T "2026-12-21 07:10");Run;8.20;60;2700;0
4;$(T "2026-12-22 18:30");Run;5.10;30;1700;0
5;$(T "2026-12-24 12:00");Run;12.40;210;4300;0"
FULL="$CONN<string name=\"strava_runs\">$OLD
$WEEK</string>"
LAST="$CONN<string name=\"strava_runs\">$OLD</string>"

start "$FULL" ""; up 1100; sleep 4; shot 01_accueil; tap "Partager mon bilan"; sleep 5; shot 02_bilan
tap "Partager mon bilan"; sleep 5; shot 03_partage
adb exec-out run-as $PKG cat cache/share/kilomorph.png > $OUT/04_image.png
[ "$(wc -c < $OUT/04_image.png)" -gt 50000 ] || fail "image vide"
adb shell input keyevent 4; sleep 1
start "$FULL" "--es kilomorph.club bilan"; tap "Masquer mes km"; saved sans_km 'name="recap_km" value="false"'; shot 05_sans_km
tap "Semaine derni"; sleep 1; shot 06_semaine_passee
start "$LAST" "--es kilomorph.club bilan"; shot 07_lundi_semaine_passee; tap "Voir cette semaine"; shot 08_vide
start "$FULL<boolean name=\"god_mode\" value=\"true\" /><string name=\"demo_runs3\">10.0;60;330</string><string name=\"demo_times\">$((NOW-9000))</string>" "--es kilomorph.club bilan"; shot 09_courses_generees
# Le studio photo partage maintenant par le même code.
start "$FULL" "--es kilomorph.club studio"; adb shell run-as $PKG rm -f cache/share/kilomorph.png; tap "Partager la photo"; sleep 9; shot 10_studio
adb exec-out run-as $PKG cat cache/share/kilomorph.png > $OUT/11_photo.png
[ "$(wc -c < $OUT/11_photo.png)" -gt 50000 ] || fail "photo vide"
adb shell input keyevent 4; sleep 1
# Grosse semaine et changement de mois : le bandeau tient sur une ligne ; un autre compagnon.
BIG=$(for i in 1 2 3 4 5 6; do echo "$((10+i));$(T "2026-12-$((27+i > 31 ? 31 : 27+i)) 0$i:00");Run;27.45;300;9000;0"; done)
adb shell "TZ=Europe/Paris date 123118002026"; adb shell am broadcast -a android.intent.action.TIME_SET > /dev/null
NOW=$(T "2026-12-31 18:00")
start "$(echo "$CONN" | sed "s/value=\"[0-9]*\"/value=\"$((NOW+90000))\"/")<string name=\"strava_runs\">$BIG</string>" "--es kilomorph.club bilan"; sleep 3; shot 15_grosse_semaine
adb shell wm size 720x1280; adb shell wm density 320; sleep 6; shot 16_grosse_petit; adb shell wm size reset; adb shell wm density reset
adb shell "TZ=Europe/Paris date 122418002026"; adb shell am broadcast -a android.intent.action.TIME_SET > /dev/null
# Petit écran.
adb shell wm size 720x1280; adb shell wm density 320
start "$FULL" "--es kilomorph.club bilan"; shot 12_petit
adb shell run-as $PKG rm -f cache/share/kilomorph.png; tap "Partager mon bilan"; sleep 5; shot 13_petit_partage
adb exec-out run-as $PKG cat cache/share/kilomorph.png > $OUT/14_petite_image.png
[ "$(wc -c < $OUT/14_petite_image.png)" -gt 30000 ] || fail "petite image vide"
adb shell wm size reset; adb shell wm density reset

adb logcat -d > $OUT/logcat.txt
grep -A 14 "FATAL EXCEPTION" $OUT/logcat.txt
if grep -E "Process: $PKG|ANR in $PKG" $OUT/logcat.txt; then FAILED=1; fi
exit $FAILED
