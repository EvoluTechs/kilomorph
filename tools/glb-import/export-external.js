// Emballe le compagnon importé (/tmp/citrouille.json, produit par export_pumpkin.py)
// au format KMM5 texturé, avec son île et son ombre.
// Usage : node export-external.js <index.html absolu> <json> <sortie .kmm> [espèce de l'île]
const puppeteer = require('puppeteer');
const fs = require('fs');
const [,, page, json, out, island] = process.argv;
(async () => {
  const b = await puppeteer.launch({ headless: 'shell', protocolTimeout: 600000, args: ['--no-sandbox', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const p = await b.newPage();
  p.on('pageerror', e => console.log('pageerror:', e.message));
  await p.goto('file://' + page + '#braise,1,0,1');
  const data = JSON.parse(fs.readFileSync(json, 'utf8'));
  const r = await p.evaluate((d, sp) => window.exportExternal(d, sp), data, island || 'braise');
  fs.writeFileSync(out, Buffer.from(r.b64, 'base64'));
  console.log('sommets', r.n);
  await b.close();
})();
