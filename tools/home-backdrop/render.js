// Dessine les fonds de l'accueil (jour et nuit) et les exporte en calques WebP.
// Dessins originaux, générés ici : ne rien coller d'une image extérieure.
// Usage : NODE_PATH=$(npm root -g) node tools/home-backdrop/render.js [dossier d'aperçus]
// Repère : 1 unité = 1 dp, x de 0 à 411 (accueil), débord à droite : la parallaxe des autres onglets.
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');

const W = 571, H = 660, SCALE = 2.55;
const OUT = path.join(__dirname, '../../app/src/main/assets/backdrops');

let seed = 7;
const rnd = () => { seed = (seed * 16807) % 2147483647; return seed / 2147483647; };
const between = (a, b) => a + (b - a) * rnd();
const n = v => v.toFixed(1);
/** Tirages du débord de droite, à part : le dessin vu depuis l'accueil n'en dépend pas. */
let side = 41;
const extra = f => { const keep = seed; seed = side; const out = f(); side = seed; seed = keep; return out; };

/** Sapin : étages de branches irréguliers, tronc fin. */
function fir(x, base, h, color, spread = 0.2) {
  const tiers = Math.max(5, Math.round(h / 11));
  const left = [], right = [];
  for (let i = 0; i < tiers; i++) {
    const t = (i + 1) / tiers;
    const y = base - h * 0.93 + h * 0.87 * t;
    const w = h * spread * Math.pow(t, 0.85);
    const up = h * 0.87 / tiers * 0.42;
    left.push([x - w * between(0.82, 1.12), y + between(-1, 1)], [x - w * 0.46, y - up]);
    right.push([x + w * between(0.82, 1.12), y + between(-1, 1)], [x + w * 0.46, y - up]);
  }
  const pts = [[x, base - h], ...right, ...left.reverse()];
  return `<path fill="${color}" d="M${pts.map(p => n(p[0]) + ' ' + n(p[1])).join('L')}Z"/>` +
    `<rect fill="${color}" x="${n(x - h * 0.016)}" y="${n(base - h * 0.12)}" width="${n(h * 0.032)}" height="${n(h * 0.14)}"/>`;
}
const poly = (pts, fill, extra = '') => `<polygon fill="${fill}" points="${pts}" ${extra}/>`;
const shape = (d, fill, extra = '') => `<path fill="${fill}" d="${d}" ${extra}/>`;
const stops = list => list.map(([o, c]) => `<stop offset="${o}" stop-color="${c}"/>`).join('');
const grad = (id, list) => `<linearGradient id="${id}" x1="0" y1="0" x2="0" y2="1">${stops(list)}</linearGradient>`;
/** Dégradé du ciel : seul le haut du dessin est visible au-dessus de l'horizon. */
const skyGrad = list => `<linearGradient id="sky" gradientUnits="userSpaceOnUse" x1="0" y1="0" x2="0" y2="360">${stops(list)}</linearGradient>`;
/** Nuage étiré à bandes, façon papier découpé. */
const streak = (x, y, w, h, a) => shape(
  `M${x} ${y}C${x + w * .18} ${y - h * .2} ${x + w * .24} ${y - h} ${x + w * .42} ${y - h * .9}C${x + w * .52} ${y - h * 1.5} ${x + w * .68} ${y - h * 1.3} ${x + w * .72} ${y - h * .6}C${x + w * .85} ${y - h * .7} ${x + w * .9} ${y - h * .1} ${x + w} ${y}C${x + w * .8} ${y + h * .25} ${x + w * .6} ${y + h * .1} ${x + w * .5} ${y + h * .35}C${x + w * .35} ${y + h * .5} ${x + w * .2} ${y + h * .15} ${x} ${y}Z`,
  '#FFF3DC', `opacity="${a}"`);

