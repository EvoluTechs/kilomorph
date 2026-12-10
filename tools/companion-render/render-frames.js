const puppeteer = require('puppeteer');
const fs = require('fs');
const [,, page, out, N] = process.argv;
(async () => {
  const b = await puppeteer.launch({ headless: 'shell', args: ['--no-sandbox', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  const p = await b.newPage();
  p.on('pageerror', e => console.log('pageerror:', e.message));
  await p.setViewport({ width: 400, height: 400, deviceScaleFactor: 1 });
  fs.mkdirSync(out, { recursive: true });
  for (const sp of ['braise', 'sylve', 'galet', 'brise']) for (let st = 1; st <= 7; st++) {
    if (sp === 'braise' && st === 1) await p.goto('file://' + page + '#braise,1,0,1');
    await p.evaluate((a, c) => window.km.set(a, c), sp, st);
    await p.evaluate(() => new Promise(r => setTimeout(r, 300)));
    for (let i = 0; i < +N; i++) {
      await p.evaluate((a) => window.km.turn(a), 0.35 + i * 2 * Math.PI / +N);
      await p.screenshot({ path: `${out}/${sp}_${st}_${String(i).padStart(2, '0')}.png`, omitBackground: true });
    }
    process.stdout.write(sp + st + ' ');
  }
  await b.close();
})();
