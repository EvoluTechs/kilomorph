// Créatures procédurales Kilomorph (issues des pré-visuels validés).
function build(T, sp, st) {
  var PAL = {
    braise: { B: 0xD9452B, D: 0x5E1A12, L: 0xFFB35C, A: 0xFFD36B },
    sylve: { B: 0x3E9B5F, D: 0x23503A, L: 0xB8EBC2, A: 0xF49AC1 },
    galet: { B: 0x8C93A6, D: 0x454B5C, L: 0xD5DAE3, A: 0x5FE0DC },
    brise: { B: 0x3FA7DB, D: 0x1A5E8C, L: 0xE6F7FF, A: 0xFFE27A }
  };
  var c = PAL[sp] || PAL.braise;
  var mats = {};
  function M(col, em) {
    var k = col + '_' + (em || 0);
    if (!mats[k]) mats[k] = new T.MeshStandardMaterial({ color: col, flatShading: true, roughness: 0.8, metalness: 0.02, emissive: em ? col : 0x000000, emissiveIntensity: em || 0, side: T.DoubleSide });
    return mats[k];
  }
  var g = new T.Group();
  var body = new T.Group(); g.add(body);
  // Parties animables (index de « bone » par sommet, voir export.js) :
  // 0 corps, 1 tête, 2 queue, 3-6 pattes, 7-8 ailes, 9-10 yeux, 11-12 pupilles, 13 bouche, 14-15 sourcils.
  var PART = 0;
  // Sous-partie d'une patte : 0 cuisse ou bras, 1 pied (cheville, patte, griffes), 2 jambe (genou compris).
  var SUB = 0;
  var rig = { kind: st <= 1 ? 0 : (sp === 'brise' ? 2 : 1), pivots: [], eyeR: 0.1, headR: 0.3 };
  for (var pi = 0; pi < 16; pi++) rig.pivots.push(new T.Vector3());
  // Anatomie pour le squelette articulé (voir export.js) : 16 = cou.
  rig.legs = []; rig.tail = []; rig.neck = null; rig.spine = null; rig.pts = null;
  function V(x, y, z) { return new T.Vector3(x, y, z); }
  function add(geo, col, pos, scl, em, parent) {
    var m = new T.Mesh(geo, M(col, em));
    m.userData.part = PART; m.userData.sub = SUB;
    if (pos) m.position.copy(pos);
    if (scl) m.scale.set(scl[0], scl[1], scl[2]);
    (parent || body).add(m); return m;
  }
  function ico(r, d) { return new T.IcosahedronGeometry(r, d == null ? 1 : d); }
  function seg(a, b, r1, r2, col, opt) {
    opt = opt || {};
    var dir = new T.Vector3().subVectors(b, a); var len = dir.length();
    var geo = opt.cone ? new T.ConeGeometry(r1, len, opt.s || 5) : new T.CylinderGeometry(r2, r1, len, opt.s || 6, opt.hs || 1);
    if (opt.flat) geo.scale(1, 1, opt.flat);
    var m = new T.Mesh(geo, M(col, opt.em));
    m.userData.part = PART; m.userData.sub = SUB;
    m.position.copy(a).addScaledVector(dir, 0.5);
    m.quaternion.setFromUnitVectors(V(0, 1, 0), dir.normalize());
    if (opt.twist) m.rotateY(opt.twist);
    (opt.parent || body).add(m); return m;
  }
  function eyes(p, r, zoff, slit, glow, browCol) {
    var keep = PART;
    rig.eyeR = r;
    [-1, 1].forEach(function (s, k) {
      var e = V(p.x, p.y, p.z + s * zoff);
      PART = 9 + k; rig.pivots[9 + k].copy(e);
      add(ico(r, 1), glow ? c.A : 0xFFFFFF, e, null, glow ? 0.9 : 0);
      var pp = V(e.x + r * 0.55, e.y + r * 0.05, e.z + s * r * 0.45);
      PART = 11 + k; rig.pivots[11 + k].copy(e);
      add(ico(r * 0.62, 1), 0x10131C, pp, slit ? [0.45, 1.1, 0.6] : [0.8, 0.9, 0.8]);
      if (browCol != null) {
        PART = 14 + k;
        var bc = V(e.x + r * 0.15, e.y + r * 1.12, e.z + s * r * 0.25);
        rig.pivots[14 + k].copy(bc);
        add(new T.BoxGeometry(r * 1.35, r * 0.26, r * 0.32), browCol, bc);
      }
    });
    PART = keep;
  }
  function mouth(p, rx, ry, rz) {
    var keep = PART; PART = 13; rig.pivots[13].copy(p);
    add(ico(1, 1), 0x3A1216, p, [rx, ry, rz]);
    add(ico(1, 0), 0xE0707A, V(p.x - rx * 0.15, p.y - ry * 0.35, p.z), [rx * 0.6, ry * 0.45, rz * 0.6]);
    PART = keep;
  }
  function fan(S, tips, col, boneCol) {
    var pos = [];
    for (var i = 0; i < tips.length - 1; i++) {
      var a = tips[i], b = tips[i + 1];
      var m = new T.Vector3().lerpVectors(a, b, 0.5).lerp(S, 0.28);
      pos.push(S.x, S.y, S.z, a.x, a.y, a.z, m.x, m.y, m.z);
      pos.push(S.x, S.y, S.z, m.x, m.y, m.z, b.x, b.y, b.z);
    }
    var geo = new T.BufferGeometry();
    geo.setAttribute('position', new T.Float32BufferAttribute(pos, 3));
    geo.computeVertexNormals();
    var fm = new T.Mesh(geo, M(col)); fm.userData.part = PART; body.add(fm);
    if (boneCol != null) tips.forEach(function (t) { seg(S, t, 0.035, 0.015, boneCol); });
  }
  function lerp(a, b, t) { return a + (b - a) * t; }
  function motes(n, rad, y0) {
    for (var i = 0; i < n; i++) {
      var an = i / n * Math.PI * 2;
      add(new T.OctahedronGeometry(0.06, 0), c.A, V(Math.cos(an) * rad, y0 + Math.sin(i * 1.7) * 0.5, Math.sin(an) * rad), null, 1.2, g);
    }
  }

  var t = Math.max(0, Math.min(1, (st - 2) / 5));
  var shadow = new T.Mesh(new T.CircleGeometry(1, 20), new T.MeshBasicMaterial({ color: 0x000000, transparent: true, opacity: 0.28, depthWrite: false }));
  shadow.rotation.x = -Math.PI / 2; shadow.position.y = 0.005; shadow.scale.setScalar(st <= 1 ? 0.55 : lerp(0.6, 1.3, t)); g.add(shadow);
  var info = { top: 1, wide: 1 };

  if (st <= 1) {
    var eggY = 0.62;
    add(ico(0.5, 2), c.B, V(0, eggY, 0), [1, 1.3, 1]);
    add(new T.TorusGeometry(0.5, 0.04, 4, 14), c.L, V(0, eggY - 0.05, 0), null).rotation.x = Math.PI / 2;
    [[0.2, 0.95, 0.35], [-0.3, 0.8, 0.3], [0.1, 0.35, -0.45], [-0.2, 1.05, -0.25], [0.42, 0.55, -0.1]].forEach(function (q) {
      add(ico(0.08, 0), c.D, V(q[0], q[1], q[2]));
    });
    if (sp === 'galet') add(new T.OctahedronGeometry(0.12, 0), c.A, V(0, 1.3, 0), [0.6, 1.6, 0.6], 0.3);
    if (sp === 'sylve') seg(V(0, 1.2, 0), V(0.12, 1.45, 0), 0.03, 0.02, c.D), add(new T.TetrahedronGeometry(0.1, 0), c.L, V(0.16, 1.48, 0), [1.4, 0.6, 1]);
    if (sp === 'braise') add(ico(0.1, 0), c.A, V(0, 1.25, 0), null, 0.6);
    if (sp === 'brise') add(new T.ConeGeometry(0.06, 0.3, 4), c.L, V(-0.05, 1.32, 0), [1, 1, 0.3]);
    info.top = 1.4; info.wide = 0.7;
    return { group: g, info: info, rig: rig };
  }

  if (sp === 'brise') {
    var L = lerp(1.5, 3.4, t), R = lerp(0.2, 0.32, t), h0 = lerp(0.55, 1.0, t);
    var N = 26, pts = [];
    for (var i = 0; i < N; i++) {
      var u = i / (N - 1);
      pts.push(V(L * (0.3 - u * 0.85), h0 + Math.max(0, 0.32 - u) * L * 0.9 + 0.1 * L * Math.sin(u * Math.PI * 2.2), 0.3 * L * Math.sin(u * Math.PI * 1.3)));
    }
    pts.forEach(function (p, i) {
      var u = i / (N - 1); var r = R * (1 - 0.8 * u) + 0.03;
      add(ico(r, 1), c.B, p);
      add(ico(r * 0.8, 1), c.L, V(p.x, p.y - r * 0.35, p.z));
    });
    var hd = pts[0].clone().add(V(0.08, 0.12, 0)); var hr = R * lerp(1.5, 1.15, t);
    PART = 1; rig.pivots[1].copy(hd); rig.headR = hr;
    rig.pivots[0].set(pts[13].x, pts[13].y, 0);
    rig.pts = pts.map(function (q) { return q.clone(); });
    add(ico(hr, 1), c.B, hd);
    add(ico(hr * 0.7, 1), c.B, V(hd.x + hr * 0.85, hd.y - hr * 0.2, hd.z), [1.4, 0.7, 0.8]);
    eyes(V(hd.x + hr * 0.45, hd.y + hr * 0.25, hd.z), hr * 0.32, hr * 0.6, t > 0.5, st === 7, c.D);
    mouth(V(hd.x + hr * 1.45, hd.y - hr * 0.42, hd.z), hr * 0.42, hr * 0.2, hr * 0.36);
    var nc = st >= 4 ? 5 : 3, cl = lerp(0.3, 0.9, t);
    for (var k = 0; k < nc; k++) {
      var a = 0.5 + k * 0.32;
      seg(V(hd.x - hr * 0.3, hd.y + hr * 0.6, hd.z), V(hd.x - Math.cos(a) * cl, hd.y + Math.sin(a) * cl * 0.8, hd.z + (k - (nc - 1) / 2) * 0.08), hr * 0.25, 0, k % 2 && st >= 6 ? c.A : c.L, { cone: true, flat: 0.3 });
    }
    if (st >= 4) [-1, 1].forEach(function (s) { seg(V(hd.x + hr * 1.3, hd.y - hr * 0.3, hd.z + s * hr * 0.3), V(hd.x + hr * 0.2, hd.y - cl * 0.7, hd.z + s * cl * 0.5), 0.02, 0.012, c.L); });
    PART = 0;
    if (st >= 3) {
      var Sw = pts[6]; var W = st >= 5 ? lerp(1.0, 1.9, t) : lerp(0.4, 0.6, t); var sp2 = st >= 5 ? 1 : 0.45;
      [-1, 1].forEach(function (s) {
        var S = V(Sw.x, Sw.y + R * 0.4, Sw.z + s * R * 0.5);
        PART = s < 0 ? 7 : 8; rig.pivots[PART].copy(S);
        var tips = [];
        for (var f = 0; f < 6; f++) {
          var an = 0.25 + f * 0.27;
          tips.push(V(S.x - Math.cos(an) * W * 0.75, S.y + Math.sin(an) * W * (0.5 + 0.5 * sp2), S.z + s * W * sp2 * (0.35 + f * 0.1)));
        }
        fan(S, tips, c.L, st >= 6 ? c.A : c.B);
      });
      PART = 0;
    }
    var tp = pts[N - 1];
    PART = 2; rig.pivots[2].copy(tp);
    for (var f2 = 0; f2 < 3; f2++) seg(tp, V(tp.x - lerp(0.3, 0.7, t), tp.y + (f2 - 1) * 0.2, tp.z + (f2 - 1) * 0.15), 0.08, 0, c.L, { cone: true, flat: 0.3 });
    PART = 0;
    if (st === 7) motes(10, 1.9, 1.3);
    info.top = h0 + L * 0.3 + lerp(0.6, 1.4, t); info.wide = L * 0.55;
    return { group: g, info: info, rig: rig };
  }

  var o;
  if (sp === 'braise') o = { bl: lerp(0.55, 0.95, t), br: lerp(0.42, 0.56, t), ll: lerp(0.26, 0.6, t), lr: lerp(0.1, 0.17, t), nl: lerp(0.18, 0.8, t), na: 1.0, hr: lerp(0.42, 0.34, t), sl: lerp(1.0, 1.7, t), tl: lerp(0.5, 1.6, t), tr: lerp(0.17, 0.25, t) };
  if (sp === 'sylve') o = { bl: lerp(0.55, 0.95, t), br: lerp(0.36, 0.46, t), ll: lerp(0.36, 0.85, t), lr: lerp(0.07, 0.11, t), nl: lerp(0.2, 0.6, t), na: 1.0, hr: lerp(0.38, 0.3, t), sl: lerp(1.1, 1.7, t), tl: 0, tr: 0 };
  if (sp === 'galet') o = { bl: lerp(0.6, 1.2, t), br: lerp(0.42, 0.75, t), ll: lerp(0.16, 0.36, t), lr: lerp(0.13, 0.27, t), nl: lerp(0.12, 0.35, t), na: 0.25, hr: lerp(0.32, 0.4, t), sl: 1.2, tl: lerp(0.3, 0.9, t), tr: lerp(0.13, 0.22, t) };
  var by = o.ll + o.br * 0.75;
  rig.pivots[0].set(0, by, 0);
  rig.spine = { back: -o.bl, front: o.bl, y: by };
  if (sp === 'galet') {
    add(ico(1, 1), c.D, V(0, by - o.br * 0.15, 0), [o.bl * 0.95, o.br * 0.6, o.br * 0.85]);
    var shell = new T.SphereGeometry(1, 8, 4, 0, Math.PI * 2, 0, Math.PI / 2);
    add(shell, c.B, V(0, by - o.br * 0.2, 0), [o.bl * 1.15, o.br * 1.25, o.br * 1.05]);
    add(new T.TorusGeometry(1, 0.06, 4, 16), c.D, V(0, by - o.br * 0.2, 0), [o.bl * 1.15, o.br * 1.05, 1]).rotation.x = Math.PI / 2;
    for (var b = 0; b < 7; b++) {
      var ba = b / 7 * Math.PI * 2;
      add(ico(o.br * 0.22, 0), c.D, V(Math.cos(ba) * o.bl * 0.6, by + o.br * 0.75, Math.sin(ba) * o.br * 0.55), [1, 0.5, 1]);
    }
  } else {
    add(ico(1, 1), c.B, V(0, by, 0), [o.bl, o.br, o.br * 0.85]);
    add(ico(1, 1), c.L, V(0.08, by - o.br * 0.28, 0), [o.bl * 0.8, o.br * 0.7, o.br * 0.66]);
  }
  [[1, 1], [1, -1], [-1, 1], [-1, -1]].forEach(function (q, li) {
    var x = q[0] * o.bl * 0.55, z = q[1] * o.br * 0.55;
    // Patte articulée : cuisse (ou bras), genou en rotule, jambe, cheville, pied et griffes.
    // Chaque segment est rigide et chaque articulation est une boule centrée sur son pivot :
    // la patte plie sans pincer la peau.
    var front = q[0] > 0, col = q[1] > 0 ? c.B : c.D;
    var hip = V(x, by - o.br * 0.2, z), ank = V(x + 0.02, o.lr * 0.6, z);
    var knee = hip.clone().lerp(ank, 0.5);
    PART = 3 + li; rig.pivots[PART].copy(hip);
    SUB = 0;
    seg(hip, knee, o.lr * (front ? 1.3 : 1.6), o.lr * 1.0, col, { s: 8, hs: 2 });
    if (!front) add(ico(o.lr * 1.3, 1), col, hip.clone().lerp(knee, 0.22), [1.15, 1.05, 0.9]); // cuisse arrière plus galbée
    SUB = 2;
    add(ico(o.lr * 1.04, 1), col, knee);
    seg(knee, ank, o.lr * 0.98, o.lr * 0.82, col, { s: 8, hs: 2 });
    SUB = 1;
    add(ico(o.lr * 0.86, 1), col, ank);
    add(ico(o.lr * 1.25, 0), c.D, V(x + o.lr * 0.4, o.lr * 0.55, z), [1.4, 0.6, 1.1]);
    if (sp !== 'sylve') for (var cl2 = -1; cl2 <= 1; cl2++) seg(V(x + o.lr * 1.2, o.lr * 0.35, z + cl2 * o.lr * 0.55), V(x + o.lr * 2.0, o.lr * 0.12, z + cl2 * o.lr * 0.7), o.lr * 0.22, 0, 0xEFE6D2, { cone: true, s: 4 });
    SUB = 0;
    rig.legs.push({ hip: hip, knee: knee, foot: ank, front: front });
  });
  PART = 0;
  var ns = V(o.bl * 0.75, by + o.br * 0.25, 0);
  var ne = V(ns.x + o.nl * Math.cos(o.na), ns.y + o.nl * Math.sin(o.na), 0);
  if (sp === 'braise' && st >= 3) add(ico(o.br * 0.78, 1), c.B, V(o.bl * 0.55, by + o.br * 0.05, 0), [1, 1.05, 0.92]);
  PART = 1; rig.pivots[1].copy(ns); rig.headR = o.hr;
  PART = 16;
  seg(ns, ne, o.br * (sp === 'braise' ? 0.62 : 0.5), o.hr * 0.75, c.B, { hs: 6 });
  PART = 1;
  rig.neck = { a: ns.clone(), b: ne.clone() };
  var hd2 = ne.clone(); var hr2 = o.hr;
  add(ico(hr2, 1), c.B, hd2);
  var sn = V(hd2.x + hr2 * 0.85, hd2.y - hr2 * 0.22, 0);
  add(ico(hr2 * 0.62, 1), sp === 'sylve' ? c.L : c.B, sn, [o.sl, 0.72, 0.85]);
  add(ico(hr2 * 0.12, 0), 0x10131C, V(sn.x + hr2 * 0.62 * o.sl * 0.95, sn.y + hr2 * 0.12, 0));
  eyes(V(hd2.x + hr2 * 0.42, hd2.y + hr2 * 0.28, 0), hr2 * lerp(0.36, 0.27, t), hr2 * 0.62, sp !== 'sylve' && t > 0.3, st === 7, c.D);
  var snR = hr2 * 0.62;
  mouth(V(sn.x + snR * o.sl * 0.55, sn.y - snR * 0.72 * 0.55, 0), snR * o.sl * 0.42, snR * 0.2, snR * 0.62);
  if (sp === 'braise' && st >= 4) {
    add(ico(hr2 * 0.5, 1), c.D, V(sn.x - hr2 * 0.05, sn.y - hr2 * 0.38, 0), [o.sl * 1.05, 0.45, 0.8]);
    [-1, 1].forEach(function (s) { seg(V(sn.x + hr2 * 0.35, sn.y - hr2 * 0.22, s * hr2 * 0.32), V(sn.x + hr2 * 0.38, sn.y - hr2 * 0.42, s * hr2 * 0.32), hr2 * 0.07, 0, 0xFFFFFF, { cone: true, s: 4 }); });
  }
  PART = 0;
  if (sp === 'braise' && st >= 3) {
    var npl = 4 + st;
    for (var pl = 0; pl < npl; pl++) {
      var uu = pl / (npl - 1);
      var pp2 = new T.Vector3().lerpVectors(V(o.bl * 0.15, by - o.br * 0.8, 0), V(ne.x + o.hr * 0.1, ne.y - o.hr * 0.6, 0), uu);
      add(new T.BoxGeometry(o.br * 0.5 * (1 - uu * 0.4), 0.05, o.br * 0.6 * (1 - uu * 0.4)), c.L, pp2).rotation.z = Math.atan2(ne.y - by, ne.x) * uu;
    }
  }
  var tail0 = V(-o.bl * 0.85, by + o.br * 0.05, 0), tailTip = tail0;
  rig.tail.push(tail0.clone());
  PART = 2; rig.pivots[2].copy(tail0);
  if (o.tl > 0) {
    var n = 8;
    for (var i2 = 1; i2 <= n; i2++) {
      var u2 = i2 / n;
      var p2 = V(tail0.x - u2 * o.tl, tail0.y - Math.sin(u2 * Math.PI * 0.7) * 0.25 * o.tl + u2 * u2 * 0.25 * o.tl, Math.sin(u2 * Math.PI) * 0.18 * o.tl);
      var rA = o.tr * (1 - 0.7 * (i2 - 1) / n), rB = o.tr * (1 - 0.7 * u2);
      seg(tailTip, p2, rA, rB, c.B, { s: 7 }); add(ico(rB, 1), c.B, p2); tailTip = p2; rig.tail.push(p2.clone());
    }
  }
  PART = 0;
  var top = hd2.y + hr2;

  if (sp === 'braise') {
    var hl = lerp(0.12, 0.6, t);
    PART = 1;
    [-1, 1].forEach(function (s) {
      seg(V(hd2.x - hr2 * 0.2, hd2.y + hr2 * 0.6, s * hr2 * 0.45), V(hd2.x - hr2 * 0.2 - hl * 0.9, hd2.y + hr2 * 0.6 + hl * 0.55, s * (hr2 * 0.45 + hl * 0.2)), hr2 * 0.2, 0, c.A, { cone: true });
    });
    PART = 0;
    var ns2 = 3 + st;
    for (var k2 = 0; k2 < ns2; k2++) {
      var u3 = k2 / (ns2 - 1);
      var bx = lerp(o.bl * 0.6, -o.bl * 0.9, u3);
      var byy = by + o.br * Math.sqrt(Math.max(0, 1 - Math.pow(bx / o.bl, 2))) * 0.95;
      var sz = lerp(0.07, 0.2, t) * (1 - Math.abs(u3 - 0.4) * 0.6);
      seg(V(bx, byy - 0.02, 0), V(bx - sz * 0.3, byy + sz, 0), sz * 0.45, 0, c.A, { cone: true, s: 4 });
    }
    if (st >= 3) {
      var spread = st >= 5 ? 1 : 0.3; var W = lerp(0.35, 1.9, t);
      [-1, 1].forEach(function (s) {
        var S = V(o.bl * 0.25, by + o.br * 0.7, s * o.br * 0.45);
        PART = s < 0 ? 7 : 8; rig.pivots[PART].copy(S);
        fan(S, [
          V(S.x - 0.05 * W, S.y + 0.95 * W * (0.4 + 0.6 * spread), S.z + s * 0.3 * W * spread),
          V(S.x - 0.5 * W, S.y + 0.85 * W * (0.4 + 0.6 * spread), S.z + s * 0.85 * W * spread),
          V(S.x - 0.95 * W, S.y + 0.4 * W * spread, S.z + s * 1.0 * W * spread),
          V(S.x - 0.75 * W, S.y - 0.05 * W, S.z + s * (0.5 * W * spread + 0.05))
        ], c.D, c.B);
      });
      PART = 0;
      if (st >= 5) top = Math.max(top, by + o.br * 0.7 + W * 0.95);
    }
    PART = 2;
    if (st >= 4) seg(tailTip, V(tailTip.x - 0.3, tailTip.y + 0.05, tailTip.z), 0.16, 0, c.D, { cone: true, flat: 0.3, s: 4 });
    PART = 0;
    if (st >= 6) {
      [[0.55, 0.1, 0.42], [0.35, -0.1, 0.44], [0.75, 0.25, 0.3]].forEach(function (q) { add(ico(0.06, 0), c.A, V(o.bl * q[0], by + q[1], q[2] * o.br / 0.5), [1.6, 0.5, 1], 0.9); });
      PART = 1; add(ico(0.07, 0), c.A, V(sn.x + hr2 * 0.9, sn.y - 0.05, 0), null, 1.2); PART = 0;
    }
  }
  if (sp === 'sylve') {
    var el = lerp(0.32, 0.45, t);
    PART = 1;
    [-1, 1].forEach(function (s) {
      seg(V(hd2.x - hr2 * 0.2, hd2.y + hr2 * 0.55, s * hr2 * 0.5), V(hd2.x - hr2 * 0.4, hd2.y + hr2 * 0.55 + el, s * (hr2 * 0.5 + el * 0.7)), hr2 * 0.38, 0, c.D, { cone: true, flat: 0.35 });
    });
    PART = 0;
    if (st >= 3) {
      for (var m2 = 0; m2 < 3 + st; m2++) {
        var a2 = m2 / (3 + st) * Math.PI * 2;
        add(ico(o.br * lerp(0.28, 0.35, t), 0), m2 % 3 ? c.D : c.L, V(ns.x + Math.cos(a2) * 0.05, ns.y + o.br * 0.15 + Math.sin(a2) * o.br * 0.35, Math.sin(a2 * 1.3) * o.br * 0.55));
      }
    }
    PART = 1;
    if (st >= 4) {
      var al = lerp(0.3, 1.25, t);
      [-1, 1].forEach(function (s) {
        var a0 = V(hd2.x - hr2 * 0.05, hd2.y + hr2 * 0.85, s * hr2 * 0.3);
        var a1 = V(a0.x - al * 0.25, a0.y + al * 0.55, s * (hr2 * 0.3 + al * 0.35));
        var a3 = V(a1.x - al * 0.35, a1.y + al * 0.45, s * (hr2 * 0.3 + al * 0.6));
        seg(a0, a1, 0.05, 0.04, c.D); seg(a1, a3, 0.04, 0.03, c.D);
        var t1 = V(a1.x + al * 0.25, a1.y + al * 0.35, a1.z + s * 0.05); seg(a1, t1, 0.03, 0.02, c.D);
        var tips = [a3, t1];
        if (st >= 6) { var t2 = V(a0.x + al * 0.1, a0.y + al * 0.6, a0.z + s * al * 0.6); seg(V((a0.x + a1.x) / 2, (a0.y + a1.y) / 2, (a0.z + a1.z) / 2), t2, 0.035, 0.02, c.D); tips.push(t2); }
        tips.forEach(function (tp, j) {
          add(new T.TetrahedronGeometry(0.1, 0), c.L, tp, [1.3, 0.7, 1.3]);
          if (st >= 5) add(ico(0.06, 0), c.A, V(tp.x + 0.05, tp.y + 0.06, tp.z), null, st === 7 ? 0.8 : 0.2);
        });
        top = Math.max(top, a3.y + 0.1, t1.y + 0.1);
      });
    }
    PART = 2; rig.pivots[2].set(-o.bl * 0.9, by + o.br * 0.3, 0);
    var tb = V(-o.bl * 0.95, by + o.br * 0.35, 0); var tn = lerp(3, 6, t);
    rig.tail = [V(-o.bl * 0.8, by + o.br * 0.3, 0), V(tb.x - tn * 0.06, tb.y + tn * 0.04, 0)];
    for (var q2 = 0; q2 < tn; q2++) add(ico(lerp(0.12, 0.2, t), 0), q2 % 2 ? c.L : c.D, V(tb.x - q2 * 0.06, tb.y + Math.sin(q2) * 0.1 + q2 * 0.04, Math.cos(q2 * 2) * 0.12));
  }
  if (sp === 'galet') {
    PART = 0;
    var ncr = [0, 0, 1, 2, 3, 4, 6, 8][st];
    for (var k3 = 0; k3 < ncr; k3++) {
      var a4 = k3 * 2.4; var rr = k3 === 0 ? 0 : 0.25 + 0.12 * (k3 % 3);
      var h = lerp(0.3, 0.9, t) * (k3 === 0 ? 1.2 : 0.8);
      var base = V(Math.cos(a4) * o.bl * rr, by + o.br * 1.0 - rr * 0.35, Math.sin(a4) * o.br * rr);
      seg(base, V(base.x + Math.cos(a4) * 0.08, base.y + h, base.z + Math.sin(a4) * 0.08), h * 0.22, 0, c.A, { cone: true, s: 4, em: 0.35 });
      top = Math.max(top, base.y + h);
    }
    PART = 1;
    if (st >= 4) seg(V(sn.x + 0.05, sn.y + hr2 * 0.3, 0), V(sn.x + 0.12, sn.y + hr2 * 0.3 + lerp(0.15, 0.35, t), 0), hr2 * 0.22, 0, c.L, { cone: true, s: 4 });
    PART = 2;
    if (st >= 4) {
      add(ico(lerp(0.16, 0.3, t), 0), c.D, tailTip);
      for (var k4 = 0; k4 < 4; k4++) { var a5 = k4 * Math.PI / 2; seg(tailTip, V(tailTip.x + Math.cos(a5) * 0.05 - 0.1, tailTip.y + Math.sin(a5) * 0.35, tailTip.z + Math.cos(a5) * 0.3), 0.07, 0, c.L, { cone: true, s: 4 }); }
    }
    top = Math.max(top, by + o.br * 1.05);
  }
  PART = 0;
  if (st === 7) motes(12, 1.8, 1.4);
  info.top = top; info.wide = o.bl + (o.tl || 0);
  return { group: g, info: info, rig: rig };
}