function day() {
  const defs = skyGrad([[0, '#A9E2F7'], [.3, '#C6E5E4'], [.55, '#F6DFAE'], [.8, '#FFC680'], [1, '#FFB26A']]) +
    `<radialGradient id="halo"><stop offset="0.45" stop-color="#FFF0B0" stop-opacity=".75"/><stop offset="1" stop-color="#FFE29A" stop-opacity="0"/></radialGradient>` +
    grad('lake', [[0, '#F3B983'], [.35, '#8E8FA0'], [1, '#2B4560']]) +
    grad('ground', [[0, '#17394A'], [.5, '#11293A'], [1, '#0E1B22']]);
  const sky = `<rect width="${W}" height="${H}" fill="url(#sky)"/>
    <circle cx="206" cy="258" r="150" fill="url(#halo)"/>
    ${streak(-60, 236, 210, 15, .75)}${streak(-30, 268, 150, 11, .6)}${streak(270, 252, 230, 15, .75)}${streak(300, 290, 190, 11, .65)}${streak(330, 176, 150, 9, .45)}${streak(-40, 178, 120, 8, .4)}
    <circle cx="206" cy="258" r="80" fill="#FFF0AE"/>
    ${streak(222, 300, 120, 9, .85)}${streak(86, 288, 100, 8, .8)}`;
  const far =
    // Buttes rouges, puis collines brunes avec leur versant à l'ombre.
    poly('0,330 0,312 22,306 40,287 58,284 66,300 88,304 104,322 130,328 150,346 0,360', '#D9704A') +
    poly('40,287 58,284 66,300 88,304 104,322 72,318 56,304', '#C25C3F') +
    shape('M236 344C262 322 276 316 296 313C316 298 340 292 362 298C392 292 408 268 428 262L471 252L498 256C516 268 536 290 571 300V360H236Z', '#E2654A') +
    shape('M362 298C392 292 408 268 428 262L471 252L498 256C516 268 536 290 571 300V360H380C392 338 382 314 362 298Z', '#CB5240') +
    shape('M0 338L30 326L62 332L92 322L128 336L170 341L206 345L252 341L286 330L318 334L350 322L392 330L430 316L471 322L506 334L540 320L571 328V390H0Z', '#9A5A45') +
    shape('M92 322L128 336L170 341L150 356L118 352ZM350 322L392 330L430 316L471 322L500 332L471 360L410 352L372 346Z', '#824A3E') +
    // Lisière lointaine.
    shape('M0 352C60 340 110 348 150 352L262 352C310 346 380 338 471 346C510 350 540 342 571 346V400H0Z', '#4C4A4C') +
    Array.from({ length: 34 }, (_, i) => i * 14 + between(-4, 4)).filter(x => x < 150 || x > 262)
      .map(x => fir(x, 356, between(12, 24), '#3F4148', .24)).join('') +
    extra(() => [478, 491, 506, 519, 534, 547, 562].map(x => fir(x, 356, between(12, 24), '#3F4148', .24)).join(''));
  const lake =
    // Lac où le soleil se reflète, bordé de deux rives.
    `<rect y="356" width="${W}" height="180" fill="url(#lake)"/>` +
    [[206, 362, 62], [206, 369, 46], [210, 377, 54], [202, 386, 34], [208, 396, 42], [205, 408, 24]]
      .map(([x, y, w]) => `<rect x="${x - w}" y="${y}" width="${w * 2}" height="2.4" rx="1.2" fill="#FFF0AE" opacity=".8"/>`).join('');
  const near =
    shape('M0 362C40 354 96 358 128 366C150 372 122 380 104 386C92 392 128 398 140 406C150 414 110 420 96 432V480H0Z', '#1F4450') +
    shape('M571 352C540 358 510 361 471 356C420 350 330 354 284 366C262 373 300 381 316 388C330 395 276 402 262 412C254 421 300 426 320 436V480H571Z', '#1F4450') +
    // Sentier de course sur la rive droite.
    shape('M571 372C540 380 505 378 471 376C430 374 392 380 372 390C354 399 392 408 402 416C414 426 388 436 372 446H396C414 436 432 426 420 414C410 405 384 399 396 392C414 384 440 383 471 386C505 388 540 390 571 382Z', '#D9A06E', 'opacity=".85"') +
    [[8, 372, 118], [104, 368, 52], [66, 374, 84], [40, 382, 62], [126, 370, 34],
     [296, 368, 46], [330, 366, 64], [352, 374, 50], [402, 370, 112], [446, 374, 92], [380, 366, 58]]
      .map(([x, y, h]) => fir(x, y, h, h > 80 ? '#122C3D' : '#1B3E4C')).join('') +
    extra(() => [[486, 368, 60], [510, 372, 106], [534, 366, 52], [556, 374, 86]].map(([x, y, h]) => fir(x, y, h, h > 80 ? '#122C3D' : '#1B3E4C')).join('')) +
    shape('M0 428C50 412 110 418 160 432C220 446 280 440 330 426C380 412 430 414 471 422C505 428 540 424 571 416V660H0Z', 'url(#ground)') +
    [[22, 440, 74], [60, 432, 40], [396, 432, 66], [364, 430, 38], [438, 436, 88]].map(([x, y, h]) => fir(x, y, h, '#0F2534')).join('') +
    extra(() => [[502, 440, 52], [544, 436, 78]].map(([x, y, h]) => fir(x, y, h, '#0F2534')).join(''));
  return { defs, sky, far, lake, near };
}

