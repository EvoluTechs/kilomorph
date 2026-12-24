#!/usr/bin/env python3
"""Trophées des Expéditions du Club : modèles originaux, construits à partir de formes simples.

Un socle de pierre à liseré doré, surmonté de l'emblème du biome. Même format que les objets de
boutique (KMM4 statique, hauteur 1, base à y = 0), donc posés sur l'île comme une déco.

    python3 trophies.py ../../app/src/main/assets/models/shop [apercu.png]
"""
import os, sys
import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'glb-import'))
from shop import write_kmm  # noqa: E402

GOLD, STONE, DARK = 0xF2C230, 0x8D96A0, 0x4A535C


class Mesh:
    def __init__(self):
        self.t, self.c = [], []

    def tri(self, a, b, c, col):
        self.t.append((a, b, c)); self.c.append(col)

    def ring(self, r, y, n, cx=0.0, cz=0.0, turn=0.0):
        a = np.arange(n) * 2 * np.pi / n + turn
        return np.stack([cx + r * np.cos(a), np.full(n, y), cz + r * np.sin(a)], 1)

    def lathe(self, profile, n, col, cx=0.0, cz=0.0, turn=0.0):
        """Solide de révolution : profil [(rayon, y)] de bas en haut, fermé aux deux bouts."""
        cols = col if isinstance(col, list) else [col] * (len(profile) - 1)
        R = [self.ring(max(r, 1e-4), y, n, cx, cz, turn) for r, y in profile]
        for k in range(len(R) - 1):
            for i in range(n):
                j = (i + 1) % n
                self.tri(R[k][i], R[k + 1][i], R[k + 1][j], cols[k])
                self.tri(R[k][i], R[k + 1][j], R[k][j], cols[k])
        lo = np.array([cx, profile[0][1], cz]); hi = np.array([cx, profile[-1][1], cz])
        for i in range(n):
            j = (i + 1) % n
            self.tri(lo, R[0][i], R[0][j], cols[0])
            self.tri(hi, R[-1][j], R[-1][i], cols[-1])

    def box(self, x0, x1, y0, y1, z0, z1, col):
        self.hexa([(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1), (x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)], col)

    def hexa(self, p, col):
        p = np.array(p, float)
        for q in ((0, 1, 2, 3), (7, 6, 5, 4), (0, 4, 5, 1), (1, 5, 6, 2), (2, 6, 7, 3), (3, 7, 4, 0)):
            self.tri(p[q[0]], p[q[1]], p[q[2]], col); self.tri(p[q[0]], p[q[2]], p[q[3]], col)

    def ball(self, r, c, col, n=10, m=6):
        prof = [(r * np.sin(np.pi * k / m), c[1] - r * np.cos(np.pi * k / m)) for k in range(m + 1)]
        self.lathe(prof, n, col, c[0], c[2])

    def star(self, r, c, col, depth=0.09, points=5):
        a = np.arange(points * 2) * np.pi / points + np.pi / 2
        rad = np.where(np.arange(points * 2) % 2 == 0, r, r * 0.45)
        P = np.stack([c[0] + rad * np.cos(a), c[1] + rad * np.sin(a), np.full(points * 2, c[2])], 1)
        f = np.array(c) + [0, 0, depth]; b = np.array(c) - [0, 0, depth]
        for i in range(points * 2):
            j = (i + 1) % (points * 2)
            self.tri(f, P[i], P[j], col); self.tri(b, P[j], P[i], col)

    def base(self, accent):
        self.lathe([(0.30, 0), (0.30, 0.07), (0.25, 0.09)], 8, DARK, turn=np.pi / 8)
        self.lathe([(0.25, 0.09), (0.25, 0.20)], 8, STONE, turn=np.pi / 8)
        self.lathe([(0.28, 0.20), (0.28, 0.24)], 8, GOLD, turn=np.pi / 8)
        self.box(-0.09, 0.09, 0.11, 0.18, 0.225, 0.245, accent)

    def save(self, path):
        V = np.array(self.t, float).reshape(-1, 3)
        V[:, 0] -= (V[:, 0].min() + V[:, 0].max()) / 2
        V[:, 2] -= (V[:, 2].min() + V[:, 2].max()) / 2
        V[:, 1] -= V[:, 1].min()
        V /= V[:, 1].max()
        c = np.array(self.c)
        C = np.stack([(c >> 16) & 255, (c >> 8) & 255, c & 255], 1) / 255.0
        write_kmm(path, V, C)
        return V, C


