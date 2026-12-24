"""Petit atelier de maillage des îles : formes simples, occlusion ambiante cuite, export KMM4.

Repère de l'app : y vers le haut, sol de l'île à y = 0, caméra du côté +z. Le compagnon se tient au centre.
"""
import struct
from contextlib import contextmanager

import numpy as np

MAGIC = 0x344D4D4B


def rgb(c):
    if isinstance(c, (int, np.integer)):
        return np.array([(c >> 16) & 255, (c >> 8) & 255, c & 255]) / 255.0
    return np.asarray(c, float)


def mix(a, b, t):
    return rgb(a) * (1 - t) + rgb(b) * t


def icosphere(sub):
    p = (1 + 5 ** 0.5) / 2
    V = np.array([(-1, p, 0), (1, p, 0), (-1, -p, 0), (1, -p, 0), (0, -1, p), (0, 1, p), (0, -1, -p), (0, 1, -p),
                  (p, 0, -1), (p, 0, 1), (-p, 0, -1), (-p, 0, 1)], float)
    F = [(0, 11, 5), (0, 5, 1), (0, 1, 7), (0, 7, 10), (0, 10, 11), (1, 5, 9), (5, 11, 4), (11, 10, 2), (10, 7, 6), (7, 1, 8),
         (3, 9, 4), (3, 4, 2), (3, 2, 6), (3, 6, 8), (3, 8, 9), (4, 9, 5), (2, 4, 11), (6, 2, 10), (8, 6, 7), (9, 8, 1)]
    T = V[np.array(F)]
    T /= np.linalg.norm(T, axis=2, keepdims=True)
    for _ in range(sub):
        a, b, c = T[:, 0], T[:, 1], T[:, 2]
        ab, bc, ca = a + b, b + c, c + a
        T = np.concatenate([np.stack(q, 1) for q in ((a, ab, ca), (ab, b, bc), (ca, bc, c), (ab, bc, ca))])
        T /= np.linalg.norm(T, axis=2, keepdims=True)
    return T


ICO = [icosphere(k) for k in range(3)]


