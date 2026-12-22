// Export des modèles 3D Kilomorph vers le format binaire lu par l'app (KMM4, squelette articulé).
// Exécuté dans index.html (three.js + creatures.js + trail.js chargés), via export-models.js.
//
// Format (petit-boutiste) :
//   int32 magic 0x344D4D4B ("KMM4")
//   int32 nbSommets, int32 nbSommetsCompagnon, int32 nbSommetsOmbre
//   float32 lookY, float32 dist, float32 hauteurCompagnon
//   int32 type (0 œuf, 1 quadrupède, 2 serpent), float32 rayonOeil, float32 rayonTete
//   int32 nbOs, puis par os : int32 parent (-1 = racine), int32 rôle, int32 rang, float32 x, y, z (pivot)
//   int32 nbPointsChemin, puis nbPointsChemin × float32 (x, y, z)
//   puis nbSommets × 24 octets :
//     float32 x,y,z | int8 nx,ny,nz,0 | uint8 r,g,b (sRGB), uint8 e | uint8 os1, os2, poids1 (0..255), 0
//   e = émissif (0..254 pour 0..2) ; 255 = ombre au sol (noir translucide).
// Les os sont rangés parents d'abord. Chaque sommet suit au plus deux os (peau souple).
(function () {
  var T = window.THREE;
  var ROLE = { ROOT: 0, SPINE: 1, CHEST: 2, NECK: 3, HEAD: 4, MOUTH: 5, EYE_L: 6, EYE_R: 7, PUPIL_L: 8, PUPIL_R: 9,
    BROW_L: 10, BROW_R: 11, TAIL: 12, LEG_UP: 13, LEG_LOW: 14, WING_L: 15, WING_R: 16, SEG: 17, FOOT: 18 };
  window.KM_ROLE = ROLE;

  // ---------- Squelette ----------
  function skeleton(rig) {
    var bones = [];
    function bone(parent, role, rank, p) { bones.push({ parent: parent, role: role, rank: rank, p: p.clone() }); return bones.length - 1; }
    var S = {};
    var pv = rig.pivots;
    if (rig.kind === 0) {
      S.root = bone(-1, ROLE.ROOT, 0, new T.Vector3(0, 0, 0));
      return { bones: bones, S: S };
    }
    if (rig.kind === 1) {
      var sp = rig.spine;
      S.root = bone(-1, ROLE.ROOT, 0, new T.Vector3(sp.back * 0.45, sp.y, 0));
      S.spine = bone(S.root, ROLE.SPINE, 0, new T.Vector3(0, sp.y, 0));
      S.chest = bone(S.spine, ROLE.CHEST, 0, new T.Vector3(sp.front * 0.45, sp.y, 0));
      S.neck = bone(S.chest, ROLE.NECK, 0, rig.neck.a);
      S.head = bone(S.neck, ROLE.HEAD, 0, rig.neck.b);
      var tl = rig.tail;
      S.tail = [];
      var prev = S.root;
      var nT = tl.length > 2 ? 4 : 1;
      for (var i = 0; i < nT; i++) {
        prev = bone(prev, ROLE.TAIL, i, along(tl, i / nT));
        S.tail.push(prev);
      }
      S.legUp = []; S.legLow = []; S.foot = [];
      rig.legs.forEach(function (lg, k) {
        var up = bone(lg.front ? S.chest : S.root, ROLE.LEG_UP, k, lg.hip);
        S.legUp.push(up);
        var low = bone(up, ROLE.LEG_LOW, k, lg.knee);
        S.legLow.push(low);
        S.foot.push(bone(low, ROLE.FOOT, k, lg.foot));
      });
      S.wingL = bone(S.chest, ROLE.WING_L, 0, pv[7]);
      S.wingR = bone(S.chest, ROLE.WING_R, 0, pv[8]);
    } else {
      var pts = rig.pts;
      S.root = bone(-1, ROLE.ROOT, 0, pts[12]);
      S.seg = [];
      var par = S.root;
      for (var j = 0; j * 3 < pts.length; j++) { par = bone(par, ROLE.SEG, j, pts[j * 3]); S.seg.push(par); }
      S.head = bone(S.seg[0], ROLE.HEAD, 0, pv[1]);
      S.wingL = bone(S.seg[2], ROLE.WING_L, 0, pv[7]);
      S.wingR = bone(S.seg[2], ROLE.WING_R, 0, pv[8]);
      S.tail = [S.seg[S.seg.length - 1]];
    }
    S.mouth = bone(S.head, ROLE.MOUTH, 0, pv[13]);
    S.eyeL = bone(S.head, ROLE.EYE_L, 0, pv[9]);
    S.eyeR = bone(S.head, ROLE.EYE_R, 0, pv[10]);
    S.pupilL = bone(S.eyeL, ROLE.PUPIL_L, 0, pv[11]);
    S.pupilR = bone(S.eyeR, ROLE.PUPIL_R, 0, pv[12]);
    S.browL = bone(S.head, ROLE.BROW_L, 0, pv[14]);
    S.browR = bone(S.head, ROLE.BROW_R, 0, pv[15]);
    return { bones: bones, S: S };
  }

  function lengths(line) {
    var L = [0];
    for (var i = 1; i < line.length; i++) L.push(L[i - 1] + line[i].distanceTo(line[i - 1]));
    return L;
  }
  // Point à la fraction u (en longueur) d'une ligne brisée.
  function along(line, u) {
    var L = lengths(line), d = u * L[L.length - 1];
    for (var k = 1; k < line.length; k++) if (L[k] >= d) {
      var f = (d - L[k - 1]) / Math.max(1e-6, L[k] - L[k - 1]);
      return line[k - 1].clone().lerp(line[k], f);
    }
    return line[line.length - 1].clone();
  }
  // Fraction (0..1, en longueur) du point de la ligne le plus proche de v.
  function param(line, v) {
    var L = lengths(line), best = 1e9, bu = 0, tmp = new T.Vector3();
    for (var k = 1; k < line.length; k++) {
      var a = line[k - 1], b = line[k], ab = new T.Vector3().subVectors(b, a), len2 = Math.max(1e-9, ab.lengthSq());
      var f = Math.max(0, Math.min(1, tmp.subVectors(v, a).dot(ab) / len2));
      var dd = a.clone().addScaledVector(ab, f).distanceToSquared(v);
      if (dd < best) { best = dd; bu = (L[k - 1] + f * Math.sqrt(len2)) / Math.max(1e-6, L[L.length - 1]); }
    }
    return bu;
  }
  function smooth(x) { x = Math.max(0, Math.min(1, x)); return x * x * (3 - 2 * x); }

  // Os et poids d'un sommet selon la partie du corps.
  function skin(rig, K, part, v, sub) {
    var S = K.S;
    function one(b) { return [b, b, 1]; }
    function two(a, b, wb) { wb = Math.max(0, Math.min(1, wb)); return [a, b, 1 - wb]; }
    function chain(list, u) {
      var f = Math.max(0, Math.min(list.length - 1, u * list.length - 0.5));
      var i = Math.floor(f);
      if (i >= list.length - 1) return one(list[list.length - 1]);
      return two(list[i], list[i + 1], smooth(f - i));
    }
    if (rig.kind === 0) return one(S.root);
    switch (part) {
      case 9: return one(S.eyeL);
      case 10: return one(S.eyeR);
      case 11: return one(S.pupilL);
      case 12: return one(S.pupilR);
      case 13: return one(S.mouth);
      case 14: return one(S.browL);
      case 15: return one(S.browR);
      case 7: return one(S.wingL);
      case 8: return one(S.wingR);
      case 1: return one(S.head);
    }
    if (rig.kind === 2) {
      if (part === 2) return one(S.tail[0]);
      return chain(S.seg, param(rig.pts, v));
    }
    if (part === 16) { // cou : soudé au poitrail en bas, à la tête en haut
      var u = param([rig.neck.a, rig.neck.b], v);
      if (u < 0.3) return two(S.chest, S.neck, 0.5 + u / 0.6);
      if (u > 0.7) return two(S.neck, S.head, (u - 0.7) / 0.3);
      return one(S.neck);
    }
    if (part >= 3 && part <= 6) { // patte : segments rigides, rotules centrées sur les pivots
      var k = part - 3;
      if (sub === 1) return one(S.foot[k]);
      if (sub === 2) return one(S.legLow[k]);
      return one(S.legUp[k]);
    }
    if (part === 2) return S.tail.length > 1 ? chain(S.tail, param(rig.tail, v)) : one(S.tail[0]);
    // Corps : bassin, milieu du dos, poitrail.
    var sp = rig.spine, x = v.x;
    var xr = sp.back * 0.45, xc = sp.front * 0.45;
    if (x <= xr) return one(S.root);
    if (x < 0) return two(S.root, S.spine, smooth((x - xr) / -xr));
    if (x < xc) return two(S.spine, S.chest, smooth(x / xc));
    return one(S.chest);
  }

  function collect(group, out, shadows, rig, K) {
    group.updateMatrixWorld(true);
    var root = K ? K.S.root : 0;
    group.traverse(function (o) {
      if (!o.isMesh) return;
      var m = o.material;
      var g = o.geometry.index ? o.geometry.toNonIndexed() : o.geometry.clone();
      g.applyMatrix4(o.matrixWorld);
      g.computeVertexNormals();
      var pos = g.attributes.position, nor = g.attributes.normal;
      if (m.transparent) {
        if (!shadows) return;
        for (var j = 0; j < pos.count; j++) shadows.push([pos.getX(j), pos.getY(j), pos.getZ(j), 0, 1, 0, 0, 0, 0, -1, root, root, 1]);
        return;
      }
      var col = m.color.clone().convertLinearToSRGB();
      var em = m.emissive && m.emissive.getHex() ? (m.emissiveIntensity || 0) : 0;
      var cols = g.attributes.color;
      var part = o.userData.part || 0;
      var v = new T.Vector3();
      for (var i = 0; i < pos.count; i++) {
        var r = col.r, gg = col.g, b = col.b;
        if (cols && m.vertexColors) {
          var vc = new T.Color(cols.getX(i), cols.getY(i), cols.getZ(i)).convertLinearToSRGB();
          r *= vc.r; gg *= vc.g; b *= vc.b;
        }
        var sk = [0, 0, 1];
        if (rig) { v.set(pos.getX(i), pos.getY(i), pos.getZ(i)); sk = skin(rig, K, part, v, o.userData.sub || 0); }
        out.push([pos.getX(i), pos.getY(i), pos.getZ(i), nor.getX(i), nor.getY(i), nor.getZ(i), r, gg, b, em, sk[0], sk[1], sk[2]]);
      }
    });
  }

  // KMM5 (textured = true) : 4 octets de plus par sommet, uint16 u, v (65535, 65535 = sans texture).
  function pack(parts, lookY, dist, height, path, rig, K, textured) {
    path = path || [];
    var bones = K ? K.bones : [];
    var all = parts.creature.concat(parts.decor, parts.shadow);
    var stride = textured ? 28 : 24;
    var size = 44 + bones.length * 24 + 4 + path.length * 12 + all.length * stride;
    var buf = new ArrayBuffer(size), dv = new DataView(buf), o = 0;
    function i32(v) { dv.setInt32(o, v, true); o += 4; }
    function f32(v) { dv.setFloat32(o, v, true); o += 4; }
    i32(textured ? 0x354D4D4B : 0x344D4D4B); i32(all.length); i32(parts.creature.length); i32(parts.shadow.length);
    f32(lookY); f32(dist); f32(height);
    i32(rig ? rig.kind : 0); f32(rig ? rig.eyeR : 0); f32(rig ? rig.headR : 0);
    i32(bones.length);
    bones.forEach(function (bn) { i32(bn.parent); i32(bn.role); i32(bn.rank); f32(bn.p.x); f32(bn.p.y); f32(bn.p.z); });
    i32(path.length);
    path.forEach(function (p) { f32(p.x); f32(p.y); f32(p.z); });
    function c8(v) { return Math.max(0, Math.min(255, Math.round(v * 255))); }
    function n8(v) { return Math.max(-127, Math.min(127, Math.round(v * 127))); }
    all.forEach(function (v) {
      dv.setFloat32(o, v[0], true); dv.setFloat32(o + 4, v[1], true); dv.setFloat32(o + 8, v[2], true);
      dv.setInt8(o + 12, n8(v[3])); dv.setInt8(o + 13, n8(v[4])); dv.setInt8(o + 14, n8(v[5])); dv.setUint8(o + 15, 0);
      dv.setUint8(o + 16, c8(v[6])); dv.setUint8(o + 17, c8(v[7])); dv.setUint8(o + 18, c8(v[8]));
      dv.setUint8(o + 19, v[9] < 0 ? 255 : Math.round(Math.min(2, v[9]) / 2 * 254));
      dv.setUint8(o + 20, v[10]); dv.setUint8(o + 21, v[11]); dv.setUint8(o + 22, Math.round(v[12] * 255)); dv.setUint8(o + 23, textured ? 0 : (v[13] || 0));
      if (textured) {
        var tu = v[13] == null ? 65535 : Math.min(65534, Math.round(v[13] * 65534));
        var tv = v[14] == null ? 65535 : Math.min(65534, Math.round(v[14] * 65534));
        dv.setUint16(o + 24, tu, true); dv.setUint16(o + 26, tv, true);
      }
      o += stride;
    });
    if (o !== size) throw new Error('taille ' + o + ' ≠ ' + size);
    var bytes = new Uint8Array(buf), s = '';
    for (var i = 0; i < bytes.length; i += 0x8000) s += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
    return btoa(s);
  }

  // Compagnon + île, cadrage identique aux pré-visuels. Le compagnon seul sert aussi à la balade.
  window.exportCreature = function (sp, st) {
    var res = build(T, sp, st);
    var box = new T.Box3().setFromObject(res.group);
    var size = box.getSize(new T.Vector3()), center = box.getCenter(new T.Vector3());
    var K = skeleton(res.rig);
    var parts = { creature: [], decor: [], shadow: [] };
    collect(res.group, parts.creature, parts.shadow, res.rig, K);
    collect(decor(T, sp, Math.max(0.85, Math.max(size.x, size.z) * 0.44)), parts.decor, null, null, null);
    var rad = Math.max(size.length() / 2, 0.9);
    var dist = rad / Math.sin(15 * Math.PI / 180) * 0.74 * (1 + (7 - st) * 0.04) * (st === 1 ? 1.15 : 1) * 1.12;
    return { b64: pack(parts, center.y * 0.92, dist, box.max.y, [], res.rig, K), n: parts.creature.length + parts.decor.length + parts.shadow.length, bones: K.bones.length };
  };

  // Compagnon importé d'un modèle externe (GLB texturé, rigué par tools/glb-import).
  // data : sommets dépliés en base64 (pos, nor, uv en float32 ; b0, b1 en uint8 ; w en float32).
  window.exportExternal = function (data, islandSp) {
    function f32(b64) { var bin = atob(b64), u = new Uint8Array(bin.length); for (var i = 0; i < bin.length; i++) u[i] = bin.charCodeAt(i); return new Float32Array(u.buffer); }
    function u8(b64) { var bin = atob(b64), u = new Uint8Array(bin.length); for (var i = 0; i < bin.length; i++) u[i] = bin.charCodeAt(i); return u; }
    var pos = f32(data.pos), nor = f32(data.nor), b0 = u8(data.b0), b1 = u8(data.b1), w = f32(data.w);
    // Couleur par sommet (personnages sans texture) ou coordonnées de texture.
    var col = data.col ? f32(data.col) : null, uv = col ? null : f32(data.uv);
    // Matière des personnages (octet 23 : brillance, 0 = éclairage simple des anciens modèles).
    var mat = data.mat ? u8(data.mat) : null;
    var n = data.count, box = new T.Box3();
    var parts = { creature: [], decor: [], shadow: [] };
    for (var i = 0; i < n; i++) {
      box.expandByPoint(new T.Vector3(pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2]));
      if (col) parts.creature.push([pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2], nor[i * 3], nor[i * 3 + 1], nor[i * 3 + 2], col[i * 3], col[i * 3 + 1], col[i * 3 + 2], 0, b0[i], b1[i], w[i], mat ? mat[i] : 0]);
      else parts.creature.push([pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2], nor[i * 3], nor[i * 3 + 1], nor[i * 3 + 2], 1, 1, 1, 0, b0[i], b1[i], w[i], uv[i * 2], uv[i * 2 + 1]]);
    }
    var size = box.getSize(new T.Vector3()), center = box.getCenter(new T.Vector3());
    var g = new T.Group();
    var shR = Math.max(size.x, size.z) * (data.softShadow ? 0.75 : 0.55);
    var sh = new T.Mesh(new T.CircleGeometry(1, data.softShadow ? 36 : 20), new T.MeshBasicMaterial({ color: 0, transparent: true, opacity: 0.28, depthWrite: false }));
    sh.rotation.x = -Math.PI / 2; sh.position.y = 0.005; sh.scale.setScalar(shR); g.add(sh);
    var K = { bones: data.bones.map(function (b) { return { parent: b.parent, role: b.role, rank: b.rank, p: new T.Vector3(b.p[0], b.p[1], b.p[2]) }; }), S: { root: 0 } };
    collect(g, [], parts.shadow, { kind: data.kind }, K);
    if (data.softShadow) {
      // Ombre douce : dégradé radial (rouge = opacité relative), octet 23 > 0 pour le shader.
      var R = shR;
      parts.shadow.forEach(function (v) {
        var r = Math.hypot(v[0], v[2]) / R;
        v[6] = v[7] = v[8] = Math.max(0, 1 - r); v[13] = 255;
      });
    }
    collect(decor(T, islandSp, Math.max(0.85, Math.max(size.x, size.z) * 0.44 * 1.6)), parts.decor, null, null, null);
    var rad = Math.max(size.length() / 2, 0.9);
    var dist = rad / Math.sin(15 * Math.PI / 180) * 0.74 * 1.12;
    var rig = { kind: data.kind, eyeR: data.eyeR, headR: data.headR };
    return { b64: pack(parts, center.y * 0.92, dist, box.max.y, [], rig, K, !col), n: parts.creature.length + parts.decor.length + parts.shadow.length };
  };

  // Paysage de la balade (chemin + nature), points du chemin inclus.
  // Une étape (10 km) du paysage d'un biome, avec les points de son chemin.
  window.exportTrail = function (biome, stage) {
    var res = buildTrail(T, biome, stage);
    var parts = { creature: [], decor: [], shadow: [] };
    collect(res.group, parts.decor, null, null, null);
    return { b64: pack(parts, 0, 0, 0, res.path, null, null), n: parts.decor.length };
  };
  window.exportTrailHorizon = function (biome) {
    var res = buildTrailHorizon(T, biome);
    var parts = { creature: [], decor: [], shadow: [] };
    collect(res.group, parts.decor, null, null, null);
    return { b64: pack(parts, 0, 0, 0, [], null, null), n: parts.decor.length };
  };
  // Borne km (plage « compagnon ») et arche (plage « décor »).
  window.exportTrailCommon = function () {
    var res = buildTrailCommon(T);
    var parts = { creature: [], decor: [], shadow: [] };
    collect(res.marker, parts.creature, null, null, null);
    collect(res.arch, parts.decor, null, null, null);
    return { b64: pack(parts, 0, 0, 0, [], null, null), n: parts.creature.length + parts.decor.length };
  };
})();
