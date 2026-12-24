// Planche de contrôle des compagnons de saison, avec les shaders de l'app :
//   NODE_PATH=$(npm root -g) node preview.js sortie.png [ids] [vues: face,trois,profil,dos,marche]
const { chromium } = require('playwright');
const fs = require('fs'), path = require('path');
const [, , out, ids = 'boreal,petale,solal,noisette', views = 'face,trois,profil,dos,marche'] = process.argv;
const V = { face: [-Math.PI / 2, 0, 0], trois: [-Math.PI / 2 + 0.45, 0, 0], profil: [0, 0, 0], dos: [Math.PI / 2 + 0.5, 0, 0], marche: [-0.5, 0.9, 1] };
(async () => {
  const b = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const p = await b.newPage({ viewport: { width: 400, height: 400 } });
  p.on('pageerror', (e) => console.log(e.message));
  await p.goto('file://' + path.join(__dirname, '../companion-render/skin-viewer.html'));
  const shots = [];
  for (const id of ids.split(',')) {
    const m = fs.readFileSync(path.join(__dirname, '../../app/src/main/assets/models', id + '.kmm')).toString('base64');
    for (const v of views.split(',')) shots.push(await p.evaluate(([s, a]) => { show(s, a[0], a[1], a[2], true); return document.getElementById('c').toDataURL(); }, [m, V[v]]));
  }
  const n = views.split(',').length;
  await p.setViewportSize({ width: n * 400, height: (shots.length / n) * 400 });
  await p.setContent(`<body style="margin:0;font-size:0;background:linear-gradient(#5fa9dc,#cfeaf7)">${shots.map((s) => `<img src="${s}" width=400>`).join('')}`);
  await p.screenshot({ path: out });
  await b.close();
})();
