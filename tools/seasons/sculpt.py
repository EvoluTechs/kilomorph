"""Atelier de sculpture des compagnons de saison : formes lisses décrites par des distances
signées (SDF), fondues entre elles, puis maillées, peintes, ombrées et attachées à un squelette.

Repère de l'app : y vers le haut, regard vers +x, gauche du personnage en -z. Toutes les fonctions
prennent un tableau de points (n, 3). Il faut numpy et scikit-image.
"""
import struct

import numpy as np
from skimage.measure import marching_cubes

MAGIC = 0x344D4D4B
# Rôles des os (identiques à Rig.kt).
ROOT, SPINE, CHEST, NECK, HEAD, MOUTH, EYE_L, EYE_R = range(8)
TAIL, LEG_UP, LEG_LOW, WING_L, WING_R, FOOT, ARM_UP, ARM_LOW, HAND = 12, 13, 14, 15, 16, 18, 19, 20, 21


# ---------- Couleurs ----------
def rgb(c):
    return np.array([(c >> 16) & 255, (c >> 8) & 255, c & 255]) / 255.0 if isinstance(c, (int, np.integer)) else np.asarray(c, float)


def step(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def mix(a, b, t):
    """Mélange de deux couleurs (ou tableaux de couleurs) ; t : un nombre par point."""
    t = np.asarray(t, float)[..., None]
    return rgb(a) * (1 - t) + rgb(b) * t


def ramp(t, *stops):
    """Dégradé : stops = (position, couleur)..."""
    xs = [s[0] for s in stops]; cs = np.array([rgb(s[1]) for s in stops])
    return np.stack([np.interp(t, xs, cs[:, k]) for k in range(3)], 1)


# ---------- Formes ----------
def rot(yaw=0.0, pitch=0.0, roll=0.0):
    """Repère tourné : roulis (autour de x), puis tangage (z), puis lacet (y)."""
    cy, sy, cp, sp, cr, sr = np.cos(yaw), np.sin(yaw), np.cos(pitch), np.sin(pitch), np.cos(roll), np.sin(roll)
    Y = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    Z = np.array([[cp, -sp, 0], [sp, cp, 0], [0, 0, 1]])
    X = np.array([[1, 0, 0], [0, cr, -sr], [0, sr, cr]])
    return Y @ Z @ X


def local(p, c, R=None):
    q = p - np.asarray(c, float)
    return q if R is None else q @ R


def ell(p, c, r, R=None):
    """Ellipsoïde (distance approchée, exacte à la surface)."""
    q = local(p, c, R); r = np.asarray(r, float)
    k0 = np.linalg.norm(q / r, axis=1); k1 = np.linalg.norm(q / (r * r), axis=1)
    return np.where(k1 < 1e-6, -r.min(), k0 * (k0 - 1) / np.maximum(k1, 1e-6))


def cone(p, a, b, ra, rb):
    """Segment arrondi, de rayon ra en a à rb en b."""
    a, b = np.asarray(a, float), np.asarray(b, float); ab = b - a
    t = np.clip((p - a) @ ab / (ab @ ab), 0, 1)
    return np.linalg.norm(p - a - t[:, None] * ab, axis=1) - (ra + (rb - ra) * t)


def tube(p, pts, rad, k=0.02):
    d = cone(p, pts[0], pts[1], rad[0], rad[1])
    for i in range(1, len(pts) - 1):
        d = join(k, d, cone(p, pts[i], pts[i + 1], rad[i], rad[i + 1]))
    return d


def join(k, *ds):
    """Réunion fondue sur une largeur k."""
    out = ds[0]
    for d in ds[1:]:
        h = np.maximum(k - np.abs(out - d), 0) / k
        out = np.minimum(out, d) - h * h * k / 4
    return out


def carve(k, d, hole):
    return -join(k, -d, hole)


def spline(pts, n=8):
    P = np.asarray(pts, float); Q = np.concatenate([[2 * P[0] - P[1]], P, [2 * P[-1] - P[-2]]]); out = []
    for i in range(len(P) - 1):
        a, b, c, d = Q[i:i + 4]
        for t in np.linspace(0, 1, n, endpoint=i == len(P) - 2):
            out.append(0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    return np.array(out)


def poly2(q, V):
    """Distance signée à un polygone fermé (q et V en 2D)."""
    d = np.full(len(q), 1e9); s = np.ones(len(q))
    for i in range(len(V)):
        a, b = V[i], V[i - 1]; e = b - a; w = q - a
        t = np.clip(w @ e / (e @ e), 0, 1)
        d = np.minimum(d, ((w - t[:, None] * e) ** 2).sum(1))
        c1, c2, c3 = q[:, 1] >= a[1], q[:, 1] < b[1], e[0] * w[:, 1] > e[1] * w[:, 0]
        s = np.where((c1 & c2 & c3) | (~c1 & ~c2 & ~c3), -s, s)
    return s * np.sqrt(d)


# ---------- Personnage ----------
class Creature:
    def __init__(self, kind, eyeR=0.05):
        self.kind, self.eyeR = kind, eyeR
        self.bones, self.index, self.parts = [], {}, []

    def bone(self, name, parent, role, rank, a, b, r=0.05):
        """Os de a (pivot) à b ; r : rayon de la chair autour, pour partager la peau entre os voisins."""
        self.index[name] = len(self.bones)
        self.bones.append(dict(name=name, parent=self.index[parent] if parent else -1, role=role, rank=rank,
                               a=np.asarray(a, float), b=np.asarray(b, float), r=r))

    def part(self, sdf, col, box, h=0.013, bones=None, mat=34, em=0.0, ao=True):
        """Une pièce : sa forme, sa couleur (points -> rgb, ou une couleur), sa boîte ((bas), (haut)), la taille
        de maille h, ses os (un nom = rigide, une liste = peau souple), sa brillance (1 à 254), sa lueur."""
        self.parts.append(dict(sdf=sdf, col=col, box=box, h=h, bones=bones, mat=mat, em=em, ao=ao))

    def solid(self, p):
        d = np.full(len(p), 1e9)
        for q in self.parts:
            if not q['ao']: continue
            lo, hi = np.asarray(q['box'][0]) - 0.12, np.asarray(q['box'][1]) + 0.12
            m = ((p > lo) & (p < hi)).all(1)
            if m.any(): d[m] = np.minimum(d[m], q['sdf'](p[m]))
        return d

    def skin(self, p, names):
        if isinstance(names, str):
            i = np.full(len(p), self.index[names]); return i, i, np.ones(len(p))
        ids = np.array([self.index[n] for n in names]); D = []
        for i in ids:
            b = self.bones[i]; ab = b['b'] - b['a']
            t = np.clip((p - b['a']) @ ab / max(ab @ ab, 1e-9), 0, 1)
            D.append(np.linalg.norm(p - b['a'] - t[:, None] * ab, axis=1) - b['r'])
        D = np.array(D); w = np.maximum(1 - (D - D.min(0)) / 0.075, 0) ** 2
        o = np.argsort(-w, axis=0)[:2]; k = np.arange(len(p)); w0, w1 = w[o[0], k], w[o[1], k]
        return ids[o[0]], ids[o[1]], w0 / (w0 + w1)

    def build(self):
        out = []
        for q in self.parts:
            lo, hi, h = np.asarray(q['box'][0], float), np.asarray(q['box'][1], float), q['h']
            n = np.ceil((hi - lo) / h).astype(int) + 1
            ax = [lo[k] + np.arange(n[k]) * h for k in range(3)]
            G = np.stack(np.meshgrid(*ax, indexing='ij'), -1).reshape(-1, 3)
            D = np.concatenate([q['sdf'](c) for c in np.array_split(G, max(1, len(G) // 200000))]).reshape(n)
            assert min(D[0].min(), D[-1].min(), D[:, 0].min(), D[:, -1].min(), D[:, :, 0].min(), D[:, :, -1].min()) > 0, 'boîte trop petite'
            V, F, _, _ = marching_cubes(D, 0.0, spacing=(h,) * 3); V = V + lo

            def grad(p, e=0.002):
                g = np.stack([q['sdf'](p + e * np.eye(3)[k]) - q['sdf'](p - e * np.eye(3)[k]) for k in range(3)], 1)
                return g / np.maximum(np.linalg.norm(g, axis=1, keepdims=True), 1e-9)
            N = grad(V)
            for _ in range(2): V = V - N * np.clip(q['sdf'](V), -h, h)[:, None] * 0.9
            N = grad(V)
            # Triangles tournés vers l'extérieur.
            fn = np.cross(V[F[:, 1]] - V[F[:, 0]], V[F[:, 2]] - V[F[:, 0]])
            area = np.linalg.norm(fn, axis=1); flip = (fn * N[F].mean(1)).sum(1) < 0
            F[flip] = F[flip][:, ::-1]; F = F[area > 1e-9]
            C = np.clip(q['col'](V), 0, 1) if callable(q['col']) else np.broadcast_to(rgb(q['col']), V.shape).copy()
            em = q['em'](V) if callable(q['em']) else np.full(len(V), q['em'])
            occ = np.zeros(len(V))
            for i, s in enumerate((0.02, 0.045, 0.08, 0.12)): occ += np.maximum(s - self.solid(V + N * s), 0) / s * 0.5 ** i
            k = np.maximum(1 - 0.46 * np.clip(occ, 0, 1.5), np.clip(em * 1.5, 0, 1))
            C = np.clip(C * k[:, None] ** np.array([0.92, 1.0, 1.0]), 0, 1)
            b0, b1, w = self.skin(V, q['bones'])
            out.append((V[F].reshape(-1, 3), N[F].reshape(-1, 3), C[F].reshape(-1, 3), em[F].reshape(-1), b0[F].reshape(-1), b1[F].reshape(-1),
                        w[F].reshape(-1), np.full(F.size, q['mat'])))
        return [np.concatenate(c) for c in zip(*out)]

    def save(self, path):
        P, N, C, em, b0, b1, w, mat = self.build()
        lo, hi = P.min(0), P.max(0); y0 = lo[1]; P = P - [0, y0, 0]; size = hi - lo
        # Ombre douce au sol : dégradé radial (rouge = opacité relative).
        R, k = max(size[0], size[2]) * 0.62, 36; a = np.arange(k + 1) * 2 * np.pi / k; cx = (lo[0] + hi[0]) / 2
        ring = np.stack([cx + R * np.cos(a), np.full(k + 1, 0.005), R * np.sin(a)], 1)
        S = np.stack([np.broadcast_to([cx, 0.005, 0], (k, 3)), ring[1:], ring[:-1]], 1).reshape(-1, 3)
        n, ns = len(P) + len(S), len(S); raw = np.zeros((n, 24), np.uint8)
        raw[:, :12] = np.concatenate([P, S]).astype('<f4').view(np.uint8).reshape(n, 12)
        raw[:, 12:15] = (np.concatenate([N, np.broadcast_to([0, 1, 0], S.shape)]) * 127).round().astype(np.int8).view(np.uint8)
        sc = np.zeros(S.shape); sc[::3] = 1
        raw[:, 16:19] = (np.concatenate([C, sc]) * 255 + 0.5).astype(np.uint8)
        raw[:, 19] = np.concatenate([np.clip(em * 127, 0, 253), np.full(ns, 255)]).astype(np.uint8)
        z = np.zeros(ns)
        raw[:, 20] = np.concatenate([b0, z]); raw[:, 21] = np.concatenate([b1, z])
        raw[:, 22] = np.concatenate([(w * 255).round(), z + 255]); raw[:, 23] = np.concatenate([mat, z + 255])
        rad = max(np.linalg.norm(size) / 2, 0.9); dist = rad / np.sin(np.radians(15)) * 0.74 * 1.12
        assert len(self.bones) <= 30
        with open(path, 'wb') as f:
            f.write(struct.pack('<iiiifffiffi', MAGIC, n, n - ns, ns, size[1] / 2 * 0.92, dist, size[1], self.kind, self.eyeR, 0.3, len(self.bones)))
            for b in self.bones: f.write(struct.pack('<iiifff', b['parent'], b['role'], b['rank'], b['a'][0], b['a'][1] - y0, b['a'][2]))
            f.write(struct.pack('<i', 0)); f.write(raw.tobytes())
        return len(P) // 3, size
