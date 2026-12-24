# Îles flottantes

30 îles originales (l'île de départ et 29 de la boutique), construites à partir de formes simples.

- `mesh.py` : briques de maillage, occlusion ambiante cuite dans les couleurs, export KMM4.
- `isles.py` : une fonction par île. `python3 isles.py [ile_xxx ...]` écrit
  `app/src/main/assets/models/isles/<id>.kmm` (toutes en quelques secondes ; numpy suffit).
- `preview.js` : planche de contrôle avec les vrais shaders de l'app (lus dans `GlView.kt`), par exemple
  `node preview.js iles.png ile 5 380` ou `node preview.js scene.png scene 6 330 ile_base,ile_or` (avec compagnon).

Règles : rayon 0,88, sol à y = 0, centre plat et dégagé (rayon 0,55), rien de haut en (-0,50 ; -0,32)
(déco achetée) ni en (0,30 ; 0,50) (familier). `with m.air():` pour ce qui flotte : l'app l'anime (`gl/Isles.kt`).

Nouvelle île : une fonction, une entrée dans `ALL`, une ligne dans `data/Cosmetics.kt` avec le même identifiant.
