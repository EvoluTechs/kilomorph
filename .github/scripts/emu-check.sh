#!/bin/sh
# Lance la balade de fin de course dans l'émulateur, prend des captures et le logcat.
set -x
APK=app/build/outputs/apk/debug/app-debug.apk
PKG=com.evolutechs.kilomorph
OUT=emu-out
mkdir -p $OUT
adb install -r $APK
# Accès aux notifications déjà accordé (sinon la demande du premier lancement couvre les captures).
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
# Pas de fenêtre système « … isn't responding » par-dessus les captures (lanceur lent sur l'émulateur).
adb shell settings put global hide_error_dialogs 1
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher || true
nodialog() { adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1; }
# Profil déjà configuré (compagnon choisi, mode démo, deux courses : 8 km puis 10 km).
prefs() {
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && printf \"%s\" \"<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\" standalone=\\\"yes\\\" ?><map><string name=\\\"species\\\">$1</string><string name=\\\"strava\\\">DEMO</string><boolean name=\\\"debug_demo\\\" value=\\\"true\\\" /><string name=\\\"demo_runs3\\\">${3:-8.0;60;330,10.0;140;315}</string>$2</map>\" > shared_prefs/kilomorph.xml && cat shared_prefs/kilomorph.xml'"
}
# Cosmétiques portés : eq <chapeau> <île> <célébration>.
eq() {
  echo "<string name=\\\"eq_CHAPEAU\\\">$1</string><string name=\\\"eq_ILE\\\">$2</string><string name=\\\"eq_EMOTE\\\">$3</string>"
}
# Écran d'un onglet (0 accueil … 4 profil), rayon de boutique en option ; puis défilement.
tab() {
  adb shell am force-stop $PKG
  adb shell am start -n $PKG/.MainActivity --ei kilomorph.tab $2 ${3:+--es kilomorph.shop $3}
  sleep 9
  nodialog
  adb exec-out screencap -p > $OUT/$1_a.png
  sleep 4
  adb exec-out screencap -p > $OUT/$1_a2.png
  adb shell input swipe 540 1700 540 600 500; sleep 3
  adb exec-out screencap -p > $OUT/$1_b.png
  adb shell input swipe 540 1700 540 600 500; sleep 3
  adb exec-out screencap -p > $OUT/$1_c.png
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
# Familier et déco d'île portés : pd <familier> <déco>.
pd() { echo "<string name=\\\"eq_FAMILIER\\\">$1</string><string name=\\\"eq_DECO\\\">$2</string><set name=\\\"owned\\\"><string>$1</string>${2:+<string>$2</string>}</set>"; }
# Défis et « Revoir ma dernière course » (branche emu/defis) : onglet Défis, Profil, Accueil, balade rejouée.
if [ "${GITHUB_REF_NAME:-}" = "emu/defis" ]; then
  prefs coureuse_route "<boolean name=\\\"god_mode\\\" value=\\\"true\\\" />" "8.0;60;330,10.0;140;315,6.0;30;300"
  tab defis 1
  adb shell input swipe 540 1700 540 600 500; sleep 3
  adb exec-out screencap -p > $OUT/defis_d.png
  adb shell input swipe 540 1700 540 600 500; sleep 3
  adb exec-out screencap -p > $OUT/defis_e.png
  tab profil 4
  tab accueil 0
  adb shell am force-stop $PKG
  adb shell am start -n $PKG/.MainActivity; sleep 8; nodialog
  adb logcat -c
  adb shell am start -n $PKG/.MainActivity --ez kilomorph.replay true
  t=0
  for s in 3 3 4 4 6; do sleep $s; t=$((t+s)); adb exec-out screencap -p > $OUT/revoir_$(printf %02d $t)s.png; done
  adb logcat -d > $OUT/revoir_logcat.txt
  grep -E "FATAL|AndroidRuntime" $OUT/revoir_logcat.txt | head -40
  exit 0
fi
# Familiers en mouvement (branche emu/familiers) : balades avec des familiers d'allures différentes.
if [ "${GITHUB_REF_NAME:-}" = "emu/familiers" ]; then
  prefs coureuse_route "$(pd pet_husky '')$(off -200)"; run fam_husky 10.0 1000
  prefs coureur_trail "$(pd pet_cheval '')$(off -190)"; run fam_cheval 8.0 800
  prefs coureur_route "$(pd pet_dragon '')$(off -180)"; run fam_dragon 6.0 600
  prefs coureuse_trail "$(pd pet_poussin '')$(off -170)"; run fam_poussin 5.0 500
  prefs coureur_route "$(pd pet_trex '')$(off -160)"; run fam_trex 5.0 500
  mkdir -p $OUT/ile
  for p in pet_chien pet_chauvesouris pet_vache; do
    prefs coureur_route "$(eq hat_casquette_rouge '' '')$(pd $p deco_banc)"
    adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity; sleep 8; nodialog
    adb shell "screenrecord --time-limit 8 --size 540x1200 /sdcard/ile_$p.mp4"
    adb pull /sdcard/ile_$p.mp4 $OUT/ile/$p.mp4 || true
  done
  exit 0
fi
# Rendu des 4 coureurs (branches emu/coureurs…) : accueil sans chapeau, puis deux balades.
case "${GITHUB_REF_NAME:-}" in emu/coureurs*)
  for sp in coureuse_route coureuse_trail coureur_route coureur_trail; do home $sp ""; done
  prefs coureuse_route "$(off -200)"; run balade_coureuse 10.0 1000
  prefs coureur_trail "$(off -190)"; run balade_coureur 8.0 800
  exit 0 ;;
