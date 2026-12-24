#!/bin/sh
# Îles flottantes dans l'émulateur : accueil sur plusieurs îles, familier et déco, onglet Compagnon, étal des îles, vidéo.
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.evolutechs.kilomorph
OUT=emu-out
mkdir -p $OUT
adb install -r $APK
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell settings put global hide_error_dialogs 1
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher || true
# start <compagnon> <île> <familier> <déco> <onglet> [rayon] : mode GOD, tout est prêté.
e() { [ -z "$2" ] || echo "<string name=\"$1\">$2</string>"; }
start() {
  cat > $OUT/p.xml <<XML
<?xml version="1.0" encoding="utf-8" standalone="yes" ?>
<map>
<string name="species">$1</string>
<string name="strava">DEMO</string>
<boolean name="debug_demo" value="true" />
<boolean name="god_mode" value="true" />
<int name="shards" value="3000" />
$(e eq_ILE "$2")
$(e eq_FAMILIER "$3")
$(e eq_DECO "$4")
</map>
XML
  adb push $OUT/p.xml /data/local/tmp/p.xml
  adb shell chmod 644 /data/local/tmp/p.xml
  adb shell am force-stop $PKG
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cat /data/local/tmp/p.xml > shared_prefs/kilomorph.xml'"
  adb shell am start -n $PKG/.MainActivity --ei kilomorph.tab $5 ${6:+--es kilomorph.shop $6}; sleep 10
}
shot() { adb exec-out screencap -p > $OUT/$1.png; }
start coureuse_route "" "" "" 0; sleep 10; start coureuse_route "" "" "" 0; sleep 5; shot accueil_base
start coureur_trail ile_sanctuaire pet_chien deco_puits 0; shot accueil_sanctuaire
start coureuse_trail ile_cite "" "" 0; shot accueil_cite
start taureau ile_volcan pet_trex "" 0; shot accueil_volcan_taureau
start coureur_route ile_sakura "" deco_banc 0; shot accueil_sakura
start coureuse_route ile_archipel "" "" 2; shot compagnon_archipel
start coureuse_route ile_miel "" "" 3 ILE; shot boutique_a
# Essayer d'autres îles d'un toucher (l'étal est déplié en grille), puis parcourir la grille.
adb shell input tap 250 1500; sleep 0.4; shot boutique_essai_a; sleep 2; shot boutique_essai_b
adb shell input swipe 1060 1900 1060 1100 600; sleep 3; shot boutique_b
adb shell input tap 540 1700; sleep 3; shot boutique_essai_c
adb shell input swipe 1060 1900 1060 1100 600; sleep 3; shot boutique_c
adb shell input swipe 1060 1900 1060 1100 600; sleep 3; shot boutique_d
start coureuse_route ile_cascades "" "" 0
adb shell "screenrecord --time-limit 10 --bit-rate 10000000 /sdcard/v.mp4" & R=$!
sleep 1; adb shell input swipe 300 1000 800 1000 700; wait $R; adb pull /sdcard/v.mp4 $OUT/iles.mp4
adb logcat -d > $OUT/logcat.txt
grep -E "KilomorphThumbs|Kilomorph3D" $OUT/logcat.txt | head -40
grep -A 12 "FATAL EXCEPTION" $OUT/logcat.txt
if grep -A 2 "FATAL EXCEPTION" $OUT/logcat.txt | grep "Process: $PKG" || grep "ANR in $PKG" $OUT/logcat.txt; then exit 1; fi
exit 0
