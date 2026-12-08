// Vignettes fixes (assets/frames/<id>.webp, 400 px, fond transparent) des compagnons KMM4 à
// couleurs par sommet (coureurs) : compagnon seul, de trois quarts, au repos.
// Usage : NODE_PATH=$(npm root -g) node render-stills.js <dossier assets> <id>...
// puis conversion en WebP (python3 -c "from PIL import Image; ...").
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const [,, assets, ...ids] = process.argv;
(async () => {
  const b = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const p = await b.newPage({ viewport: { width: 400, height: 400 } });
  p.on('pageerror', e => console.log('pageerror:', e.message));
  await p.goto('file://' + path.join(__dirname, 'skin-viewer.html'));
  for (const id of ids) {
    const b64 = fs.readFileSync(`${assets}/models/${id}.kmm`).toString('base64');
    await p.evaluate(([s]) => show(s, -Math.PI / 2 + 0.45, 0, 0, true), [b64]);
    await p.locator('canvas').screenshot({ path: `/tmp/${id}.png`, omitBackground: true });
    console.log(id);
  }
  await b.close();
})();
