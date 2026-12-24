# Fonds de l'accueil et des autres onglets

`render.js` dessine les deux paysages de l'app (jour, nuit) et les exporte en calques WebP
dans `app/src/main/assets/backdrops/` (ciel, lointain, lac, premier plan). Le dessin déborde de 160 unités à droite de l'accueil :
les calques y glissent en parallaxe d'un onglet à l'autre (4 glissements de 40 au plus). Le lac suit
le ciel, pour que le reflet reste sous l'astre.

    NODE_PATH=$(npm root -g) node tools/home-backdrop/render.js /tmp/apercus

Le dossier d'aperçus est optionnel. Dessins originaux. L'affichage est dans `HomeBackdrop.kt`,
le choix jour ou nuit (lever et coucher du soleil) dans `Daylight.kt`.
Vérification sur émulateur : workflow « Emulator check » avec `emu-backdrop.sh`.