class Mesh:
    def __init__(self, seed=1):
        self.rng = np.random.default_rng(seed)
        self.parts = []
        self.M = np.eye(4)
        self.layer = 0  # 0 : île ; 1 : éléments en suspension (animés par l'app)

    # ---------- Repère courant ----------
    @contextmanager
    def at(self, x=0.0, y=0.0, z=0.0, s=1.0, yaw=0.0, tx=0.0, tz=0.0):
        """Place ce qui suit en (x, y, z) : échelle s (ou triplet), penché (tx, tz), puis tourné de yaw."""
        old = self.M
        S = np.diag([*(np.ones(3) * s), 1.0])
        cx, sx, cz, sz, cy, sy = np.cos(tx), np.sin(tx), np.cos(tz), np.sin(tz), np.cos(yaw), np.sin(yaw)
        X = np.eye(4); X[1:3, 1:3] = [[cx, -sx], [sx, cx]]
        Z = np.eye(4); Z[:2, :2] = [[cz, -sz], [sz, cz]]
        Y = np.eye(4); Y[0, 0] = cy; Y[0, 2] = sy; Y[2, 0] = -sy; Y[2, 2] = cy
        T = np.eye(4); T[:3, 3] = (x, y, z)
        self.M = old @ T @ Y @ X @ Z @ S
        yield self
        self.M = old

    @contextmanager
    def air(self):
        self.layer = 1
        yield self
        self.layer = 0

    # ---------- Briques ----------
    def add(self, P, col, em=0.0, mat=0, ghost=False, two=False, smooth=None):
        """Triangles P (n, 3, 3). col : couleur, (bas, haut) en dégradé vertical, ou fonction(points) -> rgb.
        ghost : décalcomanie au sol (ne fait pas d'ombre) ; two : feuille à deux faces ; mat : brillance (0 = mat)."""
        P = np.asarray(P, float).reshape(-1, 3, 3)
        if callable(col):
            C = np.asarray(col(P.reshape(-1, 3)), float).reshape(-1, 3, 3)
        elif isinstance(col, (tuple, list)) and len(col) == 2:
            y = P[:, :, 1]; lo, hi = y.min(), y.max()
            t = ((y - lo) / max(hi - lo, 1e-9))[..., None]
            C = rgb(col[0]) * (1 - t) + rgb(col[1]) * t
        elif isinstance(col, np.ndarray) and col.ndim == 3:
            C = col
        else:
            C = np.broadcast_to(rgb(col), P.shape).copy()
        W = P @ self.M[:3, :3].T + self.M[:3, 3]
        N = None
        if smooth is not None:
            N = np.asarray(smooth, float).reshape(-1, 3, 3) @ np.linalg.inv(self.M[:3, :3])
            N /= np.maximum(np.linalg.norm(N, axis=2, keepdims=True), 1e-9)
        n = len(P)
        self.parts.append(dict(P=W, C=C, N=N, em=np.full(n, em), mat=np.full(n, mat), ghost=np.full(n, ghost),
                               two=np.full(n, two), layer=np.full(n, self.layer)))

    def loft(self, rings, col, cap0=True, cap1=True, **k):
        """Peau entre anneaux (du bas vers le haut), de même nombre de points. col : une couleur, ou une liste par étage."""
        R = [np.asarray(r, float) for r in rings]
        for q in range(len(R) - 1):
            a, b = R[q], R[q + 1]; a2, b2 = np.roll(a, -1, 0), np.roll(b, -1, 0)
            c = col[q] if isinstance(col, list) else col
            self.add(np.concatenate([np.stack([a, b, a2], 1), np.stack([b, b2, a2], 1)]), c, **k)
        c0, c1 = (col[0], col[-1]) if isinstance(col, list) else (col, col)
        if isinstance(c0, tuple): c0 = c0[0]
        if isinstance(c1, tuple): c1 = c1[1]
        if cap0:
            a = R[0]; o = np.broadcast_to(a.mean(0), a.shape); self.add(np.stack([o, a, np.roll(a, -1, 0)], 1), c0, **k)
        if cap1:
            a = R[-1]; o = np.broadcast_to(a.mean(0), a.shape); self.add(np.stack([o, np.roll(a, -1, 0), a], 1), c1, **k)

    @staticmethod
    def ring(r, y, n, turn=0.0, jit=None, cx=0.0, cz=0.0):
        a = np.arange(n) * 2 * np.pi / n + turn
        r = np.ones(n) * r if jit is None else r * jit
        return np.stack([cx + r * np.cos(a), np.ones(n) * y, cz + r * np.sin(a)], 1)

    def lathe(self, prof, n, col, turn=0.0, **k):
        self.loft([self.ring(max(r, 1e-4), y, n, turn) for r, y in prof], col, **k)

    def blob(self, r, col, sub=1, noise=0.0, sq=(1, 1, 1), soft=True, cut=None, **k):
        """Boule bosselée ; soft : ombrage lisse ; cut : aplatie sous cette hauteur (relative)."""
        T = ICO[sub]
        d = np.ones(T.shape[:2])
        if noise:
            w = self.rng.normal(size=(5, 3)) * 2.2; ph = self.rng.random(5) * 6.28
            d = d + noise * np.sin(T @ w.T + ph).mean(2) * 2
        P = T * d[..., None]
        if cut is not None: P[..., 1] = np.maximum(P[..., 1], cut)
        P = P * np.asarray(sq, float) * r
        self.add(P, col, smooth=T / np.asarray(sq, float) if soft else None, **k)

    def rock(self, x, z, s, col, y=0.0, sq=(1, 0.75, 1), **k):
        with self.at(x, y + s * 0.3, z, yaw=self.rng.random() * 6.28):
            T = ICO[1]
            # Bosses par sommet (mêmes valeurs pour des sommets confondus) : roche facettée, fermée.
            key = np.round(T.reshape(-1, 3), 4)
            _, inv = np.unique(key, axis=0, return_inverse=True)
            f = self.rng.uniform(0.78, 1.12, inv.max() + 1)[inv.reshape(-1)].reshape(T.shape[:2])
            c = col if isinstance(col, tuple) else (mix(col, 0x000000, 0.25), mix(col, 0xFFFFFF, 0.12))
            self.add(T * f[..., None] * np.asarray(sq, float) * s, c, **k)

    def crystal(self, r, h, col, n=6, mat=215, em=0.38, tip=0.26, skew=0.35):
        """Prisme taillé à pointe décentrée, base sombre, pointe claire."""
        dark, light = col
        t = self.rng.random() * 6.28
        j = self.rng.uniform(0.86, 1.1, n)
        off = np.array([np.cos(t), 0, np.sin(t)]) * r * skew
        b, m = self.ring(r * 0.72, -0.03, n, t, j), self.ring(r, h * (1 - tip), n, t, j)
        m[:, 1] += (m[:, 0] * np.cos(t) + m[:, 2] * np.sin(t)) * 0.5
        top = self.ring(r * 0.16, h, n, t, j) + off
        mid = mix(dark, light, 0.55)
        self.loft([b, m], (dark, mid), cap1=False, mat=mat, em=em)
        self.loft([m, top], (mid, light), cap0=False, mat=mat, em=em)

    def cluster(self, x, z, s, col, n=5, y=0.0, lean=0.45, **k):
        """Bouquet de cristaux : un grand au milieu, les autres penchés vers l'extérieur."""
        with self.at(x, y, z, s):
            self.crystal(0.13, 1.0, col, **k)
            a0 = self.rng.random() * 6.28
            for i in range(n - 1):
                a = a0 + i * 2 * np.pi / (n - 1); h = self.rng.uniform(0.38, 0.72)
                with self.at(0.17 * np.cos(a), 0, 0.17 * np.sin(a), yaw=-a, tz=-lean * self.rng.uniform(0.6, 1.1)):
                    self.crystal(self.rng.uniform(0.075, 0.11), h, col, **k)

    def ribbon(self, pts, w, col, y=0.006, steps=8, wob=0.0, ghost=True, **k):
        """Ruban posé sur une courbe lisse passant par pts (x, z) ou (x, y, z) ; w : largeur(s)."""
        P = np.asarray(pts, float)
        if P.shape[1] == 2: P = np.stack([P[:, 0], np.full(len(P), y), P[:, 1]], 1)
        W = np.ones(len(P)) * w
        Q = np.concatenate([[2 * P[0] - P[1]], P, [2 * P[-1] - P[-2]]]); out, ws = [], []
        for i in range(len(P) - 1):
            p0, p1, p2, p3 = Q[i:i + 4]
            for t in np.linspace(0, 1, steps, endpoint=i == len(P) - 2):
                out.append(0.5 * (2 * p1 + (p2 - p0) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (3 * p1 - p0 - 3 * p2 + p3) * t ** 3))
                ws.append(W[i] * (1 - t) + W[i + 1] * t)
        O = np.array(out); ws = np.array(ws)
        D = np.gradient(O, axis=0); S = np.stack([D[:, 2], np.zeros(len(O)), -D[:, 0]], 1)
        S /= np.maximum(np.linalg.norm(S, axis=1, keepdims=True), 1e-9)
        wl = ws * (1 + wob * self.rng.uniform(-1, 1, len(O))); wr = ws * (1 + wob * self.rng.uniform(-1, 1, len(O)))
        A, B = O + S * wl[:, None] / 2, O - S * wr[:, None] / 2
        T = np.concatenate([np.stack([A[:-1], B[:-1], A[1:]], 1), np.stack([B[:-1], B[1:], A[1:]], 1)])
        n = np.cross(T[:, 1] - T[:, 0], T[:, 2] - T[:, 0]); flip = n[:, 1] < 0
        T[flip] = T[flip][:, ::-1]
        self.add(T, col, ghost=ghost, two=not ghost, **k)

    def patch(self, x, z, r, col, y=0.003, n=16, wob=0.18, sx=1.0, **k):
        """Tache plate aux bords irréguliers."""
        a = np.arange(n) * 2 * np.pi / n
        ph = self.rng.random(3) * 6.28
        f = 1 + wob * (np.sin(2 * a + ph[0]) * 0.5 + np.sin(3 * a + ph[1]) * 0.35 + np.sin(5 * a + ph[2]) * 0.25)
        R = np.stack([x + r * sx * f * np.cos(a), np.full(n, y), z + r * f * np.sin(a)], 1)
        o = np.broadcast_to([x, y, z], R.shape)
        self.add(np.stack([o, np.roll(R, -1, 0), R], 1), col, ghost=True, **k)

    def tube(self, pts, rad, col, n=6, **k):
        P = np.asarray(pts, float); rad = np.ones(len(P)) * rad
        D = np.gradient(P, axis=0); D /= np.linalg.norm(D, axis=1, keepdims=True)
        rings = []
        for p, d, r in zip(P, D, rad):
            u = np.cross(d, [0.03, 0.05, 1.0]); u /= np.linalg.norm(u); v = np.cross(u, d)
            a = np.arange(n) * 2 * np.pi / n
            rings.append(p + r * (np.cos(a)[:, None] * u + np.sin(a)[:, None] * v))
        # Sens de parcours : normales vers l'extérieur.
        a, b = rings[0], rings[1]
        nrm = np.cross(b[0] - a[0], a[1] - a[0])
        if nrm @ (a[0] - P[0]) < 0: rings = [r[::-1] for r in rings]
        self.loft(rings, col, **k)

    def box(self, sx, sy, sz, col, bevel=0.0, **k):
        """Pavé centré en x et z, posé à y = 0, au sommet éventuellement rétréci."""
        b = 1 - bevel
        def r(y, f): return [(sx / 2 * f, y, -sz / 2 * f), (sx / 2 * f, y, sz / 2 * f), (-sx / 2 * f, y, sz / 2 * f), (-sx / 2 * f, y, -sz / 2 * f)]
        self.loft([r(0, 1), r(sy * (0.8 if bevel else 1), 1)] + ([r(sy, b)] if bevel else []), col, **k)

    # ---------- Finition ----------
    def bake(self, rays=28, reach=0.55, strength=0.72):
        g = {k: np.concatenate([p[k] for p in self.parts]) for k in ('P', 'C', 'em', 'mat', 'ghost', 'two', 'layer')}
        P = g['P']
        F = np.cross(P[:, 1] - P[:, 0], P[:, 2] - P[:, 0]); L = np.linalg.norm(F, axis=1)
        keep = L > 1e-9
        F = F / np.maximum(L, 1e-12)[:, None]
        N = np.concatenate([p['N'] if p['N'] is not None else np.full(p['P'].shape, np.nan) for p in self.parts])
        flat = np.isnan(N[:, 0, 0]); N[flat] = F[flat][:, None]
        # Le shader retourne la normale des faces vues de dos : le sens doit suivre la normale lissée.
        bad = (N.mean(1) * F).sum(1) < 0
        P[bad] = P[bad][:, ::-1]; N[bad] = N[bad][:, ::-1]; g['C'][bad] = g['C'][bad][:, ::-1]; F[bad] *= -1
        g = {k: v[keep] for k, v in g.items()}; P, N, F = g['P'], N[keep], F[keep]
        # Rayons en cosinus autour de la normale (Fibonacci), contre les triangles qui font de l'ombre.
        i = np.arange(rays) + 0.5
        r, th = np.sqrt(i / rays), i * 2.39996
        H = np.stack([r * np.cos(th), r * np.sin(th), np.sqrt(1 - r * r)], 1).astype('f4')
        # Volume : surfaces échantillonnées dans une grille fine, puis rayons suivis pas à pas.
        cast = ~g['ghost'] & (g['layer'] == 0); T = P[cast]; h = 0.012
        lo = T.min((0, 1)) - 0.05; dim = np.ceil((T.max((0, 1)) + 0.05 - lo) / h).astype(int) + 1
        vox = np.zeros(dim, bool)
        size = np.maximum(np.linalg.norm(T - np.roll(T, 1, 1), axis=2).max(1) / (h * 0.8), 1); lv = np.ceil(np.log2(size)).astype(int)
        for q in np.unique(lv):
            k = 2 ** q; i, j = np.meshgrid(np.arange(k + 1), np.arange(k + 1)); ok = i + j <= k; i, j = i[ok] / k, j[ok] / k
            S = T[lv == q]; W = S[:, :1] * (1 - i - j)[None, :, None] + S[:, 1:2] * i[None, :, None] + S[:, 2:] * j[None, :, None]
            vox[tuple(((W.reshape(-1, 3) - lo) / h).astype(int).T)] = True
        O = (P * 0.8 + P.mean(1, keepdims=True) * 0.2).reshape(-1, 3)
        dist = np.geomspace(0.022, reach, 13)
        def occ(n):
            n = np.repeat(n, 3, 0); up = np.where(np.abs(n[:, 1:2]) < 0.9, [[0, 1, 0]], [[1, 0, 0]])
            u = np.cross(up, n); u /= np.linalg.norm(u, axis=1, keepdims=True); v = np.cross(n, u)
            D = H[None, :, :1] * u[:, None] + H[None, :, 1:2] * v[:, None] + H[None, :, 2:] * n[:, None]
            near = np.zeros(D.shape[:2]); o = O + n * 0.014
            for t in dist[::-1]:
                c = ((o[:, None] + D * t - lo) / h).astype(int); ins = ((c >= 0) & (c < dim)).all(2); c = np.where(ins[..., None], c, 0)
                near = np.where(vox[c[..., 0], c[..., 1], c[..., 2]] & ins, 1 - t / reach, near)
            return np.sqrt(near).mean(1)
        o1 = occ(F)
        if g['two'].any(): o1 = np.where(np.repeat(g['two'], 3), np.minimum(o1, occ(-F)), o1)
        k = 1 - strength * np.clip(o1, 0, 1)
        k = np.maximum(k, np.repeat(np.clip(g['em'] * 1.6, 0, 1), 3))  # Ce qui luit reste clair.
        k = np.where(np.repeat(g['layer'] == 1, 3), 1, k)
        # Ombre légèrement froide plutôt que grise.
        g['C'] = np.clip(g['C'] * (k[:, None] ** np.array([1.05, 1.0, 0.86])).reshape(-1, 3, 3), 0, 1)
        g['N'] = N
        return g

    def save(self, path):
        g = self.bake()
        o = np.argsort(g['layer'], kind='stable'); g = {k: v[o] for k, v in g.items()}
        n = len(o) * 3; main = int((g['layer'] == 0).sum()) * 3
        raw = np.zeros((n, 24), np.uint8)
        raw[:, :12] = g['P'].reshape(-1, 3).astype('<f4').view(np.uint8).reshape(n, 12)
        raw[:, 12:15] = (np.clip(g['N'].reshape(-1, 3), -1, 1) * 127).round().astype(np.int8).view(np.uint8)
        raw[:, 16:19] = (g['C'].reshape(-1, 3) * 255 + 0.5).astype(np.uint8)
        raw[:, 19] = np.repeat(np.clip(g['em'] * 127, 0, 253), 3).astype(np.uint8)
        raw[:, 22] = 255
        raw[:, 23] = np.repeat(g['mat'], 3).astype(np.uint8)
        # « compagnon » = île, « décor » = éléments en suspension.
        with open(path, 'wb') as f:
            f.write(struct.pack('<iiiifffiffii', MAGIC, n, main, 0, 0.5, 3.0, 1.0, 0, 0.0, 0.0, 0, 0)); f.write(raw.tobytes())
        return n // 3
