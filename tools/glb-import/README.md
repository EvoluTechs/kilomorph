# Import d'un modèle 3D externe (GLB) comme compagnon

Premier essai : « Citrouille » (Pixabay, PixelLabs, modèle n° 5782, licence Pixabay :
usage commercial et modifications autorisés, revente du fichier seul interdite).
Le fichier source n'est pas dans le dépôt (50 Mo) : il est dans les fichiers du projet.

1. `rig_pumpkin.py` : articulations relevées sur des coupes du maillage, découpage du
   corps (tête, lanterne, bras, jambes, tronc), poids de peau (2 os par sommet), puis
   remise en pose neutre (le modèle d'origine est figé en pleine foulée).
2. `python3 export_pumpkin.py <citrouille.glb> ../../app/src/main/assets/models`
   écrit `/tmp/citrouille.json` et la texture `citrouille.webp` (2048 px).
3. `node export-external.js "$PWD/../companion-render/index.html" /tmp/citrouille.json ../../app/src/main/assets/models/citrouille.kmm braise`
   (puppeteer, comme `export-models.js`) emballe le tout au format KMM5 avec l'île et l'ombre.

KMM5 = KMM4 + 4 octets par sommet (uint16 u, v ; 65535 = sans texture), squelette
« bipède » (type 3) : bassin, dos, poitrail, cou, tête, cuisses, jambes, pieds, bras,
avant-bras, mains (rôles 19 à 21).

## Outil générique (v0.10.0) : les 10 compagnons

Les compagnons Braise, Sylve, Galet et Brise (procéduraux, à stades) sont retirés ; il
n'y a plus d'évolution, un seul modèle par compagnon. Les 9 nouveaux modèles Pixabay
(PixelLabs) passent par trois scripts :

1. `python3 prep.py <modèle.glb> /tmp/rig/<nom>.npz /tmp/rig/<nom>.webp 30000` : lecture du
   GLB, rotation du nœud, pose au sol, réduction à 30 000 triangles en gardant la texture
   (pymeshlab, il faut `apt-get install libopengl0`).
2. `python3 rig.py <nom> ../../app/src/main/assets/models` : squelette et peau décrits dans
   `models.py` (repères, os, régions du maillage), écrit `/tmp/rig/<nom>.json`.
3. `node export-external.js "$PWD/../companion-render/index.html" /tmp/rig/<nom>.json ../../app/src/main/assets/models/<id>.kmm sylve`
   puis texture ramenée à 1024 px.

Noms des sources → id dans l'app : taureau (angry-bull 2790), raton (raccoon 2735),
esprit (forest-spirit 6207), squelette (cute-skeleton 3515), poupee (burlap-doll 5981),
inconnu → robot (glb 3347), fantome (ghost-spirit 3368), faucheuse (grim-reaper 3011),
planete → dragonnet (tiny-planet 2830).

Genres d'animation (Rig.kt) : 1 quadrupède (taureau), 3 bipède (citrouille, raton,
squelette, robot), 4 flottant (fantôme, faucheuse, dragonnet sur son nuage), 5 dandineur
(esprit, poupée : pieds sans jambes). Rang des bras : pair = gauche, impair = droite ;
0-1 bras libre, 2-3 lanterne (pendule), 4-5 tient un objet.

## Décors des biomes (deco.py)

`deco.py` lit des GLB de décor (arbres, bâtiments…), les allège (réduction quadrique ; pour les
feuillages faits de milliers de petites feuilles, on en garde une partie, agrandies), les pose au
sol, les ramène à une hauteur de 1 et les colorie face par face (couleur du matériau ou de la
texture). Il écrit `tools/companion-render/props.js`, que `trail.js` utilise (`glb:<nom>` dans
les arbres d'un biome, `landmarks` pour les bâtiments). Aperçu : `props-preview.html`.

Sources (non versionnées, trop lourdes) : `/mnt/project-files/deco/<biome>/`.

    ./build-props.sh        # tous les décors (liste, budgets de triangles et teintes dedans)

Syntaxe de deco.py : `nom=fichier.glb:triangles[:teinte]` (teintes : `rouge` pour la roche du
canyon, `noir` pour le bois calciné). Dans `trail.js`, `PROP_H` donne la hauteur de chaque décor
semé ; un biome les utilise via `trees` (`glb:<nom>`), `rockProps`, `scatter`, `landmarks`,
`lakeProps`, `oasisTrees`, `reedProp`. Les décors modélisés à la main (lanterne, tente, cheminée
de fée, glace, roche de lave, geyser, nuage, île flottante, temple, pont) sont dans `big()`.
