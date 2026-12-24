#!/usr/bin/env python3
"""Îles flottantes de Kilomorph : modèles originaux, construits à partir de formes simples (voir mesh.py).

    python3 isles.py [ile_xxx ...]        (toutes par défaut) -> app/src/main/assets/models/isles/<id>.kmm

Le centre (rayon 0,55) reste plat et dégagé pour le compagnon ; la déco achetée se pose en (-0,50 ; -0,32) et
le familier flâne vers (0,30 ; 0,50) : n'y mettre que du ras du sol. Les grandes pièces vont derrière à droite.
"""
import os
import sys
from multiprocessing import Pool

import numpy as np

from mesh import Mesh, mix, rgb

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../app/src/main/assets/models/isles')
R = 0.88
pi, cos, sin = np.pi, np.cos, np.sin


# ---------- Socles ----------
def outline(m, n, rough=0.06, square=0.0):
    a = np.arange(n) * 2 * pi / n
    ph = m.rng.random(4) * 6.28
    f = 1 + rough * (0.55 * sin(2 * a + ph[0]) + 0.5 * sin(3 * a + ph[1]) + 0.4 * sin(5 * a + ph[2]) + 0.3 * sin(9 * a + ph[3]))
    r = R * f
    if square:
        b = a + pi / 4 + 0.32
        r = square * (np.abs(cos(b)) ** 5 + np.abs(sin(b)) ** 5) ** (-1 / 5) * (1 + 0.012 * sin(5 * a + ph[0]))
    return a, r


def ground(m, c1, c2, rim=None, lip=0.075, drip=0.07, n=44, rough=0.06, square=0.0):
    """Dessus de l'île : plateau à deux tons, bourrelet qui déborde et coule sur la roche."""
    a, r = outline(m, n, rough, square)
    rim = mix(c1, 0xFFFFFF, 0.14) if rim is None else rim
    w = m.rng.normal(size=(3, 2)) * 3.2; ph = m.rng.random(3) * 6.28
    def tone(P):
        t = 0.5 + 0.5 * sin(P[:, [0, 2]] @ w.T + ph).mean(1) * 1.6
        q = np.hypot(P[:, 0], P[:, 2]) / R
        c = rgb(c1) * (1 - np.clip(t, 0, 1))[:, None] + rgb(c2) * np.clip(t, 0, 1)[:, None]
        e = np.clip((q - 0.8) / 0.18, 0, 1)[:, None]
        return c * (1 - e) + rgb(rim) * e
    def ring(f, y): return np.stack([r * f * cos(a), np.full(n, y), r * f * sin(a)], 1)
    rings = [ring(f, 0.0) for f in (0.98, 0.91, 0.83, 0.74, 0.64, 0.5, 0.36, 0.2)]
    m.loft(rings, tone, cap0=False)
    d = np.where(np.arange(n) % 2 == 0, 1.0, 0.25) * m.rng.uniform(0.35, 1.0, n) * drip
    low = ring(0.985, -lip); low[:, 1] -= d
    under = ring(0.9, -lip * 0.8)
    m.loft([under, low, ring(1.015, -lip * 0.55), ring(1.008, -0.012), ring(0.98, 0.0)],
           [mix(c1, 0, 0.45), (mix(c1, 0x102030, 0.3), rgb(c1)), (rgb(c1), rgb(rim)), rgb(rim)], cap0=False, cap1=False)
    return a, r


def rockskin(m, a, r, prof, col, jit=0.07, columns=True):
    """Falaise : profil [(fraction du rayon, y)] de haut en bas, facettes taillées en colonnes."""
    n = len(a); rings = []
    col_f = np.where(np.arange(n) % 4 < 2, 1.0, 0.93) if columns else np.ones(n)
    col_f = col_f * m.rng.uniform(1 - jit * 0.6, 1.0, n)
    for k, (f, y) in enumerate(prof):
        j = col_f * m.rng.uniform(1 - jit * 0.5, 1 + jit * 0.3, n) if k else np.ones(n)
        yy = y + (m.rng.uniform(-0.03, 0.03, n) if 0 < k < len(prof) - 1 else 0)
        rings.append(np.stack([r * f * j * cos(a), np.ones(n) * yy, r * f * j * sin(a)], 1))
    y0, y1 = prof[-1][1], prof[0][1]
    lo, hi = rgb(col[0]), rgb(col[1])
    def shade(P):
        t = np.clip((P[:, 1] - y0) / (y1 - y0), 0, 1)[:, None]
        return lo * (1 - t) + hi * t
    m.loft(rings[::-1], shade, cap1=False)


def slabs(m, a, r, prof, col, n=11, s=0.13):
    """Blocs de roche en saillie, dessus éclairé."""
    ys = np.array([p[1] for p in prof])[::-1]; fs = np.array([p[0] for p in prof])[::-1]
    for k in range(n):
        an = k * 2 * pi / n + m.rng.uniform(-0.2, 0.2)
        y = m.rng.uniform(-0.42, -0.14)
        rr = np.interp(an % (2 * pi), a, r, period=2 * pi) * np.interp(y, ys, fs)
        w = s * m.rng.uniform(0.7, 1.25)
        with m.at(rr * 0.93 * cos(an), y, rr * 0.93 * sin(an), yaw=-an + m.rng.uniform(-0.25, 0.25), tz=-0.12):
            h = w * m.rng.uniform(0.9, 1.6)
            q = lambda y, f: [(w * .55 * f, y, -w * .7 * f), (w * .75 * f, y, w * .1 * f), (w * .45 * f, y, w * .75 * f), (-w * .5 * f, y, w * .6 * f), (-w * .5 * f, y, -w * .6 * f)]
            m.loft([q(-h, 0.35), q(-h * .35, 0.95), q(0, 1.0), q(w * .14, 0.82)], [(col[0], col[1]), rgb(col[1]), mix(col[1], 0xFFFFFF, 0.18)])


def pics(m, a, r, col, tips=None, n=15, long=1.0):
    """Dessous hérissé : couronne de pics de pierre qui pendent."""
    prof = [(0.93, -0.05), (0.92, -0.14), (0.8, -0.26), (0.5, -0.34), (0.02, -0.38)]
    rockskin(m, a, r, prof, col)
    tip = tips if tips is not None else mix(col[0], 0, 0.35)
    for cnt, rad, w, l0, l1, off in ((n, 0.74, 0.135, 0.22, 0.42, 0), (8, 0.44, 0.17, 0.4, 0.62, 0.3), (1, 0.0, 0.2, 0.74, 0.76, 0)):
        for k in range(cnt):
            an = off + k * 2 * pi / cnt + m.rng.uniform(-0.1, 0.1)
            w1 = w * m.rng.uniform(0.75, 1.2); l = long * m.rng.uniform(l0, l1); t = m.rng.random() * 6
            j = m.rng.uniform(0.8, 1.15, 6)
            with m.at(rad * cos(an) * r.mean() / 0.88, -0.17, rad * sin(an) * r.mean() / 0.88):
                rs = [m.ring(0.004, -l, 6, t), m.ring(w1 * 0.55, -l * 0.52, 6, t, j), m.ring(w1, 0.0, 6, t, j)]
                m.loft(rs, [(tip, mix(tip, col[1], 0.45)), (mix(tip, col[1], 0.45), col[1])], cap1=False)


def racine(m, a, r, col, depth=0.95, blocks=11):
    """Dessous en motte : falaise qui s'effile vers une pointe, blocs en saillie."""
    prof = [(0.94, -0.05), (0.95, -0.16), (0.86, -0.3), (0.72, -0.46), (0.5, -0.64), (0.27, -0.82), (0.03, -depth)]
    rockskin(m, a, r, prof, col, jit=0.12)
    slabs(m, a, r, prof, col, blocks)


def motte(m, a, r, col):
    """Dessous en gros galets empilés."""
    prof = [(0.92, -0.05), (0.88, -0.16), (0.6, -0.4), (0.25, -0.62), (0.02, -0.72)]
    rockskin(m, a, r, prof, col, columns=False)
    for cnt, rad, y, s in ((13, 0.74, -0.2, 0.17), (9, 0.5, -0.4, 0.18), (5, 0.24, -0.6, 0.17), (1, 0, -0.76, 0.15)):
        for k in range(cnt):
            an = k * 2 * pi / cnt + y * 9
            m.rock(rad * cos(an), rad * sin(an), s * m.rng.uniform(0.8, 1.15), (col[0], mix(col[0], col[1], 0.85)), y=y - 0.05, sq=(1, 0.95, 1))


def bloc(m, sq, top, layers, drip=0.09):
    """Bloc moelleux : dessus bombé qui coule, puis étages arrondis [(y haut, y bas, couleurs)]."""
    a, r = ground(m, *top, lip=0.13, drip=drip, n=52, square=sq)
    def ring(f, y): return np.stack([r * f * cos(a), np.full(len(a), y), r * f * sin(a)], 1)
    for k, (y1, y0, col) in enumerate(layers):
        f = 0.97 - 0.035 * k; h = y1 - y0
        m.loft([ring(f * .8, y0), ring(f * .95, y0 + h * .1), ring(f, y0 + h * .3), ring(f, y0 + h * .7), ring(f * .95, y0 + h * .93), ring(f * .8, y1)],
               [col[0], (col[0], mix(col[0], col[1], .4)), (mix(col[0], col[1], .4), mix(col[0], col[1], .8)), (mix(col[0], col[1], .8), col[1]), col[1]])
    return a, r


def studs(m, a, r, y0, y1, cols, n, s, **k):
    """Inclusions prises dans la tranche d'un bloc."""
    for _ in range(n):
        an = m.rng.random() * 2 * pi; rr = np.interp(an, a, r, period=2 * pi) * 0.94
        with m.at(rr * cos(an), m.rng.uniform(y0, y1), rr * sin(an), yaw=-an, s=(0.45, 0.7, 1)):
            m.blob(s * m.rng.uniform(0.6, 1.2), cols[m.rng.integers(len(cols))], sub=1, noise=0.08, **k)


# ---------- Végétation ----------
def tuft(m, x, z, s, col, n=5):
    lo, hi = mix(col, 0, 0.3), mix(col, 0xFFFFFF, 0.12)
    P = []
    for k in range(n):
        a = k * 2 * pi / n + m.rng.random(); d = np.array([cos(a), 0, sin(a)]); q = np.array([-sin(a), 0, cos(a)]) * 0.16 * s
        b = np.array([x, 0, z]) + d * 0.08 * s; t = b + d * s * m.rng.uniform(0.25, 0.6) + [0, s * m.rng.uniform(0.7, 1.1), 0]
        P.append((b - q, b + q, t))
    m.add(P, (lo, hi), two=True)


def tufts(m, col, pts, s=0.085):
    for x, z in pts: tuft(m, x, z, s * m.rng.uniform(0.8, 1.25), col)


def flowers(m, pts, cols, s=0.028):
    for k, (x, z) in enumerate(pts):
        h = m.rng.uniform(0.05, 0.09); c = cols[k % len(cols)]
        with m.at(x, 0, z, yaw=m.rng.random() * 6):
            m.lathe([(0.006, 0), (0.005, h)], 4, 0x4E8A3A)
            P = []
            for i in range(5):
                a, b = i * 2 * pi / 5, (i + 0.8) * 2 * pi / 5
                P.append([(0, h + .002, 0), (s * 1.3 * cos(b), h + .014, s * 1.3 * sin(b)), (s * 1.3 * cos(a), h + .014, s * 1.3 * sin(a))])
            m.add(P, c, two=True)
            with m.at(0, h + 0.006, 0): m.blob(s * 0.42, 0xFFD54A, sub=0)


def crown(m, puffs, col, noise=0.07):
    """Feuillage : boules lisses, plus claires vers le haut."""
    y0 = min(p[1] - p[3] for p in puffs); y1 = max(p[1] + p[3] for p in puffs)
    for x, y, z, r in puffs:
        lo = mix(col[0], col[1], (y - r - y0) / (y1 - y0)); hi = mix(col[0], col[1], (y + r - y0) / (y1 - y0))
        with m.at(x, y, z): m.blob(r, (lo, hi), sub=2 if r > 0.13 else 1, noise=noise, sq=(1, 0.82, 1))


