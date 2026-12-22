<?php
/*
 * Serveur Strava de Kilomorph (hébergement OVH, PHP 8).
 *
 * Seul endroit où vit le Client Secret : il échange le code d'autorisation contre des
 * jetons, les rafraîchit et les révoque. Aucune donnée d'activité Strava n'est stockée ici ;
 * l'app garde ses jetons sur le téléphone et lit les sorties de l'athlète chez Strava.
 *
 * Routes (POST, corps JSON), adresse = .../strava.php/<route> ou .../strava.php?r=<route> :
 *   token   { code }                      -> jetons + athlète
 *   refresh { refresh_token }             -> nouveaux jetons
 *   revoke  { token, athlete_id? }        -> déconnexion
 *   player, search, friends, friend_add, friend_remove { key, ... } -> pseudos et amis (social.php)
 *   bonus, redeem, claim { access_token, ... } -> codes promo et parrainage (voir bonus.php)
 *   progress_get, progress_save, progress_delete { access_token, ... } -> progression (progress.php)
 * GET .../strava.php répond { ok, configured, db } pour vérifier l'installation.
 */

declare(strict_types=1);

$config = getenv('KILOMORPH_CONFIG') ?: __DIR__ . '/config.php';
if (is_file($config)) require $config;
foreach (['STRAVA_CLIENT_ID', 'STRAVA_CLIENT_SECRET', 'DB_HOST', 'DB_NAME', 'DB_USER', 'DB_PASSWORD'] as $k) {
    if (!defined($k)) define($k, '');
}
if (!defined('STRAVA_BASE')) define('STRAVA_BASE', 'https://www.strava.com');
if (!defined('DB_DSN')) define('DB_DSN', DB_HOST !== '' ? 'mysql:host=' . DB_HOST . ';dbname=' . DB_NAME . ';charset=utf8mb4' : '');
const TABLE_ATHLETES = 'kilomorph_athletes';
const KILOMORPH = true;
require __DIR__ . '/bonus.php';
require __DIR__ . '/social.php';
require __DIR__ . '/progress.php';

