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
echo "Serveur PHP : tous les tests passent"
