#!/usr/bin/env bash
# Tests du serveur PHP avec un faux Strava et une base SQLite : bash server/test/run.sh
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
cat > "$tmp/config.php" <<PHP
<?php
const STRAVA_CLIENT_ID = '123';
const STRAVA_CLIENT_SECRET = 's3cret';
const STRAVA_BASE = 'http://127.0.0.1:18431';
const DB_DSN = 'sqlite:$tmp/db.sqlite';
PHP
php -S 127.0.0.1:18431 test/fake-strava.php >/dev/null 2>&1 & f=$!
KILOMORPH_CONFIG="$tmp/config.php" php -S 127.0.0.1:18432 -t kilomorph >/dev/null 2>&1 & s=$!
trap 'kill $f $s' EXIT
sleep 1
U=http://127.0.0.1:18432/strava.php
fail() { echo "ÉCHEC : $*"; exit 1; }
expect() { [[ "$2" == *"$3"* ]] || fail "$1 : attendu « $3 », reçu « $2 »"; }
post() { curl -s -o "$tmp/out" -w '%{http_code}' -X POST -H 'Content-Type: application/json' -d "$2" "$U$1"; }
last() { cat "$(php -r 'echo sys_get_temp_dir();')/kilomorph-fake.json"; }

expect "état" "$(curl -s $U)" '"configured":true,"db":true'
expect "token code" "$(post /token '{"code":"abc"}')" 200
expect "token corps" "$(cat $tmp/out)" '{"access_token":"acc","refresh_token":"ref2","expires_at":1900000000,"scope":"read activity:read_all","athlete":{"id":42,"firstname":"Yan"}}'
expect "token envoi" "$(last)" '"form":{"client_id":"123","client_secret":"s3cret","code":"abc","grant_type":"authorization_code"}'
grep -q s3cret "$tmp/out" && fail "le secret fuit"
expect "athlète noté" "$(php -r "echo (new PDO(\"sqlite:$tmp/db.sqlite\"))->query(\"select athlete_id from kilomorph_athletes\")->fetchColumn();")" 42
expect "refresh ?r=" "$(post '?r=refresh' '{"refresh_token":"ref1"}')" 200
expect "refresh envoi" "$(last)" '"refresh_token":"ref1","grant_type":"refresh_token"'
expect "code refusé" "$(post /token '{"code":"bad"}')" 400
expect "code manquant" "$(post /token '{}')" 400
expect "route inconnue" "$(post /nope '{"code":"x"}')" 404
expect "json invalide" "$(post /token 'pas du json')" 400
expect "revoke" "$(post /revoke '{"token":"acc","athlete_id":42}')" 200
expect "revoke auth" "$(last)" "\"auth\":\"Basic $(printf '123:s3cret' | base64)\""
expect "athlète oublié" "$(php -r "echo (new PDO(\"sqlite:$tmp/db.sqlite\"))->query(\"select count(*) from kilomorph_athletes\")->fetchColumn();")" 0
expect "config.php jamais servi (htaccess)" "$(grep -c 'config.php' kilomorph/.htaccess)" 1

# --- Codes promo et parrainage ---
q() { php -r "echo (new PDO(\"sqlite:$tmp/db.sqlite\"))->query(\"$1\")->fetchColumn();"; }
expect "bonus sans jeton" "$(post /bonus '{}')" 401
expect "bonus jeton refusé" "$(post /bonus '{"access_token":"faux"}')" 401
expect "bonus" "$(post /bonus '{"access_token":"acc"}')" 200
expect "bonus corps" "$(cat $tmp/out)" '"referrals":0,"referrals_max":20,"referred":false,"can_be_referred":true'
code42=$(php -r 'echo json_decode(file_get_contents($argv[1]))->referral_code;' "$tmp/out")
[[ "$code42" =~ ^KM[A-Z2-9]{6}$ ]] || fail "code de parrainage « $code42 »"
expect "code stable" "$(post /bonus '{"access_token":"acc"}'; cat $tmp/out)" "\"referral_code\":\"$code42\""
expect "session gardée (pas de 2e appel Strava)" "$(q 'select count(*) from kilomorph_sessions')" 1
expect "promo d'accueil" "$(post /redeem '{"access_token":"acc","code":" bienvenue "}')" 200
expect "promo montant" "$(cat $tmp/out)" '"amount":200'
expect "promo 2e fois" "$(post /redeem '{"access_token":"acc","code":"BIENVENUE"}')" 409
expect "promo inconnu" "$(post /redeem '{"access_token":"acc","code":"NIMPORTE"}')" 400
php -r "\$d=new PDO(\"sqlite:$tmp/db.sqlite\"); \$d->exec(\"insert into kilomorph_promo_codes (code,reward,max_uses,uses,active,created_at) values ('UNSEUL',50,1,0,1,'2026-01-01 00:00:00'),('FINI',50,NULL,0,1,'2026-01-01 00:00:00'),('OFF',50,NULL,0,0,'2026-01-01 00:00:00')\"); \$d->exec(\"update kilomorph_promo_codes set expires_at='2020-01-01 00:00:00' where code='FINI'\");"
expect "promo limité" "$(post /redeem '{"access_token":"amie","code":"unseul"}')" 200
expect "promo épuisé" "$(post /redeem '{"access_token":"ami2","code":"UNSEUL"}')" 410
expect "promo expiré" "$(post /redeem '{"access_token":"ami2","code":"FINI"}')" 400
expect "promo désactivé" "$(post /redeem '{"access_token":"ami2","code":"OFF"}')" 400
expect "propre code" "$(post /redeem "{\"access_token\":\"acc\",\"code\":\"$code42\"}")" 400
expect "parrainage" "$(post /redeem "{\"access_token\":\"amie\",\"code\":\"${code42,,}\"}")" 200
expect "parrainage montant" "$(cat $tmp/out)" '"kind":"referral","amount":300'
code43=$(post /bonus '{"access_token":"amie"}' >/dev/null; php -r 'echo json_decode(file_get_contents($argv[1]))->referral_code;' "$tmp/out")
expect "parrainage croisé refusé" "$(post /redeem "{\"access_token\":\"acc\",\"code\":\"$code43\"}"; cat $tmp/out)" mutual
expect "un seul parrain" "$(post /redeem "{\"access_token\":\"amie\",\"code\":\"$code42\"}")" 409
expect "parrain récompensé" "$(post /bonus '{"access_token":"acc"}'; cat $tmp/out)" '"referrals":1'
expect "éclats du parrain" "$(cat $tmp/out)" '"rewards":[{"id":1,"amount":200,"reason":"Code promo BIENVENUE"},{"id":'
php -r "\$d=new PDO(\"sqlite:$tmp/db.sqlite\"); \$d->exec(\"insert into kilomorph_athletes values (45,'2020-01-01 00:00:00','2020-01-01 00:00:00')\");"
expect "parrain trop tard" "$(post /redeem "{\"access_token\":\"ancien\",\"code\":\"$code42\"}")" 400
expect "trop tard corps" "$(cat $tmp/out)" too_late
post /bonus '{"access_token":"acc"}' >/dev/null
ids=$(php -r '$r=json_decode(file_get_contents($argv[1]))->rewards; echo json_encode(array_map(fn($x)=>$x->id,$r));' "$tmp/out")
expect "claim" "$(post /claim "{\"access_token\":\"acc\",\"ids\":$ids}")" 200
expect "plus rien en attente" "$(post /bonus '{"access_token":"acc"}'; cat $tmp/out)" '"rewards":[]'
expect "claim d'un autre joueur sans effet" "$(post /claim '{"access_token":"amie","ids":[1]}'; q 'select count(*) from kilomorph_rewards where athlete_id=43 and claimed_at is null')" 2
for i in $(seq 1 10); do post /redeem '{"access_token":"ami2","code":"FAUX'$i'"}' >/dev/null; done
expect "trop d'essais" "$(post /redeem '{"access_token":"ami2","code":"BIENVENUE"}')" 429
expect "bonus.php jamais servi (htaccess)" "$(grep -c 'bonus.php' kilomorph/.htaccess)" 1
expect "tables préfixées" "$(q "select count(*) from sqlite_master where type='table' and name not like 'kilomorph_%' and name not like 'sqlite_%'")" 0

# --- Pseudos et amis ---
K1=$(printf 'a%.0s' {1..64}); K2=$(printf 'b%.0s' {1..64}); K3=$(printf 'c%.0s' {1..64})
expect "joueur sans clé" "$(post '?r=player' '{"pseudo":"Yan"}')" 401
expect "pseudo invalide" "$(post '?r=player' "{\"key\":\"$K1\",\"pseudo\":\"a b\"}")" 400
expect "pseudo trop court" "$(post '?r=player' "{\"key\":\"$K1\",\"pseudo\":\"ab\"}")" 400
expect "inscription" "$(post '?r=player' "{\"key\":\"$K1\",\"pseudo\":\"Yannick\",\"species\":\"coureuse_route\"}")" 200
t1=$(php -r 'echo json_decode(file_get_contents($argv[1]))->tag;' "$tmp/out")
[[ "$t1" =~ ^[A-Z2-9]{4}$ ]] || fail "code « $t1 »"
expect "même clé, même code" "$(post '?r=player' "{\"key\":\"$K1\"}"; cat $tmp/out)" "\"pseudo\":\"Yannick\",\"tag\":\"$t1\""
expect "même pseudo, autre joueur" "$(post '?r=player' "{\"key\":\"$K2\",\"pseudo\":\"yannick\"}")" 200
t2=$(php -r 'echo json_decode(file_get_contents($argv[1]))->tag;' "$tmp/out")
[[ "$t2" != "$t1" ]] || fail "deux fois le même code"
expect "3e joueur" "$(post '?r=player' "{\"key\":\"$K3\",\"pseudo\":\"Élodie_92\"}")" 200
expect "recherche sans pseudo" "$(post '?r=search' "{\"key\":\"$(printf 'd%.0s' {1..64})\",\"q\":\"yan\"}")" 403
expect "recherche" "$(post '?r=search' "{\"key\":\"$K3\",\"q\":\"YAN\"}"; cat $tmp/out)" "\"pseudo\":\"Yannick\""
expect "recherche 2 résultats" "$(php -r 'echo count(json_decode(file_get_contents($argv[1]))->players);' "$tmp/out")" 2
expect "pas soi-même" "$(post '?r=search' "{\"key\":\"$K1\",\"q\":\"yan\"}"; php -r 'echo count(json_decode(file_get_contents($argv[1]))->players);' "$tmp/out")" 1
expect "recherche pseudo#code" "$(post '?r=search' "{\"key\":\"$K3\",\"q\":\"yannick#${t1,,}\"}"; php -r 'echo count(json_decode(file_get_contents($argv[1]))->players);' "$tmp/out")" 1
expect "recherche accents" "$(post '?r=search' "{\"key\":\"$K1\",\"q\":\"élo\"}"; cat $tmp/out)" '"tag"'
expect "joker % sans effet" "$(post '?r=search' "{\"key\":\"$K1\",\"q\":\"%%\"}"; cat $tmp/out)" '"players":[]'
expect "ajout ami" "$(post '?r=friend_add' "{\"key\":\"$K3\",\"pseudo\":\"Yannick\",\"tag\":\"#$t1\"}")" 200
expect "ajout ami 2 fois" "$(post '?r=friend_add' "{\"key\":\"$K3\",\"pseudo\":\"Yannick\",\"tag\":\"$t1\"}")" 200
expect "ami inconnu" "$(post '?r=friend_add' "{\"key\":\"$K3\",\"pseudo\":\"Personne\",\"tag\":\"ZZZZ\"}")" 404
expect "soi-même en ami" "$(post '?r=friend_add' "{\"key\":\"$K1\",\"pseudo\":\"Yannick\",\"tag\":\"$t1\"}")" 400
expect "liste d'amis" "$(post '?r=friends' "{\"key\":\"$K3\"}"; cat $tmp/out)" "{\"friends\":[{\"pseudo\":\"Yannick\",\"tag\":\"$t1\",\"species\":\"coureuse_route\",\"friend\":true}]}"
expect "ami marqué dans la recherche" "$(post '?r=search' "{\"key\":\"$K3\",\"q\":\"yannick#$t1\"}"; cat $tmp/out)" '"friend":true'
expect "changement de pseudo garde le code" "$(post '?r=player' "{\"key\":\"$K1\",\"pseudo\":\"YanRun\"}"; cat $tmp/out)" "\"pseudo\":\"YanRun\",\"tag\":\"$t1\""
expect "retrait ami" "$(post '?r=friend_remove' "{\"key\":\"$K3\",\"pseudo\":\"YanRun\",\"tag\":\"$t1\"}")" 200
expect "liste vide" "$(post '?r=friends' "{\"key\":\"$K3\"}"; cat $tmp/out)" '{"friends":[]}'
expect "clé jamais stockée en clair" "$(q "select count(*) from kilomorph_players where key_hash = '$K1'")" 0
expect "social.php jamais servi" "$(grep -c 'social.php' kilomorph/.htaccess)" 1
expect "tables préfixées (2)" "$(q "select count(*) from sqlite_master where type='table' and name not like 'kilomorph_%' and name not like 'sqlite_%'")" 0

# --- Progression (réinstallation) ---
F1=$(printf '1%.0s' {1..64}); F2=$(printf '2%.0s' {1..64}); F3=$(printf '3%.0s' {1..64})
D='{"species":"coureuse_route","shards":740,"since":1790000000,"records_from":0,"owned":["hat_viking","<x>"],"owned_species":["raton"],"claimed":["jour3:2026-12-08"],"credited":["1"],"equipped":{"CHAPEAU":"hat_viking"},"performance":true,"strava_runs":"9001;12;Run"}'
count() { php -r 'echo count(json_decode(file_get_contents($argv[1]))->friends);' "$tmp/out"; }
expect "progression sans jeton" "$(post '?r=progress_get' '{}')" 401
expect "progression jeton refusé" "$(post '?r=progress_save' "{\"access_token\":\"faux\",\"data\":$D}")" 401
expect "rien d'enregistré" "$(post '?r=progress_get' "{\"access_token\":\"acc\",\"key\":\"$F1\"}"; cat $tmp/out)" '{"found":false}'
post '?r=player' "{\"key\":\"$F1\",\"pseudo\":\"Retour\",\"species\":\"coureuse_route\"}" >/dev/null
tr=$(php -r 'echo json_decode(file_get_contents($argv[1]))->tag;' "$tmp/out")
post '?r=friend_add' "{\"key\":\"$F1\",\"pseudo\":\"YanRun\",\"tag\":\"$t1\"}" >/dev/null
expect "progression invalide" "$(post '?r=progress_save' "{\"access_token\":\"acc\",\"data\":{\"shards\":-5}}")" 400
expect "enregistrée" "$(post '?r=progress_save' "{\"access_token\":\"acc\",\"key\":\"$F1\",\"data\":$D}")" 200
expect "aucune sortie Strava gardée" "$(q "select count(*) from kilomorph_progress where data like '%9001%' or data like '%<x>%'")" 0
expect "autre athlète, rien" "$(post '?r=progress_get' '{"access_token":"amie"}'; cat $tmp/out)" '{"found":false}'
expect "réinstallation" "$(post '?r=progress_get' "{\"access_token\":\"acc\",\"key\":\"$F2\"}"; cat $tmp/out)" '"shards":740,"since":1790000000'
expect "pseudo retrouvé" "$(cat $tmp/out)" "\"player\":{\"pseudo\":\"Retour\",\"tag\":\"$tr\""
post '?r=friends' "{\"key\":\"$F2\"}" >/dev/null; expect "amis retrouvés" "$(count)" 1
post '?r=friends' "{\"key\":\"$F1\"}" >/dev/null; expect "ancienne installation encore valable" "$(count)" 1
post '?r=player' "{\"key\":\"$F3\",\"pseudo\":\"Doublon\"}" >/dev/null
post '?r=friend_add' "{\"key\":\"$F3\",\"pseudo\":\"Élodie_92\",\"tag\":\"$(q "select tag from kilomorph_players where pseudo='Élodie_92'")\"}" >/dev/null
post '?r=friend_add' "{\"key\":\"$F3\",\"pseudo\":\"YanRun\",\"tag\":\"$t1\"}" >/dev/null
expect "réinstallation avec pseudo ressaisi" "$(post '?r=progress_get' "{\"access_token\":\"acc\",\"key\":\"$F3\"}"; cat $tmp/out)" '"pseudo":"Retour"'
expect "doublon supprimé" "$(q "select count(*) from kilomorph_players where pseudo='Doublon'")" 0
post '?r=friends' "{\"key\":\"$F3\"}" >/dev/null; expect "amis réunis" "$(count)" 2
expect "clé rattachée, pas de nouveau joueur" "$(post '?r=player' "{\"key\":\"$F3\",\"species\":\"raton\"}"; cat $tmp/out)" "\"tag\":\"$tr\""
expect "mise à jour" "$(post '?r=progress_save' "{\"access_token\":\"acc\",\"key\":\"$F3\",\"data\":{\"shards\":10,\"since\":1790000000}}")" 200
expect "mise à jour relue" "$(post '?r=progress_get' '{"access_token":"acc"}'; cat $tmp/out)" '"data":{"shards":10,"since":1790000000,"equipped":{}}'
expect "effacement" "$(post '?r=progress_delete' '{"access_token":"acc"}')" 200
expect "effacée" "$(post '?r=progress_get' '{"access_token":"acc"}'; cat $tmp/out)" '{"found":false}'
expect "progress.php jamais servi" "$(grep -c 'progress.php' kilomorph/.htaccess)" 1
expect "tables préfixées (3)" "$(q "select count(*) from sqlite_master where type='table' and name not like 'kilomorph_%' and name not like 'sqlite_%'")" 0
echo "Serveur PHP : tous les tests passent"
