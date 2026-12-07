#!/bin/sh
# Lance la balade de fin de course dans l'émulateur, prend des captures et le logcat.
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.evolutechs.kilomorph
OUT=emu-out
mkdir -p $OUT
adb install -r $APK
# Pas de fenêtre système « … isn't responding » par-dessus les captures (lanceur lent sur l'émulateur).
adb shell settings put global hide_error_dialogs 1
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher || true
nodialog() { adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1; }
# Profil déjà configuré (compagnon choisi, mode démo, deux courses : 8 km puis 10 km).
prefs() {
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && printf \"%s\" \"<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\" standalone=\\\"yes\\\" ?><map><string name=\\\"species\\\">$1</string><string name=\\\"strava\\\">DEMO</string><string name=\\\"demo_runs3\\\">8.0;60;330,10.0;140;315</string>$2</map>\" > shared_prefs/kilomorph.xml && cat shared_prefs/kilomorph.xml'"
}
# Cosmétiques portés : eq <chapeau> <aura> <île> <célébration>.
eq() {
  echo "<string name=\\\"eq_CHAPEAU\\\">$1</string><string name=\\\"eq_AURA\\\">$2</string><string name=\\\"eq_ILE\\\">$3</string><string name=\\\"eq_EMOTE\\\">$4</string>"
}
home() {
  prefs $1 "$2"
  adb shell am force-stop $PKG
  adb shell am start -n $PKG/.MainActivity
  sleep 9
  nodialog
  adb exec-out screencap -p > $OUT/accueil_$1_a.png
  sleep 2
  adb exec-out screencap -p > $OUT/accueil_$1_b.png
}
run() {
  name=$1; km=$2; xp=$3
  adb shell am force-stop $PKG
  adb shell am start -n $PKG/.MainActivity
  sleep 8
  nodialog
  adb logcat -c
  adb shell "screenrecord --time-limit 16 --size 540x1200 --bit-rate 3000000 /sdcard/${name}.mp4" &
  adb shell am start -n $PKG/.MainActivity --ed kilomorph.walk_km $km --ei kilomorph.walk_xp $xp
  t=0
  for s in 2 4 4 3 1 1 1 1 1 1 2 2 3 5; do
    sleep $s; t=$((t+s))
    adb exec-out screencap -p > $OUT/${name}_$(printf %02d $t)s.png
  done
  adb pull /sdcard/${name}.mp4 $OUT/${name}.mp4 || true
  adb logcat -d > $OUT/${name}_logcat.txt
  grep -E "FATAL|AndroidRuntime|kilomorph|GLThread|Exception" $OUT/${name}_logcat.txt | head -80
}
# Grand Voyage : accueil et carte dans plusieurs biomes (décalage de km de test).
off() { echo "<string name=\\\"demo_offset_km\\\">$1</string>"; }
home raton "$(eq hat_haut_forme_violet aura_royale ile_fee emote_salto)"
home esprit "$(eq hat_bonnet_vert aura_foret ile_automne emote_supersaut)$(off 3600)"
adb shell am start -n $PKG/.MainActivity --ez kilomorph.journey true; sleep 4; nodialog
adb exec-out screencap -p > $OUT/carte_toundra.png
adb shell input swipe 540 1900 540 500 400; sleep 2
adb exec-out screencap -p > $OUT/carte_toundra_bas.png
adb shell input swipe 540 1900 540 500 400; sleep 2
adb exec-out screencap -p > $OUT/carte_toundra_fin.png
# Balades : une par biome ; certaines franchissent l'entrée d'un nouveau biome.
prefs raton "$(eq hat_haut_forme_violet aura_royale ile_fee emote_salto)$(off -181.4)"; run brumes_entree 10.0 1000
prefs taureau "$(eq hat_cornes aura_braise ile_volcan emote_toupie)$(off 163.6)"; run automne 10.0 1000
prefs dragonnet "$(eq hat_couronne_givre aura_arcenciel ile_nuit emote_toupie)$(off 467.6)"; run desert_entree 10.0 1000
prefs robot "$(eq hat_fete_bleu aura_givre ile_hiver emote_danse)$(off 1263.6)"; run canyon 10.0 1000
prefs esprit "$(eq hat_bonnet_vert aura_foret ile_automne emote_supersaut)$(off 2263.6)"; run jungle 10.0 1000
prefs poupee "$(eq hat_noel aura_givre ile_hiver emote_salto)$(off 3168.6)"; run toundra_entree 10.0 1000
prefs faucheuse "$(eq hat_haut_forme aura_arcenciel ile_desert emote_supersaut)$(off 5263.6)"; run volcan 10.0 1000
prefs citrouille "$(eq hat_sorciere aura_neon ile_nuit emote_toupie)$(off 6963.6)"; run cimes 10.0 1000
exit 0
