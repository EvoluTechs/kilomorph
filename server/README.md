# Serveur Strava de Kilomorph

Un script PHP (`kilomorph/strava.php`, avec `bonus.php` pour les codes promo et le parrainage,
`social.php` pour les pseudos et amis, `progress.php` pour la sauvegarde de la progression) pour l'hébergement OVH : il garde le Client Secret
Strava, échange le code d'autorisation contre des jetons, les rafraîchit et les révoque.
Aucune activité Strava n'est stockée. Installation : voir `docs/STRAVA_SETUP.md`.

Tests (PHP 8 avec curl et pdo_sqlite, faux Strava local) : `bash server/test/run.sh`
