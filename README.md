# Kilomorph

Application Android de défis de course : chaque km couru (via Strava) fait évoluer un compagnon 3D.

## Ce que contient la v1 (version de test)
- 4 compagnons 3D originaux (Braise, Sylve, Galet, Brise), 7 stades chacun, rendus en 3D
  (modèles 3D pré-calculés en vues tournantes, `app/src/main/assets/frames/`).
- Fond nature lac et montagne animé, plans en parallaxe pendant les changements d'écran.
- Écrans : accueil en 2 étapes (choix du compagnon, connexion Strava), Accueil, Défis,
  Compagnon (évolution), Boutique et Passe de saison, Profil.
- Données de démonstration tant que Strava et le serveur ne sont pas branchés.

## Stack
- Kotlin + Jetpack Compose (Material 3), minSdk 26
- 3D : modèles three.js (r159) pré-calculés en 36 vues par créature (`tools/companion-render`), affichés en rotation dans Compose
- Strava : OAuth mobile (`kilomorph://kilomorph.app/strava`), voir [docs/STRAVA_SETUP.md](docs/STRAVA_SETUP.md)
- Backend : Supabase, à venir (échange de jeton Strava, webhooks, XP)

## Construire
- Chaque push sur `main` produit un APK de test dans l'onglet **Actions** (artefact `kilomorph-debug-apk`).
- En local : `./gradlew assembleDebug` (JDK 17+, SDK Android 37).

## Crédits
- three.js (licence MIT), polices Inter et Space Grotesk (SIL Open Font License).

## Widget
`widget/` : le compagnon sur son île et le défi de la semaine, sur l'écran d'accueil du téléphone (3 mises en
page selon la taille). Il relit les préférences sans ouvrir l'app et se redessine en quittant l'app, après chaque
vérification Strava de fond, à minuit, au lever et au coucher du soleil. Vérification : workflow « Emulator check »,
`emu-widget.sh` (captures dans la Release `emu-widget`).
