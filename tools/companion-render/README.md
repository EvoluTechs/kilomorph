# Rendu des compagnons

`index.html` + `creatures.js` construisent les 28 créatures (4 compagnons × 7 stades) en 3D avec three.js.
`render-frames.js` les photographie sous 36 angles dans un Chrome sans écran :

    npm install puppeteer
    node render-frames.js "$PWD/index.html" /tmp/frames 36

Convertir ensuite les PNG en WebP (qualité 80) dans `app/src/main/assets/frames/`,
nommés `<espece>_<stade>_<vue>.webp`.

## Modèles 3D temps réel (format KMM2)

Depuis la version 0.3, l'app affiche les compagnons en vraie 3D (OpenGL ES, `app/.../gl/`).
`export.js` convertit les créatures et le paysage de la balade (`trail.js`) en fichiers binaires :

    node export-models.js "$PWD/index.html" ../../app/src/main/assets/models

Une vue fixe par créature reste dans `assets/frames/<espèce>_<stade>.webp` (vignettes de la
boutique, et secours si OpenGL n'est pas disponible) : `render-frames.js` avec N = 1.

## Paysages du Grand Voyage (un par biome)

`trail.js` décrit les 10 biomes (`TRAIL_BIOMES`) ; `export-trails.js` exporte un paysage par biome
(`app/src/main/assets/models/trail_<biome>.kmm`) et, en option, un aperçu PNG de chacun
(`trail-preview.html`). Les bornes en km et les ciels sont dans `data/Journey.kt`.

    NODE_PATH=$(npm root -g) node export-trails.js ../../app/src/main/assets/models /tmp/trailshots
