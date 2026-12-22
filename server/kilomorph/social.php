<?php
/*
 * Joueurs et amis de Kilomorph (inclus par strava.php, jamais appelé directement).
 *
 * Chaque installation a une clé secrète tirée au hasard par l'app ; le serveur n'en garde que
 * l'empreinte (SHA-256). Le joueur choisit un pseudo, le serveur ajoute un code de 4 caractères
 * (#7K2Q) pour que « pseudo#code » soit unique. Rien de Strava n'est montré aux autres joueurs :
 * seulement le pseudo, le code et le compagnon.
 *
 * Routes (POST, corps JSON, toujours avec « key », 32 à 128 caractères hexadécimaux) :
 *   player        { pseudo?, species? }   -> crée ou met à jour le joueur : { pseudo, tag }
 *   search        { q }                   -> joueurs dont le pseudo commence par q (ou pseudo#code exact)
 *   friends       {}                      -> mes amis
 *   friend_add    { pseudo, tag }         -> ajoute un ami
 *   friend_remove { pseudo, tag }         -> retire un ami
 */

if (!defined('KILOMORPH')) { http_response_code(404); exit; }

if (!defined('PLAYERS_PER_IP_HOUR')) define('PLAYERS_PER_IP_HOUR', 10); // nouveaux joueurs par adresse IP et par heure
if (!defined('FRIENDS_MAX')) define('FRIENDS_MAX', 200);

const T_PLAYERS = 'kilomorph_players';
const T_FRIENDS = 'kilomorph_friends';
const T_KEYS = 'kilomorph_player_keys';
const T_SIGNUPS = 'kilomorph_signups';
const TAG_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

function social_schema(PDO $pdo): void
{
    $sqlite = $pdo->getAttribute(PDO::ATTR_DRIVER_NAME) === 'sqlite';
    $auto = $sqlite ? 'INTEGER PRIMARY KEY AUTOINCREMENT' : 'BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY';
    $pdo->exec('CREATE TABLE IF NOT EXISTS ' . T_PLAYERS . " (
        id $auto,
        key_hash CHAR(64) NOT NULL UNIQUE,
        pseudo VARCHAR(16) NOT NULL,
        pseudo_lc VARCHAR(16) NOT NULL,
        tag CHAR(4) NOT NULL,
        species VARCHAR(40) NULL,
        created_at DATETIME NOT NULL,
        last_seen DATETIME NOT NULL,
        UNIQUE (pseudo_lc, tag)
    )");
    $pdo->exec('CREATE TABLE IF NOT EXISTS ' . T_FRIENDS . ' (
        player_id BIGINT NOT NULL,
        friend_id BIGINT NOT NULL,
        created_at DATETIME NOT NULL,
        PRIMARY KEY (player_id, friend_id)
    )');
    // Autres installations du même joueur (réinstallation, 2e téléphone), voir adopt_player().
    $pdo->exec('CREATE TABLE IF NOT EXISTS ' . T_KEYS . ' (
        key_hash CHAR(64) NOT NULL PRIMARY KEY,
        player_id BIGINT NOT NULL,
        created_at DATETIME NOT NULL
    )');
    $pdo->exec('CREATE TABLE IF NOT EXISTS ' . T_SIGNUPS . ' (
        ip_hash CHAR(64) NOT NULL,
        created_at DATETIME NOT NULL
    )');
}

function lower(string $s): string
{
    return function_exists('mb_strtolower') ? mb_strtolower($s, 'UTF-8') : strtolower($s);
}

/** Pseudo valide : 3 à 16 caractères, lettres (accents compris), chiffres, « _ », « - » ou « . ». */
function clean_pseudo(mixed $p): ?string
{
    if (!is_string($p)) return null;
    $p = trim($p);
    return preg_match('/^[\p{L}\p{N}_.\-]{3,16}$/u', $p) ? $p : null;
}

function clean_tag(mixed $t): ?string
{
    if (!is_string($t)) return null;
    $t = strtoupper(trim($t, " #"));
    return preg_match('/^[A-Z0-9]{4}$/', $t) ? $t : null;
}