def tree(m, x, z, s, col, trunk=(0x5A3A26, 0x8A5E3C), lean=0.12):
    """Arbre rond : tronc courbé, trois branches, bouquet de boules."""
    with m.at(x, 0, z, s, yaw=m.rng.random() * 6.28):
        m.tube([(0, -.02, 0), (lean * .4, .22, 0), (lean, .45, 0), (lean * 1.1, .6, 0)], [.085, .055, .045, .03], trunk)
        m.tube([(lean * .8, .36, 0), (lean + .14, .52, .06)], [.028, .016], trunk, n=5)
        m.tube([(lean * .8, .38, 0), (lean - .15, .56, -.05)], [.028, .016], trunk, n=5)
        crown(m, [(lean, .78, 0, .25), (lean + .2, .62, .07, .17), (lean - .2, .66, -.05, .18), (lean + .02, .64, .19, .16), (lean, .66, -.2, .17)], col)


def fir(m, x, z, s, col, snow=None):
    with m.at(x, 0, z, s, yaw=m.rng.random() * 6.28):
        m.lathe([(.05, -.02), (.04, .2)], 6, 0x6B4A32)
        for r, y, h in ((.25, .13, .34), (.2, .34, .32), (.14, .54, .34)):
            n = 14; j = np.where(np.arange(n) % 2 == 0, 1.08, 0.86)
            m.loft([m.ring(r * .5, y + .02, n), m.ring(r, y, n, 0, j), m.ring(.012, y + h, n)], [mix(col[0], 0, .3), (col[0], col[1])])
            if snow is not None:
                m.loft([m.ring(r * .72, y + h * .34, n, 0, j), m.ring(.01, y + h + .012, n)], (snow, 0xFFFFFF), cap0=False)


def palm(m, x, z, s, yaw=0.0, lean=0.24, green=(0x2F8F3E, 0x8FD24A), n=8, nuts=True):
    with m.at(x, 0, z, s, yaw=yaw):
        pts = [np.array([lean * t * t, .72 * t, 0]) for t in np.linspace(0, 1, 7)]
        for k in range(6):  # Anneaux du stipe.
            a, b = pts[k], pts[k + 1]
            m.tube([a, b], [.05 - .003 * k, .038 - .003 * k], (0x7A5232, 0xB98652), n=7)
        o = pts[-1]
        for k in range(n):
            a = k * 2 * pi / n + m.rng.uniform(-.15, .15); L = m.rng.uniform(.34, .42); up = m.rng.uniform(.08, .16)
            d = np.array([cos(a), 0, sin(a)]); q = np.array([-sin(a), 0, cos(a)])
            T = np.linspace(0, 1, 6); P = []
            sp = [o + d * L * t + np.array([0, up * 4 * t * (1 - t) * 1.1 - .2 * t * t, 0]) for t in T]
            w = [.02, .075, .085, .072, .045, .0]
            for i in range(5):
                for sg in (1, -1):
                    e0 = sp[i] + q * sg * w[i] - [0, w[i] * .6, 0]; e1 = sp[i + 1] + q * sg * w[i + 1] - [0, w[i + 1] * .6, 0]
                    P += [(sp[i], e0, e1), (sp[i], e1, sp[i + 1])]
            g = green; m.add(P, lambda W, o=o, L=L, g=g: rgb(g[0]) + (rgb(g[1]) - rgb(g[0])) * np.clip(np.linalg.norm(W - o, axis=1) / L, 0, 1)[:, None], two=True)
        if nuts:
            for k in range(3):
                with m.at(o[0] + .045 * cos(k * 2.1), o[1] - .035, .045 * sin(k * 2.1)): m.blob(.034, (0x4A2E1C, 0x8A5A34), sub=1)


def bush(m, x, z, s, col):
    crown(m, [(x, s * .42, z, s * .62), (x + s * .5, s * .26, z + s * .12, s * .42), (x - s * .48, s * .28, z + s * .05, s * .44)], col)


def mushroom(m, x, z, h, cap, em=0.0, dots=0xFFF6E8):
    with m.at(x, 0, z, h, yaw=m.rng.random() * 6, tz=m.rng.uniform(-.12, .12)):
        m.lathe([(.13, -.02), (.09, .3), (.1, .62)], 8, (0xCFBFA4, 0xFFF4E2), em=em * .35)
        n = 12
        m.loft([m.ring(.1, .56, n), m.ring(.4, .55, n), m.ring(.42, .62, n), m.ring(.33, .82, n), m.ring(.16, .95, n), m.ring(.01, .99, n)],
               [mix(cap[0], 0xFFFFFF, .5), cap[0], (cap[0], mix(cap[0], cap[1], .5)), (mix(cap[0], cap[1], .5), cap[1]), cap[1]], cap0=False, em=em, mat=60)
        for k in range(5):
            a = k * 2 * pi / 5
            with m.at(.29 * cos(a), .84, .29 * sin(a), yaw=-a, tz=-.75, s=(1, .3, 1)): m.blob(.07, dots, sub=0, em=em)


def fern(m, x, z, s, col, n=7):
    P = []
    for k in range(n):
        a = k * 2 * pi / n + m.rng.random() * .4; d = np.array([cos(a), 0, sin(a)]); q = np.array([-sin(a), 0, cos(a)])
        o = np.array([x, 0, z]); T = np.linspace(0, 1, 5)
        sp = [o + d * s * t + np.array([0, s * (1.5 * t - 1.35 * t * t), 0]) for t in T]; w = np.array([.04, .13, .14, .09, 0]) * s
        for i in range(4):
            for sg in (1, -1): P += [(sp[i], sp[i] + q * sg * w[i], sp[i + 1] + q * sg * w[i + 1]), (sp[i], sp[i + 1] + q * sg * w[i + 1], sp[i + 1])]
    m.add(P, (mix(col, 0, .3), mix(col, 0xFFFFFF, .15)), two=True)


# ---------- Eau, lave, pierre ----------
WATER = (0x1FA3C8, 0x8FEBF2)


def pond(m, x, z, r, col=WATER, bank=None, em=0.05, wob=.18, sx=1.0):
    st = m.rng.bit_generator.state
    for f, c, y, k in ((1.2, bank, .0025, {}), (1.0, col[0], .0045, dict(mat=235, em=em)), (.74, mix(col[0], col[1], .45), .0055, dict(mat=235, em=em)), (.4, col[1], .0065, dict(mat=235, em=em))):
        if c is None: continue
        m.rng.bit_generator.state = st
        m.patch(x, z, r * f, c, y=y, n=22, wob=wob, sx=sx, **k)


def fall(m, a, r, an, w=.12, drop=.62, col=WATER, em=.3, y=0.006, inner=.72, foam=(0xF2FEFF, 0xEFFCFF)):
    """Cascade : l'eau quitte le plateau à l'angle an et tombe devant la falaise."""
    e = np.interp(an % (2 * pi), a, r, period=2 * pi); d = np.array([cos(an), sin(an)])
    P = [(d[0] * f, yy, d[1] * f) for f, yy in ((e * inner, y), (e * .95, y + .002), (e * 1.03, -.012), (e * 1.06, -.12), (e * 1.065, -drop * .6), (e * 1.06, -drop))]
    top, lo = rgb(col[0]), rgb(col[1])
    def c(W):
        t = np.clip(-W[:, 1] / drop, 0, 1)[:, None]; return top * (1 - t) + lo * t
    m.ribbon(P, [w * .8, w, w, w * .92, w * .85, w * .6], c, ghost=False, steps=5, em=em, mat=200)
    q = np.array([-d[1], d[0]])
    for k in (-1, 1):  # Filets plus clairs.
        P2 = [(p[0] + q[0] * w * .23 * k + d[0] * .008, p[1] + .004, p[2] + q[1] * w * .23 * k + d[1] * .008) for p in P[1:]]
        m.ribbon(P2, [w * .1, w * .13, w * .12, w * .1, w * .03], foam[0], ghost=False, steps=5, em=em)
    for k in range(5):
        with m.at(d[0] * e * 1.06 + m.rng.uniform(-.05, .05), -drop - m.rng.uniform(-.02, .05), d[1] * e * 1.06 + m.rng.uniform(-.05, .05)): m.blob(m.rng.uniform(.025, .05), foam[1], sub=1, em=.4)


def lava(m, pts, w, y=.004, **k):
    m.ribbon(pts, np.ones(len(pts)) * w if np.isscalar(w) else w, 0xE8431C, y=y, em=.75, wob=.22, **k)
    m.ribbon(pts, (np.ones(len(pts)) * w if np.isscalar(w) else np.asarray(w)) * .5, 0xFFC23A, y=y + .002, em=1.0, wob=.2, **k)


def cracks(m, col, n=9, r0=.3, r1=.85, w=.012, em=0.0):
    for k in range(n):
        a = k * 2 * pi / n + m.rng.uniform(-.2, .2); r = m.rng.uniform(r0, r0 + .12); P = []
        while r < r1:
            P.append((r * cos(a), r * sin(a))); r += .11; a += m.rng.uniform(-.28, .28)
        m.ribbon(P, np.linspace(w * .4, w * 1.5, len(P)), col, y=.0035, steps=2, em=em)
        if len(P) > 3:
            p = np.array(P[2]); b = np.arctan2(p[1], p[0]) + m.rng.choice([-.7, .7])
            m.ribbon([p, p + .13 * np.array([cos(b), sin(b)])], [w, w * .3], col, y=.0035, steps=2, em=em)


def path(m, pts, w, col, edge):
    m.ribbon(pts, np.asarray(w) * 1.22, edge, y=.0022, wob=.1)
    m.ribbon(pts, w, col, y=.0034, wob=.07)


def stones(m, pts, col, s=.06):
    for x, z in pts: m.rock(x, z, s * m.rng.uniform(.6, 1.3), col)


def mesa(m, x, z, r, h, cols, n=9, steps=4):
    """Butte en strates."""
    t = m.rng.random() * 6; y = -.02
    for k in range(steps):
        dh = h / steps * m.rng.uniform(.8, 1.2); f = 1 - .13 * k; j = m.rng.uniform(.86, 1.1, n); c = cols[k % len(cols)]
        with m.at(x, 0, z): m.loft([m.ring(r * f, y, n, t, j), m.ring(r * f * .95, y + dh * .75, n, t, j), m.ring(r * f * .86, y + dh, n, t, j)], [(mix(c, 0, .22), c), mix(c, 0xFFFFFF, .2)], cap0=False)
        y += dh * .97


def mountain(m, x, z, r, h, col, cap=None, n=11):
    t = m.rng.random() * 6; j = np.where(np.arange(n) % 2 == 0, 1.12, .84) * m.rng.uniform(.93, 1.07, n)
    with m.at(x, 0, z):
        rs = [m.ring(r, -.02, n, t, j), m.ring(r * .66, h * .34, n, t, j), m.ring(r * .34, h * .68, n, t, j), m.ring(.01, h, n, t)]
        rs[2][:, 1] += np.where(np.arange(n) % 2 == 0, -.05, .05) * h
        m.loft(rs[:3], (col[0], col[1]), cap1=False)
        m.loft(rs[2:], cap if cap is not None else (col[1], mix(col[1], 0xFFFFFF, .2)), cap0=False)
        if cap is not None:
            low = m.ring(r * .36, h * .68, n, t, j); low[:, 1] += np.where(np.arange(n) % 2 == 0, -.17, .02) * h; low[:, [0, 2]] *= np.where(np.arange(n) % 2 == 0, 1.3, 1.04)[:, None]
            m.loft([low, rs[2] * [1.05, 1, 1.05] + [0, .012, 0]], cap[0], cap0=False, cap1=False)


def debris(m, col, top=None, n=5, r=1.02):
    """Petits rochers en suspension autour de l'île."""
    with m.air():
        for k in range(n):
            a = .5 + k * 2 * pi / n + m.rng.uniform(-.3, .3); s = m.rng.uniform(.035, .075); y = m.rng.uniform(-.42, -.12)
            m.rock(r * cos(a), r * sin(a), s, col, y=y, sq=(1, .9, 1))
            if top is not None and s > .05:
                with m.at(r * cos(a), y + s * .75, r * sin(a), s=(1, .4, 1)): m.blob(s * .85, top, sub=1, noise=.05)


