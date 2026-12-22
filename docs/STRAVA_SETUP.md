# Brancher Strava sur Kilomorph

Tant que ces étapes ne sont pas faites, l'app tourne en **mode démo** (chiffres d'exemple).
Compter 15 minutes. Trois morceaux :

1. l'appli développeur Strava (donne un Client ID public et un Client Secret privé) ;
2. le petit serveur PHP sur l'hébergement OVH (il garde le Client Secret) ;
3. l'app, qui reçoit le Client ID et l'adresse du serveur (Claude s'en charge).

## 1. Créer l'appli développeur Strava

1. Ouvrir https://www.strava.com/settings/api avec le compte Strava d'EvoluTechs
   (un abonnement Strava est exigé pour utiliser l'API).
2. Remplir le formulaire :
   - **Application Name** : Kilomorph (le mot « Strava » est interdit dans le nom)
   - **Category** : Training
   - **Website** : le site EvoluTechs
   - **Authorization Callback Domain** : `kilomorph.app` (exactement, sans https ni barre)
   - Ajouter l'icône de l'app.
3. Valider. Strava affiche un **Client ID** (un nombre, public) et un **Client Secret** (privé).
4. Envoyer le **Client ID** à Claude. Ne jamais envoyer ni publier le Client Secret.

## 2. Installer le serveur sur l'hébergement OVH

Fichiers : dossier `server/kilomorph/` du dépôt (`strava.php`, `bonus.php`, `social.php`, `progress.php`, `.htaccess`, `config.example.php`).

1. Avec le gestionnaire FTP d'OVH (ou FileZilla), créer un dossier `kilomorph` à la racine
   du site (souvent `www/`), puis y envoyer les 6 fichiers.
   Le fichier `.htaccess` commence par un point : certains outils le masquent, l'envoyer quand même.
2. Dans ce dossier sur le serveur, copier `config.example.php` en **`config.php`** et le remplir :
   - `STRAVA_CLIENT_ID` : le Client ID ;
   - `STRAVA_CLIENT_SECRET` : le Client Secret ;
   - la base MySQL (nécessaire pour les codes promo et le parrainage) : `DB_HOST`
     (ex. `xxxxx.mysql.db`), `DB_NAME`, `DB_USER`, `DB_PASSWORD`. Le serveur crée tout seul ses
     tables `kilomorph_…` (voir `docs/CODES_PROMO.md`) ; aucune activité Strava n'y est gardée.
3. Vérifier dans le navigateur : `https://<ton-site>/kilomorph/strava.php` doit afficher
   `{"ok":true,"service":"kilomorph-strava","configured":true,"db":true}`
   (`db` vaut `false` si la base n'est pas remplie : Strava marche, mais pas les codes promo).
   `https://<ton-site>/kilomorph/config.php` doit être **refusé** (erreur 403).
4. Envoyer à Claude l'adresse `https://<ton-site>/kilomorph/strava.php`. Elle doit être en **https**.

Le site doit tourner en PHP 8 (Hébergement › Informations générales › version PHP dans
l'espace client OVH ; sinon fichier `.ovhconfig`).

## 3. L'app

Claude met le Client ID et l'adresse du serveur dans `gradle.properties`
(`kilomorph.stravaClientId`, `kilomorph.serverUrl` : ce sont des valeurs publiques), puis publie
un nouvel APK. Le bouton « Se connecter avec Strava » apparaît alors à l'accueil et dans le Profil.

## Comment ça marche

- L'app ouvre la page d'autorisation Strava (lecture seule des activités), qui revient sur
  `kilomorph://kilomorph.app/strava`.
- Le serveur échange le code contre des jetons avec le Client Secret, et les rafraîchit
  (un jeton Strava dure 6 heures). Il ne stocke aucune activité.
- L'app lit les sorties directement chez Strava : les 30 derniers jours à la première connexion, puis
  toutes les 30 minutes environ en arrière-plan et à chaque ouverture. Chaque nouvelle course
  envoie la notification « nouvelle course » qui ouvre la balade 3D.
- Comptent : course, trail, tapis (100 XP/km) ; marche et rando à moitié ; jamais les saisies
  manuelles ni les autres sports.
- « Débrancher Strava » dans le Profil révoque l'accès chez Strava et repasse en mode démo.

## Réinstallation et changement de téléphone

- La progression est sauvegardée sur le serveur (`progress.php`, table `kilomorph_progress`) quelques
  secondes après chaque changement, rattachée à l'athlète Strava. Au premier écran, « Déjà joueur ? »
  puis Strava rend pseudo, amis, compagnon, éclats, objets et défis récupérés.
- Aucune donnée d'activité n'est sauvegardée : seulement la date de début de partie. L'app relit les
  sorties chez Strava depuis cette date, puis recalcule km, niveau, badges et records.
- « Débrancher Strava » garde la sauvegarde ; « Recommencer » l'efface.
- Deux téléphones utilisés en même temps : le dernier changement envoyé l'emporte.
- Test émulateur : workflow « Emulator check », script `emu-reinstall.sh`.

## Limites Strava

L'appli commence en « Single Player Mode » (1 athlète : le propriétaire de l'appli). On passe à
10 athlètes depuis le tableau de bord Strava, et au-delà il faut demander une revue à Strava.
Lectures partagées entre tous les athlètes : 200 toutes les 15 minutes, 2 000 par jour.
