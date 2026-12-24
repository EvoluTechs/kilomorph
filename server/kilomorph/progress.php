<?php
/*
 * Sauvegarde de la progression de Kilomorph (inclus par strava.php, jamais appelé directement).
 *
 * Après une réinstallation (ou sur un autre téléphone), le joueur se reconnecte avec Strava et
 * retrouve son pseudo#code, ses amis, son compagnon, ses éclats et ses objets. Le compte est
 * l'athlète Strava, prouvé par son jeton d'accès (athlete_from_token, bonus.php).
 *
 * Aucune donnée d'activité Strava ici (règles Strava) : ni sorties, ni km, ni niveau, ni records.
 * On garde seulement « since », la date à partir de laquelle les sorties comptent : l'app relit
 * ces sorties chez Strava et recalcule le reste.
 *
 * Routes (POST, corps JSON, toujours avec access_token) :
 *   progress_get    { key }        -> { found, data, player } ; rattache cette installation au joueur
 *   progress_save   { key, data }  -> enregistre (remplace) la progression
 *   progress_delete {}             -> efface la progression (« Recommencer »)
 */

if (!defined('KILOMORPH')) { http_response_code(404); exit; }

const T_PROGRESS = 'kilomorph_progress';
const PROGRESS_MAX_BYTES = 60000; // une colonne TEXT de MySQL tient 65 535 octets

function progress_schema(PDO $pdo): void
{
    $pdo->exec('CREATE TABLE IF NOT EXISTS ' . T_PROGRESS . ' (
        athlete_id BIGINT NOT NULL PRIMARY KEY,
        player_id BIGINT NULL,
        data TEXT NOT NULL,
        created_at DATETIME NOT NULL,
        updated_at DATETIME NOT NULL
    )');
}

/** Ne garde que les champs de jeu connus, bien formés ; null si la progression est inutilisable. */
function clean_progress(mixed $d): ?array
{
    if (!is_array($d)) return null;
    $out = [];
    $id = static fn(mixed $v, string $re = '/^[A-Za-z0-9_:.\-]{1,60}$/'): bool => is_string($v) && preg_match($re, $v) === 1;
    if ($id($d['species'] ?? null, '/^[a-z0-9_]{1,40}$/')) $out['species'] = $d['species'];
    foreach (['shards', 'since', 'records_from'] as $k) {
        if (is_int($d[$k] ?? null) && $d[$k] >= 0 && $d[$k] <= 100_000_000_000) $out[$k] = $d[$k];
    }
    foreach (['owned', 'owned_species', 'claimed', 'credited'] as $k) {
        if (is_array($d[$k] ?? null)) $out[$k] = array_values(array_unique(array_filter($d[$k], static fn($v) => $id($v))));
    }
    $worn = [];
    foreach (is_array($d['equipped'] ?? null) ? $d['equipped'] : [] as $slot => $item) {
        if ($id($slot, '/^[A-Z]{1,20}$/') && $id($item)) $worn[$slot] = $item;
    }
    $out['equipped'] = (object)$worn;
    if (is_bool($d['performance'] ?? null)) $out['performance'] = $d['performance'];
    return isset($out['since'], $out['shards']) ? $out : null;
}

function progress_row(PDO $pdo, int $athlete): ?array
{
    $s = $pdo->prepare('SELECT player_id, data FROM ' . T_PROGRESS . ' WHERE athlete_id = ?');
    $s->execute([$athlete]);
    return $s->fetch(PDO::FETCH_ASSOC) ?: null;
}

function progress_route(string $route, array $input): never
{
    $pdo = db();
    if ($pdo === null) reply(['error' => 'no_db', 'message' => 'Base de données non configurée'], 503);
    $token = is_string($input['access_token'] ?? null) && $input['access_token'] !== '' && strlen($input['access_token']) < 200 ? $input['access_token'] : null;
    $athlete = athlete_from_token($pdo, $token);
    $keyHash = is_string($input['key'] ?? null) && preg_match('/^[0-9a-f]{32,128}$/', $input['key']) ? hash('sha256', $input['key']) : null;
    $saved = progress_row($pdo, $athlete);
    $player = $saved !== null && $saved['player_id'] !== null ? player_by_id($pdo, (int)$saved['player_id']) : null;

    switch ($route) {
        case 'progress_get':
            if ($saved === null) reply(['found' => false]);
            if ($player !== null && $keyHash !== null) adopt_player($pdo, (int)$player['id'], $keyHash);
            reply(['found' => true, 'data' => json_decode((string)$saved['data']), 'player' => $player !== null ? public_player($player) : null]);
        case 'progress_save':
            $data = clean_progress($input['data'] ?? null);
            $json = $data !== null ? json_encode($data, JSON_UNESCAPED_SLASHES) : false;
            if ($json === false) reply(['error' => 'bad_progress'], 400);
            if (strlen($json) > PROGRESS_MAX_BYTES) reply(['error' => 'too_big'], 413);
            // Le joueur déjà rattaché reste le bon ; sinon, celui de cette installation.
            $playerId = $player['id'] ?? ($keyHash !== null ? (player_row($pdo, $keyHash)['id'] ?? null) : null);
            $update = static fn() => $pdo->prepare('UPDATE ' . T_PROGRESS . ' SET player_id = ?, data = ?, updated_at = ? WHERE athlete_id = ?')
                ->execute([$playerId, $json, now_utc(), $athlete]);
            if ($saved !== null) {
                $update();
            } else {
                try {
                    $pdo->prepare('INSERT INTO ' . T_PROGRESS . ' (athlete_id, player_id, data, created_at, updated_at) VALUES (?, ?, ?, ?, ?)')
                        ->execute([$athlete, $playerId, $json, now_utc(), now_utc()]);
                } catch (PDOException $e) {
                    $update(); // deux envois simultanés : la ligne vient d'être créée
                }
            }
            reply(['ok' => true]);
        case 'progress_delete':
            $pdo->prepare('DELETE FROM ' . T_PROGRESS . ' WHERE athlete_id = ?')->execute([$athlete]);
            reply(['ok' => true]);
    }
    reply(['error' => 'not_found'], 404);
}