def motes(m, col, n=9, s=.013, y=(.15, .75), r=(.55, .95), em=1.4):
    """Lucioles, étincelles, pollen."""
    with m.air():
        for k in range(n):
            a = k * 2.4 + m.rng.random(); q = m.rng.uniform(*r)
            with m.at(q * cos(a), m.rng.uniform(*y), q * sin(a)): m.blob(s * m.rng.uniform(.7, 1.3), col, sub=0, em=em)


def petals(m, cols, n=14, y=(.1, .8), r=(.45, .95), s=.022):
    with m.air():
        for k in range(n):
            a = k * 2.4; q = m.rng.uniform(*r)
            with m.at(q * cos(a), m.rng.uniform(*y), q * sin(a), s, yaw=m.rng.random() * 6, tx=m.rng.uniform(-1, 1), tz=m.rng.uniform(-1, 1)):
                m.add([[(-1, 0, 0), (0, .2, .7), (1, 0, 0)], [(-1, 0, 0), (1, 0, 0), (0, .2, -.7)]], cols[k % len(cols)], two=True)


def cloud(m, x, y, z, s):
    with m.air():
        for dx, dy, r in ((0, .1, .5), (.55, 0, .36), (-.55, 0, .38), (.95, -.06, .22), (-.92, -.08, .2)):
            with m.at(x + dx * s, y + dy * s, z): m.blob(r * s, (0xD5E6F5, 0xFFFFFF), sub=1, sq=(1, .75, .8), em=.4)


# ---------- Les îles ----------
GRASS = (0x5FAE3E, 0x7CC74A)
EARTH = (0x4A3428, 0x9A6C48)
GREY = (0x3E444E, 0x8C939C)


def base(m):  # Île de départ : prairie, sentier du coureur, borne et arbre.
    a, r = ground(m, *GRASS); racine(m, a, r, EARTH)
    path(m, [(-.2, .9), (-.1, .55), (.08, .15), (.02, -.3), (.22, -.62), (.3, -.86)], [.24, .22, .2, .17, .14, .12], 0xE6CE94, 0xB9A067)
    tree(m, .62, -.4, .78, (0x2F7F3A, 0x9BD450)); bush(m, .8, -.08, .13, (0x3B8A3C, 0x8FD050)); bush(m, -.74, .1, .12, (0x3B8A3C, 0x8FD050))
    fir(m, -.2, -.74, .62, (0x23693F, 0x4FA552)); stones(m, [(-.7, .32), (-.62, .42), (.72, .28), (.02, -.8)], 0x9AA0A6)
    with m.at(.42, 0, .66, yaw=.3):  # Borne kilométrique.
        m.box(.1, .13, .06, 0xF4F1E8, bevel=.25); m.box(.104, .035, .064, 0xC6F432)
    flowers(m, [(-.5, .5), (-.42, .62), (.6, .1), (.66, .5), (-.8, -.08), (.45, -.14)], [0xFFFFFF, 0xFFD54A, 0xFF8FB8])
    tufts(m, 0x4E9A36, [(-.35, .72), (.2, .78), (.75, .12), (-.66, .2), (.5, .4), (-.3, -.55), (.3, -.45), (-.8, -.2)])
    debris(m, 0x8A6448, GRASS[1]); petals(m, [0xFFFFFF, 0xFFE58A], 8, s=.014)


def automne(m):
    a, r = ground(m, 0xC98A2E, 0xE0A83C, rough=.08); racine(m, a, r, (0x3E2A26, 0x8A5540))
    path(m, [(.5, .8), (.2, .5), (-.1, .1), (.05, -.4), (-.05, -.84)], [.2, .2, .18, .15, .12], 0xB9793E, 0x8E5A2C)
    tree(m, .6, -.42, .85, (0xB23A1C, 0xF59A2E)); tree(m, -.16, -.7, .55, (0xC2641A, 0xFFCB45)); bush(m, .8, .02, .12, (0xA8381E, 0xF0803A))
    for x, z, s in ((-.7, .2, .105), (-.58, .36, .075), (.68, .32, .085)):  # Citrouilles à côtes.
        with m.at(x, s * .7, z, s):
            for k in range(8):
                b = k * pi / 4
                with m.at(.42 * cos(b), 0, .42 * sin(b), yaw=-b): m.blob(.62, (0xC4561A, 0xFF9A35), sub=1, sq=(.95, 1.12, .62))
            m.tube([(0, .6, 0), (.05, .85, 0), (.18, .98, 0)], [.13, .09, .07], 0x5E7A34, n=5)
    for _ in range(26):
        q, b = m.rng.uniform(.35, .82), m.rng.random() * 6.28
        m.patch(q * cos(b), q * sin(b), m.rng.uniform(.014, .026), [0xD8431F, 0xFFB52E, 0x9E4A22][m.rng.integers(3)], y=.005, n=5, wob=.4)
    tufts(m, 0xB8862A, [(-.4, .66), (.1, .78), (.72, .16), (-.78, -.02), (.4, .5)]); debris(m, 0x7E4E3A, 0xE0A83C); petals(m, [0xE8562A, 0xFFB52E, 0xC2641A], 13)


def desert(m):  # Buttes en strates, cactus, oasis qui s'écoule.
    a, r = ground(m, 0xE2A566, 0xEFBE7E, rough=.07, drip=.04); racine(m, a, r, (0x6E2E22, 0xC9663C))
    S = [0xB9512E, 0xD9743F, 0xE8955A]
    mesa(m, .6, -.42, .2, .5, S); mesa(m, .22, -.74, .13, .3, S); mesa(m, .8, -.1, .11, .2, S, steps=3); mesa(m, -.76, .06, .1, .15, S, steps=2)
    def cactus(x, z, s):
        g = (0x2E6E3C, 0x6DB552)
        with m.at(x, 0, z, s, yaw=m.rng.uniform(-.5, .5)):
            m.lathe([(.075, -.02), (.09, .3), (.085, .52), (.05, .62), (.004, .65)], 9, g)
            m.tube([(.05, .22, 0), (.19, .24, 0), (.21, .32, 0), (.21, .45, 0)], [.045, .05, .05, .02], g, n=7); m.tube([(-.05, .3, 0), (-.17, .32, 0), (-.19, .4, 0), (-.19, .5, 0)], [.04, .045, .045, .02], g, n=7)
            with m.at(0, .66, 0): m.blob(.04, 0xFF5E8A, sub=0)
    cactus(-.12, -.7, .62); cactus(.72, .22, .42)
    pond(m, -.42, .56, .17, bank=0xC98E50, sx=1.2); fall(m, a, r, 2.2, .1, .5, inner=.8)
    stones(m, [(-.66, .34), (.56, .56), (.4, -.6), (-.24, .74)], 0xC9683E, .05)
    for z in (.05, .2, .36): m.ribbon([(-.05, z), (.2, z + .03), (.5, z - .02)], [.004, .014, .004], 0xD39452, y=.003)
    debris(m, 0xC0623A)


def hiver(m):  # Sapins enneigés et bonhomme de neige.
    a, r = ground(m, 0xE4F0FA, 0xF8FCFF, rim=0xFFFFFF, lip=.1, drip=.11); racine(m, a, r, (0x35445E, 0x7E93B0))
    g = (0x1F5A4C, 0x3E8A68)
    fir(m, .6, -.44, .95, g, 0xDCEBF7); fir(m, .3, -.72, .66, g, 0xDCEBF7); fir(m, -.14, -.76, .52, g, 0xDCEBF7); fir(m, .82, -.1, .42, g, 0xDCEBF7)
    with m.at(-.72, 0, .16, .62, yaw=.9):
        for y, s in ((.13, .17), (.36, .125), (.55, .09)):
            with m.at(0, y, 0): m.blob(s, (0xC9DCEE, 0xFFFFFF), sub=2, em=.15)
        with m.at(0, .55, .085, tx=pi / 2): m.lathe([(.022, 0), (.001, .1)], 6, 0xFF8A2E)
        for x in (-.03, .03):
            with m.at(x, .585, .08): m.blob(.013, 0x1E2630, sub=0)
        m.lathe([(.1, .43), (.115, .47), (.095, .5)], 10, 0xD8343A); m.lathe([(.1, .625), (.1, .64)], 10, 0x2A3140); m.lathe([(.065, .64), (.062, .74)], 10, 0x2A3140)
        m.tube([(.11, .38, 0), (.25, .5, .02)], [.01, .007], 0x5A3A26, n=4); m.tube([(-.11, .38, 0), (-.25, .46, .04)], [.01, .007], 0x5A3A26, n=4)
    path(m, [(.35, .82), (.1, .5), (-.05, .1), (.12, -.4)], [.2, .19, .17, .1], 0xCFE0EE, 0xDCE9F4)
    for x, z, s in ((.72, .3, .13), (-.56, .52, .12), (.52, .6, .08), (-.34, -.68, .1)):
        with m.at(x, -.01, z, s=(1, .45, 1)): m.blob(s, (0xD3E3F1, 0xFFFFFF), sub=1, noise=.05)
    motes(m, 0xFFFFFF, 16, .012, em=.5); debris(m, 0x7E93B0, 0xFFFFFF)


def nuit(m):  # Clairière qui luit dans le noir, lune et lanternes.
    a, r = ground(m, 0x27407A, 0x31539A, rim=0x4A74C2); racine(m, a, r, (0x171A38, 0x4A4C86))
    for x, z, h, c in ((.6, -.44, .46, (0x2F6BFF, 0x8FE8FF)), (.78, -.18, .27, (0x7A4BFF, 0xD9A6FF)), (.4, -.66, .3, (0x7A4BFF, 0xD9A6FF)), (-.76, .1, .2, (0x2F6BFF, 0x8FE8FF)), (-.64, .3, .14, (0x7A4BFF, 0xD9A6FF)), (.74, .26, .13, (0x2F6BFF, 0x8FE8FF))): mushroom(m, x, z, h, c, em=.55, dots=0xEFFBFF)
    fir(m, -.12, -.74, .72, (0x14284E, 0x2E5790)); fir(m, .12, -.78, .5, (0x14284E, 0x2E5790))
    for x, z in ((-.52, .52), (.5, .62)):  # Lanternes de pierre.
        with m.at(x, 0, z, .8):
            m.box(.12, .03, .12, 0x5E659A); m.box(.05, .1, .05, 0x767DB4)
            with m.at(0, .1, 0): m.box(.09, .07, .09, 0xFFD27A, em=1.3)
            with m.at(0, .17, 0): m.box(.15, .05, .15, 0x4C5388, bevel=.6)
    for k in range(9):
        t = k / 8; m.patch(.5 * sin(t * 5) * .75, .78 - t * 1.4, .055, 0x5E79C4, y=.0035, n=8)
    tufts(m, 0x4C78CC, [(-.3, .72), (.2, .8), (.8, .05), (-.8, -.08), (.3, -.5), (-.68, .44)])
    motes(m, 0xFFF1A0, 13, .012); debris(m, 0x4A4C86, 0x31539A)


def fee(m):  # Arc-en-ciel, champignons roses, étoiles.
    a, r = ground(m, 0xF7A8DC, 0xFFC4EA, rim=0xFFE0F6, drip=.1); motte(m, a, r, (0x7A4FA8, 0xD9A6F0))
    for k, c in enumerate((0xFF6B8E, 0xFFB259, 0xFFE66B, 0x7FE8A0, 0x6CC8FF, 0xB58CFF)):
        rr = .47 - k * .035; T = np.linspace(0, pi, 15)
        m.tube([(.16 + rr * cos(t), rr * sin(t) * 1.12 - .02, -.64 - .12 * cos(t)) for t in T], .0185, c, n=6, em=.25)
    for x, z in ((.6, -.76), (-.28, -.54)):
        for dx, s in ((0, .1), (.09, .075), (-.09, .08)):
            with m.at(x + dx, .05, z + abs(dx) * .4): m.blob(s, (0xE8DDFB, 0xFFFFFF), sub=1, sq=(1, .8, 1), em=.3)
    for x, z, h, c in ((.76, -.2, .32, (0xFF4F9A, 0xFFA0CC)), (.8, .08, .18, (0x9A5CFF, 0xD0AEFF)), (-.76, .1, .23, (0xFF4F9A, 0xFFA0CC)), (-.66, .3, .14, (0x9A5CFF, 0xD0AEFF))): mushroom(m, x, z, h, c, em=.08)
    flowers(m, [(-.5, .55), (-.38, .68), (.62, .45), (.52, .62), (.1, .8), (.7, .32), (-.8, -.1)], [0xFFFFFF, 0xB58CFF, 0xFFF1A6], .036)
    path(m, [(-.1, .86), (.05, .5), (-.05, .05), (.14, -.5)], [.18, .18, .15, .12], 0xFFF0D6, 0xE58AC4)
    tufts(m, 0xE07AC0, [(.3, .74), (-.6, .42), (.48, -.3)])
    with m.air():
        for k in range(6):
            b = k * 2.4 + .6
            with m.at(.86 * cos(b), .25 + .1 * k, .86 * sin(b), .036, yaw=k):
                A = np.arange(10) * pi / 5; q = np.where(np.arange(10) % 2 == 0, 1, .45); P = np.stack([q * sin(A), q * cos(A), 0 * A], 1); Q = np.roll(P, -1, 0)
                for s in (1, -1): m.add(np.stack([np.broadcast_to([0, 0, .3 * s], P.shape), P, Q], 1), 0xFFE58A, em=.7, two=True)
    debris(m, 0xB98AD8, 0xFFC4EA)


