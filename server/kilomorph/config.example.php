<?php
// Copie ce fichier en « config.php » (même dossier) sur l'hébergement OVH, puis remplis-le.
// config.php n'est JAMAIS envoyé dans le dépôt GitHub : il contient le Client Secret.

// Appli développeur Strava (strava.com/settings/api).
const STRAVA_CLIENT_ID = '';      // ex. '123456' (public)
const STRAVA_CLIENT_SECRET = '';  // privé : ne le donne à personne

// Base MySQL OVH : nécessaire pour les codes promo et le parrainage. Sert aussi à compter les athlètes reliés (Strava limite
// l'appli à 10 athlètes avant revue). Tables préfixées « kilomorph_ ». Laisser DB_HOST vide
// pour ne pas utiliser de base.
const DB_HOST = '';               // ex. 'monsite.mysql.db'
const DB_NAME = '';
const DB_USER = '';
const DB_PASSWORD = '';

// Parrainage (facultatif : valeurs par défaut ci-dessous si rien n'est indiqué).
// const REFERRAL_REWARD_REFEREE = 300;  // éclats offerts au filleul
// const REFERRAL_REWARD_REFERRER = 300; // éclats offerts au parrain, par filleul
// const REFERRAL_MAX = 20;              // filleuls récompensés au plus par parrain
// const REFERRAL_DAYS = 30;             // délai après la 1re connexion pour entrer un code de parrain
// Codes promo : table kilomorph_promo_codes dans phpMyAdmin (voir docs/CODES_PROMO.md).
