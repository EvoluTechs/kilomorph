#!/bin/sh
# Onglet Défis dans l'émulateur : Solo (à faire, récupérer, « Défi réalisé »), puis la route de la
# Saison sans et avec le Passe, en Découverte et en Performance.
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
# Couper le lanceur relance l'interface système : sans attendre, la barre d'état revient en cours
# de test, décale l'écran et les touches tombent à côté.
sleep 25
shot() { adb exec-out screencap -p > $OUT/$1.png; }
up() { adb shell input swipe 540 1800 540 ${1:-500} 900; sleep 2; }
# start <préférences en plus> : app relancée sur l'onglet Défis, mode démo.
start() {
  adb shell am force-stop $PKG
  cat > $OUT/p.xml <<XML
<?xml version="1.0" encoding="utf-8" standalone="yes" ?>
<map>
<string name="species">coureuse_route</string>
<string name="strava">DEMO</string>
<boolean name="debug_demo" value="true" />
<string name="demo_runs3">8.0;60;330,10.0;140;315,13.0;160;300</string>
$1
</map>
XML
  adb push $OUT/p.xml /data/local/tmp/p.xml
  adb shell chmod 644 /data/local/tmp/p.xml
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat /data/local/tmp/p.xml > shared_prefs/kilomorph.xml'"
  adb shell am start -n $PKG/.MainActivity --ei kilomorph.tab 1
  sleep 10
}
# tap <début du texte> : touche le premier élément dont le texte commence ainsi.
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > $OUT/ui.xml
  xy=$(python3 - "$OUT/ui.xml" "$1" <<'PY'
import re, sys
for n in re.findall(r'<node [^>]*>', open(sys.argv[1]).read()):
    t = re.search(r' text="([^"]*)"', n)
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
    if t and b and t[1].startswith(sys.argv[2]):
        print((int(b[1]) + int(b[3])) // 2, (int(b[2]) + int(b[4])) // 2)
        break
PY
)
  if [ -z "$xy" ]; then echo "ECHEC : « $1 » introuvable"; FAILED=1; else adb shell input tap $xy; sleep 2; fi
}
road() {
  tap Saison
  shot $1_1
  for i in 2 3 4 5 6 7; do up; shot $1_$i; done
}
D=$(date -d '-3 days' +%F); W=$(date -d '-7 days' +%G-W%-V); M=$(date -d "$(date +%Y-%m-15) -1 month" +%Y-%-m)
PAST="<set name=\"challenges_claimed\"><string>jour3:$D</string><string>jourmin:$D</string><string>sem2:$W</string><string>semdplus:$W</string><string>mois40:$M</string></set>"
adb logcat -c
start "$PAST"
shot solo_1_a_faire
sleep 5
tap Récupérer; shot solo_2_recupere
# Fichier intermédiaire : dans un tube, « adb shell date » avalerait l'entrée de grep.
TODAY=$(adb shell date +%F | tr -d '\r')
adb shell run-as $PKG cat shared_prefs/kilomorph.xml > $OUT/prefs_recupere.xml
grep -q "jour3:$TODAY" $OUT/prefs_recupere.xml || { echo "ECHEC : défi non enregistré"; FAILED=1; }
sleep 3
tap "Défi réalisé"; shot solo_3_realise
up; shot solo_4_realise_bas
road saison
start "<boolean name=\"perf\" value=\"true\" /><boolean name=\"debug_pass\" value=\"true\" />"
road passe
adb shell run-as $PKG cat shared_prefs/kilomorph.xml > $OUT/prefs.xml
adb logcat -d > $OUT/logcat.txt
if grep -E "Process: $PKG|ANR in $PKG" $OUT/logcat.txt; then FAILED=1; fi
exit $FAILED