def volcano(m, x, z, r, h, rock):
    n = 12; t = .3; j = np.where(np.arange(n) % 2 == 0, 1.08, .92)
    with m.at(x, 0, z):
        rs = [m.ring(r * f, h * y, n, t, j) for f, y in ((1, -.03), (.74, .3), (.52, .64), (.38, .95), (.33, 1), (.24, .9))]
        m.loft(rs[:5], [(rock[0], mix(*rock, .4)), (mix(*rock, .4), mix(*rock, .8)), (mix(*rock, .8), rock[1]), rock[1]], cap0=False, cap1=False)
        m.loft([rs[5], rs[4]], (0xE8431C, rock[1]), cap0=False, cap1=False); m.loft([rs[5] * [1, 1, 1], rs[5] * [.9, 1, .9] + [0, .01, 0]], 0xFFB52E, em=1.1)
        F = np.array([1, .74, .52, .38, .34]); Y = np.array([-.0, .3, .64, .95, 1.0])
        for an, y1, w in ((1.75, 0, .12), (2.65, .25, .07), (.75, .12, .085), (4.0, .3, .07)):
            ys = np.linspace(1.0, y1, 7); P = []
            for i, y in enumerate(ys):
                q = np.interp(y, Y, F) * r * 1.06 + .012; b = an + .09 * sin(i * 1.7); P.append((q * cos(b), y * h + .012, q * sin(b)))
            W = np.linspace(.7, 1.25, 7) * w
            m.ribbon(P, W, 0xF0501E, ghost=False, steps=3, em=.8)
            m.ribbon([(p[0] * 1.03, p[1] + .006, p[2] * 1.03) for p in P], W * .45, 0xFFCB45, ghost=False, steps=3, em=1.1)


def smoke(m, x, y, z, s, cols=(0x7E6A6C, 0xD6C8C8)):
    with m.air():
        for k, (dx, dy, q) in enumerate(((0, 0, .055), (.05, .07, .065), (-.02, .13, .075), (.07, .19, .085), (.0, .25, .07), (.13, .27, .07), (.09, .34, .05))):
            with m.at(x + dx * s, y + dy * s, z + .03 * (k % 2)): m.blob(q * s, mix(cols[0], cols[1], k / 6), sub=1, noise=.06, em=.1)


def volcan(m):  # Le volcan : cône fumant, coulée qui traverse l'île et déborde.
    a, r = ground(m, 0x7A2A26, 0x93372B, rim=0xB5492F, drip=.05, rough=.08); racine(m, a, r, (0x2C1216, 0x8A3228))
    volcano(m, .4, -.5, .36, .62, (0x4A1C1E, 0x8E3A2C)); smoke(m, .4, .74, -.5, 1)
    lava(m, [(.34, -.2), (.52, .06), (.62, .3), (.56, .55), (.62, .74)], [.12, .1, .09, .1, .1])
    fall(m, a, r, np.arctan2(.74, .62), .1, .45, (0xF0501E, 0xFFB52E), em=.95, inner=.92, foam=(0xFFE27A, 0xFF8A2E))
    cracks(m, 0x3A1416, 8, .28, .84); stones(m, [(-.7, .22), (-.56, .5), (.78, -.02), (-.2, -.74), (-.36, .7), (.3, .72)], 0x5A2422, .075)
    motes(m, 0xFFB52E, 12, .012, y=(.2, 1.0)); debris(m, 0x6E2A24)


def aurore(m):  # Nuit polaire : voiles de lumière, glace verte.
    a, r = ground(m, 0xBFEBE4, 0xE2FBF4, rim=0xF4FFFC, lip=.09, drip=.1); pics(m, a, r, (0x1D4A66, 0x6FC4C8), mix(0x6FE8C8, 0xFFFFFF, .2))
    for z, h, y0, c0, c1, ph in ((-.72, .5, .38, 0x2FE39A, 0x8F6BFF, 0), (-.8, .42, .56, 0x39D0E8, 0xE07BFF, 1.4)):
        T = np.linspace(-.72, .78, 26); zz = z + .09 * sin(T * 6 + ph); yy = y0 + .06 * sin(T * 4 + ph); hh = h * (.65 + .35 * sin(T * 11 + ph)) * np.clip(1.15 - np.abs(T) / .8, .12, 1)
        P = []; C = []
        for i in range(25):
            A, B = (T[i], yy[i], zz[i]), (T[i + 1], yy[i + 1], zz[i + 1]); A1, B1 = (T[i] + .02, yy[i] + hh[i], zz[i]), (T[i + 1] + .02, yy[i + 1] + hh[i + 1], zz[i + 1])
            P += [(A, B, B1), (A, B1, A1)]; C += [(rgb(c0), rgb(c0), rgb(c1)), (rgb(c0), rgb(c1), rgb(c1))]
        with m.air(): m.add(P, np.array(C), em=.75, two=True)
    ice = (0x2AA79A, 0xD6FFF2)
    m.cluster(.7, -.3, .34, ice, 5, em=.25); m.cluster(-.76, .12, .2, ice, 4, em=.25); m.cluster(.76, .26, .13, ice, 4, em=.25)
    fir(m, .28, -.7, .55, (0x1C5A5E, 0x3E9A8A), 0xE2FBF4); fir(m, -.16, -.74, .44, (0x1C5A5E, 0x3E9A8A), 0xE2FBF4)
    pond(m, -.35, .6, .15, (0x2FB8A8, 0xC4FFE8), 0xFFFFFF, em=.25, sx=1.4); motes(m, 0xD6FFF2, 12, .011, em=.9); debris(m, 0x5AAEB4, 0xE2FBF4)


def menthe(m):  # Menthe fraîche : grandes feuilles et berlingots.
    a, r = ground(m, 0x7FDDB0, 0xA6F0C8, rim=0xD2FFE4, drip=.11); motte(m, a, r, (0x2C7A68, 0x8FDCC0))
    def candy(x, z, s, c):
        with m.at(x, 0, z, s, yaw=.5):
            T = np.concatenate([[(0, y, 0) for y in np.linspace(-.02, .62, 9)], [(.15 - .15 * cos(t), .62 + .15 * sin(t), 0) for t in np.linspace(.35, pi, 7)]])
            for i in range(len(T) - 1): m.tube([T[i], T[i + 1]], .055, c if i % 2 else 0xFFFFFF, n=8, mat=150)
    candy(.6, -.46, .82, 0x2FC48A); candy(.32, -.7, .5, 0x39B8C8)
    def leaf(x, z, s, n=6):
        fern_c = (0x1F8A5E, 0x6FE09A)
        for k in range(n):
            b = k * 2 * pi / n; tilt = .5 if k % 2 else .95
            with m.at(x, .02, z, s, yaw=-b, tz=tilt - .55):
                T = np.linspace(0, 1, 6); w = .3 * np.sin(np.pi * np.clip(T * .93 + .05, 0, 1)); P = []
                for i in range(5):
                    for g in (1, -1): P += [((T[i], .1 * sin(3 * T[i]), 0), (T[i], .1 * sin(3 * T[i]) + w[i] * .45, g * w[i]), (T[i + 1], .1 * sin(3 * T[i + 1]) + w[i + 1] * .45, g * w[i + 1])), ((T[i], .1 * sin(3 * T[i]), 0), (T[i + 1], .1 * sin(3 * T[i + 1]) + w[i + 1] * .45, g * w[i + 1]), (T[i + 1], .1 * sin(3 * T[i + 1]), 0))]
                m.add(P, lambda W: rgb(fern_c[0]) + (rgb(fern_c[1]) - rgb(fern_c[0])) * np.clip(W[:, :1], 0, 1), two=True)
    leaf(.78, -.12, .2); leaf(-.74, .12, .2); leaf(-.14, -.72, .22); leaf(.7, .32, .13); leaf(-.6, .42, .13)
    for x, z, s, c in ((-.42, .64, .055, 0xFFFFFF), (.5, .6, .06, 0x5FE0B0), (.08, .78, .045, 0x8FE8F0)):  # Bonbons.
        with m.at(x, s * .8, z): m.blob(s, (mix(c, 0x2C7A68, .3), c), sub=2, sq=(1, .8, 1), mat=190)
    pts = [(.45 * (1 - t) * cos(9 * t), .45 * (1 - t) * sin(9 * t)) for t in np.linspace(0, .93, 14)]
    m.ribbon(pts, .05, 0xD2FFE4, y=.0035); debris(m, 0x6FC4A4, 0xA6F0C8); motes(m, 0xFFFFFF, 8, .011, em=.6)


def cendre(m):  # Orgues de basalte, arbre mort, braises.
    a, r = ground(m, 0x7E7C80, 0x949296, rim=0xB2B0B4, drip=.04); racine(m, a, r, (0x26262C, 0x68666E))
    for x, z, big in ((.62, -.42, 1.0), (-.12, -.76, .5), (.8, -.02, .42)):
        for i in range(-2, 3):
            for k in range(-2, 3):
                X, Z = (i + .5 * (k % 2)) * .105, k * .091; q = np.hypot(X, Z)
                if q > .22 * (.55 + .45 * big): continue
                h = big * (.56 - 1.5 * q) * m.rng.uniform(.75, 1.15)
                if h > .03:
                    with m.at(x + X, 0, z + Z): m.loft([m.ring(.058, -.02, 6, pi / 6), m.ring(.058, h, 6, pi / 6), m.ring(.05, h + .008, 6, pi / 6)], [(0x3A3A42, 0x6E6C76), 0x9A98A2], cap0=False)
    with m.at(-.76, 0, .1, .62, yaw=.4):
        t = (0x2E2A2C, 0x57504E); m.tube([(0, -.02, 0), (.03, .28, 0), (-.03, .52, 0), (.02, .74, 0)], [.06, .045, .035, .012], t)
        for p in ([(.02, .3, 0), (.18, .44, .04), (.22, .6, .04)], [(-.01, .42, 0), (-.17, .54, -.03), (-.27, .56, -.03)], [(0, .56, 0), (.12, .7, -.05), (.12, .8, -.05)]): m.tube(p, [.026, .018, .006], t, n=5)
    cracks(m, 0x4A484E, 7, .3, .84); cracks(m, 0xFF7A2E, 3, .5, .84, .009, em=.9)
    stones(m, [(-.55, .5), (.62, .5), (.3, .74), (-.3, .74)], 0x5E5C64, .065); motes(m, 0xFF8A3A, 9, .01); debris(m, 0x5E5C64)


