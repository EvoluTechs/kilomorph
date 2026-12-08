// Exporte les paysages de balade (KMM4) : par biome, trail_<biome>_<étape>.kmm (TRAIL_STAGES étapes
// de 10 km qui se raccordent) et trail_<biome>_sky.kmm (décor lointain) ; trail_common.kmm (borne, arche).
// Aperçus PNG : une vue par étape.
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
  const K = await p.evaluate(() => TRAIL_STAGES);
  const only = process.env.BIOMES ? process.env.BIOMES.split(',') : BIOMES;
  for (const bi of only) {
    for (let s = 0; s < K; s++) {
      const t = await p.evaluate(([x, st]) => window.exportTrail(x, st), [bi, s]);
      fs.writeFileSync(`${out}/trail_${bi}_${s}.kmm`, Buffer.from(t.b64, 'base64'));
      console.log(bi, s, t.n);
    }
    const h = await p.evaluate(x => window.exportTrailHorizon(x), bi);
    fs.writeFileSync(`${out}/trail_${bi}_sky.kmm`, Buffer.from(h.b64, 'base64'));
  }
  const c = await p.evaluate(() => window.exportTrailCommon());
  fs.writeFileSync(`${out}/trail_common.kmm`, Buffer.from(c.b64, 'base64'));
  if (shots) {
    fs.mkdirSync(shots, { recursive: true });
    for (const bi of only) for (let s = 0; s < K; s++) {
      await p.goto('file://' + path.join(__dirname, 'trail-preview.html') + '#' + bi + ',' + s + '.35');
      await p.reload();
      await p.waitForFunction(() => window.done);
      await p.screenshot({ path: `${shots}/${bi}_${s}.png` });
    }
  }
  await b.close();
})();
