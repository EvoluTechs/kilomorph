// Emballe un compagnon importé (JSON écrit par rig.py, export_pumpkin.py ou skinned.py)
// au format KMM5 texturé (ou KMM4 à couleurs par sommet si le JSON a « col »), avec son île
// et son ombre.
// Usage : NODE_PATH=$(npm root -g) node export-external.js <index.html absolu> <json> <sortie .kmm> [espèce de l'île]
const { chromium } = require('playwright');
const fs = require('fs');
const [,, page, json, out, island] = process.argv;
(async () => {
  const b = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const p = await b.newPage();
  p.on('pageerror', e => console.log('pageerror:', e.message));
  await p.goto('file://' + page + '#braise,1,0,1');
  const data = JSON.parse(fs.readFileSync(json, 'utf8'));
  const r = await p.evaluate(([d, sp]) => window.exportExternal(d, sp), [data, island || 'braise']);
  fs.writeFileSync(out, Buffer.from(r.b64, 'base64'));
  console.log('sommets', r.n);
  await b.close();
})();