def corail(m):  # Récif : branches de corail, coquillages, étoile de mer.
    a, r = ground(m, 0xFFD9B8, 0xFFE8D0, rim=0xFFF4E4, drip=.05); motte(m, a, r, (0xA8485A, 0xFF9A88))
    def coral(x, z, s, c, stems=7):
        """Buisson de corail : tiges fines en éventail, chacune fourchue, bouts ronds et clairs."""
        tipc = mix(c[1], 0xFFFFFF, .35)
        with m.at(x, 0, z, s):
            with m.at(0, .02, 0, s=(1, .5, 1)): m.blob(.2, c[0], sub=1, noise=.08)
            for k in range(stems):
                b = k * 2.4; o = .1 + .75 * np.sqrt(k / stems); d = np.array([cos(b) * o, 1, sin(b) * o * .8]); d /= np.linalg.norm(d)
                L = m.rng.uniform(.55, .7) * (1.15 - .35 * o); mid = d * L * .55; q = np.array([-sin(b), .0, cos(b)])
                m.tube([(0, 0, 0), mid * .5 + [0, .03, 0], mid], [.062, .052, .046], (c[0], mix(*c, .6)), n=6)
                for g in (-1, 1):
                    e = mid + (d + q * g * .5 + [0, .35, 0]) * L * .42; m.tube([mid, (mid + e) / 2 + q * g * .03, e], [.044, .038, .032], (mix(*c, .6), c[1]), n=5)
                    with m.at(*e): m.blob(.044, tipc, sub=1, em=.12)
    coral(.58, -.46, .8, (0xD8325C, 0xFF7E96), 9); coral(.8, -.1, .42, (0xE8702A, 0xFFB868)); coral(-.76, .1, .4, (0x8E48CC, 0xD49AFF)); coral(-.12, -.74, .5, (0xE8702A, 0xFFB868))
    for x, z, s in ((.3, -.72, .11), (-.62, .4, .08), (.72, .3, .07)):  # Coraux cerveaux.
        with m.at(x, s * .3, z): m.blob(s, (0xC94F86, 0xFFB0D0), sub=2, noise=.11, sq=(1, .75, 1))
    with m.at(.42, .012, .68, .1, yaw=.4):
        A = np.arange(10) * pi / 5; q = np.where(np.arange(10) % 2 == 0, 1, .42); P = np.stack([q * cos(A), 0 * A, q * sin(A)], 1); Q = np.roll(P, -1, 0)
        m.add(np.stack([np.broadcast_to([0, .28, 0], P.shape), Q, P], 1), 0xFF7A3A)
    with m.at(-.36, .0, .66, .09, yaw=-.4):  # Coquille.
        for k in range(7):
            b = (k - 3) * .33
            with m.at(0, .06, 0, yaw=0): m.tube([(0, 0, 0), (sin(b) * .55, .2 + .28 * cos(b), .1), (sin(b), .12 + .8 * cos(b) * .5, .1)], [.05, .13, .1], 0xFFE3EC if k % 2 else 0xFFB8CC, n=5)
    pond(m, 0, .02, .3, (0x5FD8D0, 0xB8FFF0), 0xFFF6EA, sx=1.15); tufts(m, 0x3FA890, [(.5, -.72), (.78, .12), (-.8, -.08), (-.7, .28)], .1)
    motes(m, 0xE8FFFF, 9, .014, em=.5); debris(m, 0xE0707A)


def lagon(m):  # Atoll : eau turquoise, langue de sable, palmiers.
    a, r = ground(m, 0xF2DCA0, 0xFBEBBE, rim=0x7ED65A, drip=.09); racine(m, a, r, (0x135A66, 0x3FB8B0))
    pond(m, 0, .1, .54, (0x18B0C0, 0x9FF5E4), 0xFFF4D0, wob=.13, sx=1.12); m.patch(0, 0, .27, 0xFBEBBE, y=.0075, n=20)
    path(m, [(0, 0), (-.05, .3), (.1, .56), (.05, .84)], [.2, .13, .13, .18], 0xFBEBBE, 0xE0C687)
    palm(m, .56, -.5, .95, yaw=2.6); palm(m, .78, -.22, .7, yaw=-.4, lean=.12); palm(m, -.1, -.78, .72, yaw=.6); palm(m, -.8, .16, .52, yaw=2.9)
    bush(m, .4, -.68, .13, (0x2F8A3C, 0x86D04A)); bush(m, .82, .06, .1, (0x2F8A3C, 0x86D04A)); bush(m, -.72, .34, .08, (0x2F8A3C, 0x86D04A))
    fall(m, a, r, 2.35, .13, .58, inner=.6); stones(m, [(-.5, .7), (-.7, .5), (.6, .56)], 0xC9B28A, .05)
    with m.at(.7, 0, .36, .1, yaw=.6): m.blob(1, (0xD8343A, 0xFF7A6A), sub=1, sq=(1, .55, .8), cut=-.2)  # Crabe dodu.
    with m.at(.7, .075, .36, yaw=.6):
        for s in (-1, 1):
            with m.at(.03 * s, 0, .05): m.blob(.018, 0xFFFFFF, sub=1)
            with m.at(.03 * s, .003, .066): m.blob(.008, 0x1E2630, sub=0)
            with m.at(.12 * s, -.03, .05): m.blob(.032, 0xE8483E, sub=1)
    debris(m, 0x3FA8A0, 0x7ED65A); cloud(m, -.86, .62, -.6, .1)


def bigtree(m, x, z, s, leaf, trunk, puffs):
    with m.at(x, 0, z, s):
        for k in range(8):  # Racines.
            b = k * pi / 4 + m.rng.uniform(-.2, .2); L = m.rng.uniform(.26, .42)
            m.tube([(.05 * cos(b), .26, .05 * sin(b)), (.13 * cos(b), .09, .13 * sin(b)), (L * cos(b + .2), -.015, L * sin(b + .2))], [.06, .05, .016], trunk, n=5)
        m.tube([(0, 0, 0), (.02, .2, .01), (-.03, .42, .02), (.02, .6, 0)], [.135, .095, .09, .07], trunk, n=9)
        for d in ((.32, .74, .1), (-.34, .72, .06), (.05, .82, -.28), (-.05, .78, .28)): m.tube([(0, .44, .01), (d[0] * .5, .58, d[2] * .5), d], [.06, .045, .022], trunk, n=6)
        crown(m, puffs, leaf)


def sakura(m):  # Vieux cerisier, pavillon, ruisseau et pétales.
    a, r = ground(m, 0xF08CB8, 0xFFB0D0, rim=0xFFD0E4, drip=.09); racine(m, a, r, (0x3A2636, 0x8A5A6E))
    bigtree(m, .46, -.5, .72, (0xD8508E, 0xFFC4DC), (0x3E2620, 0x7E5240), [(0, .98, 0, .27), (.33, .84, .1, .22), (-.35, .82, .05, .23), (.05, .84, -.28, .22), (-.05, .8, .28, .2), (.24, 1.0, -.12, .18), (-.2, 1.02, -.1, .18)])
    with m.at(-.74, 0, .12, .5, yaw=.8):  # Pavillon à deux toits.
        m.box(.42, .05, .42, 0x8D8592)
        for y, w in ((.05, .28), (.33, .2)):
            with m.at(0, y, 0): m.box(w, .17, w, (0xA8323A, 0xE0524A))
            with m.at(0, y + .17, 0):
                n = 4; q = w * .98
                m.loft([m.ring(q, .0, n, pi / 4), m.ring(q * .95, .025, n, pi / 4), m.ring(q * .5, .09, n, pi / 4), m.ring(q * .18, .13, n, pi / 4)], [0x3A3050, (0x4A3E66, 0x6E5E90), 0x6E5E90])
        m.lathe([(.02, .62), (.012, .78)], 5, 0xF2C230)
    m.ribbon([(.1, -.84), (-.12, -.55), (.1, -.1), (-.06, .3), (.2, .62), (.26, .86)], .15, 0xE27AA8, y=.0022)
    m.ribbon([(.1, -.84), (-.12, -.55), (.1, -.1), (-.06, .3), (.2, .62), (.26, .86)], .105, 0x4FC0DC, y=.0036, mat=230, em=.06); fall(m, a, r, np.arctan2(.86, .26), .11, .55, inner=.94)
    for k in range(22):
        q, b = m.rng.uniform(.35, .84), m.rng.random() * 6.28; m.patch(q * cos(b), q * sin(b), .016, 0xFFE3EE, y=.005, n=5, wob=.3)
    bush(m, .82, -.02, .11, (0xB8437E, 0xFFA6CC)); stones(m, [(-.5, .56), (.6, .5), (-.24, -.7), (.76, .2)], 0x9A8A98, .06)
    petals(m, [0xFFC4DC, 0xFF8FBC, 0xFFFFFF], 20); debris(m, 0x7E5468, 0xFFB0D0)


def dore(m):  # Trésor : petit temple rond, pépites, couronne de cristaux jaunes.
    a, r = ground(m, 0xE8B030, 0xFFD25A, rim=0xFFEFA6, drip=.09); pics(m, a, r, (0x7A4A14, 0xE8A830), 0xFFE58A)
    with m.at(.5, 0, -.52, .92):
        m.lathe([(.27, -.02), (.27, .04), (.23, .045), (.23, .085)], 16, [0xD9C9A0, 0xF4E8C8, 0xE8D8B0])
        for k in range(6):
            b = k * pi / 3 + .3
            with m.at(.18 * cos(b), .085, .18 * sin(b)): m.lathe([(.034, 0), (.026, .02), (.023, .3), (.034, .33)], 8, (0xE0D0A8, 0xFFFBEA))
        m.lathe([(.23, .41), (.235, .45), (.2, .47), (.17, .54), (.09, .61), (.01, .63)], 16, [0xF4E8C8, 0xF4E8C8, (0xC98A1E, 0xE8B030), (0xE8B030, 0xFFD25A), 0xFFE58A], mat=170)
        with m.at(0, .66, 0): m.blob(.035, 0xFFF1A6, sub=1, mat=200, em=.3)
        with m.at(0, .22, 0): m.blob(.06, 0xFFF1A6, sub=1, soft=False, em=.6, mat=200)
    gold = (0xE09A1E, 0xFFF6B8)
    m.cluster(.8, -.1, .24, gold, 5); m.cluster(-.78, .1, .24, gold, 5); m.cluster(-.12, -.76, .3, gold, 5); m.cluster(.74, .3, .12, gold, 4)
    for x, z in ((-.5, .56), (-.42, .62), (.5, .6), (.58, .54), (.54, .66), (.05, .8)):
        with m.at(x, .004, z, yaw=m.rng.random() * 6, tz=m.rng.uniform(0, .3)): m.lathe([(.045, 0), (.045, .016), (.034, .017), (.034, .013)], 12, [0xD9921E, 0xFFE27A, 0xE8B030], mat=200)
    path(m, [(-.1, .86), (.02, .5), (.0, .05), (.3, -.3)], [.18, .18, .16, .13], 0xFFF1C4, 0xC98A1E)
    motes(m, 0xFFF6C0, 14, .012, em=1.0); debris(m, 0xD9921E, 0xFFD25A)


# ---------- Nouvelles îles : première planche ----------
def glacier(m):  # Pic des glaces : sommet enneigé, falaises bleues, sentier gelé.
    a, r = ground(m, 0xCDE2F2, 0xE6F3FC, rim=0xFFFFFF, lip=.09, drip=.08, rough=.09); pics(m, a, r, (0x1E3558, 0x5F8FBC), 0xA8DCF4, long=1.1)
    mountain(m, .44, -.5, .36, .8, (0x3A5478, 0x7C9CC0), (0xE6F3FC, 0xFFFFFF)); mountain(m, .02, -.72, .2, .4, (0x3A5478, 0x7C9CC0), (0xE6F3FC, 0xFFFFFF), 9); mountain(m, .8, -.2, .16, .3, (0x3A5478, 0x7C9CC0), (0xE6F3FC, 0xFFFFFF), 9)
    ice = (0x2F7FC4, 0xDFF7FF)
    for an, h in ((2.75, .2), (2.95, .3), (3.16, .24), (3.36, .14)):  # Séracs.
        with m.at(.77 * cos(an), 0, .77 * sin(an), yaw=-an, tz=-.12): m.loft([m.ring(.085, -.02, 5, an, None), m.ring(.075, h, 5, an + .2), m.ring(.05, h + .025, 5, an + .2)], [ice, 0xFFFFFF], mat=180)
    path(m, [(.32, .84), (.12, .52), (-.12, .15), (.06, -.2), (.2, -.36)], [.22, .2, .17, .13, .07], 0xF8FDFF, 0xA6C8E2)
    pond(m, -.38, .6, .14, (0x5FB4E8, 0xCFF0FF), 0xFFFFFF, sx=1.35); m.cluster(.74, .26, .14, ice, 4); stones(m, [(.55, .58), (-.6, .4), (-.3, -.62)], 0x6E8CB0, .06)
    cloud(m, .78, .66, -.5, .1); motes(m, 0xFFFFFF, 9, .011, em=.5); debris(m, 0x6E9CC8, 0xFFFFFF)