function decor(T, sp, r) {
  var grp = new T.Group();
  var cols = { braise: [0x4C4A3E, 0x3A2E2C], sylve: [0x5B8C4E, 0x6B4E3A], galet: [0x75845F, 0x5E5A55], brise: [0x84BC7E, 0x7A5E48] };
  var cc = cols[sp] || cols.sylve;
  function mm(col, em) { return new T.MeshStandardMaterial({ color: col, flatShading: true, roughness: 0.9, emissive: em ? col : 0x000000, emissiveIntensity: em || 0 }); }
  function put(geo, col, x, y, z, sc, em) { var m = new T.Mesh(geo, mm(col, em)); m.position.set(x, y, z); if (sc) m.scale.set(sc[0], sc[1], sc[2]); grp.add(m); return m; }
  var top = put(new T.CylinderGeometry(r, r * 0.94, 0.2, 9), cc[0], 0, -0.1, 0);
  var rim = put(new T.CylinderGeometry(r * 0.94, r * 0.82, 0.22, 9), cc[1], 0, -0.31, 0);
  put(new T.ConeGeometry(r * 0.82, r * 0.75, 9), cc[1], 0, -0.42 - r * 0.375, 0).rotation.x = Math.PI;
  function ring(i, n, rr) { var a = i / n * Math.PI * 2 + 0.4; return [Math.cos(a) * r * rr, Math.sin(a) * r * rr]; }
  for (var i = 0; i < 9; i++) { var p = ring(i, 9, 0.85 - (i % 2) * 0.12); put(new T.ConeGeometry(0.05, 0.16, 3), sp === 'braise' ? 0x6E7A4A : 0x3F7A3A, p[0], 0.08, p[1]); put(new T.ConeGeometry(0.04, 0.12, 3), sp === 'braise' ? 0x6E7A4A : 0x4F9A48, p[0] + 0.05, 0.06, p[1] + 0.03); }
  if (sp === 'braise') {
    for (var j = 0; j < 4; j++) { var q = ring(j, 4, 0.78); put(new T.IcosahedronGeometry(0.12 + (j % 2) * 0.06, 0), 0x2E2626, q[0], 0.06, q[1]); }
    put(new T.BoxGeometry(r * 0.9, 0.02, 0.05), 0xFF7A2E, -r * 0.1, 0.005, r * 0.55, null, 1.4).rotation.y = 0.6;
    put(new T.BoxGeometry(r * 0.5, 0.02, 0.04), 0xFFB347, r * 0.35, 0.005, -r * 0.5, null, 1.4).rotation.y = -0.4;
  }
  if (sp === 'sylve') {
    [[0.75, 0.2], [-0.7, -0.35], [0.3, -0.78]].forEach(function (q, k) {
      var x = q[0] * r, z = q[1] * r, h = 0.12 + k * 0.03;
      put(new T.CylinderGeometry(0.025, 0.03, h, 5), 0xF2EBDD, x, h / 2, z);
      put(new T.SphereGeometry(0.075, 6, 3, 0, Math.PI * 2, 0, Math.PI / 2), 0xE5604A, x, h, z);
    });
    put(new T.ConeGeometry(0.16, 0.45, 6), 0x2E6B45, -r * 0.72, 0.32, r * 0.4); put(new T.CylinderGeometry(0.03, 0.03, 0.12, 5), 0x6B4E3A, -r * 0.72, 0.06, r * 0.4);
  }
  if (sp === 'galet') {
    for (var j2 = 0; j2 < 5; j2++) { var q2 = ring(j2, 5, 0.8); put(new T.IcosahedronGeometry(0.1 + (j2 % 3) * 0.05, 0), 0x8A949B, q2[0], 0.05, q2[1]); }
    [[0.6, -0.55], [-0.75, 0.2]].forEach(function (q) { put(new T.OctahedronGeometry(0.08, 0), 0x5FE0DC, q[0] * r, 0.1, q[1] * r, [0.6, 1.8, 0.6], 0.4); });
  }
  if (sp === 'brise') {
    [[0.85, 0.35, 0.5], [-0.8, -0.5, 0.35], [0.1, 0.92, 0.25]].forEach(function (q) {
      for (var k2 = 0; k2 < 3; k2++) put(new T.IcosahedronGeometry(0.11 - k2 * 0.02, 0), 0xFFFFFF, q[0] * r + k2 * 0.1, q[2] + 0.05 * k2, q[1] * r);
    });
    for (var f = 0; f < 5; f++) { var q3 = ring(f, 5, 0.6); put(new T.IcosahedronGeometry(0.035, 0), f % 2 ? 0xFFE27A : 0xF49AC1, q3[0], 0.06, q3[1]); }
  }
  return grp;
}