function night() {
  const defs = skyGrad([[0, '#1B3B66'], [.45, '#285584'], [1, '#3A73A6']]) +
    `<radialGradient id="glow"><stop offset="0.25" stop-color="#DDEBFF" stop-opacity=".5"/><stop offset="1" stop-color="#A9CBF5" stop-opacity="0"/></radialGradient>` +
    `<mask id="crescent"><rect width="${W}" height="${H}" fill="#000"/><circle cx="236" cy="98" r="27" fill="#fff"/><circle cx="247" cy="90" r="23.5" fill="#000"/></mask>` +
    grad('lake', [[0, '#2F73B4'], [.4, '#1B4577'], [1, '#122A44']]) +
    grad('ground', [[0, '#0F2742'], [.5, '#0E2030'], [1, '#0E1B22']]);
  const sky = `<rect width="${W}" height="${H}" fill="url(#sky)"/>` +
    Array.from({ length: 90 }, () => `<circle cx="${n(between(0, 471))}" cy="${n(290 * Math.pow(rnd(), 1.2))}" r="${n(between(.4, 1))}" fill="#fff" opacity="${n(between(.25, .75))}"/>`).join('') +
    extra(() => Array.from({ length: 18 }, () => `<circle cx="${n(between(471, W))}" cy="${n(290 * Math.pow(rnd(), 1.2))}" r="${n(between(.4, 1))}" fill="#fff" opacity="${n(between(.25, .75))}"/>`).join('')) +
    `<circle cx="236" cy="98" r="58" fill="url(#glow)"/><circle cx="236" cy="98" r="27" fill="#30598A"/><rect width="${W}" height="${H}" fill="#fff" mask="url(#crescent)"/>`;
  const far =
    // Grand sommet, face éclairée du côté de la lune.
    shape('M0 330L34 300L62 292L96 254L118 236L134 214L150 226L166 232L188 256L214 270L246 296L300 330V390H0Z', '#1F6DB5') +
    shape('M134 214L118 236L96 254L62 292L34 300L0 330V390H92L112 336L100 312L124 284L118 262L138 240Z', '#175796') +
    shape('M134 214L118 236L111 242L122 246L128 238L137 250L146 240L154 246L166 232L150 226Z', '#CFE5FA') +
    shape('M220 330L262 294L292 276L318 264L340 278L372 288L408 272L436 254L471 270L500 292L532 284L571 306V390H220Z', '#2A7CC6') +
    shape('M318 264L292 276L262 294L220 330V390H300L322 330L308 306L326 288ZM436 254L408 272L372 288L396 312L388 350L420 330L418 296L440 276Z', '#1D65AB') +
    shape('M0 340L40 326L86 334L130 318L176 336L222 342L270 330L316 336L362 318L410 332L471 316L512 332L545 320L571 328V400H0Z', '#154C84') +
    shape('M130 318L176 336L222 342L190 360L150 352ZM362 318L410 332L471 316L498 327L471 352L420 356L384 346Z', '#113F70') +
    Array.from({ length: 36 }, (_, i) => i * 13.5 + between(-4, 4)).map(x => fir(x, 358, between(12, 26), '#1B2F66', .24)).join('') +
    extra(() => [486, 500, 513, 527, 541, 554, 568].map(x => fir(x, 358, between(12, 26), '#1B2F66', .24)).join(''));
  const lake =
    `<rect y="354" width="${W}" height="180" fill="url(#lake)"/>` +
    [[240, 362, 40], [236, 370, 26], [242, 379, 32], [236, 390, 18], [241, 402, 24]]
      .map(([x, y, w]) => `<rect x="${x - w}" y="${y}" width="${w * 2}" height="2.2" rx="1.1" fill="#DCEBFF" opacity=".55"/>`).join('');
  const near =
    shape('M0 360C50 352 100 358 124 366C142 373 104 381 92 388C82 396 118 402 128 411C134 420 96 424 84 436V480H0Z', '#123258') +
    shape('M571 356C540 350 505 356 471 352C410 348 340 354 300 366C282 373 322 380 334 388C346 397 296 404 284 414C278 423 316 428 334 438V480H571Z', '#123258') +
    [[14, 374, 96], [48, 370, 58], [84, 372, 72], [112, 368, 38],
     [310, 368, 40], [338, 372, 74], [366, 368, 52], [398, 374, 126], [430, 370, 70], [458, 374, 100]]
      .map(([x, y, h]) => fir(x, y, h, h > 80 ? '#0A1A30' : '#132A5A')).join('') +
    extra(() => [[484, 368, 54], [508, 374, 112], [536, 370, 62], [560, 374, 92]].map(([x, y, h]) => fir(x, y, h, h > 80 ? '#0A1A30' : '#132A5A')).join('')) +
    shape('M0 422C60 430 120 440 190 436C270 430 330 412 390 412C420 412 450 416 471 420C505 427 540 430 571 424V660H0Z', 'url(#ground)') +
    [[16, 438, 62], [46, 440, 84], [374, 428, 48], [408, 430, 92], [446, 430, 60]].map(([x, y, h]) => fir(x, y, h, '#0B1C2E')).join('') +
    extra(() => [[490, 434, 44], [530, 438, 82]].map(([x, y, h]) => fir(x, y, h, '#0B1C2E')).join(''));
  return { defs, sky, far, lake, near };
}