def braise(m):  # Orgues noires fendues de lave.
    a, r = ground(m, 0x33262E, 0x43323A, rim=0x5E444C, drip=.03, rough=.09); pics(m, a, r, (0x160E14, 0x4E3640), 0xE8501E)
    def pile(x, z, s, n):
        y = 0
        for k in range(n):
            w = s * (1.15 - .13 * k) * m.rng.uniform(.85, 1.1); h = s * m.rng.uniform(.5, .8)
            with m.at(x + m.rng.uniform(-.1, .1) * s, y, z + m.rng.uniform(-.1, .1) * s, yaw=m.rng.random() * 6, tz=m.rng.uniform(-.08, .08)):
                j = m.rng.uniform(.82, 1.12, 7); m.loft([m.ring(w * .82, 0, 7, 0, j), m.ring(w, h * .4, 7, 0, j), m.ring(w * .86, h, 7, 0, j)], [(0x1E141A, 0x4A343C), 0x6A4E56])
                if k < n - 1: m.lathe([(w * .62, h * .95), (w * .62, h * 1.22)], 7, 0xFF6A22, em=.95)
            y += h * 1.15
    pile(.62, -.42, .16, 6); pile(.24, -.74, .1, 5); pile(.82, -.06, .085, 4); pile(-.77, .08, .095, 4)
    lava(m, [(-.8, .36), (-.55, .42), (-.3, .56), (.0, .6), (.3, .52), (.58, .5), (.72, .42)], [.05, .08, .1, .07, .1, .08, .05])
    lava(m, [(.5, -.2), (.36, -.36), (.1, -.5), (-.12, -.76)], [.03, .07, .08, .1]); cracks(m, 0xE8501E, 6, .34, .84, .01, em=.8)
    fall(m, a, r, np.arctan2(-.76, -.12), .1, .4, (0xF0501E, 0xFFB52E), em=.95, inner=.9, foam=(0xFFE27A, 0xFF8A2E))
    stones(m, [(.5, .7), (-.3, .76), (.76, .22)], 0x3A2A32, .07); motes(m, 0xFF9A3A, 14, .012, y=(.1, .9)); debris(m, 0x3A2A32)


def cristal(m):  # Grands prismes bleus.
    a, r = ground(m, 0x7CB8F0, 0x9CD0FA, rim=0xCFEBFF, drip=.05); racine(m, a, r, (0x1C3E86, 0x5A9AE8))
    b, v = (0x2458C8, 0xDCF2FF), (0x6A4FD8, 0xF0E2FF)
    m.cluster(.52, -.48, .72, b, 7); m.cluster(.04, -.76, .32, v, 5); m.cluster(.82, -.08, .26, v, 5); m.cluster(-.78, .1, .27, b, 5); m.cluster(.72, .32, .13, b, 4); m.cluster(-.56, .5, .13, v, 4)
    for k in range(9):
        q = k * 2.4; m.patch(.26 * np.sqrt(k + .4) * cos(q), .26 * np.sqrt(k + .4) * sin(q), .09, 0xB4DEFF, y=.0033, n=6, wob=.3, mat=170)
    motes(m, 0xE6F6FF, 11, .012); 
    with m.air():
        for k in range(4):
            q = .9 + k * 1.55
            with m.at(1.0 * cos(q), -.35 + .06 * k, 1.0 * sin(q), tz=.3, yaw=k): m.crystal(.035, .15, b if k % 2 else v)


def cascades(m):  # Deux ruisseaux qui se rejoignent et tombent de partout.
    a, r = ground(m, *GRASS, rough=.1); racine(m, a, r, (0x4A2E1E, 0xA8703E))
    A = [[(.62, -.56), (.4, -.34), (.5, -.02), (.42, .32), (.55, .58), (.6, .72)], [(.4, -.34), (.05, -.46), (-.22, -.6), (-.32, -.82)], [(.5, -.02), (.7, .06), (.9, .02)], [(.42, .32), (.05, .56), (-.35, .5), (-.6, .62)]]
    for P, w in zip(A, (.13, .1, .08, .1)): m.ribbon(P, w * 1.4, 0x9FD860, y=.0022)
    for P, w in zip(A, (.13, .1, .08, .1)): m.ribbon(P, w, 0x35B4DC, y=.0036, mat=235, em=.08); m.ribbon(P, w * .35, 0xB4F2FA, y=.0048, mat=235, em=.1, wob=.4)
    for p, w in (((.6, .72), .13), ((-.32, -.82), .11), ((.9, .02), .09), ((-.6, .62), .11)): fall(m, a, r, np.arctan2(p[1], p[0]), w, .6, inner=.93)
    mountain(m, .68, -.6, .15, .3, (0x5E6670, 0x9AA2A8), None, 8)
    tree(m, .2, -.7, .62, (0x2E7E34, 0xA0DA50)); tree(m, .78, -.24, .5, (0x2E7E34, 0xA0DA50)); tree(m, -.77, .12, .52, (0x2E7E34, 0xA0DA50))
    with m.at(.46, .015, .14, yaw=.12):  # Passerelle.
        for k in range(7):
            t = (k - 3) / 3
            with m.at(t * .13, .05 * (1 - t * t), 0): m.box(.036, .014, .17, 0xB98652 if k % 2 else 0xA87444)
    stones(m, [(.3, .46), (.62, .34), (-.1, .7), (-.46, .38), (.26, -.52)], 0x9AA0A6, .05); bush(m, -.55, .32, .08, (0x3B8A3C, 0x9FD850)); bush(m, .8, .28, .09, (0x3B8A3C, 0x9FD850))
    tufts(m, 0x4E9A36, [(.2, .72), (-.2, .74), (-.8, -.1), (.3, -.1)]); debris(m, 0x94663E, GRASS[1])


def arche(m):  # Arche de pierre moussue, mousses jaunes.
    a, r = ground(m, 0x93A58C, 0xA9B99C, rim=0xC6D2B4, drip=.05); racine(m, a, r, (0x3E4C44, 0x8A9C88))
    G = [0x7E9080, 0x93A592, 0xA8B8A2]
    for k in range(11):  # Voussoirs irréguliers.
        t = pi * k / 10; x, y = .4 - .27 * cos(t), .1 + .42 * sin(t)
        w = m.rng.uniform(.1, .13) * (1.25 if k in (0, 10) else 1)
        with m.at(x, y - .06, -.56 + .1 * cos(t), yaw=m.rng.uniform(-.2, .2), tz=(pi / 2 - t) * -.55): m.rock(0, 0, w, G[k % 3], sq=(1.15, .72, 1.05))
    for x, s in ((.13, .13), (.67, .15)): m.rock(x, -.56 + (.1 if x < .4 else -.1), s, G[0], sq=(1, 1.1, 1))
    for x, y, z, s in ((.4, .55, -.56, .1), (.26, .5, -.52, .07), (.58, .42, -.6, .08)):
        with m.at(x, y, z, s=(1, .45, 1)): m.blob(s, (0x5E9A34, 0xA8D848), sub=1, noise=.08)
    for x, z, s in ((-.75, .12, .15), (.76, -.02, .13), (.7, .3, .09), (-.55, .5, .09), (-.12, -.74, .13)):
        bush(m, x, z, s, (0x6E9A2C, 0xC8E048))
        for _ in range(6):
            q, b = m.rng.uniform(.1, .5) * s, m.rng.random() * 6.28
            with m.at(x + q * cos(b), s * .95, z + q * sin(b)): m.blob(.014, 0xFFE24A, sub=0)
    for k, (x, z) in enumerate(((.38, -.3), (.26, -.06), (.06, .1), (-.04, .34), (.08, .56), (.02, .78))): m.patch(x, z, .085, 0xC9D2BE, y=.0035, n=7, wob=.25)
    stones(m, [(.5, .6), (-.7, .34), (-.3, .72)], G[2], .06); tufts(m, 0x7EA83E, [(.3, .72), (-.8, -.08), (.56, .14)]); debris(m, 0x8A9C88, 0xA9B99C)


def ambre(m):  # Cristaux d'ambre à l'ombre des palmiers.
    a, r = ground(m, 0xE8862E, 0xF7A440, rim=0xFFC870, drip=.05); racine(m, a, r, (0x5E2E1A, 0xB06A34))
    c = (0xC85A0E, 0xFFE88A)
    m.cluster(.42, -.56, .56, c, 7, em=.28); m.cluster(-.77, .1, .3, c, 5, em=.28); m.cluster(.74, .3, .15, c, 4, em=.28); m.cluster(-.12, -.76, .24, c, 4, em=.28)
    palm(m, .74, -.34, .86, yaw=.5, lean=.14); palm(m, .16, -.8, .74, yaw=2.4, lean=.2)
    path(m, [(-.2, .84), (.0, .5), (.1, .05), (.02, -.4)], [.18, .18, .15, .1], 0xFFD08A, 0xC96A1E)
    fern(m, .8, .0, .15, 0x6FAE3A); fern(m, -.62, .38, .13, 0x6FAE3A); stones(m, [(.52, .6), (-.42, .66), (.3, .76)], 0xB8642E, .06)
    motes(m, 0xFFD87A, 10, .012); debris(m, 0xA8602E)


def turquoise(m):  # Terre craquelée d'où percent des gemmes.
    a, r = ground(m, 0xC9A064, 0xDDB97C, rim=0xEBD09A, drip=.03, rough=.08); racine(m, a, r, (0x4E3524, 0xA07848))
    cracks(m, 0x7A5430, 11, .22, .86, .016); c = (0x0E8A9A, 0xC4FFF6)
    m.cluster(.56, -.44, .62, c, 6, lean=.75); m.cluster(.1, -.74, .36, c, 5, lean=.7); m.cluster(.8, .0, .2, c, 5, lean=.7); m.cluster(-.76, .12, .28, c, 6, lean=.8); m.cluster(-.5, .56, .12, c, 4); m.cluster(.66, .4, .14, c, 4)
    for x, z in ((.34, -.62), (.74, -.22), (-.66, .3), (.4, .7), (-.2, .78), (-.82, -.06)): tuft(m, x, z, .12, 0xB08A3C, 7)
    stones(m, [(-.32, .7), (.2, .78), (.42, -.26)], 0xA88454, .055); motes(m, 0xB8FFF4, 10, .011); debris(m, 0x94703E)


def jungle(m):  # Bosquet touffu, rocher dressé, lianes.
    a, r = ground(m, 0x6FBE34, 0x8FD848, rim=0xB4EA62, drip=.12); racine(m, a, r, (0x3E2A1C, 0x8E6238))
    j = m.rng.uniform(.85, 1.1, 7)
    with m.at(.46, 0, -.58): m.loft([m.ring(.17, -.02, 7, 0, j), m.ring(.13, .26, 7, .1, j), m.ring(.1, .5, 7, .2, j), m.ring(.05, .62, 7, .2, j)], [(0x55616A, 0x7E8A92), (0x7E8A92, 0x9AA6AC), 0xB4BEC2])
    with m.at(.46, .56, -.58, s=(1, .5, 1)): m.blob(.12, (0x3B8A3C, 0x9FD850), sub=1, noise=.08)
    palm(m, .72, -.36, .9, yaw=.4, lean=.12); palm(m, .14, -.74, .82, yaw=2.2, lean=.22); palm(m, -.8, .08, .55, yaw=2.8, lean=.12)
    tree(m, .84, -.02, .42, (0x2E7E34, 0x9FD850))
    for x, z, s in ((.3, -.62, .17), (.62, -.24, .13), (-.66, .26, .15), (.74, .28, .14), (-.5, .56, .11), (-.2, -.76, .15)): fern(m, x, z, s, 0x3F9A3A)
    for x, z, s in ((.62, .5, .1), (-.74, .4, .08), (-.06, -.8, .12)): bush(m, x, z, s, (0x3B8A3C, 0xA8E050))
    flowers(m, [(-.38, .68), (.44, .66), (.7, .14), (-.62, .08), (.4, -.36)], [0xFF5E7A, 0xFFB52E, 0xFFFFFF], .04)
    for an in (.6, 1.3, 1.9, 2.8, 5.6):  # Lianes qui pendent.
        e = np.interp(an, a, r) * 1.02; L = m.rng.uniform(.25, .45)
        m.tube([(e * .95 * cos(an), .0, e * .95 * sin(an)), (e * 1.02 * cos(an), -.06, e * 1.02 * sin(an)), (e * 1.02 * cos(an + .05), -L * .6, e * 1.02 * sin(an + .05)), (e * cos(an + .02), -L, e * sin(an + .02))], [.012, .013, .011, .005], 0x3F8A34, n=4)
        for t in (.3, .55, .8):
            with m.at(e * 1.03 * cos(an + .04), -L * t, e * 1.03 * sin(an + .04), s=(1, .6, 1)): m.blob(.026, 0x7CC74A, sub=0)
    path(m, [(.05, .86), (-.08, .5), (.06, .1), (.0, -.4)], [.17, .16, .15, .1], 0xD8C47E, 0x5CA02C); debris(m, 0x7E5836, 0x8FD848)


