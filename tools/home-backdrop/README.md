# Fonds de l'accueil

`render.js` dessine les deux paysages de l'accueil (jour, nuit) et les exporte en calques WebP
dans `app/src/main/assets/backdrops/` (ciel, lointain, premier plan, pour la parallaxe).

    NODE_PATH=$(npm root -g) node tools/home-backdrop/render.js /tmp/apercus

Le dossier d'aperçus est optionnel. Dessins originaux. L'affichage est dans `HomeBackdrop.kt`,
le choix jour ou nuit (lever et coucher du soleil) dans `Daylight.kt`.
Vérification sur émulateur : workflow « Emulator check » avec `emu-backdrop.sh`.
