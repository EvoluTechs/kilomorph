#!/bin/sh
# Lance la balade de fin de course dans l'émulateur, prend des captures et le logcat.
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.evolutechs.kilomorph
OUT=emu-out
mkdir -p $OUT
adb install -r $APK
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
  adb exec-out screencap -p > $OUT/accueil_$1_a.png
  sleep 2
  adb exec-out screencap -p > $OUT/accueil_$1_b.png
}
run() {
  name=$1; km=$2; xp=$3
  adb shell am force-stop $PKG
  adb shell am start -n $PKG/.MainActivity
  sleep 8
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
home citrouille "$(eq hat_sorciere aura_neon ile_nuit emote_toupie)"
home raton "$(eq hat_bonnet_rouge aura_givre ile_hiver emote_danse)"
home squelette "$(eq hat_couronne aura_royale ile_fee emote_salto)"
home robot "$(eq hat_helice aura_foret ile_automne emote_supersaut)"
home taureau "$(eq hat_viking aura_braise ile_volcan emote_toupie)"
home esprit "$(eq hat_fleurs aura_foret ile_automne emote_danse)"
home poupee "$(eq hat_noel aura_givre ile_hiver emote_salto)"
home fantome "$(eq hat_aureole aura_ombre ile_nuit emote_toupie)"
home faucheuse "$(eq hat_haut_forme aura_arcenciel ile_desert emote_supersaut)"
home dragonnet "$(eq hat_fete_rose aura_neon ile_fee emote_salto)"
# Onglet Compagnon (jauges), deux glissements vers la gauche.
adb shell input swipe 900 1200 150 1200 300; sleep 2
adb shell input swipe 900 1200 150 1200 300; sleep 3
adb exec-out screencap -p > $OUT/compagnon_jauges.png
adb shell input swipe 540 1800 540 600 400; sleep 2
adb exec-out screencap -p > $OUT/compagnon_jauges_bas.png
prefs raton "$(eq hat_haut_forme_violet aura_royale ile_fee emote_salto)"; run raton 10.0 1000
prefs taureau "$(eq hat_cornes aura_braise ile_volcan emote_toupie)"; run taureau 10.0 1000
prefs esprit "$(eq hat_bonnet_vert aura_foret ile_automne emote_supersaut)"; run esprit 10.0 1000
prefs robot "$(eq hat_fete_bleu aura_givre ile_hiver emote_danse)"; run robot 10.0 1000
prefs dragonnet "$(eq hat_couronne_givre aura_arcenciel ile_nuit emote_toupie)"; run dragonnet 10.0 1000
exit 0