def miel(m):  # Bloc de miel : rayon de cire, coulures dorées, abeilles.
    a, r = bloc(m, .73, (0xFFB52E, 0xFFCB52, 0xFFE07A), [(-.08, -.42, (0xD87A14, 0xF7A42A)), (-.38, -.74, (0xB8481E, 0xE8763A))], .13)
    studs(m, a, r, -.68, -.46, [0xFFD87A, 0xF29A4A, 0xFFE8B0], 26, .045)
    for i in range(-5, 6):  # Alvéoles au sol.
        for k in range(-5, 6):
            x, z = (i + .5 * (k % 2)) * .15, k * .13
            if .36 < np.hypot(x, z) < .66 and m.rng.random() < .55: m.patch(x, z, .07, [0xF2951E, 0xFFD870][m.rng.integers(2)], y=.0035, n=6, wob=0, mat=190)
    with m.at(.44, 0, -.46, .95):  # Ruche.
        for k, (q, y) in enumerate(((.19, .0), (.225, .1), (.21, .2), (.17, .3), (.11, .39))):
            m.lathe([(q * .82, y), (q, y + .03), (q, y + .08), (q * .8, y + .11)], 14, [0xC9821E, (0xD8921E, 0xF2B23A), 0xFFD060])
        with m.at(-.03, .12, .215, s=(1, 1.1, .3)): m.blob(.06, 0x4A2A12, sub=1)
    for x, z, s in ((-.6, .16, .1), (.62, .1, .11), (.1, -.62, .09), (-.42, .5, .08), (.5, .5, .07)):  # Gouttes de miel.
        with m.at(x, 0, z): m.blob(s, (0xE8851A, 0xFFDB6A), sub=2, sq=(1, .62, 1), cut=-.1, mat=230, em=.12)
    for x, z in ((.64, -.14), (-.62, -.04), (.3, .62), (-.12, .66)): tuft(m, x, z, .1, 0xB86A1E, 7)
    with m.air():
        for k in range(4):
            b = .4 + k * 1.6
            with m.at(.74 * cos(b), .42 + .12 * (k % 2) + .05 * k, .74 * sin(b), .055, yaw=-b):
                for i, c in enumerate((0x3A2A1A, 0xFFCB3A, 0x3A2A1A, 0xFFCB3A)):
                    with m.at(0, 0, (i - 1.5) * .42): m.blob((.42, .58, .6, .5)[i], c, sub=1)
                m.add([[(0, .4, 0), (s * 1.3, 1.1, .5), (s * 1.3, 1.0, -.5)] for s in (1, -1)], 0xF4FBFF, em=.2, two=True)


def banquise(m):  # Bloc de banquise : glace bleue en tranches, pics violets.
    a, r = bloc(m, .73, (0x8FD4FA, 0xB8E8FF, 0xE8F9FF), [(-.08, -.44, (0x1E4E9A, 0x3E86D8)), (-.4, -.76, (0x5AAEE8, 0xA8E0FA))], .1)
    for k in range(20):  # Stries dans la tranche.
        an = k * 2 * pi / 20 + .1; e = np.interp(an, a, r) * .98
        with m.at(e * cos(an), -.38, e * sin(an), yaw=-an): m.box(.03, m.rng.uniform(.12, .24), .05, (0x2A62B4, 0x7CC4F4), bevel=.4, mat=170)
    c = (0x5A5AD0, 0xEDE6FF); m.cluster(.46, -.46, .52, c, 6); m.cluster(-.6, .14, .24, c, 5); m.cluster(.62, .12, .19, c, 5); m.cluster(.04, -.6, .2, c, 4)
    for x, z, s in ((.5, .48, .13), (-.42, .5, .12), (-.2, -.62, .12)):
        with m.at(x, -.01, z, s=(1, .4, 1)): m.blob(s, (0xC4E8FA, 0xFFFFFF), sub=2, noise=.05)
    pond(m, 0, .05, .28, (0x5FB8F0, 0xD4F4FF), 0xF2FCFF, sx=1.2)
    with m.at(.3, 0, .62, .17, yaw=.3):  # Poisson pris dans un glaçon.
        m.box(1.0, .7, .55, (0x7CC4F4, 0xE0F7FF), bevel=.12, mat=220)
        with m.at(0, .34, .29, s=(1, 1, .2)):
            m.blob(.2, 0xFF8A4A, sub=1, sq=(1.35, .75, 1)); m.add([[(-.2, 0, .1), (-.42, .17, .1), (-.42, -.17, .1)]], 0xFF6A2E, two=True)
    motes(m, 0xFFFFFF, 10, .012, em=.6)


def epines(m):  # Bloc d'épines : roche grenat fendue, crocs rouges.
    a, r = bloc(m, .73, (0x9A2A3A, 0xB63A48, 0xD85A62), [(-.08, -.4, (0x4E1220, 0x8E2434)), (-.36, -.76, (0x380C18, 0x6E1A2A))], .04)
    cracks(m, 0x4A0E1C, 10, .24, .68, .018); studs(m, a, r, -.68, -.18, [0x5A1424, 0xA83244], 16, .06)
    def horn(x, z, h, w, an):
        with m.at(x, 0, z, yaw=-an):
            m.tube([(0, -.02, 0), (.09 * h, h * .3, 0), (.11 * h, h * .58, 0), (.03 * h, h * .82, 0), (-.13 * h, h, 0)], [w, w * .82, w * .6, w * .34, .003], (0x6A0E1E, 0xFF5A4A), n=6, mat=150)
            m.lathe([(w * 1.7, -.01), (w * 1.35, .035), (w * .9, .05)], 7, 0x6E1A2A)
    for x, z, h, w in ((.46, -.48, .56, .085), (.62, -.24, .32, .06), (.18, -.6, .36, .065), (-.62, .1, .3, .06), (-.56, .34, .17, .04), (.64, .2, .2, .045), (.5, .52, .13, .035), (-.3, .6, .12, .032)): horn(x, z, h, w, np.arctan2(z, x))
    for x, z in ((.3, .6), (-.2, -.6), (.6, -.02)): m.rock(x, z, .06, 0x7E2434)
    motes(m, 0xFF6A5A, 9, .011); debris(m, 0x7E2434, r=.95)


def potager(m):  # Bloc de jardin : terre en coupe, carrés de légumes.
    a, r = bloc(m, .73, (0x63B436, 0x86D04A, 0xA8E860), [(-.08, -.42, (0x6A4224, 0x9A6636)), (-.38, -.76, (0x3A2618, 0x5E4028))], .14)
    studs(m, a, r, -.7, -.46, [0x8A7E74, 0xA89A8C, 0x6E645C], 20, .06); studs(m, a, r, -.36, -.16, [0xF0E4C8, 0xB07A44], 9, .025)
    for x, z, w in ((.44, -.46, .3), (.1, -.58, .22)):  # Rangs de terre.
        with m.at(x, 0, z): m.box(w, .035, .24, (0x5E3C22, 0x7E5430), bevel=.12)
    for k in range(4):
        x = .34 + .07 * k  # Carottes.
        with m.at(x, .03, -.4): m.lathe([(.022, 0), (.02, .02)], 6, 0xFF8A2E)
        tuft(m, x, -.4, .1, 0x3F9A3A, 5)
    for k in range(3):
        with m.at(.35 + .095 * k, .06, -.52): m.blob(.045, (0x3F8A3A, 0xB4EA7A), sub=1, noise=.1)
    with m.at(.1, 0, -.58, .5): # Tournesol.
        m.tube([(0, 0, 0), (.03, .5, 0), (0, .98, .03)], .03, 0x4E8A3A, n=5); fern(m, .02, 0, .3, 0x4FAE3A, 4)
        with m.at(0, 1.0, .06, tx=pi / 2 - .2):
            m.lathe([(.12, 0), (.11, .04)], 10, 0x6A4020); m.add([[(.1 * cos(t - .3), .01, .1 * sin(t - .3)), (.27 * cos(t), .02, .27 * sin(t)), (.1 * cos(t + .3), .01, .1 * sin(t + .3))] for t in np.arange(12) * pi / 6], 0xFFC92E, two=True)
    for x in (-.64, -.5):  # Clôture.
        with m.at(x, 0, .3): m.box(.03, .15, .03, 0xE8D8B4, bevel=.3)
    with m.at(-.57, .08, .3): m.box(.2, .025, .015, 0xF4E8C8)
    fern(m, -.62, .1, .14, 0x4FAE3A); fern(m, .63, .0, .15, 0x4FAE3A); bush(m, .6, .32, .09, (0x3B8A3C, 0xA8E050)); fern(m, -.36, .56, .1, 0x4FAE3A)
    flowers(m, [(.5, .52), (.38, .62), (-.2, .64), (-.64, -.06), (.64, -.18)], [0xFFFFFF, 0xFF8FB8, 0xFFD54A], .034); tufts(m, 0x4E9A36, [(.1, .66), (.3, .5), (-.5, .46), (.24, -.3)])
    petals(m, [0xFFFFFF, 0xFFE58A], 7, s=.014)


# ---------- Nouvelles îles : seconde planche ----------
def sanctuaire(m):  # Arbre-mère aux racines géantes, deux cascades, cercle de pierres.
    a, r = ground(m, 0x4E9A3A, 0x68B646, rim=0x94D860, drip=.12); racine(m, a, r, (0x33282E, 0x7A6258))
    bigtree(m, .42, -.5, .84, (0x1F6A34, 0x86CC4A), (0x4A2E1C, 0x9A6A3E), [(0, 1.0, 0, .28), (.36, .84, .1, .23), (-.36, .82, .06, .24), (.05, .86, -.3, .23), (-.05, .8, .3, .2), (.26, 1.02, -.14, .19), (-.22, 1.04, -.1, .2)])
    for k, an in enumerate((.35, .95, 2.45, 3.0)):  # Menhirs gravés.
        with m.at(.75 * cos(an), 0, .75 * sin(an), yaw=-an, tz=m.rng.uniform(-.1, .1)):
            h = (.2, .14, .15, .23)[k]; j = m.rng.uniform(.85, 1.1, 6); m.loft([m.ring(.06, -.02, 6, 0, j), m.ring(.052, h * .8, 6, 0, j), m.ring(.03, h, 6, 0, j)], (0x6A7478, 0xA8B2B0))
            with m.at(-.052, h * .5, 0, s=(.25, 1, 1)): m.blob(.016, 0x8FFFC4, sub=0, em=1.2)
    for an, w in ((1.75, .13), (4.4, .1)): fall(m, a, r, an, w, .62, inner=.8)
    pond(m, .72 * cos(1.75), .66 * sin(1.75), .11, bank=0x8ACB50, sx=1.3)
    for x, z, h in ((.74, -.12, .12), (.66, -.02, .08), (-.68, .06, .1), (.1, -.72, .13)): mushroom(m, x, z, h, (0xD8502E, 0xFF9A5A))
    bush(m, -.18, -.76, .13, (0x2E7A38, 0x86CC4A)); fern(m, .8, .06, .13, 0x4FAE4A); fern(m, -.5, .56, .12, 0x4FAE4A); fern(m, .5, .62, .11, 0x4FAE4A)
    tufts(m, 0x3F8A34, [(.3, .74), (-.3, .7), (.82, .3), (-.8, .24), (.1, -.36)]); motes(m, 0xC8FFB0, 14, .012); debris(m, 0x6E5A50, 0x68B646)


