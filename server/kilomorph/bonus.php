<?php
/*
 * Codes promo et parrainage de Kilomorph (inclus par strava.php, jamais appelé directement).
 *
 * Le compte d'un joueur = son identifiant d'athlète Strava, prouvé par son jeton d'accès :
 * le serveur le vérifie une fois chez Strava (GET /api/v3/athlete) puis garde 6 h l'empreinte
 * du jeton. Les éclats gagnés sont notés dans kilomorph_rewards ; l'app les récupère, les ajoute
 * à son solde puis confirme (claim), ce qui évite tout double crédit.
 *
 * Routes (POST, corps JSON, toujours avec access_token) :
 *   bonus  {}            -> code de parrainage, nombre de filleuls, éclats en attente
 *   redeem { code }      -> code promo OU code de parrainage d'un ami
 *   claim  { ids: [..] } -> éclats bien reçus par l'app
 */

if (!defined('KILOMORPH')) { http_response_code(404); exit; }

// Montants par défaut, modifiables dans config.php.
if (!defined('REFERRAL_REWARD_REFEREE')) define('REFERRAL_REWARD_REFEREE', 300); // filleul
if (!defined('REFERRAL_REWARD_REFERRER')) define('REFERRAL_REWARD_REFERRER', 300); // parrain
if (!defined('REFERRAL_MAX')) define('REFERRAL_MAX', 20);   // filleuls récompensés par parrain
if (!defined('REFERRAL_DAYS')) define('REFERRAL_DAYS', 30); // délai pour entrer un code de parrain
if (!defined('CODE_FAILS_PER_HOUR')) define('CODE_FAILS_PER_HOUR', 10);

const T_PROMO = 'kilomorph_promo_codes';
const T_PROMO_USED = 'kilomorph_promo_redemptions';
const T_REF_CODES = 'kilomorph_referral_codes';
const T_REFERRALS = 'kilomorph_referrals';
const T_REWARDS = 'kilomorph_rewards';
const T_SESSIONS = 'kilomorph_sessions';
const T_FAILS = 'kilomorph_code_failures';
const CODE_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

function bonus_schema(PDO $pdo): void
{
    $sqlite = $pdo->getAttribute(PDO::ATTR_DRIVER_NAME) === 'sqlite';
    $auto = $sqlite ? 'INTEGER PRIMARY KEY AUTOINCREMENT' : 'BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY';
    $pdo->exec('CREATE TABLE IF NOT EXISTS ' . T_PROMO . ' (
        code VARCHAR(32) NOT NULL PRIMARY KEY,
        reward INT NOT NULL,
        max_uses INT NULL,
        uses INT NOT NULL DEFAULT 0,
        expires_at DATETIME NULL,
        active TINYINT NOT NULL DEFAULT 1,
        note VARCHAR(120) NULL,
        created_at DATETIME NOT NULL
    )');
    $pdo->exec('CREATE TABLE IF NOT EXISTS ' . T_PROMO_USED . ' (
        code VARCHAR(32) NOT NULL,
        athlete_id BIGINT NOT NULL,
        redeemed_at DATETIME NOT NULL,
        PRIMARY KEY (code, athlete_id)
    )');
    $pdo->exec('CREATE TABLE IF NOT EXISTS ' . T_REF_CODES . ' (
        athlete_id BIGINT NOT NULL PRIMARY KEY,
        code VARCHAR(16) NOT NULL UNIQUE,
        created_at DATETIME NOT NULL
    )');
    $pdo->exec('CREATE TABLE IF NOT EXISTS ' . T_REFERRALS . ' (
        referee_id BIGINT NOT NULL PRIMARY KEY,
        referrer_id BIGINT NOT NULL,
        created_at DATETIME NOT NULL
    )');
    $pdo->exec('CREATE TABLE IF NOT EXISTS ' . T_REWARDS . " (
        id $auto,
        athlete_id BIGINT NOT NULL,
        amount INT NOT NULL,
        reason VARCHAR(160) NOT NULL,
        created_at DATETIME NOT NULL,
        claimed_at DATETIME NULL
    )");
    $pdo->exec('CREATE TABLE IF NOT EXISTS ' . T_SESSIONS . ' (
        token_hash CHAR(64) NOT NULL PRIMARY KEY,
        athlete_id BIGINT NOT NULL,
        expires_at DATETIME NOT NULL
    )');
    $pdo->exec('CREATE TABLE IF NOT EXISTS ' . T_FAILS . ' (
        athlete_id BIGINT NOT NULL,
        failed_at DATETIME NOT NULL
    )');
    // Code d'accueil créé à l'installation (désactivable dans phpMyAdmin : active = 0).
    $n = (int)$pdo->query('SELECT COUNT(*) FROM ' . T_PROMO)->fetchColumn();
    if ($n === 0) {
        $pdo->prepare('INSERT INTO ' . T_PROMO . ' (code, reward, max_uses, uses, expires_at, active, note, created_at) VALUES (?, ?, NULL, 0, NULL, 1, ?, ?)')
            ->execute(['BIENVENUE', 200, 'Code d\'accueil créé à l\'installation', gmdate('Y-m-d H:i:s')]);
    }
}