def desert(m):  # Soleil des mirages au-dessus d'une dune.
    m.base(0xE3C27E)
    m.lathe([(0.24, 0.24), (0.17, 0.33), (0.0, 0.40)], 10, [0xE3C27E, 0xF0D79A])
    m.lathe([(0.03, 0.36), (0.03, 0.55)], 6, GOLD)
    m.ball(0.15, (0, 0.72, 0), 0xFFB02E)
    for k in range(8):
        a = k * np.pi / 4
        d = np.array([np.cos(a), np.sin(a), 0]); s = np.array([-np.sin(a), np.cos(a), 0]) * 0.04; z = np.array([0, 0, 0.03])
        o = np.array([0, 0.72, 0]); tip = o + d * 0.28
        q = [o + d * 0.17 + s, o + d * 0.17 + z, o + d * 0.17 - s, o + d * 0.17 - z]
        for i in range(4):
            m.tri(q[(i + 1) % 4], q[i], tip, GOLD)


def volcan(m):
    m.base(0xFF5A1F)
    m.lathe([(0.27, 0.24), (0.19, 0.45), (0.11, 0.70), (0.09, 0.70), (0.06, 0.64)], 9, [0x3A2A33, 0x4C3841, 0x5C4650, 0xFF7A2E])
    for a, l in ((0.4, 0.34), (2.3, 0.26), (4.4, 0.38)):
        for k in range(4):
            y0, y1 = 0.71 - l * k / 4, 0.71 - l * (k + 1) / 4
            r = lambda y: 0.11 + (0.70 - min(y, 0.70)) * 0.32 + 0.012
            p = lambda y, w: np.array([r(y) * np.cos(a + w), y, r(y) * np.sin(a + w)])
            w = 0.24 - 0.04 * k
            m.tri(p(y0, w), p(y0, -w), p(y1, -w), 0xFF6A20); m.tri(p(y0, w), p(y1, -w), p(y1, w), 0xFFA030)
            m.tri(p(y0, w), p(y1, -w), p(y0, -w), 0xFF6A20); m.tri(p(y0, w), p(y1, w), p(y1, -w), 0xFFA030)
    m.ball(0.05, (0.02, 0.80, 0), 0xFFC94A, 7, 5); m.ball(0.035, (-0.07, 0.90, 0.03), 0xFF7A2E, 6, 4); m.ball(0.03, (0.07, 0.97, -0.02), 0xFFA030, 6, 4)


def jungle(m):  # Totem de la canopée.
    m.base(0x2A8C40)
    m.box(-0.13, 0.13, 0.24, 0.48, -0.11, 0.11, 0x8A5A2B)
    m.box(-0.11, 0.11, 0.48, 0.70, -0.09, 0.09, 0xA8713A)
    for x in (-0.06, 0.06):
        m.box(x - 0.03, x + 0.03, 0.38, 0.44, 0.11, 0.13, 0xF2F4F8)
        m.box(x - 0.025, x + 0.025, 0.58, 0.63, 0.09, 0.11, GOLD)
    m.box(-0.07, 0.07, 0.29, 0.33, 0.11, 0.13, 0x3B2412)
    m.box(-0.05, 0.05, 0.52, 0.55, 0.09, 0.11, 0x3B2412)
    for k in range(7):
        a = k * 2 * np.pi / 7
        d = np.array([np.cos(a), 0, np.sin(a)]); s = np.array([-np.sin(a), 0, np.cos(a)]) * 0.07
        o = np.array([0, 0.70, 0]); mid = d * 0.16 + [0, 0.88, 0]; tip = d * 0.30 + [0, 0.74, 0]
        col = 0x2A8C40 if k % 2 else 0x4FB85A
        for u, v, w in ((o, mid + s, mid - s), (mid - s, mid + s, tip)):
            m.tri(u, v, w, col); m.tri(u, w, v, col)
    m.ball(0.07, (0, 0.80, 0), 0xFF5E7A, 8, 5)


