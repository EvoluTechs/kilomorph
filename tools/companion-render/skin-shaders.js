var VS = `uniform mat4 uProj;
uniform mat4 uView;
uniform mat4 uModel;
uniform vec4 uBones[90];
attribute vec3 aPos;
attribute vec3 aNor;
attribute vec4 aCol;
attribute vec4 aSkin;
varying vec3 vNor;
varying vec4 vCol;
varying float vDist;
varying vec3 vEye;
varying float vMat;
vec3 bone(int b, vec4 p) {
  return vec3(dot(uBones[b * 3], p), dot(uBones[b * 3 + 1], p), dot(uBones[b * 3 + 2], p));
}
void main() {
  int b0 = int(aSkin.x + 0.5);
  int b1 = int(aSkin.y + 0.5);
  float w = aSkin.z / 255.0;
  vec4 p = vec4(aPos, 1.0);
  vec3 pos = bone(b0, p) * w + bone(b1, p) * (1.0 - w);
  vec4 n4 = vec4(aNor, 0.0);
  vec3 nor = bone(b0, n4) * w + bone(b1, n4) * (1.0 - w);
  vec4 wp = uModel * vec4(pos, 1.0);
  vec4 v = uView * wp;
  vNor = mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz) * nor;
  vCol = aCol;
  vec3 t = uView[3].xyz;
  vec3 cam = -vec3(dot(uView[0].xyz, t), dot(uView[1].xyz, t), dot(uView[2].xyz, t));
  vEye = cam - wp.xyz;
  vMat = aSkin.w / 255.0;
  vDist = -v.z;
  gl_Position = uProj * v;
}`;
var FS = `precision mediump float;
uniform vec4 uFog;
uniform vec3 uFogCol;
varying vec3 vNor;
varying vec4 vCol;
varying float vDist;
varying vec3 vEye;
varying float vMat;
void main() {
  bool hd = vMat > 0.002;
  if (vCol.a > 0.999) {
    vec4 s = vec4(0.0, 0.0, 0.0, 0.28);
    gl_FragColor = hd ? s * min(1.0, smoothstep(0.0, 1.0, vCol.r) * 1.7) : s;
    return;
  }
  vec3 n = normalize(vNor);
  if (!gl_FrontFacing) n = -n;
  vec3 alb = pow(vCol.rgb, vec3(2.2));
  float em = vCol.a;
  vec3 hemi = mix(vec3(0.0343, 0.0802, 0.0423), vec3(0.6724, 0.8388, 1.0), n.y * 0.5 + 0.5) * 0.4775;
  vec3 sunDir = vec3(0.4243, 0.7071, 0.5657);
  vec3 rimDir = vec3(-0.6690, 0.4181, -0.5017);
  vec3 sunCol = vec3(1.0, 0.7605, 0.5029);
  vec3 c;
  if (hd) {
    float gs = (vMat * 255.0 - 1.0) / 253.0;
    vec3 e = normalize(vEye);
    float nd = dot(n, sunDir);
    vec3 light = hemi
      + sunCol * (0.7321 * max((nd + 0.3) / 1.3, 0.0))
      + vec3(0.2747, 0.6514, 1.0) * (0.2865 * max(dot(n, rimDir), 0.0));
    vec3 h = normalize(sunDir + e);
    float sp = pow(max(dot(n, h), 0.0), mix(12.0, 96.0, gs)) * mix(0.03, 0.8, gs * gs) * smoothstep(-0.05, 0.25, nd);
    float fr = pow(1.0 - max(dot(n, e), 0.0), 3.0) * (0.55 + 0.45 * n.y);
    c = alb * light * 1.02 + sunCol * sp + vec3(0.45, 0.62, 0.85) * fr * 0.16 + alb * (em * 2.0);
  } else {
    vec3 light = hemi
      + sunCol * (0.7321 * max(dot(n, sunDir), 0.0))
      + vec3(0.2747, 0.6514, 1.0) * (0.2865 * max(dot(n, rimDir), 0.0));
    c = alb * light * 1.06 + alb * (em * 2.0);
  }
  if (uFog.y > 0.0) {
    float f = smoothstep(uFog.x, uFog.y, vDist) * uFog.z;
    c = mix(c, pow(uFogCol, vec3(2.2)), f);
  }
  gl_FragColor = vec4(pow(c, vec3(1.0 / 2.2)), 1.0);
}`;
