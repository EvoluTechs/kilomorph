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
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && printf \"%s\" \"<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\" standalone=\\\"yes\\\" ?><map><string name=\\\"species\\\">$1</string><string name=\\\"strava\\\">DEMO</string><string name=\\\"demo_runs3\\\">${3:-8.0;60;330,10.0;140;315}</string>$2</map>\" > shared_prefs/kilomorph.xml && cat shared_prefs/kilomorph.xml'"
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
off() { echo "<string name=\\\"demo_offset_km\\\">$1</string>"; }
# Accueil : compagnon en grand, jauges verticales à droite (deux formes différentes).
home raton "$(eq hat_haut_forme_violet aura_royale ile_fee emote_salto)"
prefs dragonnet "$(eq hat_couronne_givre aura_arcenciel ile_nuit emote_toupie)" "12.0;200;300,7.0;80;340"
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity; sleep 9; nodialog
adb exec-out screencap -p > $OUT/accueil_dragonnet_baisse.png
home taureau "$(eq hat_cornes aura_braise ile_volcan emote_toupie)"
prefs raton "$(eq hat_haut_forme_violet aura_royale ile_fee emote_salto)$(off -200)"; run prairie 10.0 1000
# Continuité : la course suivante (+10 km) repart de l'arrivée de la précédente ; puis une course courte.
prefs raton "$(eq hat_haut_forme_violet aura_royale ile_fee emote_salto)$(off -190)"; run suite 10.0 1000
prefs raton "$(eq hat_haut_forme_violet aura_royale ile_fee emote_salto)$(off -187)"; run court 3.0 300
# Décors des autres biomes (km au total ≈ 236 + décalage).
prefs taureau "" ; run lacs 10.0 1000
prefs taureau "$(off 1100)"; run canyon 10.0 1000
prefs taureau "$(off 3300)"; run toundra 10.0 1000
prefs taureau "$(off 4900)"; run feu 10.0 1000
prefs taureau "$(off 7000)"; run cimes 10.0 1000
# Version alpha (R8, signée autrement, non débogable) : installation propre, l'app démarre.
REL=app/build/outputs/apk/release/app-release.apk
if [ -f $REL ]; then
  adb uninstall $PKG
  adb install $REL
  adb logcat -c
  adb shell am start -n $PKG/.MainActivity; sleep 12; nodialog
  adb exec-out screencap -p > $OUT/alpha_demarrage.png
  adb shell input swipe 540 1700 540 700 400; sleep 3
  adb exec-out screencap -p > $OUT/alpha_demarrage_bas.png
  adb logcat -d > $OUT/alpha_logcat.txt
  grep -E "FATAL|AndroidRuntime" $OUT/alpha_logcat.txt | head -40
fi
exit 0