function now_utc(int $offset = 0): string
{
    return gmdate('Y-m-d H:i:s', time() + $offset);
}

/** GET vers l'API Strava avec le jeton de l'athlète ; renvoie [code HTTP, corps décodé]. */
function strava_get(string $path, string $token): array
{
    $url = STRAVA_BASE . $path;
    $headers = ['Authorization: Bearer ' . $token, 'Accept: application/json'];
    if (function_exists('curl_init')) {
        $c = curl_init($url);
        curl_setopt_array($c, [CURLOPT_HTTPHEADER => $headers, CURLOPT_RETURNTRANSFER => true, CURLOPT_TIMEOUT => 20]);
        $raw = curl_exec($c);
        $status = (int)curl_getinfo($c, CURLINFO_RESPONSE_CODE);
        curl_close($c);
    } else {
        $ctx = stream_context_create(['http' => ['header' => implode("\r\n", $headers), 'timeout' => 20, 'ignore_errors' => true]]);
        $raw = @file_get_contents($url, false, $ctx);
        $status = preg_match('#HTTP/\S+ (\d{3})#', $http_response_header[0] ?? '', $m) ? (int)$m[1] : 0;
    }
    if ($raw === false || $status === 0) return [0, []];
    return [$status, json_decode((string)$raw, true) ?: []];
}

/** Identifiant Strava du joueur, prouvé par son jeton d'accès (vérifié chez Strava, puis gardé 6 h). */
function athlete_from_token(PDO $pdo, ?string $token): int
{
    if ($token === null) reply(['error' => 'missing_token'], 401);
    $hash = hash('sha256', $token);
    $s = $pdo->prepare('SELECT athlete_id FROM ' . T_SESSIONS . ' WHERE token_hash = ? AND expires_at > ?');
    $s->execute([$hash, now_utc()]);
    $id = (int)$s->fetchColumn();
    if ($id > 0) return $id;
    [$status, $a] = strava_get('/api/v3/athlete', $token);
    if ($status === 0) reply(['error' => 'strava_unreachable'], 502);
    if ($status === 401) reply(['error' => 'strava_token', 'message' => 'Jeton Strava refusé'], 401);
    if ($status !== 200 || empty($a['id'])) reply(['error' => 'strava', 'status' => $status], 502);
    $id = (int)$a['id'];
    $pdo->prepare('DELETE FROM ' . T_SESSIONS . ' WHERE expires_at <= ?')->execute([now_utc()]);
    try {
        $pdo->prepare('INSERT INTO ' . T_SESSIONS . ' (token_hash, athlete_id, expires_at) VALUES (?, ?, ?)')
            ->execute([$hash, $id, now_utc(6 * 3600)]);
    } catch (PDOException $e) {
        // Deux appels simultanés avec le même jeton : déjà noté.
    }
    seen($id);
    return $id;
}

function normalize_code(?string $code): string
{
    return strtoupper(preg_replace('/[^A-Za-z0-9]/', '', (string)$code));
}

/** Code de parrainage du joueur (créé à la première demande), ex. KM7F3K2Q. */
function referral_code(PDO $pdo, int $athlete): string
{
    $s = $pdo->prepare('SELECT code FROM ' . T_REF_CODES . ' WHERE athlete_id = ?');
    $s->execute([$athlete]);
    $code = $s->fetchColumn();
    if ($code) return (string)$code;
    for ($try = 0; $try < 8; $try++) {
        $code = 'KM';
        for ($i = 0; $i < 6; $i++) $code .= CODE_ALPHABET[random_int(0, strlen(CODE_ALPHABET) - 1)];
        try {
            $pdo->prepare('INSERT INTO ' . T_REF_CODES . ' (athlete_id, code, created_at) VALUES (?, ?, ?)')
                ->execute([$athlete, $code, now_utc()]);
            return $code;
        } catch (PDOException $e) {
            $s->execute([$athlete]);
            if ($existing = $s->fetchColumn()) return (string)$existing;
        }
    }
    reply(['error' => 'server'], 500);
}