/** Code libre pour ce pseudo (4 caractères sans 0/O ni 1/I pour éviter les confusions). */
function free_tag(PDO $pdo, string $pseudoLc, ?string $keep = null): string
{
    $s = $pdo->prepare('SELECT 1 FROM ' . T_PLAYERS . ' WHERE pseudo_lc = ? AND tag = ?');
    if ($keep !== null) {
        $s->execute([$pseudoLc, $keep]);
        if (!$s->fetchColumn()) return $keep;
    }
    for ($try = 0; $try < 50; $try++) {
        $tag = '';
        for ($i = 0; $i < 4; $i++) $tag .= TAG_ALPHABET[random_int(0, strlen(TAG_ALPHABET) - 1)];
        $s->execute([$pseudoLc, $tag]);
        if (!$s->fetchColumn()) return $tag;
    }
    reply(['error' => 'pseudo_full', 'message' => 'Ce pseudo est très demandé : choisis-en un autre.'], 409);
}

/** Joueur de cette installation : clé d'origine, ou clé rattachée après une réinstallation. */
function player_row(PDO $pdo, string $keyHash): ?array
{
    $s = $pdo->prepare('SELECT id, pseudo, tag, species FROM ' . T_PLAYERS . ' WHERE key_hash = ?');
    $s->execute([$keyHash]);
    if ($r = $s->fetch(PDO::FETCH_ASSOC)) return $r;
    $k = $pdo->prepare('SELECT player_id FROM ' . T_KEYS . ' WHERE key_hash = ?');
    $k->execute([$keyHash]);
    $id = $k->fetchColumn();
    return $id === false ? null : player_by_id($pdo, (int)$id);
}

function player_by_id(PDO $pdo, int $id): ?array
{
    $s = $pdo->prepare('SELECT id, pseudo, tag, species FROM ' . T_PLAYERS . ' WHERE id = ?');
    $s->execute([$id]);
    return $s->fetch(PDO::FETCH_ASSOC) ?: null;
}

/**
 * Rattache une installation au joueur retrouvé grâce à son compte Strava. Si elle avait déjà créé
 * un autre joueur (pseudo saisi avant la reconnexion), ses amis passent au joueur retrouvé et le
 * doublon disparaît. Les autres installations du joueur continuent de marcher.
 */
function adopt_player(PDO $pdo, int $playerId, string $keyHash): void
{
    $dup = player_row($pdo, $keyHash);
    if ($dup !== null && (int)$dup['id'] === $playerId) return;
    $pdo->beginTransaction();
    try {
        if ($dup !== null) {
            $old = (int)$dup['id'];
            $s = $pdo->prepare('SELECT player_id, friend_id, created_at FROM ' . T_FRIENDS . ' WHERE player_id = ? OR friend_id = ?');
            $s->execute([$old, $old]);
            $links = $s->fetchAll(PDO::FETCH_ASSOC);
            $pdo->prepare('DELETE FROM ' . T_FRIENDS . ' WHERE player_id = ? OR friend_id = ?')->execute([$old, $old]);
            $has = $pdo->prepare('SELECT 1 FROM ' . T_FRIENDS . ' WHERE player_id = ? AND friend_id = ?');
            $add = $pdo->prepare('INSERT INTO ' . T_FRIENDS . ' (player_id, friend_id, created_at) VALUES (?, ?, ?)');
            foreach ($links as $l) {
                $a = (int)$l['player_id'] === $old ? $playerId : (int)$l['player_id'];
                $b = (int)$l['friend_id'] === $old ? $playerId : (int)$l['friend_id'];
                $has->execute([$a, $b]);
                $exists = (bool)$has->fetchColumn();
                $has->closeCursor();
                if ($a !== $b && !$exists) $add->execute([$a, $b, $l['created_at']]);
            }
            // L'ancienne clé d'origine du doublon et ses clés rattachées passent au joueur retrouvé.
            $s = $pdo->prepare('SELECT key_hash FROM ' . T_PLAYERS . ' WHERE id = ?');
            $s->execute([$old]);
            $origin = (string)$s->fetchColumn();
            $s->closeCursor();
            $pdo->prepare('UPDATE ' . T_KEYS . ' SET player_id = ? WHERE player_id = ?')->execute([$playerId, $old]);
            $pdo->prepare('DELETE FROM ' . T_PLAYERS . ' WHERE id = ?')->execute([$old]);
            $keys = array_unique([$origin, $keyHash]);
        } else {
            $keys = [$keyHash];
        }
        $pdo->prepare('DELETE FROM ' . T_KEYS . ' WHERE key_hash = ?')->execute([$keyHash]);
        foreach ($keys as $k) {
            $pdo->prepare('INSERT INTO ' . T_KEYS . ' (key_hash, player_id, created_at) VALUES (?, ?, ?)')
                ->execute([$k, $playerId, gmdate('Y-m-d H:i:s')]);
        }
        $pdo->commit();
    } catch (Throwable $e) {
        $pdo->rollBack();
        error_log('kilomorph: rattachement impossible : ' . $e->getMessage());
        reply(['error' => 'retry', 'message' => 'Réessaie.'], 409);
    }
}