def toundra(m):  # Cristaux de glace.
    m.base(0xBFE3F2)
    for x, z, r, h, t in ((0, 0, 0.12, 0.72, 0), (-0.15, 0.05, 0.075, 0.42, 0.4), (0.15, 0.04, 0.08, 0.50, 0.9), (0.04, -0.14, 0.07, 0.38, 0.2), (-0.04, 0.16, 0.05, 0.26, 0.7)):
        m.lathe([(r * 0.8, 0.24), (r, 0.24 + h * 0.65), (0.0, 0.24 + h)], 6, [0x8FD0EE, 0xE6F6FF], x, z, t)


def canyon(m):  # Arche de grès, strates rouges.
    m.base(0xC0663F)
    cols = [0x9E4A2C, 0xC0663F, 0xD98556]
    n = 9
    for k in range(n):
        a0, a1 = np.pi * k / n, np.pi * (k + 1) / n
        def p(a, r, z): return (r * np.cos(a), 0.42 + r * 1.15 * np.sin(a), z)
        ro, ri = 0.27, 0.15
        q = [p(a0, ri, -0.08), p(a0, ro, -0.08), p(a0, ro, 0.08), p(a0, ri, 0.08), p(a1, ri, -0.08), p(a1, ro, -0.08), p(a1, ro, 0.08), p(a1, ri, 0.08)]
        m.hexa(q, cols[k % 3])
    for s in (-1, 1):
        x0, x1 = sorted((s * 0.15, s * 0.27))
        m.box(x0, x1, 0.24, 0.33, -0.09, 0.09, cols[0]); m.box(x0, x1, 0.33, 0.42, -0.08, 0.08, cols[2])
    m.ball(0.06, (0, 0.44, 0), GOLD, 8, 5)
    m.lathe([(0.02, 0.24), (0.02, 0.40)], 6, GOLD)


def cimes(m):  # Étoile posée sur les nuages.
    m.base(0xC9A6FF)
    for x, y, z, r in ((0, 0.34, 0, 0.13), (-0.15, 0.31, 0.03, 0.09), (0.15, 0.31, 0.02, 0.10), (0.05, 0.31, 0.13, 0.08), (-0.06, 0.31, -0.12, 0.08)):
        m.ball(r, (x, y, z), 0xF4F0FF, 9, 6)
    m.lathe([(0.025, 0.42), (0.025, 0.58)], 6, GOLD)
    m.star(0.24, (0, 0.76, 0), 0xFFD84A)
    m.star(0.07, (-0.24, 0.62, 0.02), 0xC9A6FF, 0.04); m.star(0.06, (0.25, 0.58, 0.02), 0xC9A6FF, 0.04)


ALL = [('trophee_desert', desert), ('trophee_volcan', volcan), ('trophee_jungle', jungle),
       ('trophee_canyon', canyon), ('trophee_toundra', toundra), ('trophee_cimes', cimes)]


def preview(models, path):
    from PIL import Image, ImageDraw
    S = 340
    im = Image.new('RGB', (S * 3, S * 2), (22, 39, 46)); d = ImageDraw.Draw(im)
    a, b = 0.5, 0.35
    Ry = np.array([[np.cos(a), 0, -np.sin(a)], [0, 1, 0], [np.sin(a), 0, np.cos(a)]])
    Rx = np.array([[1, 0, 0], [0, np.cos(b), -np.sin(b)], [0, np.sin(b), np.cos(b)]])
    for i, (V, C) in enumerate(models):
        W = (V - [0, 0.5, 0]) @ Ry.T @ Rx.T
        T = W.reshape(-1, 3, 3)
        N = np.cross(T[:, 1] - T[:, 0], T[:, 2] - T[:, 0]); N /= np.maximum(np.linalg.norm(N, axis=1, keepdims=True), 1e-9)
        for k in np.argsort(T[:, :, 2].mean(1)):
            if N[k, 2] <= 0: continue
            sh = 0.55 + 0.45 * max(0, N[k] @ np.array([0.4, 0.7, 0.6]))
            pts = [(S * (i % 3) + S / 2 + p[0] * S * 0.8, S * (i // 3) + S / 2 - p[1] * S * 0.8) for p in T[k]]
            d.polygon(pts, fill=tuple(int(255 * min(1, x * sh)) for x in C[k]))
    im.save(path)


if __name__ == '__main__':
    out = sys.argv[1]
    done = []
    for name, build in ALL:
        m = Mesh(); build(m)
        done.append(m.save(os.path.join(out, name + '.kmm')))
        print(name, len(m.c), 'triangles')
    if len(sys.argv) > 2: preview(done, sys.argv[2])