function reply(array $body, int $status = 200): never
{
    http_response_code($status);
    header('Content-Type: application/json; charset=utf-8');
    header('Cache-Control: no-store');
    echo json_encode($body, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}

/** POST de formulaire vers Strava ; renvoie [code HTTP, corps décodé]. */
function post(string $path, array $form, array $headers = []): array
{
    $url = STRAVA_BASE . $path;
    $headers[] = 'Content-Type: application/x-www-form-urlencoded';
    $data = http_build_query($form);
    if (function_exists('curl_init')) {
        $c = curl_init($url);
        curl_setopt_array($c, [
            CURLOPT_POST => true, CURLOPT_POSTFIELDS => $data, CURLOPT_HTTPHEADER => $headers,
            CURLOPT_RETURNTRANSFER => true, CURLOPT_TIMEOUT => 20,
        ]);
        $raw = curl_exec($c);
        $status = (int)curl_getinfo($c, CURLINFO_RESPONSE_CODE);
        curl_close($c);
    } else {
        $ctx = stream_context_create(['http' => [
            'method' => 'POST', 'header' => implode("\r\n", $headers), 'content' => $data,
            'timeout' => 20, 'ignore_errors' => true,
        ]]);
        $raw = @file_get_contents($url, false, $ctx);
        $status = preg_match('#HTTP/\S+ (\d{3})#', $http_response_header[0] ?? '', $m) ? (int)$m[1] : 0;
    }
    if ($raw === false || $status === 0) return [0, []];
    return [$status, json_decode((string)$raw, true) ?: []];
}

function db(): ?PDO
{
    static $pdo = false;
    if ($pdo !== false) return $pdo;
    $pdo = null;
    if (DB_DSN === '') return null;
    try {
        $pdo = new PDO(DB_DSN, DB_USER ?: null, DB_PASSWORD ?: null, [PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION]);
        $pdo->exec('CREATE TABLE IF NOT EXISTS ' . TABLE_ATHLETES . ' (
            athlete_id BIGINT NOT NULL PRIMARY KEY,
            first_seen DATETIME NOT NULL,
            last_seen DATETIME NOT NULL
        )');
        bonus_schema($pdo);
        social_schema($pdo);
        progress_schema($pdo);
    } catch (Throwable $e) {
        error_log('kilomorph: base indisponible : ' . $e->getMessage());
        $pdo = null;
    }
    return $pdo;
}

/** Note qu'un athlète est relié (identifiant Strava et dates seulement). */
function seen(int $athleteId): void
{
    $pdo = db();
    if ($pdo === null || $athleteId <= 0) return;
    $now = gmdate('Y-m-d H:i:s');
    try {
        $u = $pdo->prepare('UPDATE ' . TABLE_ATHLETES . ' SET last_seen = ? WHERE athlete_id = ?');
        $u->execute([$now, $athleteId]);
        $exists = $pdo->prepare('SELECT 1 FROM ' . TABLE_ATHLETES . ' WHERE athlete_id = ?');
        $exists->execute([$athleteId]);
        if (!$exists->fetchColumn()) {
            $pdo->prepare('INSERT INTO ' . TABLE_ATHLETES . ' (athlete_id, first_seen, last_seen) VALUES (?, ?, ?)')
                ->execute([$athleteId, $now, $now]);
        }
    } catch (Throwable $e) {
        error_log('kilomorph: ' . $e->getMessage());
    }
}

function forget(int $athleteId): void
{
    $pdo = db();
    if ($pdo === null || $athleteId <= 0) return;
    try {
        $pdo->prepare('DELETE FROM ' . TABLE_ATHLETES . ' WHERE athlete_id = ?')->execute([$athleteId]);
    } catch (Throwable $e) {
        error_log('kilomorph: ' . $e->getMessage());
    }
}

/** Échange avec /oauth/token ; ne renvoie à l'app que le nécessaire (jamais le secret). */
function tokens(array $form): never
{
    [$status, $t] = post('/oauth/token', ['client_id' => STRAVA_CLIENT_ID, 'client_secret' => STRAVA_CLIENT_SECRET] + $form);
    if ($status === 0) reply(['error' => 'strava_unreachable'], 502);
    if ($status !== 200 || empty($t['access_token'])) {
        reply(['error' => 'strava', 'status' => $status, 'message' => $t['message'] ?? 'Strava a refusé la demande'], $status >= 500 ? 502 : ($status ?: 502));
    }
    $a = $t['athlete'] ?? null;
    $athlete = is_array($a) && isset($a['id']) ? ['id' => (int)$a['id'], 'firstname' => (string)($a['firstname'] ?? '')] : null;
    if ($athlete) seen($athlete['id']);
    reply([
        'access_token' => $t['access_token'],
        'refresh_token' => $t['refresh_token'] ?? null,
        'expires_at' => (int)($t['expires_at'] ?? 0),
        'scope' => $t['scope'] ?? null,
        'athlete' => $athlete,
    ]);
}

// ---------------------------------------------------------------------------

$configured = STRAVA_CLIENT_ID !== '' && STRAVA_CLIENT_SECRET !== '';
$method = $_SERVER['REQUEST_METHOD'] ?? 'GET';
$route = trim((string)($_GET['r'] ?? $_SERVER['PATH_INFO'] ?? ''), '/');

if ($method === 'GET') reply(['ok' => true, 'service' => 'kilomorph-strava', 'configured' => $configured, 'db' => db() !== null]);
if ($method !== 'POST') reply(['error' => 'method'], 405);
if (!$configured) reply(['error' => 'not_configured', 'message' => 'config.php incomplet'], 503);

$input = json_decode((string)file_get_contents('php://input'), true);
if (!is_array($input)) reply(['error' => 'bad_json'], 400);
$str = static fn(string $k): ?string =>
    is_string($input[$k] ?? null) && $input[$k] !== '' && strlen($input[$k]) < 200 ? $input[$k] : null;

switch ($route) {
    case 'token':
        $code = $str('code') ?? reply(['error' => 'missing_code'], 400);
        tokens(['code' => $code, 'grant_type' => 'authorization_code']);
    case 'refresh':
        $refresh = $str('refresh_token') ?? reply(['error' => 'missing_refresh_token'], 400);
        tokens(['refresh_token' => $refresh, 'grant_type' => 'refresh_token']);
    case 'revoke':
        $token = $str('token') ?? reply(['error' => 'missing_token'], 400);
        [$status] = post('/oauth/revoke', ['token' => $token], [
            'Authorization: Basic ' . base64_encode(STRAVA_CLIENT_ID . ':' . STRAVA_CLIENT_SECRET),
        ]);
        forget((int)($input['athlete_id'] ?? 0));
        reply(['ok' => $status === 200], $status === 200 ? 200 : 502);
    case 'player':
    case 'search':
    case 'friends':
    case 'friend_add':
    case 'friend_remove':
        social_route($route, $input);
    case 'bonus':
    case 'redeem':
    case 'claim':
        bonus_route($route, $input);
    case 'progress_get':
    case 'progress_save':
    case 'progress_delete':
        progress_route($route, $input);
    default:
        reply(['error' => 'not_found'], 404);
}
