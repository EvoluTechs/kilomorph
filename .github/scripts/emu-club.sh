#!/bin/sh
# Kilomorph Club dans l'émulateur : sans le Club (Expédition offerte, route à deux lots, studio et
# partage), avec le Club (Expédition en cours, balade dans son biome, arrivée, lots), joker de série.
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

# 1. Sans le Club. Un ancien objet du Passe porté sans être gagné ne doit plus s'afficher.
start "$DEMO$RUNS<string name=\"eq_ILE\">ile_aurore</string>" ""
shot 01_accueil; up 900; shot 02_accueil_expedition
start "$DEMO$RUNS" "--es kilomorph.club club"; shot 03_club_a; up; shot 03_club_b; up; shot 03_club_c
start "$DEMO$RUNS" "--es kilomorph.club expeditions"; shot 04_expeditions_a; up; shot 04_expeditions_b; up; shot 04_expeditions_c
start "$DEMO$RUNS" "--es kilomorph.club expeditions"; tap "Partir"; shot 05_depart; saved depart "expon:[0-9]*:desert"
start "$DEMO$RUNS" "--ei kilomorph.tab 1"; tap Saison; shot 06_route_a; up; shot 06_route_b; up; shot 06_route_c
start "$DEMO$RUNS" "--es kilomorph.club studio"; shot 07_studio; up 1200; shot 07_studio_paysages
start "$DEMO$RUNS" "--ei kilomorph.tab 3 --es kilomorph.shop DECO"; shot 08_boutique_deco

# 2. Avec le Club : Expédition du volcan partie avant les 3 courses (39 km sur 42).
EXP="<set name=\"challenges_claimed\"><string>expon:$((NOW-10000)):volcan</string></set>"
start "$DEMO$RUNS$CLUB$EXP" ""; up 900; shot 10_accueil_en_route
start "$DEMO$RUNS$CLUB$EXP" "--es kilomorph.club expeditions"; shot 11_en_route_a; up; shot 11_en_route_b
start "$DEMO$RUNS$CLUB$EXP" "--ez kilomorph.replay true" 9; shot 12_balade_volcan; sleep 16; shot 12_balade_recap
start "$DEMO$RUNS$CLUB<set name=\"challenges_claimed\"><string>expon:$((NOW-10000)):desert</string><string>expdone:volcan</string></set>" "--es kilomorph.club club"
shot 13_club_actif; tap "Tout récupérer"; shot 13_club_lots; saved lots "club:saison"
tap "Récupérer 300"; saved mois "clubmois:"
# Arrivée : 39 km + une sortie de 10 km datée de maintenant.
RUNS4=$(echo "$RUNS" | sed "s/13.0;160;300/13.0;160;300,10.0;50;320/; s/$((NOW-3000))/$((NOW-3000)),$((NOW-1000))/")
start "$DEMO$RUNS4$CLUB$EXP" "--ez kilomorph.replay true" 25; shot 14_arrivee_recap
start "$DEMO$RUNS4$CLUB$EXP" "--es kilomorph.club expeditions"; shot 15_arrivee; tap "Récupérer le trophée"; shot 16_trophee
saved trophee "expdone:volcan"; saved trophee2 "trophee_volcan"; saved trophee3 "expon:" absent
tap "Garder un souvenir"; sleep 6; shot 17_studio_trophee
tap "Partager la photo"; sleep 5; shot 18_partage
adb exec-out run-as $PKG cat cache/share/kilomorph.png > $OUT/19_photo_partagee.png
[ "$(wc -c < $OUT/19_photo_partagee.png)" -gt 50000 ] || fail "photo partagée vide"
adb shell input keyevent 4; sleep 1
start "$DEMO$RUNS4$CLUB<set name=\"owned\"><string>trophee_volcan</string><string>trophee_cimes</string></set><string name=\"eq_DECO\">trophee_cimes</string>" ""; shot 20_accueil_trophee

# 3. Joker : sorties cette semaine, il y a 2 et 3 semaines ; la semaine passée est manquée.
W=604800
REAL="<string name=\"strava\">AUTHORIZED</string><string name=\"strava_refresh\">x</string><string name=\"strava_access\">x</string><long name=\"strava_expires\" value=\"$((NOW+90000))\" /><long name=\"strava_last_sync\" value=\"${NOW}000\" /><string name=\"debug_server\">http://127.0.0.1:9</string><string name=\"debug_strava_api\">http://127.0.0.1:9</string><string name=\"strava_runs\">1;$((NOW-3*W));Run;5.00;20;1800;0
2;$((NOW-2*W));Run;5.00;20;1800;0
3;$((NOW-60));Run;5.00;20;1800;0</string>"
start "$REAL" ""; up 900; shot 30_serie_sans_joker
start "$REAL" "--es kilomorph.club club"; up; up; up; tap "Version de test"; saved joker "joker:s[0-9]"; shot 31_club_active
adb shell input keyevent 4; sleep 2; up 900; shot 32_serie_avec_joker

# 3 bis. GOD mode (préférence posée directement, le code reste secret) : tout est ouvert, puis rendu.
GOD='<boolean name="god_mode" value="true" />'
start "$REAL$GOD<string name=\"eq_CHAPEAU\">hat_couronne_givre</string>" ""; shot 33_god_accueil
start "$REAL$GOD" "--es kilomorph.club club"; shot 34_god_club
start "$REAL$GOD" "--es kilomorph.club expeditions"; up; up; shot 35_god_expeditions
start "$REAL$GOD" "--ei kilomorph.tab 3 --es kilomorph.shop CHAPEAU"; shot 36_god_boutique
start "$REAL$GOD" "--ei kilomorph.tab 2"; up; shot 37_god_compagnons; tap "Citrouille"; saved god_choix 'name="species">citrouille'; saved god_choix2 'name="owned_species"' absent
# On quitte le GOD mode avec ce compagnon prêté : le vrai revient.
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity --ei kilomorph.tab 4; sleep 10
up 300; up 300; up 300; up 300; up 300; shot 38_god_profil; tap "Désactiver le GOD mode"
saved god_fin 'name="god_mode" value="false"'; saved god_fin2 'name="species">coureuse_trail'

# 4. Petit écran.
adb shell wm size 720x1280; adb shell wm density 320
start "$DEMO$RUNS" "--es kilomorph.club club"; shot 40_petit_club
start "$DEMO$RUNS" "--es kilomorph.club studio"; shot 41_petit_studio
start "$DEMO$RUNS" "--ei kilomorph.tab 1"; tap Saison; adb shell input swipe 700 1100 700 400 900; sleep 2; shot 42_petite_route
adb shell wm size reset; adb shell wm density reset

adb logcat -d > $OUT/logcat.txt
grep -A 14 "FATAL EXCEPTION" $OUT/logcat.txt
if grep -E "Process: $PKG|ANR in $PKG" $OUT/logcat.txt; then FAILED=1; fi
exit $FAILED
