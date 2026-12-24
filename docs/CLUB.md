# Kilomorph Club et Expéditions

Abonnement, pas encore ouvert : `AppState.hasClub` est toujours faux dans la version du Play Store.
L'écran du Club affiche « À venir » à la place du bouton d'achat.
Dans la version de test, un bouton en bas de l'écran du Club l'active gratuitement.
Le GOD mode (code de l'administrateur) ouvre tout, dans toutes les versions : Club, objets, trophées,
compagnons, Expéditions, paysages. Rien n'est ajouté aux achats : on retrouve les siens en le quittant.

## Règle à garder

On fait payer du contenu de jeu, jamais l'accès aux données Strava (politique d'API Strava, § 5.8).
Import, historique, statistiques et **tous les défis** restent gratuits.

| | Gratuit | Club |
| --- | --- | --- |
| Expéditions (`data/Expeditions.kt`) | « Le marathon des mirages » | les 6 |
| Défis de saison (`data/Challenges.kt`) | un lot par défi | un second lot, et 4 objets (`Club.objects`) |
| Série | normale | 2 semaines manquées par mois pardonnées |
| Studio photo (`ui/screens/StudioScreen.kt`) | biomes atteints | les 10 biomes |
| Éclats | en jouant | 300 par mois en plus |

Les badges de régularité ignorent les jokers. Une Expédition commencée se termine sans le Club.

## Ajouter une Expédition

Une entrée dans `Expedition` (biome, km, date d'ouverture, 4 pages de carnet), un trophée dans
`tools/trophies/trophies.py` et sa ligne `t(...)` dans `data/Cosmetics.kt`.

## Enregistrement

Tout tient dans l'ensemble `challenges_claimed`, déjà sauvegardé par le serveur : `club:<défi>`,
`clubmois:<mois>`, `expon:<départ>:<id>`, `expdone:<id>`, `joker:s<semaine>`.

## Reste à faire pour vendre

Produits d'abonnement dans la Play Console, Google Play Billing dans l'app, vérification des achats
par le serveur, accord de Strava lors de la revue (plus de 10 athlètes).
