# Kilomorph

Application Android de défis de course : chaque km couru (via Strava) fait évoluer un compagnon 3D.

## Ce que contient la v1 (version de test)
- 4 compagnons 3D originaux (Braise, Sylve, Galet, Brise), 7 stades chacun, rendus en temps réel
  (three.js embarqué dans l'app, `app/src/main/assets/companion/`).
- Fond nature lac et montagne animé, plans en parallaxe pendant les changements d'écran.
- Écrans : accueil en 2 étapes (choix du compagnon, connexion Strava), Accueil, Défis,
  Compagnon (évolution), Boutique et Passe de saison, Profil.
- Données de démonstration tant que Strava et le serveur ne sont pas branchés.

## Stack
- Kotlin + Jetpack Compose (Material 3), minSdk 26
- 3D : three.js r159 dans une WebView transparente (pas de réseau)
- Strava : OAuth mobile (`kilomorph://kilomorph.app/strava`), voir [docs/STRAVA_SETUP.md](docs/STRAVA_SETUP.md)
- Backend : Supabase, à venir (échange de jeton Strava, webhooks, XP)

## Construire
- Chaque push sur `main` produit un APK de test dans l'onglet **Actions** (artefact `kilomorph-debug-apk`).
- En local : `./gradlew assembleDebug` (JDK 17+, SDK Android 37).

## Crédits
- three.js (licence MIT), polices Inter et Space Grotesk (SIL Open Font License).