esac
# Boutique seule (branche emu/boutique, ou lancement manuel sur une branche claude/…) : rayons familiers, déco, chapeaux, îles ; accueil et balade avec familier.
case "${GITHUB_REF_NAME:-}" in emu/boutique|claude/*) BOUTIQUE=1 ;; esac
if [ -n "${BOUTIQUE:-}" ]; then
  prefs coureuse_route "<boolean name=\\\"god_mode\\\" value=\\\"true\\\" />$(eq hat_sombrero ile_sakura emote_salto)$(pd pet_dragon_or deco_cerisier)"
  tab boutique_familiers 3 FAMILIER
  tab boutique_deco 3 DECO
  tab boutique_chapeaux 3 CHAPEAU
  tab boutique_iles 3 ILE
  tab compagnon 2
  home coureuse_route "$(eq hat_poussin ile_lagon emote_salto)$(pd pet_chien deco_puits)"
  home coureur_trail "$(eq hat_cowboy ile_or emote_danse)$(pd pet_cheval_blanc deco_kiosque)"
  home taureau "$(eq hat_pirate '' '')$(pd pet_trex deco_tresor)"
  mkdir -p $OUT/familiers
  for p in pet_poussin pet_chat pet_alpaga pet_cheval pet_fantome pet_abeille pet_serpent pet_cerf; do
    prefs coureur_route "$(eq hat_casquette_rouge '' '')$(pd $p deco_banc)"
    adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity; sleep 8; nodialog
    adb exec-out screencap -p > $OUT/familiers/$p.png
  done
  prefs coureuse_route "$(eq hat_glace '' emote_salto)$(pd pet_husky '')$(off -200)"; run balade_familier 10.0 1000
  prefs coureur_trail "$(pd pet_dragon '')$(off -190)"; run balade_dragon 6.0 600
  exit 0
fi
# Accueil : les 4 coureurs gratuits (avec et sans chapeau), badges à gauche du compagnon.
if [ "${GITHUB_REF_NAME:-}" != "emu/strava" ]; then
home coureuse_route "$(eq hat_bonnet_rouge ile_fee emote_salto)"
home coureur_trail ""
home coureur_route "$(eq hat_couronne_givre ile_nuit emote_toupie)"
home coureuse_trail "$(eq hat_helice ile_aurore emote_danse)"
fi
# Strava : connexion (retour d'autorisation simulé), import des 30 derniers jours, puis nouvelle
# course trouvée par la vérification de fond, avec sa notification. Faux Strava sur l'hôte (10.0.2.2).
# Vrai serveur OVH : codes promo déployés ? (jeton bidon : 401 strava_token si bonus.php est là, 404 sinon)
{ curl -s -m 20 https://evolutechs.fr/kilomorph/strava.php; echo; curl -s -m 20 -X POST -H 'Content-Type: application/json' -d '{"access_token":"test"}' 'https://evolutechs.fr/kilomorph/strava.php?r=bonus'; echo; } > $OUT/serveur-ovh.txt 2>&1 || true
cat $OUT/serveur-ovh.txt
# GOD mode (préférence posée directement, le code reste secret) : boutique toute débloquée.
prefs coureur_route "<boolean name=\\\"god_mode\\\" value=\\\"true\\\" />"
tab god_boutique 3
# Accueil sans Strava (plus de mode démo) : écran de connexion avec le bouton officiel.
adb shell am force-stop $PKG
adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && printf \"%s\" \"<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\" standalone=\\\"yes\\\" ?><map><string name=\\\"species\\\">coureuse_route</string><string name=\\\"player_pseudo\\\">Yannick</string><string name=\\\"player_tag\\\">Y4N1</string></map>\" > shared_prefs/kilomorph.xml'"
adb shell am start -n $PKG/.MainActivity; sleep 9; nodialog
adb exec-out screencap -p > $OUT/revue_connexion.png
python3 .github/scripts/strava-mock.py $OUT/strava-mock.log &
MOCK=$!
sleep 2
prefs coureuse_route "<string name=\\\"debug_server\\\">http://10.0.2.2:8765/strava.php</string><string name=\\\"debug_strava_api\\\">http://10.0.2.2:8765/api/v3</string>"
adb logcat -c
adb shell am force-stop $PKG
adb shell am start -n $PKG/.MainActivity; sleep 9; nodialog
adb shell "am start -a android.intent.action.VIEW -d 'kilomorph://kilomorph.app/strava?state=&code=test&scope=read,activity:read_all' $PKG"
sleep 4
adb exec-out screencap -p > $OUT/strava_connexion.png
sleep 8; nodialog
adb exec-out screencap -p > $OUT/strava_accueil.png
adb shell input swipe 540 1700 540 600 500; sleep 3
adb exec-out screencap -p > $OUT/strava_accueil_b.png
adb shell am start -n $PKG/.MainActivity --ei kilomorph.tab 4; sleep 6
adb exec-out screencap -p > $OUT/strava_profil.png
# uiautomator : trouve un champ (EDIT = le 1er, EDITLAST = le dernier) ou un texte, et touche-le.
ui() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > $OUT/ui.xml; }
at() { python3 - "$OUT/ui.xml" "$1" <<'PY'
import re, sys
t = open(sys.argv[1]).read(); want = sys.argv[2]
for m in re.finditer(r'<node [^>]*>', t):
    n = m.group(0)
    ok = ('class="android.widget.EditText"' in n) if want.startswith("EDIT") else ('text="%s"' % want in n)
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
    if ok and b:
        hit = "%d %d" % ((int(b[1]) + int(b[3])) // 2, (int(b[2]) + int(b[4])) // 2)
        if want != "EDITLAST": break
else:
    pass
print(hit if 'hit' in dir() else "")
PY
}
tap() { ui; local xy; xy=$(at "$1"); echo "tap $1 : $xy"; [ -n "$xy" ] && adb shell input tap $xy; }
# Code promo : on remonte le champ code promo à l'écran, saisie de BIENVENUE (dernier champ visible).
adb shell input swipe 540 1600 540 1000 400; sleep 2
tap EDITLAST; sleep 1
adb shell input text bienvenue; sleep 1
adb exec-out screencap -p > $OUT/strava_code_saisi.png
adb shell input keyevent 66; sleep 5
adb shell input keyevent 4; sleep 1
adb exec-out screencap -p > $OUT/strava_code_valide.png
# Revue Strava : « Mes dernières sorties » (View on Strava, Powered by Strava).
for i in 1 2 3 4; do adb shell input swipe 540 1800 540 700 500; sleep 2; adb exec-out screencap -p > $OUT/revue_profil_$i.png; done
adb shell input swipe 540 1700 540 600 500; sleep 3
adb exec-out screencap -p > $OUT/strava_profil_b.png
adb shell input swipe 540 1700 540 600 500; sleep 3
adb exec-out screencap -p > $OUT/strava_profil_c.png
adb shell am start -n $PKG/.MainActivity --ei kilomorph.tab 1; sleep 6
adb exec-out screencap -p > $OUT/strava_defis.png
# Amis : pseudo, puis recherche « ma » et ajout de Malik.
tap Amis; sleep 3
adb exec-out screencap -p > $OUT/amis_pseudo.png
tap EDIT; sleep 1; adb shell input text Yannick; adb shell input keyevent 66; sleep 5
adb exec-out screencap -p > $OUT/amis_apres_pseudo.png
tap EDIT; sleep 1; adb shell input text ma; sleep 4
adb shell input keyevent 4; sleep 1
adb exec-out screencap -p > $OUT/amis_recherche.png
tap "+ Ajouter"; sleep 4
adb exec-out screencap -p > $OUT/amis_ajout.png
adb shell input swipe 540 1700 540 600 500; sleep 3
adb exec-out screencap -p > $OUT/strava_defis_b.png
adb shell cmd jobscheduler run -f $PKG 4201; sleep 12
adb shell cmd statusbar expand-notifications; sleep 3
adb exec-out screencap -p > $OUT/strava_notification.png
adb shell cmd statusbar collapse
adb shell dumpsys jobscheduler | grep -A4 "$PKG" | head -30 > $OUT/strava_job.txt
adb shell dumpsys notification --noredact | grep -B2 -A12 "pkg=$PKG" | head -60 > $OUT/strava_notif.txt
adb shell run-as $PKG cat shared_prefs/kilomorph.xml > $OUT/strava_prefs.xml
adb shell am start -n $PKG/.MainActivity --ei kilomorph.tab 0; sleep 6
adb exec-out screencap -p > $OUT/strava_accueil_apres.png
adb logcat -d > $OUT/strava_logcat.txt
grep -E "FATAL|AndroidRuntime|StravaSync|kilomorph" $OUT/strava_logcat.txt | head -40
kill $MOCK
# Branche emu/strava : seulement la vérification Strava (plus rapide).
if [ "${GITHUB_REF_NAME:-}" = "emu/strava" ]; then exit 0; fi
# Boutique : compagnons, chapeaux, îles, célébrations (vrais visuels) ; écran Compagnon (objets).
prefs coureuse_trail "$(eq hat_helice ile_aurore emote_danse)<set name=\\\"owned\\\"><string>hat_fete_rose</string><string>ile_desert</string><string>emote_toupie</string></set>"
tab boutique_compagnons 3
tab boutique_chapeaux 3 CHAPEAU
tab boutique_iles 3 ILE
tab boutique_celebrations 3 EMOTE
tab compagnon 2
tab profil 4
# Chapeaux sur la tête des coureurs : un lancement par chapeau, capture de l'accueil.
mkdir -p $OUT/chapeaux
for sp in coureuse_route coureur_trail; do
  for h in hat_fete_rose hat_bonnet_rouge hat_fleurs hat_helice hat_haut_forme hat_sorciere hat_cornes hat_viking hat_couronne hat_aureole hat_noel; do
    prefs $sp "$(eq $h '' '')"
    adb shell am force-stop $PKG
    adb shell am start -n $PKG/.MainActivity
    sleep 7
    adb exec-out screencap -p > $OUT/chapeaux/${sp}_$h.png
  done
done
# Balades avec les coureurs (démarche, course, arrivée) ; un compagnon de la boutique gardé (acquis d'office).
prefs coureuse_route "$(eq hat_bonnet_rouge ile_fee emote_salto)$(off -200)"; run prairie 10.0 1000
prefs coureur_trail "$(eq '' '' emote_supersaut)$(off -190)"; run suite 10.0 1000
prefs raton "$(off -187)"; run court 3.0 300
prefs coureuse_trail "$(off 1100)"; run canyon 10.0 1000
# Premier lancement : choix parmi les 4 coureurs.
adb shell pm clear $PKG
adb shell am start -n $PKG/.MainActivity; sleep 20; nodialog
adb exec-out screencap -p > $OUT/onboarding.png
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
