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

## Coureurs gratuits (v0.17.0) : personnages déjà rigués

Deux personnages Quaternius (CC0, `quaternius_cc0-female-character-1349.glb` et
`quaternius_cc0-male-character-1354.glb`, copies dans `/mnt/project-files/personnages/`) donnent
les 4 compagnons gratuits : coureuse et coureur, chacun en tenue route (dossard, short, bandeau)
et en tenue trail (gilet d'hydratation, flasques, sac, manchons). Les 10 compagnons Pixabay
passent en boutique.

    python3 skinned.py femme.glb homme.glb       # écrit /tmp/rig/<id>.json pour les 4 tenues
    export NODE_PATH=$(npm root -g)
    for n in coureuse_route coureuse_trail coureur_route coureur_trail; do
      node export-external.js "$PWD/../companion-render/index.html" /tmp/rig/$n.json ../../app/src/main/assets/models/$n.kmm sylve
    done
    node ../companion-render/render-stills.js ../../app/src/main/assets coureuse_route coureuse_trail coureur_route coureur_trail
    # puis /tmp/<id>.png -> assets/frames/<id>.webp (PIL, qualité 85)

`skinned.py` pose le maillage dans la 1re image de l'animation « Idle », regroupe les 42
articulations du GLB sur les 17 os du squelette bipède (2 os par sommet), colorie chaque
triangle (pas de texture : KMM4 à couleurs par sommet ; les triangles sont coupés aux limites de
couleur pour des bords nets) et ajoute les pièces de la tenue (boîtes et cylindres fixés sur un
os). Les tenues sont dans `OUTFITS`. `export-external.js` utilise maintenant playwright.

## Stylized Nature MegaKit (v0.23.0)

Pack Quaternius (CC0, version gratuite « Standard », 68 modèles), livré en .gltf avec textures à
découpe alpha (feuillages en cartes). `gltf2glb.py` le convertit en GLB autonomes (textures 256 px),
rangés dans `/mnt/project-files/deco/megakit/`. Les décors tirés du pack portent le préfixe `nk_`
dans `build-props.sh`, `PROP_H` et les biomes de `trail.js`.

`deco.py` traite les matériaux `alphaMode: MASK` (le rendu de l'app n'a pas de transparence) :
- plus de 150 cartes de feuilles : elles sont regroupées en touffes (k-moyennes) et chaque touffe
  devient une enveloppe convexe à facettes (`puffs`) ;
- sinon (sapins, fougères, fleurs) : les faces presque transparentes sont retirées, le reste est
  réduit sans garder les bords ;
- teinte `f=RRGGBB` : recolore le seul feuillage (ex. `nk_arbre5_auto`, `nk_tordu_vert`).

## Ultimate Stylized Nature (v0.24.0)

Second pack Quaternius (CC0, Google Drive du site), dont seul le dossier glTF sert : 36 modèles
(bouleaux, érables, 10 arbres morts, buissons, fleurs, herbes). Feuillage en `alphaMode: BLEND`,
traité comme `MASK`. GLB convertis dans `/mnt/project-files/deco/ultimate/`, préfixe `us_`.
Les cartes de feuilles à un quad par grappe (au moins 20 pièces de ≤ 2,5 faces) passent aussi en touffes.

## Objets de boutique (v0.25.0) : `shop.py`

Familiers, déco d'île et chapeaux rigolos viennent de GLB Quaternius (CC0) publiés sur Pixabay par
Quaternius_CC0. `shop.py` réutilise `deco.build` (réduction, couleur par face, hauteur 1, base à y = 0)
et écrit un petit KMM4 statique par objet dans `app/src/main/assets/models/shop/<id>.kmm` (tous les
sommets sur l'os 0). La liste (id, n° Pixabay, budget de triangles) est `shop-items.tsv` ; sources et
licences : `docs/SOURCES-boutique.md`. GLB d'origine : dossier du projet `boutique/glb/`.

    python3 shop.py /chemin/des/glb ../../app/src/main/assets/models/shop shop-items.tsv

Dans l'app : `gl/ShopModels.kt` charge les modèles ; le familier se pose devant l'île (petits bonds, ou
vol plané si `fly`) et trottine à côté du compagnon en balade ; la déco se pose derrière, à gauche ;
les chapeaux GLB passent par `Accessories.hat` (taille max = `size`). Récupération : pages Pixabay lues
dans Chrome (fetch du GLB « processed_… » depuis la page), regroupées en un seul fichier téléchargé.

### Rendu affiné (v0.28.0)

`skinned.py` affine maintenant le maillage (`smooth.py`, il faut `pip install scipy trimesh embreex`) :
sommets soudés, une passe de subdivision de Loop (4 fois plus de triangles, arêtes de plus de
55° gardées vives ; `KM_LEVELS=0` pour s'en passer), normales lissées par groupes (50°), poids de
peau interpolés puis 2 os gardés. L'occlusion ambiante (lancer de rayons, 40 par sommet) est
cuite dans les couleurs. Chaque sommet porte une brillance (octet 23 du sommet KMM4, `GLOSS` par
matériau) : quand elle est non nulle, le shader (GlView.kt, skin-shaders.js) passe en éclairage
« personnage » (lumière enveloppante, reflet du soleil, liseré de ciel sur les contours) ; les
autres modèles (octet à 0) ne changent pas. L'ombre au sol de ces modèles est un dégradé radial
(`softShadow`). Détails de tenue : semelle intermédiaire, talon et bout de chaussure, laçage,
bande latérale, ceinture et ourlet du short, liserés du haut, montre au poignet.

## Familiers animés (pets.py, v0.29.0)

Les animaux Quaternius sont riggés et livrés avec leurs animations. `pets.py` garde le maillage
skinné (2 os par sommet, 30 os au plus) et échantillonne 24 images des clips repos / marche /
course (Gallop, Run, Walk) ou vol (Flying) dans `assets/models/shop/<id>.kma` ; le `.kmm` du
familier est remplacé. `gl/PetBody.kt` mélange les clips selon la vitesse.

    python3 pets.py /mnt/project-files/boutique/glb ../../app/src/main/assets/models/shop shop-items.tsv [id ...]

Sans GLB d'origine (cheval blanc 1081, baleine 1472, araignée 1368, guêpe 1463, poisson-globe 1265),
le familier reste rigide et n'a que le mouvement procédural.