function public_player(array $r, bool $friend = false): array
{
    return ['pseudo' => (string)$r['pseudo'], 'tag' => (string)$r['tag'], 'species' => $r['species'] !== null ? (string)$r['species'] : null, 'friend' => $friend];
}

/** Joueur désigné par pseudo + code (ami à ajouter ou retirer). */
function find_player(PDO $pdo, array $input): array
{
    $pseudo = clean_pseudo($input['pseudo'] ?? null);
    $tag = clean_tag($input['tag'] ?? null);
    if ($pseudo === null || $tag === null) reply(['error' => 'bad_player'], 400);
    $s = $pdo->prepare('SELECT id, pseudo, tag, species FROM ' . T_PLAYERS . ' WHERE pseudo_lc = ? AND tag = ?');
    $s->execute([lower($pseudo), $tag]);
    $r = $s->fetch(PDO::FETCH_ASSOC);
    if (!$r) reply(['error' => 'unknown_player', 'message' => 'Joueur introuvable.'], 404);
    return $r;
}

function social_route(string $route, array $input): never
{
    $pdo = db();
    if ($pdo === null) reply(['error' => 'no_db', 'message' => 'Base de données non configurée'], 503);
    $key = is_string($input['key'] ?? null) && preg_match('/^[0-9a-f]{32,128}$/', $input['key']) ? $input['key'] : null;
    if ($key === null) reply(['error' => 'missing_key'], 401);
    $hash = hash('sha256', $key);
    $me = player_row($pdo, $hash);
    $now = gmdate('Y-m-d H:i:s');

    if ($route === 'player') {
        $pseudo = array_key_exists('pseudo', $input) ? clean_pseudo($input['pseudo']) : null;
        if (array_key_exists('pseudo', $input) && $pseudo === null) {
            reply(['error' => 'bad_pseudo', 'message' => 'Pseudo : 3 à 16 lettres ou chiffres (et _ - .).'], 400);
        }
        $species = is_string($input['species'] ?? null) && preg_match('/^[a-z0-9_]{1,40}$/', $input['species']) ? $input['species'] : null;
        if ($me === null) {
            if ($pseudo === null) reply(['error' => 'bad_pseudo', 'message' => 'Choisis un pseudo.'], 400);
            $ip = hash('sha256', (string)($_SERVER['REMOTE_ADDR'] ?? ''));
            $pdo->prepare('DELETE FROM ' . T_SIGNUPS . ' WHERE created_at < ?')->execute([gmdate('Y-m-d H:i:s', time() - 3600)]);
            $c = $pdo->prepare('SELECT COUNT(*) FROM ' . T_SIGNUPS . ' WHERE ip_hash = ?');
            $c->execute([$ip]);
            if ((int)$c->fetchColumn() >= PLAYERS_PER_IP_HOUR) reply(['error' => 'too_many', 'message' => 'Trop d’inscriptions : réessaie dans une heure.'], 429);
            $tag = free_tag($pdo, lower($pseudo));
            try {
                $pdo->prepare('INSERT INTO ' . T_PLAYERS . ' (key_hash, pseudo, pseudo_lc, tag, species, created_at, last_seen) VALUES (?, ?, ?, ?, ?, ?, ?)')
                    ->execute([$hash, $pseudo, lower($pseudo), $tag, $species, $now, $now]);
            } catch (PDOException $e) {
                // Même clé envoyée deux fois en même temps, ou code pris entre-temps : on relit.
                $me = player_row($pdo, $hash);
                if ($me === null) reply(['error' => 'retry', 'message' => 'Réessaie.'], 409);
                reply(public_player($me));
            }
            $pdo->prepare('INSERT INTO ' . T_SIGNUPS . ' (ip_hash, created_at) VALUES (?, ?)')->execute([$ip, $now]);
            reply(['pseudo' => $pseudo, 'tag' => $tag, 'species' => $species, 'friend' => false]);
        }
        $newPseudo = $pseudo ?? (string)$me['pseudo'];
        $tag = lower($newPseudo) === lower((string)$me['pseudo']) ? (string)$me['tag'] : free_tag($pdo, lower($newPseudo), (string)$me['tag']);
        $pdo->prepare('UPDATE ' . T_PLAYERS . ' SET pseudo = ?, pseudo_lc = ?, tag = ?, species = COALESCE(?, species), last_seen = ? WHERE id = ?')
            ->execute([$newPseudo, lower($newPseudo), $tag, $species, $now, $me['id']]);
        reply(public_player(player_row($pdo, $hash)));
    }

    if ($me === null) reply(['error' => 'no_player', 'message' => 'Choisis d’abord ton pseudo.'], 403);
    $myId = (int)$me['id'];
    $friendIds = static function () use ($pdo, $myId): array {
        $s = $pdo->prepare('SELECT friend_id FROM ' . T_FRIENDS . ' WHERE player_id = ?');
        $s->execute([$myId]);
        return array_map('intval', $s->fetchAll(PDO::FETCH_COLUMN));
    };

    switch ($route) {
        case 'search':
            $q = is_string($input['q'] ?? null) ? trim($input['q']) : '';
            $tag = null;
            if (str_contains($q, '#')) {
                [$q, $t] = explode('#', $q, 2);
                $tag = clean_tag($t);
                $q = trim($q);
            }
            if (!preg_match('/^[\p{L}\p{N}_.\-]{2,16}$/u', $q)) reply(['players' => []]);
            $like = str_replace(['!', '%', '_'], ['!!', '!%', '!_'], lower($q)) . '%';
            $sql = 'SELECT id, pseudo, tag, species FROM ' . T_PLAYERS . " WHERE pseudo_lc LIKE ? ESCAPE '!' AND id <> ?";
            $args = [$like, $myId];
            if ($tag !== null) { $sql .= ' AND tag = ?'; $args[] = $tag; }
            $sql .= ' ORDER BY (pseudo_lc = ?) DESC, last_seen DESC LIMIT 20';
            $args[] = lower($q);
            $s = $pdo->prepare($sql);
            $s->execute($args);
            $friends = array_flip($friendIds());
            reply(['players' => array_map(static fn($r) => public_player($r, isset($friends[(int)$r['id']])), $s->fetchAll(PDO::FETCH_ASSOC))]);
        case 'friends':
            $s = $pdo->prepare('SELECT p.id, p.pseudo, p.tag, p.species FROM ' . T_FRIENDS . ' f JOIN ' . T_PLAYERS . ' p ON p.id = f.friend_id WHERE f.player_id = ? ORDER BY p.pseudo_lc');
            $s->execute([$myId]);
            $pdo->prepare('UPDATE ' . T_PLAYERS . ' SET last_seen = ? WHERE id = ?')->execute([$now, $myId]);
            reply(['friends' => array_map(static fn($r) => public_player($r, true), $s->fetchAll(PDO::FETCH_ASSOC))]);
        case 'friend_add':
            $f = find_player($pdo, $input);
            if ((int)$f['id'] === $myId) reply(['error' => 'self', 'message' => 'C’est toi !'], 400);
            if (count($friendIds()) >= FRIENDS_MAX) reply(['error' => 'friends_full', 'message' => 'Liste d’amis pleine.'], 409);
            try {
                $pdo->prepare('INSERT INTO ' . T_FRIENDS . ' (player_id, friend_id, created_at) VALUES (?, ?, ?)')->execute([$myId, (int)$f['id'], $now]);
            } catch (PDOException $e) {
                // Déjà ami : rien à faire.
            }
            reply(['ok' => true, 'player' => public_player($f, true)]);
        case 'friend_remove':
            $f = find_player($pdo, $input);
            $pdo->prepare('DELETE FROM ' . T_FRIENDS . ' WHERE player_id = ? AND friend_id = ?')->execute([$myId, (int)$f['id']]);
            reply(['ok' => true]);
    }
    reply(['error' => 'not_found'], 404);
}
