#!/bin/sh
# Guide de première visite : accueil complet d'un nouveau joueur, les étapes du guide, reprise après
# fermeture, puis réinstallation (progression restaurée : pas de guide) et petit écran.
# Vrai serveur PHP (base SQLite) devant le faux Strava, tous deux sur l'hôte (10.0.2.2).
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.evolutechs.kilomorph
OUT=$PWD/emu-out
FAILED=0
mkdir -p $OUT
python3 .github/scripts/strava-mock.py $OUT/strava.log --ancienne & MOCK=$!
cat > $OUT/config.php <<PHP
<?php
const STRAVA_CLIENT_ID = '123';
const STRAVA_CLIENT_SECRET = 'test';
const STRAVA_BASE = 'http://127.0.0.1:8765';
const DB_DSN = 'sqlite:$OUT/db.sqlite';
PHP
KILOMORPH_CONFIG=$OUT/config.php php -S 0.0.0.0:8766 -t server/kilomorph > $OUT/serveur.log 2>&1 & PHPD=$!
sleep 2
adb shell settings put global hide_error_dialogs 1
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher || true

install() {
  adb install -r $APK
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
}
# prefs <contenu> : préférences de l'app, avec les adresses de test.
prefs() {
  cat > $OUT/p.xml <<XML
<?xml version="1.0" encoding="utf-8" standalone="yes" ?>
<map>
<string name="debug_server">http://10.0.2.2:8766/strava.php</string>
<string name="debug_strava_api">http://10.0.2.2:8765/api/v3</string>
$1
</map>
XML
  adb push $OUT/p.xml /data/local/tmp/p.xml
  adb shell chmod 644 /data/local/tmp/p.xml
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat /data/local/tmp/p.xml > shared_prefs/kilomorph.xml'"
}
start() { adb shell am start -n $PKG/.MainActivity "$@"; sleep 12; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1; }
shot() { adb exec-out screencap -p > $OUT/$1.png; }
dump() { adb shell run-as $PKG cat shared_prefs/kilomorph.xml > $OUT/$1.xml; }
check() { if grep -q "$2" "$OUT/$1"; then echo "OK $1 : $2"; else echo "ÉCHEC $1 : $2"; FAILED=1; fi; }
authorize() { adb shell "am start -a android.intent.action.VIEW -d 'kilomorph://kilomorph.app/strava?state=&code=test&scope=read,activity:read_all' $PKG"; sleep 12; }


# tapon <texte> : touche l'élément qui porte ce texte.
tapon() {
  for n in 1 2 3; do
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml $OUT/ui.xml > /dev/null 2>&1
    XY=$(python3 -c '
import re, sys
for m in re.finditer(r"<node [^>]*>", open(sys.argv[1], encoding="utf-8").read()):
    n = m.group(0)
    if re.search("(text|content-desc)=\"[^\"]*" + re.escape(sys.argv[2]), n):
        a, b, c, d = map(int, re.search(r"bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"", n).groups())
        print((a + c) // 2, (b + d) // 2); break
' $OUT/ui.xml "$1")
    [ -n "$XY" ] && break
    adb shell am start -n $PKG/.MainActivity > /dev/null; sleep 3 # une fenêtre du système passe parfois devant
  done
  if [ -z "$XY" ]; then echo "ÉCHEC : « $1 » introuvable"; FAILED=1; shot introuvable_$(date +%s); else adb shell input tap $XY; fi
}
absent() { if grep -q "$2" "$OUT/$1"; then echo "ÉCHEC $1 : $2 présent"; FAILED=1; else echo "OK $1 : sans $2"; fi; }
nouveau() {
  tapon "Ton pseudo"; sleep 2; adb shell input text "$1"; adb shell input keyevent 66; sleep 5
  tapon "Coureuse trail"; sleep 2
  adb shell input swipe 540 1700 540 500 400; sleep 2
  tapon "Continuer avec"; sleep 4
  authorize
}

# 1. Nouveau joueur : accueil, puis les cinq étapes.
install; prefs ""; adb logcat -c
start
nouveau Nina
shot 1_etape1; dump e1; check e1.xml 'guide_step" value="0"'
tapon "Suivant"; sleep 5; shot 1_etape2
tapon "Suivant"; sleep 5; shot 1_etape3; dump e3; check e3.xml 'guide_step" value="2"'
# Fermée en plein guide : il reprend là où il en était.
adb shell am force-stop $PKG; start; shot 2_reprise
tapon "Suivant"; sleep 5; shot 2_etape4
adb shell input keyevent 4; sleep 5; shot 2_retour_etape3
tapon "Boutique"; sleep 5; shot 2_onglet_etape4
tapon "Suivant"; sleep 6; shot 2_etape5
tapon "C’est parti"; sleep 3; sleep 1; shot 2_fin; dump fin; absent fin.xml guide_step
adb shell am force-stop $PKG; start; shot 2_relance

# 2. Réinstallation : la progression revient, sans guide, même si un pseudo est retapé avant.
adb shell input keyevent 3; sleep 6
adb uninstall $PKG; install; prefs ""
start
tapon "Ton pseudo"; sleep 2; adb shell input text Autre; adb shell input keyevent 66; sleep 5
dump retape; check retape.xml 'guide_step" value="0"'
authorize; shot 3_restaure; dump restaure
check restaure.xml 'player_pseudo">Nina<'
absent restaure.xml guide_step

# 3. Petit écran (360 × 640 dp) : relancé depuis le Profil.
adb shell wm size 720x1280; adb shell wm density 320; sleep 5
adb shell am force-stop $PKG; start
tapon "Profil"; sleep 4
for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18; do adb shell input swipe 360 950 360 250 200; done; sleep 2
shot 4_profil
tapon "Revoir le guide"; sleep 5
for i in 1 2 3 4; do shot 4_petit$i; tapon "Suivant"; sleep 5; done
shot 4_petit5
adb shell input keyevent 4; sleep 5; tapon "Passer"; sleep 3; shot 4_passe; dump passe; absent passe.xml guide_step
adb shell wm size reset; adb shell wm density reset

adb logcat -d > $OUT/logcat.txt
kill $MOCK $PHPD
if grep -A40 "AndroidRuntime: Process: $PKG" $OUT/logcat.txt || grep "ANR in $PKG" $OUT/logcat.txt; then FAILED=1; fi
exit $FAILED
