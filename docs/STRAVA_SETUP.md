# Créer l'appli développeur Strava pour Kilomorph

Tant que ces étapes ne sont pas faites, l'app tourne en **mode démo** (chiffres d'exemple).

1. Se connecter sur https://www.strava.com/settings/api avec le compte Strava d'EvoluTechs.
   Un abonnement Strava est exigé pour utiliser l'API.
2. Remplir le formulaire :
   - **Application Name** : Kilomorph
   - **Category** : Training
   - **Website** : https://kilomorph.app (ou le site EvoluTechs)
   - **Authorization Callback Domain** : `kilomorph.app`
   - Ajouter le logo de l'app.
3. Valider. Strava affiche un **Client ID** (public) et un **Client Secret** (privé).
4. Mettre le Client ID dans GitHub : dépôt › Settings › Secrets and variables › Actions ›
   *New repository secret*, nom `STRAVA_CLIENT_ID`. La prochaine compilation l'intégrera à l'APK
   et le bouton « Se connecter avec Strava » apparaîtra.
5. **Ne jamais** mettre le Client Secret dans l'app : il servira au serveur Kilomorph
   (échange du code d'autorisation contre un jeton, webhooks).

Limites à connaître : l'appli commence en « Single Player Mode » (1 athlète), passe à 10 athlètes
depuis le tableau de bord, et au-delà il faut demander une revue à Strava.

Adresse de retour utilisée par l'app : `kilomorph://kilomorph.app/strava`.
