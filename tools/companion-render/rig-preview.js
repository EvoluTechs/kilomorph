// Matrices colonne-major, identiques au code Kotlin (Rig.kt).
var M4 = {
  id: function () { var m = new Float32Array(16); m[0] = m[5] = m[10] = m[15] = 1; return m; },
  mul: function (a, b) { var o = new Float32Array(16); for (var c = 0; c < 4; c++) for (var r = 0; r < 4; r++) { var s = 0; for (var k = 0; k < 4; k++) s += a[k * 4 + r] * b[c * 4 + k]; o[c * 4 + r] = s; } return o; },
  T: function (x, y, z) { var m = M4.id(); m[12] = x; m[13] = y; m[14] = z; return m; },
  S: function (x, y, z) { var m = M4.id(); m[0] = x; m[5] = y; m[10] = z; return m; },
  RX: function (a) { var m = M4.id(), c = Math.cos(a), s = Math.sin(a); m[5] = c; m[6] = s; m[9] = -s; m[10] = c; return m; },
  RY: function (a) { var m = M4.id(), c = Math.cos(a), s = Math.sin(a); m[0] = c; m[2] = -s; m[8] = s; m[10] = c; return m; },
  RZ: function (a) { var m = M4.id(), c = Math.cos(a), s = Math.sin(a); m[0] = c; m[1] = s; m[4] = -s; m[5] = c; return m; },
  about: function (p, m) { return M4.mul(M4.T(p[0], p[1], p[2]), M4.mul(m, M4.T(-p[0], -p[1], -p[2]))); }
};
function defaultPose() {
  return { breath: 1, headPitch: 0, headYaw: 0, headRoll: 0, headY: 0, tailYaw: 0, tailPitch: 0, legs: [0, 0, 0, 0], flap: 0,
    eyeOpen: 1, eyeScale: 1, lookY: 0, lookZ: 0, mouthOpen: 0.35, mouthWide: 1, browY: 0, browTilt: 0,
    wavePhase: 0, waveAmp: 0, waveK: 0, eggTilt: 0, eggSquash: 1 };
}
function waveAt(x, P) { return P.waveAmp * Math.sin(P.wavePhase + x * P.waveK); }
function waveYAt(x, P) { return P.waveAmp * 0.35 * Math.cos(P.wavePhase * 0.5 + x * P.waveK * 0.5); }
function rigMatrices(R, P) {
  var out = new Float32Array(256), mats = [];
  for (var i = 0; i < 16; i++) mats.push(M4.id());
  var pv = R.pivots;
  if (R.kind === 0) {
    mats[0] = M4.about([0, 0, 0], M4.mul(M4.RZ(P.eggTilt), M4.S(1 / Math.sqrt(P.eggSquash), P.eggSquash, 1 / Math.sqrt(P.eggSquash))));
  } else {
    var bs = 1 + (P.breath - 1) * 0.5;
    mats[0] = M4.about(pv[0], M4.S(bs, P.breath, bs));
    var serp = R.kind === 2;
    function wt(p) { return serp ? M4.T(0, waveYAt(p[0], P), waveAt(p[0], P)) : M4.id(); }
    var H = M4.mul(M4.mul(wt(pv[1]), M4.T(0, P.headY, 0)), M4.about(pv[1], M4.mul(M4.RY(P.headYaw), M4.mul(M4.RZ(P.headPitch), M4.RX(P.headRoll)))));
    mats[1] = H;
    mats[2] = M4.mul(wt(pv[2]), M4.about(pv[2], M4.mul(M4.RY(P.tailYaw), M4.RZ(P.tailPitch))));
    for (var l = 0; l < 4; l++) mats[3 + l] = M4.about(pv[3 + l], M4.RZ(P.legs[l]));
    mats[7] = M4.mul(wt(pv[7]), M4.about(pv[7], M4.RX(P.flap)));
    mats[8] = M4.mul(wt(pv[8]), M4.about(pv[8], M4.RX(-P.flap)));
    var r = R.eyeR;
    for (var k = 0; k < 2; k++) {
      var es = M4.S(P.eyeScale, P.eyeScale * P.eyeOpen, P.eyeScale);
      mats[9 + k] = M4.mul(H, M4.about(pv[9 + k], es));
      mats[11 + k] = M4.mul(H, M4.mul(M4.about(pv[11 + k], es), M4.T(0, P.lookY * r, P.lookZ * r)));
      mats[14 + k] = M4.mul(H, M4.mul(M4.T(0, P.browY * r, 0), M4.about(pv[14 + k], M4.RZ(P.browTilt))));
    }
    mats[13] = M4.mul(H, M4.about(pv[13], M4.S(P.mouthWide, P.mouthOpen, P.mouthWide)));
  }
  for (var j = 0; j < 16; j++) out.set(mats[j], j * 16);
  return out;
}
// Expressions (cibles du visage).
var FACES = {
  neutre:   { eyeOpen: 1, eyeScale: 1, browY: 0, browTilt: 0, mouthOpen: 0.35, mouthWide: 1, headPitch: 0 },
  joie:     { eyeOpen: 0.45, eyeScale: 1, browY: 0.3, browTilt: 0.12, mouthOpen: 1.5, mouthWide: 1.25, headPitch: 0.12 },
  surprise: { eyeOpen: 1.15, eyeScale: 1.22, browY: 0.5, browTilt: 0.1, mouthOpen: 1.9, mouthWide: 0.8, headPitch: 0.15 },
  fier:     { eyeOpen: 0.2, eyeScale: 1, browY: 0.2, browTilt: -0.05, mouthOpen: 0.9, mouthWide: 1.3, headPitch: 0.32 },
  fatigue:  { eyeOpen: 0.38, eyeScale: 1, browY: -0.12, browTilt: 0.4, mouthOpen: 1.1, mouthWide: 0.9, headPitch: -0.25 },
  effort:   { eyeOpen: 0.7, eyeScale: 1, browY: -0.18, browTilt: -0.4, mouthOpen: 0.8, mouthWide: 1.15, headPitch: -0.05 }
};
