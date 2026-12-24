#!/bin/sh
# Réinstallation : une ancienne version déjà jouée est mise à jour, désinstallée puis réinstallée ;
# la connexion Strava doit rendre pseudo, compagnon, éclats, objets et toutes les sorties.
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

# 1. Ancienne version déjà jouée, avec une sortie de plus de 30 jours, mise à jour vers celle-ci.
install
KEY=$(printf 'a%.0s' 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20 21 22 23 24 25 26 27 28 29 30 31 32)
TAG=$(curl -s -X POST -d "{\"key\":\"$KEY\",\"pseudo\":\"Yannick\",\"species\":\"coureur_trail\"}" 'http://127.0.0.1:8766/strava.php?r=player' | sed 's/.*"tag":"\([^"]*\)".*/\1/')
OLD=$(( $(date +%s) - 80 * 86400 ))
prefs "<string name=\"species\">boreal</string><set name=\"owned_species\"><string>boreal</string></set><string name=\"strava\">AUTHORIZED</string>
<string name=\"strava_refresh\">ref</string><long name=\"strava_athlete\" value=\"42\" /><string name=\"strava_name\">Yannick</string>
<string name=\"strava_runs\">9008;$OLD;Run;42.20;210;14348;0</string>
<string name=\"player_key\">$KEY</string><string name=\"player_pseudo\">Yannick</string><string name=\"player_tag\">$TAG</string>
<int name=\"shards\" value=\"640\" /><set name=\"owned\"><string>hat_viking</string></set><string name=\"eq_CHAPEAU\">hat_viking</string>
<set name=\"challenges_claimed\"><string>mois40:$(date +%Y)-$(date +%-m)</string></set>"
start
shot 1_avant_accueil
adb shell am start -n $PKG/.MainActivity --ei kilomorph.tab 4; sleep 6
shot 1_avant_profil
adb shell input keyevent 3; sleep 5
dump avant
php -r '$r = (new PDO("sqlite:" . $argv[1]))->query("select athlete_id, player_id, data from kilomorph_progress")->fetch(PDO::FETCH_ASSOC); echo json_encode($r);' $OUT/db.sqlite > $OUT/sauvegarde.json
cat $OUT/sauvegarde.json
check sauvegarde.json 'shards.*:640'
check sauvegarde.json 'hat_viking'

# 2. Désinstallation, réinstallation : premier écran, puis connexion Strava.
adb uninstall $PKG
install
prefs ""
adb logcat -c
start
shot 2_premier_ecran
dump neuf
if grep -q player_pseudo $OUT/neuf.xml; then echo "ÉCHEC : l'app n'est pas neuve"; FAILED=1; fi
authorize
shot 3_retour_accueil
adb shell am start -n $PKG/.MainActivity --ei kilomorph.tab 4; sleep 6
shot 3_retour_profil
adb shell input keyevent 3; sleep 5
dump apres
check apres.xml "player_pseudo\">Yannick<"
check apres.xml "player_tag\">$TAG<"
check apres.xml 'name="species">boreal<'
check apres.xml '<string>boreal</string>'
check apres.xml 'name="shards" value="640"'
check apres.xml 'eq_CHAPEAU">hat_viking<'
check apres.xml 'mois40:'
check apres.xml '9008;'
check apres.xml '9005;'

# 3. L'app relancée garde tout.
adb shell am force-stop $PKG
start
shot 4_relance
adb logcat -d > $OUT/logcat.txt
grep -E "FATAL|AndroidRuntime|StravaSync|Progress" $OUT/logcat.txt | head -40
if grep -q "FATAL EXCEPTION" $OUT/logcat.txt; then FAILED=1; fi
kill $MOCK $PHPD
exit $FAILED
