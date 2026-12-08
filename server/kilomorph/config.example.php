<?php
// Copie ce fichier en « config.php » (même dossier) sur l'hébergement OVH, puis remplis-le.
// config.php n'est JAMAIS envoyé dans le dépôt GitHub : il contient le Client Secret.

// Appli développeur Strava (strava.com/settings/api).
const STRAVA_CLIENT_ID = '';      // ex. '123456' (public)
const STRAVA_CLIENT_SECRET = '';  // privé : ne le donne à personne

// Base MySQL OVH (facultatif). Sert seulement à compter les athlètes reliés (Strava limite
// l'appli à 10 athlètes avant revue). Tables préfixées « kilomorph_ ». Laisser DB_HOST vide
// pour ne pas utiliser de base.
const DB_HOST = '';               // ex. 'monsite.mysql.db'
const DB_NAME = '';
const DB_USER = '';
const DB_PASSWORD = '';
