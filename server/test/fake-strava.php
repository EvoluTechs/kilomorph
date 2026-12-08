<?php
// Faux Strava pour les tests : php -S 127.0.0.1:PORT test/fake-strava.php
$path = parse_url($_SERVER['REQUEST_URI'], PHP_URL_PATH);
parse_str(file_get_contents('php://input'), $form);
file_put_contents(sys_get_temp_dir() . '/kilomorph-fake.json', json_encode(['path' => $path, 'form' => $form, 'auth' => $_SERVER['HTTP_AUTHORIZATION'] ?? null]));
header('Content-Type: application/json');
if ($path === '/oauth/revoke') { http_response_code(200); exit; }
if ($path === '/api/v3/athlete') {
    $ids = ['Bearer acc' => 42, 'Bearer amie' => 43, 'Bearer ami2' => 44, 'Bearer ancien' => 45];
    $id = $ids[$_SERVER['HTTP_AUTHORIZATION'] ?? ''] ?? 0;
    if (!$id) { http_response_code(401); echo '{"message":"Authorization Error"}'; exit; }
    echo json_encode(['id' => $id, 'firstname' => 'T' . $id]); exit;
}
if (($form['client_secret'] ?? '') !== 's3cret') { http_response_code(401); echo '{"message":"Bad Request"}'; exit; }
if (($form['code'] ?? '') === 'bad') { http_response_code(400); echo '{"message":"Bad Request","errors":[{"field":"code","code":"invalid"}]}'; exit; }
echo json_encode(['token_type' => 'Bearer', 'access_token' => 'acc', 'refresh_token' => 'ref2', 'expires_at' => 1900000000, 'expires_in' => 21600,
    'scope' => 'read activity:read_all', 'athlete' => ['id' => 42, 'firstname' => 'Yan', 'lastname' => 'X']]);
