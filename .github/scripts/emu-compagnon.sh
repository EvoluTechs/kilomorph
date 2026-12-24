#!/bin/sh
# Compagnon de saison : route pas finie, route finie (accueil, enregistrement), saison suivante
# (compagnon gagné mais pas encore accueilli), boutique, puis les quatre compagnons en vrai (GOD mode).
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.evolutechs.kilomorph
OUT=$PWD/emu-out
FAILED=0
mkdir -p $OUT
adb root; sleep 3; adb wait-for-device
adb shell settings put global hide_error_dialogs 1
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher || true
adb shell settings put global auto_time 0
adb shell settings put global auto_time_zone 0
adb shell cmd alarm set-timezone Europe/Paris || adb shell setprop persist.sys.timezone Europe/Paris
adb install -r $APK
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
sleep 15
fail() { echo "ECHEC : $1"; FAILED=1; }
shot() { adb exec-out screencap -p > $OUT/$1.png; }
up() { adb shell input swipe 1060 1800 1060 ${1:-600} 900; sleep 2; }
clock() { adb shell "TZ=Europe/Paris date $1"; adb shell am broadcast -a android.intent.action.TIME_SET > /dev/null; }
# start <compagnon> <préférences> <options d'ouverture>
start() {
  adb shell am force-stop $PKG
  cat > $OUT/p.xml <<XML
<?xml version="1.0" encoding="utf-8" standalone="yes" ?>
<map>
<string name="species">$1</string>
<string name="pseudo">Testeur</string>
<string name="strava">DEMO</string><boolean name="debug_demo" value="true" />
$2
</map>
XML
  adb push $OUT/p.xml /data/local/tmp/p.xml
  adb shell chmod 644 /data/local/tmp/p.xml
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat /data/local/tmp/p.xml > shared_prefs/kilomorph.xml'"
  adb shell am start -n $PKG/.MainActivity $3
  sleep 11
}
dump() { adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb shell cat /sdcard/ui.xml > $OUT/ui.xml; }
sees() { dump; grep -q "$1" $OUT/ui.xml || fail "« $1 » pas affiché"; }
hides() { dump; if grep -q "$1" $OUT/ui.xml; then fail "« $1 » affiché"; fi; }
tap() {
  dump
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
saved() {
  sleep 1
  adb shell run-as $PKG cat shared_prefs/kilomorph.xml > $OUT/$1.xml
  if [ "$3" = absent ]; then grep -q "$2" $OUT/$1.xml && fail "$2 présent ($1)"; else grep -q "$2" $OUT/$1.xml || fail "$2 absent ($1)"; fi
}
# courses <semaines> : par semaine à partir du 28 décembre 2026, lundi et samedi à 7 h, mercredi et dimanche à 20 h 30.
courses() { python3 - "$1" <<'PY'
import datetime as d, sys
z = d.timezone(d.timedelta(hours=1)); t = []
for w in range(int(sys.argv[1])):
    for day, h, m in ((0, 7, 0), (2, 20, 30), (5, 7, 0), (6, 20, 30)):
        t.append(int(d.datetime(2026, 12, 28, h, m, tzinfo=z).timestamp()) + (w * 7 + day) * 86400)
print('<string name="demo_runs3">' + ','.join(['13.0;200;540'] * len(t)) + '</string><string name="demo_times">' + ','.join(map(str, t)) + '</string>')
PY
}
TOUT=$(courses 6); PEU=$(courses 2)
adb logcat -c

# 1. Route pas finie : ce qu'il reste à faire, rien à accueillir.
clock 021512002027
start coureuse_trail "$PEU" "--ei kilomorph.tab 1"; tap Saison; sleep 9; for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16; do adb shell input swipe 1060 700 1060 1900 150; sleep 1; done; sees "Encore"; hides "Accueillir"; shot 01_route_en_cours

# 2. Route finie : accueil du renard, enregistré comme compagnon possédé et choisi.
start coureuse_trail "$TOUT" "--ei kilomorph.tab 1"; tap Saison; sleep 9; shot 02_bout_de_route
adb shell "screenrecord --time-limit 9 --bit-rate 8000000 /sdcard/v.mp4" & R=$!
sleep 1; tap "Accueillir Boréal"; shot 04_bienvenue; wait $R; adb pull /sdcard/v.mp4 $OUT/bienvenue.mp4
saved gagne '<string>boreal</string>'; saved gagne2 'name="species">boreal'
tap "Courir avec"; sleep 2; for i in 1 2 3 4; do up; done; sees "Il est avec toi"; shot 05_avec_toi
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity; sleep 11; shot 06_accueil_renard
saved relance 'name="species">boreal'

# 3. Saison suivante, dans l'autre mode : le renard gagné attend toujours, la lapine est à gagner.
clock 030212002027
start coureuse_trail "$TOUT<boolean name=\"perf\" value=\"true\" />" "--ei kilomorph.tab 1"; tap Saison; sleep 7; sees "Accueillir Boréal"; sees "Pétale"; shot 07_saison_suivante
tap "Accueillir Boréal"; saved tard '<string>boreal</string>'

# 4. Boutique : jamais en vente, le bouton mène à la route.
start coureuse_trail "$PEU" "--ei kilomorph.tab 3"
adb shell am start -n $PKG/.MainActivity > /dev/null; sleep 1
for i in 1 2 3 4 5 6 7; do dump; grep -q 'text="Compagnons"' $OUT/ui.xml && break; adb shell input swipe 900 1000 200 1000 300; sleep 1; done
tap "Compagnons"; sleep 2; shot 08_boutique; tap "Tout voir"
for i in 1 2 3 4 5 6; do dump; grep -q 'text="Boréal"' $OUT/ui.xml && break; up 1200; done
tap "Boréal"; sleep 3; shot 09_boutique_renard; saved boutique 'owned_species' absent
tap "Voir la route"; sleep 9; for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16; do adb shell input swipe 1060 700 1060 1900 150; sleep 1; done; sees "Compagnon de saison"; shot 10_route_depuis_boutique

# 5. Les quatre : accueil avec chapeau, puis en balade (course).
GOD='<boolean name="god_mode" value="true" />'
for s in boreal petale solal noisette; do
  start $s "$PEU$GOD<string name=\"eq_CHAPEAU\">hat_bonnet_rouge</string>" ""; shot 20_${s}_accueil
  start $s "$PEU$GOD" "--ez kilomorph.replay true"
  adb shell "screenrecord --time-limit 5 --bit-rate 8000000 /sdcard/v.mp4"; adb pull /sdcard/v.mp4 $OUT/$s.mp4; shot 21_${s}_balade
done
start solal "$PEU$GOD" "--ei kilomorph.tab 2"; shot 30_compagnon; up; up; shot 31_mes_compagnons

# 6. Petit écran, texte agrandi.
clock 021512002027
adb shell wm size 720x1280; adb shell wm density 320; adb shell settings put system font_scale 1.3
start coureuse_trail "$TOUT" "--ei kilomorph.tab 1"; tap Saison; sleep 9; up 900; shot 40_petit_ecran; tap "Accueillir"; sleep 2; shot 41_petit_bienvenue
adb shell wm size reset; adb shell wm density reset; adb shell settings put system font_scale 1.0

adb logcat -d > $OUT/logcat.txt
if grep -E "Process: $PKG|ANR in $PKG" $OUT/logcat.txt; then FAILED=1; fi
exit $FAILED
