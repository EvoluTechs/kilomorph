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
avant-bras, mains (rôles 19 à 21). Un seul modèle sert pour les 7 stades.