/** Bandes verticales utiles de chaque calque (haut, bas), reprises dans HomeBackdrop.kt. */
const BANDS = { sky: [0, 400], far: [200, 400], lake: [350, 540], near: [240, 660] };

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: W, height: H }, deviceScaleFactor: SCALE });
  const encode = async (png, quality) => Buffer.from(await page.evaluate(async ([b64, q]) => {
    const img = new Image(); img.src = 'data:image/png;base64,' + b64; await img.decode();
    const c = document.createElement('canvas'); c.width = img.width; c.height = img.height;
    c.getContext('2d').drawImage(img, 0, 0);
    return c.toDataURL('image/webp', q).split(',')[1];
  }, [png.toString('base64'), quality]), 'base64');
  fs.mkdirSync(OUT, { recursive: true });
  for (const [name, scene] of Object.entries({ jour: day(), nuit: night() })) {
    const show = body => page.setContent(`<body style="margin:0;background:transparent"><svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}" style="display:block"><defs>${scene.defs}</defs>${body}</svg>`);
    for (const [layer, [top, bottom]] of Object.entries(BANDS)) {
      await show(scene[layer]);
      const png = await page.screenshot({ omitBackground: true, clip: { x: 0, y: top, width: W, height: bottom - top } });
      fs.writeFileSync(path.join(OUT, `${name}_${layer}.webp`), await encode(png, 0.92));
    }
    if (process.argv[2]) {
      await show(scene.sky + scene.far + scene.lake + scene.near);
      await page.screenshot({ path: path.join(process.argv[2], `${name}.png`) });
    }
  }
  await browser.close();
})();
