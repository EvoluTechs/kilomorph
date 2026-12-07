// Exporte les 28 compagnons et le paysage de la balade au format KMM4 dans les assets de l'app.
// Usage : node export-models.js <chemin absolu de index.html> <dossier de sortie>
const puppeteer = require('puppeteer');
const fs = require('fs');
const [,, page, out] = process.argv;
(async () => {
  const b = await puppeteer.launch({ headless: 'shell', args: ['--no-sandbox', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const p = await b.newPage();
  p.on('pageerror', e => console.log('pageerror:', e.message));
  await p.goto('file://' + page + '#braise,1,0,1');
  fs.mkdirSync(out, { recursive: true });
  for (const sp of ['braise', 'sylve', 'galet', 'brise']) for (let st = 1; st <= 7; st++) {
    const r = await p.evaluate((a, c) => window.exportCreature(a, c), sp, st);
    fs.writeFileSync(`${out}/${sp}_${st}.kmm`, Buffer.from(r.b64, 'base64'));
    process.stdout.write(`${sp}${st}:${r.n}/${r.bones} `);
  }
  const t = await p.evaluate(() => window.exportTrail());
  fs.writeFileSync(`${out}/trail.kmm`, Buffer.from(t.b64, 'base64'));
  console.log('\ntrail:', t.n);
  await b.close();
})();