function add_reward(PDO $pdo, int $athlete, int $amount, string $reason): void
{
    $pdo->prepare('INSERT INTO ' . T_REWARDS . ' (athlete_id, amount, reason, created_at) VALUES (?, ?, ?, ?)')
        ->execute([$athlete, $amount, $reason, now_utc()]);
}

function pending_rewards(PDO $pdo, int $athlete): array
{
    $s = $pdo->prepare('SELECT id, amount, reason FROM ' . T_REWARDS . ' WHERE athlete_id = ? AND claimed_at IS NULL ORDER BY id');
    $s->execute([$athlete]);
    return array_map(static fn($r) => ['id' => (int)$r['id'], 'amount' => (int)$r['amount'], 'reason' => (string)$r['reason']], $s->fetchAll(PDO::FETCH_ASSOC));
}

function bonus_status(PDO $pdo, int $athlete): array
{
    $n = $pdo->prepare('SELECT COUNT(*) FROM ' . T_REFERRALS . ' WHERE referrer_id = ?');
    $n->execute([$athlete]);
    $r = $pdo->prepare('SELECT 1 FROM ' . T_REFERRALS . ' WHERE referee_id = ?');
    $r->execute([$athlete]);
    $referred = (bool)$r->fetchColumn();
    return [
        'referral_code' => referral_code($pdo, $athlete),
        'referrals' => (int)$n->fetchColumn(),
        'referrals_max' => REFERRAL_MAX,
        'referred' => $referred,
        'can_be_referred' => !$referred && is_new_player($pdo, $athlete),
        'referral_days' => REFERRAL_DAYS,
        'reward_referee' => REFERRAL_REWARD_REFEREE,
        'reward_referrer' => REFERRAL_REWARD_REFERRER,
        'rewards' => pending_rewards($pdo, $athlete),
    ];
}

/** Nouveau joueur : première connexion Strava il y a moins de REFERRAL_DAYS jours. */
function is_new_player(PDO $pdo, int $athlete): bool
{
    $s = $pdo->prepare('SELECT first_seen FROM ' . TABLE_ATHLETES . ' WHERE athlete_id = ?');
    $s->execute([$athlete]);
    $first = $s->fetchColumn();
    return $first === false || (string)$first > now_utc(-REFERRAL_DAYS * 86400);
}

function fail_code(PDO $pdo, int $athlete, string $error, string $message, int $status = 400): never
{
    $pdo->prepare('INSERT INTO ' . T_FAILS . ' (athlete_id, failed_at) VALUES (?, ?)')->execute([$athlete, now_utc()]);
    reply(['error' => $error, 'message' => $message], $status);
}

