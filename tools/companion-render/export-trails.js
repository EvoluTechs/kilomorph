// Exporte un paysage de balade par biome (KMM4) : trail_<biome>.kmm, et un aperçu PNG par biome.
// Usage : node export-trails.js <dossier des assets> [dossier des aperçus]
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const [,, out, shots] = process.argv;
const BIOMES = ['prairie', 'brumes', 'lacs', 'automne', 'desert', 'canyon', 'jungle', 'toundra', 'volcan', 'cimes'];
fs.mkdirSync(out, { recursive: true });
(async () => {
  const b = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const p = await b.newPage({ viewport: { width: 540, height: 960 } });
  p.on('pageerror', e => console.log('pageerror:', e.message));
  await p.goto('file://' + path.join(__dirname, 'index.html') + '#braise,1,0,1');
  for (const bi of BIOMES) {
    const t = await p.evaluate(x => window.exportTrail(x), bi);
    fs.writeFileSync(`${out}/trail_${bi}.kmm`, Buffer.from(t.b64, 'base64'));
    console.log(bi, t.n);
  }
  if (shots) {
    fs.mkdirSync(shots, { recursive: true });
    for (const bi of BIOMES) {
      await p.goto('file://' + path.join(__dirname, 'trail-preview.html') + '#' + bi + ',0.35');
      await p.reload();
      await p.waitForFunction(() => window.done);
      await p.screenshot({ path: `${shots}/${bi}.png` });
    }
  }
  await b.close();
})();
