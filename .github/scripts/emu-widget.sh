#!/bin/sh
# Widget : toutes ses tailles (de jour, de nuit, partie pas commencée), puis posé pour de vrai sur
# l'écran d'accueil du téléphone, touché, et remis à jour quand le compagnon et l'heure changent.
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.evolutechs.kilomorph
OUT=$PWD/emu-out
mkdir -p $OUT
adb root; sleep 3; adb wait-for-device
adb shell settings put global hide_error_dialogs 1
adb shell settings put global auto_time 0
adb shell settings put global auto_time_zone 0
adb shell cmd alarm set-timezone Europe/Paris || adb shell setprop persist.sys.timezone Europe/Paris
adb install -r $APK
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
at() { TZ=Europe/Paris date -d "$1" +%s; }
# prefs <compagnon> <chapeau> <île> <familier> <sorties Strava, séparées par des espaces>
prefs() {
  {
    echo '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map>'
    [ -n "$1" ] && echo "<string name=\"species\">$1</string>"
    echo '<string name="strava">AUTHORIZED</string><string name="strava_refresh">faux</string><string name="strava_access">faux</string>'
    echo '<long name="strava_expires" value="1900000000" /><string name="debug_server">http://10.0.2.2:9</string><string name="debug_strava_api">http://10.0.2.2:9</string>'
    echo '<boolean name="notif_asked" value="true" />'
    echo "<set name=\"owned\"><string>$2</string><string>$3</string><string>$4</string></set>"
    [ -n "$2" ] && echo "<string name=\"eq_CHAPEAU\">$2</string>"
    [ -n "$3" ] && echo "<string name=\"eq_ILE\">$3</string>"
    [ -n "$4" ] && echo "<string name=\"eq_FAMILIER\">$4</string>"
    echo "<string name=\"strava_runs\">$(echo "$5" | tr ' ' '\n')</string>"
    echo '</map>'
  } > $OUT/p.xml
  adb push $OUT/p.xml /data/local/tmp/p.xml
  adb shell chmod 644 /data/local/tmp/p.xml
  adb shell am force-stop $PKG
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat /data/local/tmp/p.xml > shared_prefs/kilomorph.xml'"
}
clock() { adb shell "TZ=Europe/Paris date $1"; adb shell am broadcast -a android.intent.action.TIME_SET > /dev/null; }
shot() { adb exec-out screencap -p > $OUT/$1.png; }
galerie() { adb shell am start -n $PKG/.WidgetGalleryActivity; sleep ${2:-12}; shot $1; adb shell input swipe 540 2000 540 200 300; sleep 2; shot $1-bas; adb shell am force-stop $PKG; }
# touche <texte> : appuie au milieu du premier élément qui porte ce texte.
touche() {
  adb shell uiautomator dump /sdcard/ui.xml; adb pull /sdcard/ui.xml $OUT/ui.xml
  B=$(tr '>' '\n' < $OUT/ui.xml | grep -i "text=\"$1" | head -1 | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/')
  [ -n "$B" ] || { echo "ABSENT : $1"; return 1; }
  set -- $B; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2))
}
UNE="1;$(at '2026-12-22 18:30');Run;8.40;95;2850;0"
DEUX="$UNE 2;$(at '2026-12-23 07:15');Run;6.10;40;2100;0"

adb logcat -c
clock 122412002026
prefs coureuse_route "" "" "" "$UNE"; galerie jour 25
prefs coureur_trail "" ile_sanctuaire pet_chien "$DEUX"; galerie reussi
prefs "" "" "" "" ""; galerie debut
clock 122422002026
prefs coureur_route "" ile_sakura "" "$UNE"; galerie nuit
adb shell settings put system font_scale 1.3
galerie nuit-grandstextes
adb shell settings put system font_scale 1.0

# Pour de vrai, dans le lanceur.
clock 122412002026
prefs coureuse_route "" "" "" "$UNE"
adb shell am start -n $PKG/.MainActivity --ei kilomorph.tab 4; sleep 12
for i in 1 2 3 4 5 6; do adb shell input swipe 540 1700 540 900 400; sleep 1; shot profil-$i; done
adb shell input keyevent HOME; sleep 5
adb shell am start -n $PKG/.WidgetGalleryActivity --ez pin true; sleep 8; shot ajout-demande
touche "Add to home" || touche "Add auto"; sleep 5
adb shell input keyevent HOME; sleep 15; shot lanceur-1
adb shell dumpsys appwidget > $OUT/appwidget.txt
adb shell dumpsys alarm | grep -B2 -A6 WIDGET_REFRESH > $OUT/alarme.txt
# Le panneau ouvre les défis.
touche "Défi de la semaine"; sleep 12; shot lanceur-touche
# Autre compagnon et sorties : l'app ouverte puis quittée, le widget suit.
prefs coureur_trail "" ile_sanctuaire pet_chien "$DEUX"
adb shell am start -n $PKG/.MainActivity; sleep 12; adb shell input keyevent HOME; sleep 12; shot lanceur-2
# L'heure tourne : la nuit tombe sans ouvrir l'app.
clock 122422002026; sleep 12; shot lanceur-nuit
adb logcat -d > $OUT/logcat.txt
grep -E "KilomorphWidget|KilomorphPortrait|AppWidget" $OUT/logcat.txt | head -40
if grep -A40 "AndroidRuntime: Process: $PKG" $OUT/logcat.txt || grep -E "ANR in $PKG|Mise à jour du widget" $OUT/logcat.txt; then exit 1; fi
grep -q "$PKG.widget.KilomorphWidget" $OUT/appwidget.txt || exit 1
exit 0