def cite(m):  # Cité du ciel : plateforme, tours de verre, anneaux de lumière.
    n = 48; a, r = ground(m, 0x2E4A68, 0x3A5C80, rim=0x7CA8CC, lip=.09, drip=0.0, rough=.0, n=n)
    prof = [(.93, -.05), (.95, -.12), (.95, -.2), (.7, -.3), (.62, -.34), (.6, -.5), (.34, -.62), (.3, -.74), (.05, -.86)]
    for k in range(len(prof) - 1):
        (f1, y1), (f0, y0) = prof[k], prof[k + 1]; lit = k in (1, 4, 6)
        m.loft([m.ring(R * f0, y0, 16), m.ring(R * f1, y1, 16)], 0x3FE0F0 if k == 4 else (0x24344A, 0x5A7898) if k % 2 == 0 else (0x34506E, 0x86A8C4), cap0=k == len(prof) - 2, cap1=False, em=.7 if k == 4 else 0, mat=0 if lit else 120)
    T = np.linspace(0, 2 * pi, 49)
    for q, w, c in ((.8, .016, 0x5FF0FF), (.5, .012, 0x5FF0FF), (.44, .03, 0x4E7496)): m.ribbon([(q * cos(t), q * sin(t)) for t in T], w, c, steps=2, em=.8 if c == 0x5FF0FF else 0, y=.004)
    for k in range(8):
        t = k * pi / 4 + .2; m.ribbon([(.5 * cos(t), .5 * sin(t)), (.8 * cos(t), .8 * sin(t))], .009, 0x5FF0FF, steps=2, em=.8, y=.004)
    def tower(x, z, w, h, n=6, tip=True, c=(0x2C4260, 0x9CC4DC)):
        with m.at(x, 0, z, yaw=m.rng.random()):
            m.loft([m.ring(w * 1.15, 0, n), m.ring(w * 1.15, .04, n), m.ring(w, .05, n), m.ring(w * .92, h * .72, n), m.ring(w * .6, h, n)], [0x6E90AC, 0x8FB0C8, c, c], mat=200)
            for y in np.arange(.14, h * .7, .09): m.loft([m.ring(w * 1.02, y, n), m.ring(w * 1.02, y + .014, n)], 0x7CF4FF, em=.9)
            if tip: m.lathe([(.009, h), (.003, h + .16)], 5, 0xE6F6FF); 
            with m.at(0, h + (.16 if tip else .02), 0): m.blob(.016, 0xFF6AD0, sub=0, em=1.3)
    tower(.5, -.5, .1, .72); tower(.28, -.68, .075, .5, 8); tower(.7, -.34, .07, .46, 5); tower(.8, -.1, .05, .26, 8, False); tower(.08, -.76, .055, .32, 6, False)
    with m.at(-.75, 0, .1):  # Dôme.
        m.lathe([(.12, -.01), (.12, .04)], 14, 0x6E90AC); m.lathe([(.105, .04), (.1, .08), (.075, .12), (.04, .143), (.004, .15)], 14, (0x2FA8D0, 0xD0FAFF), mat=235, em=.25)
    for an in (.55, 1.2, 2.2):  # Balises.
        with m.at(.79 * cos(an), 0, .79 * sin(an)): m.lathe([(.02, 0), (.014, .09)], 6, 0x8FB0C8); m.lathe([(.017, .09), (.017, .115), (.003, .125)], 6, 0x7CF4FF, em=1.2)
    with m.air():
        for x, y, z, b in ((-.7, .5, -.5, .4), (.86, .56, .1, -.8), (-.3, .8, -.8, 0)):  # Navettes.
            with m.at(x, y, z, .07, yaw=b):
                m.blob(.6, (0x8FA8C0, 0xFFFFFF), sub=1, sq=(1.7, .6, .8), mat=200)
                with m.at(.45, .2, 0): m.blob(.34, 0x3FC8E8, sub=1, mat=240, em=.3)
                with m.at(-.95, 0, 0): m.blob(.22, 0xFF8A4A, sub=0, em=1.3)


def temple(m):  # Temple oublié : gradins, colonnes brisées, lierre et glyphes.
    a, r = ground(m, 0x5C9444, 0x74AE50, rim=0x9ACB62, drip=.12); racine(m, a, r, (0x35332F, 0x7E7A6E))
    s1, s2 = (0x5E635C, 0x8E948A), (0x747A70, 0xA8AEA0)
    with m.at(.4, 0, -.54, yaw=-.25):
        y = -.01
        for w, h in ((.66, .07), (.56, .07), (.46, .07)):
            with m.at(0, y, 0): m.box(w, h, w * .72, s1)
            y += h
        for k in range(5):
            with m.at(0, 0, .3 - .035 * k): m.box(.16, .045 * (k + 1), .04, s2)
        with m.at(0, y, -.02): m.box(.34, .2, .2, s1)
        with m.at(0, y, .085): m.box(.1, .14, .012, 0x1E2A26); 
        with m.at(0, y + .16, .085): m.box(.05, .025, .016, 0x6FFFD0, em=1.1)
        for x in (-.18, .18):
            with m.at(x, y, .11): m.lathe([(.03, 0), (.023, .015), (.021, .18), (.03, .2)], 8, s2)
        for w, d, h in ((.48, .34, .035), (.36, .25, .06), (.24, .17, .055), (.12, .1, .05)):
            with m.at(0, y + .2, 0): m.box(w, h, d, s2, bevel=.1)
            y += h
        for x, yy, z in ((-.2, .42, .1), (.17, .46, .06), (.05, .53, .03)):
            with m.at(x, yy, z, s=(1, .5, 1)): m.blob(.07, (0x3B7A34, 0x86C04A), sub=1, noise=.1)
    for x, z, h, t in ((.8, -.08, .3, 0), (-.74, .1, .26, .05), (-.12, -.76, .36, 0), (.72, .28, .12, 0)):  # Colonnes brisées.
        with m.at(x, 0, z, tz=t):
            m.box(.13, .035, .13, s1); 
            for k in range(int(h / .06)):
                with m.at(m.rng.uniform(-.005, .005), .035 + .06 * k, 0): m.lathe([(.044, 0), (.047, .03), (.044, .057)], 9, s2)
    with m.at(-.52, .045, .56, yaw=.6, tz=pi / 2): m.lathe([(.045, -.12), (.045, .12)], 9, s2)
    for k, (x, z) in enumerate(((.3, -.16), (.2, .06), (.04, .24), (.06, .48), (-.06, .7))): 
        with m.at(x, 0, z, yaw=k): m.box(.16, .006, .13, 0xA8AEA0, ghost=True)
    for x, z, s in ((.6, -.22, .13), (-.66, .28, .12), (.6, .56, .1), (.02, -.62, .13)): fern(m, x, z, s, 0x4F9A3E)
    tufts(m, 0x4E8A36, [(.3, .74), (-.3, .74), (.82, .14), (-.8, -.06), (-.38, .46)])
    for an in (.9, 1.6, 2.4, 5.9):
        e = np.interp(an, a, r) * 1.02; L = m.rng.uniform(.25, .4); m.tube([(e * .95 * cos(an), .0, e * .95 * sin(an)), (e * 1.03 * cos(an), -.07, e * 1.03 * sin(an)), (e * cos(an + .04), -L, e * sin(an + .04))], [.012, .013, .005], 0x4F8A3A, n=4)
    motes(m, 0x8FFFE0, 10, .012); debris(m, 0x7E7A6E, 0x74AE50)


def archipel(m):  # Grappe lumineuse : trois îlots reliés par des ponts de corde.
    a, r = ground(m, 0x3A8A6A, 0x4FA87E, rim=0x7CE0A8, drip=.1); racine(m, a, r, (0x2A2440, 0x6A5A8A), depth=.8)
    def islet(x, y, z, s, what):
        with m.at(x, y, z, s):
            b = np.arange(14) * 2 * pi / 14; j = m.rng.uniform(.92, 1.08, 14)
            m.loft([m.ring(.2, -.9, 14, 0, j) * [.1, 1, .1], m.ring(.55, -.5, 14, 0, j * m.rng.uniform(.8, 1.1, 14)), m.ring(.9, -.12, 14, 0, j)], (0x2A2440, 0x6A5A8A), cap1=False)
            m.loft([m.ring(.9, -.16, 14, 0, j), m.ring(1.03, -.09, 14, 0, j), m.ring(1, 0, 14, 0, j)], [0x2E7058, (0x4FA87E, 0x7CE0A8)])
            what()
    def lagoon(): pond(m, .1, .1, .58, (0x1FA8D8, 0xA0FFF4), 0x86E8B0, em=.45); palm(m, -.55, -.45, 1.5, yaw=.3)
    def glow(): mushroom(m, .1, -.2, 1.1, (0x2FA8FF, 0xA0F4FF), em=.6); mushroom(m, -.5, .3, .6, (0xA04FFF, 0xE6B0FF), em=.6); fern(m, .5, .4, .5, 0x4FC890)
    islet(.72, .22, -.6, .24, lagoon); islet(-.2, .46, -.86, .19, glow); islet(-.96, -.06, .2, .15, glow)
    def bridge(p, q, sag=.07, n=9):
        p, q = np.array(p), np.array(q); d = q - p; yaw = -np.arctan2(d[2], d[0]); S = np.array([sin(yaw), 0, cos(yaw)]) * .042
        L = [p + d * t - np.array([0, sag * 4 * t * (1 - t), 0]) for t in np.linspace(0, 1, n)]
        for k, c in enumerate(L):
            with m.at(*c, yaw=yaw): m.box(.034, .01, .085, 0xB98652 if k % 2 else 0x9A6A3E)
        for s in (1, -1):
            m.tube([c + S * s + [0, .055, 0] for c in L], .005, 0xE0C48A, n=4)
            for c in (L[0], L[-1]): m.tube([c + S * s - [0, .01, 0], c + S * s + [0, .075, 0]], .009, 0x6E4A2C, n=5)
    bridge((.5, .0, -.42), (.58, .22, -.5), .0, 5); bridge((.55, .24, -.74), (-.04, .47, -.84)); 
    pond(m, -.36, .58, .16, (0x1FA8D8, 0xA0FFF4), 0x86E8B0, em=.45, sx=1.3); fall(m, a, r, 2.15, .1, .5, (0x2FB8E8, 0xC0FFF8), em=.4, inner=.88)
    for x, z, h, c in ((.8, .02, .22, (0x2FA8FF, 0xA0F4FF)), (.7, .22, .13, (0xA04FFF, 0xE6B0FF)), (.1, -.74, .16, (0x2FA8FF, 0xA0F4FF)), (-.7, .3, .11, (0xA04FFF, 0xE6B0FF))): mushroom(m, x, z, h, c, em=.6)
    for x, z in ((.56, .56), (.3, -.62), (-.62, .46), (.84, -.2)): fern(m, x, z, .12, 0x3FB888)
    flowers(m, [(.3, .74), (.44, .66), (-.1, .78), (.66, .4), (-.8, .04)], [0x7CF4FF, 0xE6B0FF], .034); path(m, [(.05, .84), (.0, .45), (.1, .05), (.44, -.4)], [.15, .15, .13, .1], 0xC8E0B8, 0x2E7A5C)
    motes(m, 0xA0FFF0, 16, .013); debris(m, 0x6A5A8A, 0x4FA87E, 4)


ALL = dict(ile_base=base, ile_automne=automne, ile_desert=desert, ile_hiver=hiver, ile_nuit=nuit, ile_fee=fee, ile_volcan=volcan,
           ile_aurore=aurore, ile_menthe=menthe, ile_cendre=cendre, ile_corail=corail, ile_lagon=lagon, ile_sakura=sakura, ile_or=dore,
           ile_glacier=glacier, ile_braise=braise, ile_cristal=cristal, ile_cascades=cascades, ile_arche=arche, ile_ambre=ambre,
           ile_turquoise=turquoise, ile_jungle=jungle, ile_miel=miel, ile_banquise=banquise, ile_epines=epines, ile_potager=potager,
           ile_sanctuaire=sanctuaire, ile_cite=cite, ile_temple=temple, ile_archipel=archipel)


def make(name):
    m = Mesh(sum(map(ord, name)))
    ALL[name](m)
    n = m.save(os.path.join(OUT, name + '.kmm'))
    return name, n


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    with Pool() as p:
        for name, n in p.imap_unordered(make, sys.argv[1:] or list(ALL)): print(f'{name}: {n} triangles', flush=True)
