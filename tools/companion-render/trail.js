// Paysage de la balade Kilomorph : chemin de terre, collines, lac, forêt, montagnes, fanions des km.
// Procédural et déterministe (même résultat à chaque export).
function buildTrail(T) {
  var seed = 7;
  function rnd() { seed = (seed * 16807) % 2147483647; return (seed - 1) / 2147483646; }
  function smooth(a, b, x) { var t = Math.max(0, Math.min(1, (x - a) / (b - a))); return t * t * (3 - 2 * t); }
  function pathX(z) { return 6 * Math.sin(z * 0.045) + 2.5 * Math.sin(z * 0.12 + 1); }
  var LAKE = { x: -21, z: -58, r: 11 };
  function base(x, z) { return 0.9 * Math.sin(x * 0.15) * Math.cos(z * 0.11) + 0.5 * Math.sin(x * 0.31 + z * 0.23); }
  function lakeDip(x, z) { var dx = x - LAKE.x, dz = (z - LAKE.z) * 0.8; return Math.exp(-(dx * dx + dz * dz) / (LAKE.r * LAKE.r)); }
  function height(x, z) {
    var d = Math.abs(x - pathX(z));
    var s = smooth(2.2, 26, d);
    return base(x, z) * (0.4 + 0.6 * s) + s * s * 6 - lakeDip(x, z) * 7;
  }
  var WATER_Y = -0.35;

  var g = new T.Group();
  var mats = {};
  function M(col, em) {
    var k = col + '_' + (em || 0);
    if (!mats[k]) mats[k] = new T.MeshStandardMaterial({ color: col, flatShading: true, roughness: 0.9, emissive: em ? col : 0, emissiveIntensity: em || 0 });
    return mats[k];
  }
  function put(geo, col, x, y, z, em) { var m = new T.Mesh(geo, M(col, em)); m.position.set(x, y, z); g.add(m); return m; }

  // Terrain : grille à facettes, couleur par triangle.
  (function () {
    var X0 = -46, X1 = 46, Z0 = -150, Z1 = 22, S = 2.3;
    var nx = Math.round((X1 - X0) / S), nz = Math.round((Z1 - Z0) / S);
    var pos = [], col = [];
    var grass = [new T.Color(0x6FA84E), new T.Color(0x5E9A45), new T.Color(0x7DB457), new T.Color(0x669F49)];
    var dry = new T.Color(0x93A95A), rock = new T.Color(0x8C8F88), mud = new T.Color(0x8F8A5A);
    function P(i, j) {
      var x = X0 + i * S + (j % 2) * S * 0.5, z = Z0 + j * S;
      return [x, height(x, z), z];
    }
    function tri(a, b, c) {
      pos.push(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2]);
      var cx = (a[0] + b[0] + c[0]) / 3, cy = (a[1] + b[1] + c[1]) / 3, cz = (a[2] + b[2] + c[2]) / 3;
      var d = Math.abs(cx - pathX(cz));
      var k;
      if (d < 2.0) k = dry;
      else if (cy < WATER_Y + 0.35) k = mud;
      else if (cy > 5.2) k = rock;
      else k = grass[Math.floor(rnd() * grass.length)];
      for (var q = 0; q < 3; q++) col.push(k.r, k.g, k.b);
    }
    for (var j = 0; j < nz; j++) for (var i = 0; i < nx; i++) {
      var a = P(i, j), b = P(i + 1, j), c = P(i, j + 1), d2 = P(i + 1, j + 1);
      tri(a, c, b); tri(b, c, d2);
    }
    var geo = new T.BufferGeometry();
    geo.setAttribute('position', new T.Float32BufferAttribute(pos, 3));
    geo.setAttribute('color', new T.Float32BufferAttribute(col, 3));
    var mat = new T.MeshStandardMaterial({ color: 0xFFFFFF, vertexColors: true, flatShading: true, roughness: 1 });
    g.add(new T.Mesh(geo, mat));
  })();

  // Chemin : points + ruban de terre claire.
  var path = [];
  for (var z = 10; z >= -128; z -= 0.75) path.push(new T.Vector3(pathX(z), height(pathX(z), z), z));
  (function () {
    var pos = [];
    for (var i = 0; i < path.length - 1; i++) {
      var a = path[i], b = path[i + 1];
      var t = new T.Vector3().subVectors(b, a).normalize();
      var n = new T.Vector3(-t.z, 0, t.x).multiplyScalar(0.8);
      var p = [a.clone().add(n), a.clone().sub(n), b.clone().add(n), b.clone().sub(n)];
      p.forEach(function (v) { v.y += 0.1; });
      pos.push(p[0].x, p[0].y, p[0].z, p[2].x, p[2].y, p[2].z, p[1].x, p[1].y, p[1].z);
      pos.push(p[1].x, p[1].y, p[1].z, p[2].x, p[2].y, p[2].z, p[3].x, p[3].y, p[3].z);
    }
    var geo = new T.BufferGeometry();
    geo.setAttribute('position', new T.Float32BufferAttribute(pos, 3));
    g.add(new T.Mesh(geo, M(0xD9BC8A)));
  })();

  // Lac.
  var water = new T.Mesh(new T.CircleGeometry(LAKE.r * 1.25, 18), M(0x4E9FC4, 0.18));
  water.rotation.x = -Math.PI / 2; water.scale.set(1, 1.25, 1); water.position.set(LAKE.x, WATER_Y, LAKE.z); g.add(water);

  function free(x, z, minD) {
    if (Math.abs(x - pathX(z)) < minD) return false;
    if (lakeDip(x, z) > 0.12) return false;
    return true;
  }
  // Arbres : sapins et feuillus.
  for (var t = 0; t < 260; t++) {
    var x = -44 + rnd() * 88, zz = -146 + rnd() * 164;
    if (!free(x, zz, 3.2)) continue;
    var y = height(x, zz), s = 0.8 + rnd() * 0.7;
    put(new T.CylinderGeometry(0.12 * s, 0.16 * s, 0.9 * s, 5), 0x6B4A33, x, y + 0.45 * s, zz);
    if (rnd() < 0.6) {
      var gc = rnd() < 0.5 ? 0x2E6B45 : 0x3B7D4F;
      put(new T.ConeGeometry(0.95 * s, 1.6 * s, 7), gc, x, y + 1.5 * s, zz);
      put(new T.ConeGeometry(0.7 * s, 1.3 * s, 7), gc, x, y + 2.3 * s, zz);
    } else {
      put(new T.IcosahedronGeometry(1.0 * s, 0), rnd() < 0.5 ? 0x5FA04A : 0x75B04F, x, y + 1.55 * s, zz);
    }
  }
  // Rochers.
  for (var r = 0; r < 60; r++) {
    var rx = -40 + rnd() * 80, rz = -140 + rnd() * 155;
    if (!free(rx, rz, 1.8)) continue;
    var rs = 0.25 + rnd() * 0.6;
    put(new T.IcosahedronGeometry(rs, 0), rnd() < 0.5 ? 0x9A9C94 : 0x7E817A, rx, height(rx, rz) + rs * 0.3, rz).rotation.set(rnd() * 3, rnd() * 3, 0);
  }
  // Fleurs le long du chemin.
  var fl = [0xF49AC1, 0xFFE27A, 0xFFFFFF, 0xC7A6FF];
  for (var f = 0; f < 220; f++) {
    var pz = 8 - rnd() * 134, side = rnd() < 0.5 ? -1 : 1;
    var fx = pathX(pz) + side * (1.3 + rnd() * 3.5);
    if (!free(fx, pz, 1.2)) continue;
    put(new T.OctahedronGeometry(0.09, 0), fl[f % 4], fx, height(fx, pz) + 0.12, pz, 0.15);
  }
  // Montagnes enneigées au loin.
  for (var m = 0; m < 22; m++) {
    var an = -Math.PI * 1.1 + m / 21 * Math.PI * 1.2 + (rnd() - 0.5) * 0.1;
    var dist = 235 + rnd() * 45;
    var mx = Math.cos(an) * dist, mz = -55 + Math.sin(an) * dist;
    var h = 55 + rnd() * 40, rad = 42 + rnd() * 22;
    var mt = put(new T.ConeGeometry(rad, h, 7), rnd() < 0.5 ? 0x6E7F8E : 0x7D8B98, mx, h / 2 - 4, mz);
    mt.rotation.y = rnd() * 3;
    var cap = put(new T.ConeGeometry(rad * 0.32, h * 0.32, 7), 0xF2F6FA, mx, h - 4 - h * 0.16 + 0.05, mz);
    cap.rotation.y = mt.rotation.y;
  }
  // Fanions des kilomètres (10) et arche d'arrivée.
  var lens = [0];
  for (var i = 1; i < path.length; i++) lens.push(lens[i - 1] + path[i].distanceTo(path[i - 1]));
  var total = lens[lens.length - 1];
  function at(d) { for (var i = 1; i < lens.length; i++) if (lens[i] >= d) return path[i]; return path[path.length - 1]; }
  for (var k = 1; k <= 10; k++) {
    var p = at(total * k / 10.5), side2 = k % 2 ? 1 : -1;
    var px = p.x + side2 * 1.3, py = height(px, p.z);
    put(new T.CylinderGeometry(0.04, 0.05, 1.6, 5), 0xE8E2D4, px, py + 0.8, p.z);
    put(new T.BoxGeometry(0.04, 0.32, 0.5), k === 10 ? 0xFFB35C : 0xC6F432, px, py + 1.42, p.z - 0.25, 0.35);
  }
  var end = at(total * 10 / 10.5);
  [-1, 1].forEach(function (s) { put(new T.CylinderGeometry(0.09, 0.1, 2.6, 6), 0xE8E2D4, end.x + s * 1.4, end.y + 1.3, end.z - 0.6); });
  put(new T.BoxGeometry(3.0, 0.45, 0.12), 0xC6F432, end.x, end.y + 2.55, end.z - 0.6, 0.4);

  return { group: g, path: path };
}
