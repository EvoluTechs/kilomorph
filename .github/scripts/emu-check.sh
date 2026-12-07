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
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && printf \"%s\" \"<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\" standalone=\\\"yes\\\" ?><map><string name=\\\"species\\\">$1</string><string name=\\\"strava\\\">DEMO</string><string name=\\\"demo_runs3\\\">8.0;60;330,10.0;140;315</string></map>\" > shared_prefs/kilomorph.xml && cat shared_prefs/kilomorph.xml'"
}
home() {
  prefs $1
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
  adb shell am start -n $PKG/.MainActivity --ed kilomorph.walk_km $km --ei kilomorph.walk_xp $xp
  t=0
  for s in 2 4 4 3 1 1 1 1 1 1 2 2 3 5; do
    sleep $s; t=$((t+s))
    adb exec-out screencap -p > $OUT/${name}_$(printf %02d $t)s.png
  done
  adb logcat -d > $OUT/${name}_logcat.txt
  grep -E "FATAL|AndroidRuntime|kilomorph|GLThread|Exception" $OUT/${name}_logcat.txt | head -80
}
for sp in citrouille raton squelette robot taureau esprit poupee fantome faucheuse dragonnet; do home $sp; done
# Onglet Compagnon (jauges), deux glissements vers la gauche.
adb shell input swipe 900 1200 150 1200 300; sleep 2
adb shell input swipe 900 1200 150 1200 300; sleep 3
adb exec-out screencap -p > $OUT/compagnon_jauges.png
adb shell input swipe 540 1800 540 600 400; sleep 2
adb exec-out screencap -p > $OUT/compagnon_jauges_bas.png
for sp in raton taureau esprit dragonnet fantome; do prefs $sp; run $sp 10.0 1000; done
exit 0
