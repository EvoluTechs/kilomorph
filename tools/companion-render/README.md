# Rendu des compagnons

`index.html` + `creatures.js` construisent les 28 créatures (4 compagnons × 7 stades) en 3D avec three.js.
`render-frames.js` les photographie sous 36 angles dans un Chrome sans écran :

    npm install puppeteer
    node render-frames.js "$PWD/index.html" /tmp/frames 36

Convertir ensuite les PNG en WebP (qualité 80) dans `app/src/main/assets/frames/`,
nommés `<espece>_<stade>_<vue>.webp`.
