// Planche de contrôle des îles, avec les shaders de l'app (lus dans GlView.kt) :
//   node preview.js sortie.png [vue: ile|scene|hero] [colonnes] [taille] [ile_xxx,ile_yyy] [compagnon]
const fs = require('fs'), path = require('path');
const { chromium } = require('playwright');
const [, , out, view = 'ile', cols = '5', size = '380', only = '', body = 'coureuse_route', turn = '0'] = process.argv;
const root = path.join(__dirname, '../../app/src/main');
const kt = fs.readFileSync(path.join(root, 'java/com/evolutechs/kilomorph/gl/GlView.kt'), 'utf8');
const sh = (n) => kt.split(`const val ${n} = """`)[1].split('"""')[0].trim();
const dir = path.join(root, 'assets/models/isles');
const ids = only ? only.split(',') : fs.readdirSync(dir).filter((f) => f.endsWith('.kmm')).map((f) => f.slice(0, -4));
const b64 = (f) => fs.readFileSync(f).toString('base64');
(async () => {
  const b = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const p = await b.newPage();
  p.on('console', (m) => console.log(m.text())); p.on('pageerror', (e) => console.log(String(e)));
  await p.setContent('<canvas id=c></canvas>');
  const url = await p.evaluate(async ({ vs, fs, isles, body, view, cols, size, turn }) => {
    const cv = document.getElementById('c'); cv.width = cv.height = size * 2;
    const gl = cv.getContext('webgl', { antialias: true, preserveDrawingBuffer: true });
    const pr = gl.createProgram();
    for (const [t, s] of [[gl.VERTEX_SHADER, vs], [gl.FRAGMENT_SHADER, fs]]) {
      const o = gl.createShader(t); gl.shaderSource(o, s); gl.compileShader(o);
      if (!gl.getShaderParameter(o, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(o));
      gl.attachShader(pr, o);
    }
    ['aPos', 'aNor', 'aCol', 'aSkin', 'aUV'].forEach((n, i) => gl.bindAttribLocation(pr, i, n));
    gl.linkProgram(pr); gl.useProgram(pr);
    const U = (n) => gl.getUniformLocation(pr, n);
    const load = (s) => {
      const u = Uint8Array.from(atob(s), (c) => c.charCodeAt(0)), d = new DataView(u.buffer);
      const n = d.getInt32(4, true), nc = d.getInt32(8, true), ns = d.getInt32(12, true);
      let o = 44 + d.getInt32(40, true) * 24; o += 4 + d.getInt32(o, true) * 12;
      const buf = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, buf); gl.bufferData(gl.ARRAY_BUFFER, u.subarray(o, o + n * 24), gl.STATIC_DRAW);
      return { buf, n, nc, ns };
    };
    const draw = (m, a, c) => {
      gl.bindBuffer(gl.ARRAY_BUFFER, m.buf);
      for (let i = 0; i < 4; i++) gl.enableVertexAttribArray(i);
      gl.vertexAttribPointer(0, 3, gl.FLOAT, false, 24, 0); gl.vertexAttribPointer(1, 3, gl.BYTE, true, 24, 12);
      gl.vertexAttribPointer(2, 4, gl.UNSIGNED_BYTE, true, 24, 16); gl.vertexAttribPointer(3, 4, gl.UNSIGNED_BYTE, false, 24, 20);
      gl.disableVertexAttribArray(4); gl.vertexAttrib2f(4, 1, 1); gl.drawArrays(gl.TRIANGLES, a, c);
    };
    const bones = new Float32Array(360); for (let i = 0; i < 30; i++) { bones[i * 12] = bones[i * 12 + 5] = bones[i * 12 + 10] = 1; }
    const persp = (f, n, r) => { const t = 1 / Math.tan(f / 2); return [t, 0, 0, 0, 0, t, 0, 0, 0, 0, (r + n) / (n - r), -1, 0, 0, 2 * r * n / (n - r), 0]; };
    const look = (e, c) => {
      const s = (a, b) => a.map((x, i) => x - b[i]), nz = (a) => { const l = Math.hypot(...a); return a.map((x) => x / l); }, X = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]], D = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
      const f = nz(s(c, e)), r = nz(X(f, [0, 1, 0])), u = X(r, f);
      return [r[0], u[0], -f[0], 0, r[1], u[1], -f[1], 0, r[2], u[2], -f[2], 0, -D(r, e), -D(u, e), D(f, e), 1];
    };
    const mod = (a) => [Math.cos(a), 0, -Math.sin(a), 0, 0, 1, 0, 0, Math.sin(a), 0, Math.cos(a), 0, 0, 0, 0, 1];
    const B = load(body), rows = Math.ceil(isles.length / cols);
    const sheet = document.createElement('canvas'); sheet.width = cols * size; sheet.height = rows * (size + 20);
    const g = sheet.getContext('2d'); g.font = '14px sans-serif'; g.textAlign = 'center';
    isles.forEach(([id, data], k) => {
      const I = load(data); gl.viewport(0, 0, size * 2, size * 2); gl.clearColor(0, 0, 0, 0); gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
      gl.enable(gl.DEPTH_TEST); gl.enable(gl.BLEND); gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
      const [e, l, d, c] = { ile: [[.3, .62, 1], 0, 5.0, [0, -.1, 0]], scene: [[.12, .38, 1], 0, 2.88, [0, .46, 0]], hero: [[.1, .24, 1], 0, 3.1, [0, .417, 0]] }[view];
      const L = Math.hypot(...e);
      gl.uniformMatrix4fv(U('uProj'), false, persp(Math.PI / 6, .1, 100)); gl.uniformMatrix4fv(U('uView'), false, look(e.map((x, i) => x / L * d + c[i]), c));
      gl.uniform4fv(U('uBones'), bones); gl.uniform4f(U('uFog'), 0, 0, 0, 0); gl.uniform4f(U('uTint'), 1, 1, 1, 0); gl.uniform1f(U('uSnow'), 0); gl.uniform4f(U('uShadow'), 0, 0, 0, .28);
      const fit = view === 'ile' ? 1 : 0.8; // Réduction appliquée par l'app dans une vue carrée.
      gl.uniformMatrix4fv(U('uModel'), false, mod(turn).map((v, i) => (i < 12 ? v * fit : v))); draw(I, 0, I.n);
      if (view !== 'ile') { gl.uniformMatrix4fv(U('uModel'), false, mod(turn - 1.05)); draw(B, 0, B.nc); draw(B, B.n - B.ns, B.ns); }
      const x = (k % cols) * size, y = Math.floor(k / cols) * (size + 20);
      const q = g.createLinearGradient(0, y, 0, y + size + 20); q.addColorStop(0, '#5fa9dc'); q.addColorStop(1, '#cfeaf7'); g.fillStyle = q; g.fillRect(x, y, size, size + 20);
      g.drawImage(cv, x, y, size, size); g.fillStyle = '#123'; g.fillText(id, x + size / 2, y + size + 12);
    });
    return sheet.toDataURL('image/png');
  }, { vs: sh('VERTEX'), fs: sh('FRAGMENT'), isles: ids.map((i) => [i, b64(path.join(dir, i + '.kmm'))]), body: b64(path.join(root, `assets/models/${body}.kmm`)), view, cols: +cols, size: +size, turn: +turn });
  fs.writeFileSync(out, Buffer.from(url.split(',')[1], 'base64'));
  await b.close();
})();
