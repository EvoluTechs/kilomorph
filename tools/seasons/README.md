# Compagnons de saison

Quatre personnages originaux, dessinés par le code (rien d'importé) : Boréal (hiver), Pétale
(printemps), Solal (été), Noisette (automne).

- `sculpt.py` : formes lisses en distances signées, fondues entre elles, puis maillage, couleurs,
  occlusion, squelette et export KMM4.
- `creatures.py` : une fonction par personnage. `python3 creatures.py [boreal …]` écrit
  `app/src/main/assets/models/<id>.kmm` en quelques secondes (`pip install numpy scikit-image`).
- `preview.js` : planche de contrôle (face, trois quarts, profil, dos, marche) sans émulateur :
  `NODE_PATH=$(npm root -g) node preview.js planche.png boreal,petale`.
- Vignettes `assets/frames/<id>.webp` : `../companion-render/render-stills.js`, puis WebP qualité 85.

Règles : regard vers +x, pieds à y = 0, environ 1 de haut, 30 os au plus. Les os `EYE` clignent et
`MOUTH` sourit (`gl/Rig.kt`). Bras de rang 4 : tient un objet.

Dans l'app : `Species` (`data/Game.kt`, champ `season` = mois où la saison commence), place du chapeau
dans `gl/Accessories.kt`. Le compagnon se gagne quand tous les défis de la route sont réussis
(`AppState.companionsWaiting`) ; s'il n'a pas été accueilli à temps, il attend toute la saison suivante.
Il rejoint `owned_species`, déjà sauvegardé par le serveur. Vérification : `emu-compagnon.sh`.
