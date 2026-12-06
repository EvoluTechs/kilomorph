# Kilomorph

Application Android de défis de course : les km parcourus (via Strava) font évoluer un personnage 3D.

## Stack
- Kotlin + Jetpack Compose (Material 3)
- 3D : SceneView (Filament), modèles glTF/GLB — à venir
- Données de course : API Strava (OAuth + webhooks) — à venir
- Backend : Supabase — à venir

## Construire
- Android Studio : ouvrir le dossier, puis Run.
- Ligne de commande : `./gradlew assembleDebug` (JDK 17+).
- Chaque push sur `main` produit un APK de debug téléchargeable dans l'onglet Actions de GitHub.
