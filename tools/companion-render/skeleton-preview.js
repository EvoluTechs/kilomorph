// Squelette : même calcul que Skeleton.kt.
function parseKmm4(b64) {
  var bin = atob(b64), buf = new ArrayBuffer(bin.length), u = new Uint8Array(buf);
  for (var i = 0; i < bin.length; i++) u[i] = bin.charCodeAt(i);
  var dv = new DataView(buf), o = 0;
  function i32() { var v = dv.getInt32(o, true); o += 4; return v; }
  function f32() { var v = dv.getFloat32(o, true); o += 4; return v; }
  var M = { magic: i32(), n: i32(), nC: i32(), nS: i32(), lookY: f32(), dist: f32(), height: f32(), kind: i32(), eyeR: f32(), headR: f32(), bones: [] };
  var nb = i32();
  for (var b = 0; b < nb; b++) M.bones.push({ parent: i32(), role: i32(), rank: i32(), p: [f32(), f32(), f32()] });
  var np = i32(); M.path = []; for (var k = 0; k < np; k++) M.path.push([f32(), f32(), f32()]);
  M.vbytes = new Uint8Array(buf, o, M.n * 24);
  return M;
}
function bonePose(n) { var a = []; for (var i = 0; i < n; i++) a.push({ yaw: 0, pitch: 0, roll: 0, sx: 1, sy: 1, sz: 1, tx: 0, ty: 0, tz: 0 }); return a; }
function boneRows(M, P) {
  var world = [], rows = new Float32Array(30 * 12);
  M.bones.forEach(function (b, i) {
    var q = P[i], p = b.p;
    var loc = M4.mul(M4.T(p[0] + q.tx, p[1] + q.ty, p[2] + q.tz), M4.mul(M4.RY(q.yaw), M4.mul(M4.RZ(q.pitch), M4.mul(M4.RX(q.roll), M4.mul(M4.S(q.sx, q.sy, q.sz), M4.T(-p[0], -p[1], -p[2]))))));
    var w = b.parent >= 0 ? M4.mul(world[b.parent], loc) : loc;
    world.push(w);
    for (var r = 0; r < 3; r++) for (var c = 0; c < 4; c++) rows[i * 12 + r * 4 + c] = w[c * 4 + r];
  });
  for (var j = M.bones.length; j < 30; j++) { rows[j * 12] = 1; rows[j * 12 + 5] = 1; rows[j * 12 + 10] = 1; }
  return rows;
}
var ROLE = { ROOT: 0, SPINE: 1, CHEST: 2, NECK: 3, HEAD: 4, MOUTH: 5, EYE_L: 6, EYE_R: 7, PUPIL_L: 8, PUPIL_R: 9, BROW_L: 10, BROW_R: 11, TAIL: 12, LEG_UP: 13, LEG_LOW: 14, WING_L: 15, WING_R: 16, SEG: 17 };
function walkPose(M, ph, amt) {
  var P = bonePose(M.bones.length), h = M.height;
  M.bones.forEach(function (b, i) {
    var q = P[i];
    switch (b.role) {
      case ROLE.ROOT: q.ty = -Math.cos(2 * ph) * 0.025 * h * amt; q.roll = Math.sin(ph) * 0.03 * amt; break;
      case ROLE.SPINE: q.yaw = Math.sin(ph) * 0.05 * amt; break;
      case ROLE.CHEST: q.yaw = -Math.sin(ph) * 0.08 * amt; q.roll = -Math.sin(ph) * 0.03 * amt; break;
      case ROLE.NECK: q.pitch = Math.sin(2 * ph) * 0.05 * amt; q.yaw = Math.sin(ph) * 0.05 * amt; break;
      case ROLE.HEAD: q.pitch = -Math.sin(2 * ph) * 0.04 * amt; break;
      case ROLE.TAIL: q.yaw = Math.sin(ph - b.rank * 0.8) * (0.12 + 0.06 * b.rank) * amt; q.pitch = Math.cos(ph * 2 - b.rank) * 0.03 * amt; break;
      case ROLE.LEG_UP: var s = (b.rank === 0 || b.rank === 3) ? 0 : Math.PI; q.pitch = Math.sin(ph + s) * 0.42 * amt; break;
      case ROLE.LEG_LOW: var s2 = (b.rank === 0 || b.rank === 3) ? 0 : Math.PI; q.pitch = -Math.max(0, Math.cos(ph + s2)) * 0.8 * amt; break;
      case ROLE.SEG: q.yaw = Math.sin(ph - b.rank * 0.7) * 0.18 * amt; break;
      case ROLE.WING_L: q.roll = 0.2 * Math.sin(ph) * amt; break;
      case ROLE.WING_R: q.roll = -0.2 * Math.sin(ph) * amt; break;
    }
  });
  return P;
}
