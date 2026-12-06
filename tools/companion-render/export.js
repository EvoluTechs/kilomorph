// Export des modèles 3D Kilomorph vers le format binaire lu par l'app (KMM2).
// Exécuté dans index.html (three.js + creatures.js + trail.js chargés), via export-models.js.
//
// Format (petit-boutiste) :
//   int32 magic 0x324D4D4B ("KMM2")
//   int32 nbSommets, int32 nbSommetsCompagnon, int32 nbSommetsOmbre
//   float32 lookY, float32 dist, float32 hauteurCompagnon
//   int32 nbPointsChemin, puis nbPointsChemin × float32 (x, y, z)
//   puis nbSommets × 20 octets : float32 x,y,z | int8 nx,ny,nz,0 | uint8 r,g,b (sRGB), uint8 e
//   e = émissif (0..254 pour 0..2) ; 255 = ombre au sol (noir translucide).
// Ordre des sommets : compagnon, décor, ombre (toujours à la fin).
(function () {
  var T = window.THREE;

  function collect(group, out, shadows) {
    group.updateMatrixWorld(true);
    group.traverse(function (o) {
      if (!o.isMesh) return;
      var m = o.material;
      var g = o.geometry.index ? o.geometry.toNonIndexed() : o.geometry.clone();
      g.applyMatrix4(o.matrixWorld);
      g.computeVertexNormals();
      var pos = g.attributes.position, nor = g.attributes.normal;
      if (m.transparent) {
        if (!shadows) return;
        for (var j = 0; j < pos.count; j++) shadows.push([pos.getX(j), pos.getY(j), pos.getZ(j), 0, 1, 0, 0, 0, 0, -1]);
        return;
      }
      var col = m.color.clone().convertLinearToSRGB();
      var em = m.emissive && m.emissive.getHex() ? (m.emissiveIntensity || 0) : 0;
      var cols = g.attributes.color;
      for (var i = 0; i < pos.count; i++) {
        var r = col.r, gg = col.g, b = col.b;
        if (cols && m.vertexColors) {
          var vc = new T.Color(cols.getX(i), cols.getY(i), cols.getZ(i)).convertLinearToSRGB();
          r *= vc.r; gg *= vc.g; b *= vc.b;
        }
        out.push([pos.getX(i), pos.getY(i), pos.getZ(i), nor.getX(i), nor.getY(i), nor.getZ(i), r, gg, b, em]);
      }
    });
  }

  function pack(parts, lookY, dist, height, path) {
    path = path || [];
    var all = parts.creature.concat(parts.decor, parts.shadow);
    var size = 36 + path.length * 12 + all.length * 20;
    var buf = new ArrayBuffer(size), dv = new DataView(buf), o = 0;
    function i32(v) { dv.setInt32(o, v, true); o += 4; }
    function f32(v) { dv.setFloat32(o, v, true); o += 4; }
    i32(0x324D4D4B); i32(all.length); i32(parts.creature.length); i32(parts.shadow.length);
    f32(lookY); f32(dist); f32(height); i32(path.length);
    path.forEach(function (p) { f32(p.x); f32(p.y); f32(p.z); });
    function c8(v) { return Math.max(0, Math.min(255, Math.round(v * 255))); }
    function n8(v) { return Math.max(-127, Math.min(127, Math.round(v * 127))); }
    all.forEach(function (v) {
      dv.setFloat32(o, v[0], true); dv.setFloat32(o + 4, v[1], true); dv.setFloat32(o + 8, v[2], true);
      dv.setInt8(o + 12, n8(v[3])); dv.setInt8(o + 13, n8(v[4])); dv.setInt8(o + 14, n8(v[5])); dv.setInt8(o + 15, 0);
      dv.setUint8(o + 16, c8(v[6])); dv.setUint8(o + 17, c8(v[7])); dv.setUint8(o + 18, c8(v[8]));
      dv.setUint8(o + 19, v[9] < 0 ? 255 : Math.round(Math.min(2, v[9]) / 2 * 254));
      o += 20;
    });
    var bytes = new Uint8Array(buf), s = '';
    for (var i = 0; i < bytes.length; i += 0x8000) s += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
    return btoa(s);
  }

  // Compagnon + île, cadrage identique aux pré-visuels. Le compagnon seul sert aussi à la balade.
  window.exportCreature = function (sp, st) {
    var res = build(T, sp, st);
    var box = new T.Box3().setFromObject(res.group);
    var size = box.getSize(new T.Vector3()), center = box.getCenter(new T.Vector3());
    var parts = { creature: [], decor: [], shadow: [] };
    collect(res.group, parts.creature, parts.shadow);
    collect(decor(T, sp, Math.max(0.85, Math.max(size.x, size.z) * 0.44)), parts.decor, null);
    var rad = Math.max(size.length() / 2, 0.9);
    var dist = rad / Math.sin(15 * Math.PI / 180) * 0.74 * (1 + (7 - st) * 0.04) * (st === 1 ? 1.15 : 1) * 1.12;
    return { b64: pack(parts, center.y * 0.92, dist, box.max.y), n: parts.creature.length + parts.decor.length + parts.shadow.length };
  };

  // Paysage de la balade (chemin + nature), points du chemin inclus.
  window.exportTrail = function () {
    var res = buildTrail(T);
    var parts = { creature: [], decor: [], shadow: [] };
    collect(res.group, parts.decor, null);
    return { b64: pack(parts, 0, 0, 0, res.path), n: parts.decor.length };
  };
})();