/** Un code saisi dans l'app : d'abord les codes promo, puis les codes de parrainage. */
function redeem(PDO $pdo, int $athlete, string $code): never
{
    $pdo->prepare('DELETE FROM ' . T_FAILS . ' WHERE failed_at < ?')->execute([now_utc(-3600)]);
    $f = $pdo->prepare('SELECT COUNT(*) FROM ' . T_FAILS . ' WHERE athlete_id = ?');
    $f->execute([$athlete]);
    if ((int)$f->fetchColumn() >= CODE_FAILS_PER_HOUR) {
        reply(['error' => 'too_many_attempts', 'message' => 'Trop d’essais : réessaie dans une heure.'], 429);
    }
    if (strlen($code) < 4 || strlen($code) > 32) fail_code($pdo, $athlete, 'unknown_code', 'Ce code n’existe pas.');

    $p = $pdo->prepare('SELECT code, reward, max_uses, uses, expires_at, active FROM ' . T_PROMO . ' WHERE code = ?');
    $p->execute([$code]);
    if ($promo = $p->fetch(PDO::FETCH_ASSOC)) {
        if (!(int)$promo['active']) fail_code($pdo, $athlete, 'inactive', 'Ce code n’est plus valable.');
        if ($promo['expires_at'] !== null && (string)$promo['expires_at'] <= now_utc()) fail_code($pdo, $athlete, 'expired', 'Ce code a expiré.');
        $pdo->beginTransaction();
        try {
            $pdo->prepare('INSERT INTO ' . T_PROMO_USED . ' (code, athlete_id, redeemed_at) VALUES (?, ?, ?)')
                ->execute([$code, $athlete, now_utc()]);
        } catch (PDOException $e) {
            $pdo->rollBack();
            reply(['error' => 'already_used', 'message' => 'Tu as déjà utilisé ce code.'], 409);
        }
        // Le compteur n'avance que s'il reste des utilisations (sûr même avec des appels simultanés).
        $u = $pdo->prepare('UPDATE ' . T_PROMO . ' SET uses = uses + 1 WHERE code = ? AND (max_uses IS NULL OR uses < max_uses)');
        $u->execute([$code]);
        if ($u->rowCount() !== 1) {
            $pdo->rollBack();
            reply(['error' => 'exhausted', 'message' => 'Ce code a déjà été utilisé par tout le monde.'], 410);
        }
        $amount = (int)$promo['reward'];
        add_reward($pdo, $athlete, $amount, 'Code promo ' . $code);
        $pdo->commit();
        reply(['ok' => true, 'kind' => 'promo', 'amount' => $amount, 'message' => "Code accepté : +$amount éclats !"]);
    }

    $r = $pdo->prepare('SELECT athlete_id FROM ' . T_REF_CODES . ' WHERE code = ?');
    $r->execute([$code]);
    $referrer = (int)$r->fetchColumn();
    if ($referrer <= 0) fail_code($pdo, $athlete, 'unknown_code', 'Ce code n’existe pas.');
    if ($referrer === $athlete) reply(['error' => 'own_code', 'message' => 'C’est ton propre code : partage-le à tes amis !'], 400);
    $loop = $pdo->prepare('SELECT 1 FROM ' . T_REFERRALS . ' WHERE referee_id = ? AND referrer_id = ?');
    $loop->execute([$referrer, $athlete]);
    if ($loop->fetchColumn()) reply(['error' => 'mutual', 'message' => 'Tu es déjà le parrain de cet ami.'], 400);
    if (!is_new_player($pdo, $athlete)) {
        reply(['error' => 'too_late', 'message' => 'Le code d’un parrain s’entre dans les ' . REFERRAL_DAYS . ' jours qui suivent ta première connexion Strava.'], 400);
    }
    $c = $pdo->prepare('SELECT COUNT(*) FROM ' . T_REFERRALS . ' WHERE referrer_id = ?');
    $c->execute([$referrer]);
    $full = (int)$c->fetchColumn() >= REFERRAL_MAX;
    $pdo->beginTransaction();
    try {
        $pdo->prepare('INSERT INTO ' . T_REFERRALS . ' (referee_id, referrer_id, created_at) VALUES (?, ?, ?)')
            ->execute([$athlete, $referrer, now_utc()]);
    } catch (PDOException $e) {
        $pdo->rollBack();
        reply(['error' => 'already_referred', 'message' => 'Tu as déjà un parrain.'], 409);
    }
    add_reward($pdo, $athlete, REFERRAL_REWARD_REFEREE, 'Bienvenue de ton parrain');
    // Au-delà de REFERRAL_MAX filleuls, le filleul est récompensé mais plus le parrain.
    if (!$full) add_reward($pdo, $referrer, REFERRAL_REWARD_REFERRER, 'Un ami a rejoint Kilomorph avec ton code');
    $pdo->commit();
    reply(['ok' => true, 'kind' => 'referral', 'amount' => REFERRAL_REWARD_REFEREE,
        'message' => 'Parrainage validé : +' . REFERRAL_REWARD_REFEREE . ' éclats, et ton parrain en reçoit aussi !']);
}

/** Routes du bonus ; $input = corps JSON déjà décodé. */
function bonus_route(string $route, array $input): never
{
    $pdo = db();
    if ($pdo === null) reply(['error' => 'no_db', 'message' => 'Base de données non configurée'], 503);
    $token = is_string($input['access_token'] ?? null) && $input['access_token'] !== '' && strlen($input['access_token']) < 200 ? $input['access_token'] : null;
    $athlete = athlete_from_token($pdo, $token);
    switch ($route) {
        case 'bonus':
            reply(bonus_status($pdo, $athlete));
        case 'redeem':
            redeem($pdo, $athlete, normalize_code(is_string($input['code'] ?? null) ? $input['code'] : ''));
        case 'claim':
            $ids = array_slice(array_values(array_filter(array_map('intval', is_array($input['ids'] ?? null) ? $input['ids'] : []), static fn($i) => $i > 0)), 0, 100);
            if ($ids) {
                $in = implode(',', array_fill(0, count($ids), '?'));
                $pdo->prepare('UPDATE ' . T_REWARDS . " SET claimed_at = ? WHERE athlete_id = ? AND claimed_at IS NULL AND id IN ($in)")
                    ->execute(array_merge([now_utc(), $athlete], $ids));
            }
            reply(['ok' => true]);
    }
    reply(['error' => 'not_found'], 404);
}
