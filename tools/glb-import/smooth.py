"""Affinage des personnages rigués (coureurs) : soudure des sommets, subdivision de Loop
(arêtes vives conservées), normales lissées par groupes et occlusion ambiante cuite dans
les couleurs.

Les attributs « linéaires » (poids de peau par os) sont interpolés sur les nouveaux
sommets ; les positions suivent les masques de Loop, ce qui arrondit le maillage low-poly
sans toucher aux arêtes franches (semelles, bords de vêtements raides, mèches).
"""
import numpy as np


def weld(P, F, tol=1e-5):
    """Fusionne les sommets confondus. Renvoie (positions, faces, index d'origine -> soudé)."""
    key = np.round(P / tol).astype(np.int64)
    _, first, inv = np.unique(key, axis=0, return_index=True, return_inverse=True)
    inv = inv.reshape(-1)
    return P[first], inv[F], inv, first


def face_normals(P, F):
    n = np.cross(P[F[:, 1]] - P[F[:, 0]], P[F[:, 2]] - P[F[:, 0]])
    return n / (np.linalg.norm(n, axis=1, keepdims=True) + 1e-12)


def _edges(F):
    m = len(F)
    E = np.concatenate([F[:, [0, 1]], F[:, [1, 2]], F[:, [2, 0]]])  # arête k du triangle f : ligne k * m + f
    opp = np.concatenate([F[:, 2], F[:, 0], F[:, 1]])
    Es = np.sort(E, 1)
    ue, einv, cnt = np.unique(Es, axis=0, return_inverse=True, return_counts=True)
    return ue, einv.reshape(-1), cnt, opp, np.tile(np.arange(m), 3)


def loop(P, F, A, crease_deg=55.0, sharp=None):
    """Une passe de subdivision de Loop. A : attributs interpolés linéairement (n, k).
    sharp(edge_faces_a, edge_faces_b) -> bool optionnel : arêtes forcées vives (ex. limites
    de matériaux qui doivent rester nettes). Renvoie (P, F, A, parent face)."""
    n, m = len(P), len(F)
    ue, einv, cnt, opp, fidx = _edges(F)
    ne = len(ue)
    fn = face_normals(P, F)
    # Les deux triangles de chaque arête intérieure.
    order = np.argsort(einv, kind='stable')
    start = np.concatenate([[0], np.cumsum(cnt)[:-1]])
    o1 = order[start]
    o2 = order[np.minimum(start + 1, len(order) - 1)]
    two = cnt == 2
    f1, f2 = fidx[o1], fidx[o2]
    crease = ~two | ((fn[f1] * fn[f2]).sum(1) < np.cos(np.radians(crease_deg)))
    if sharp is not None:
        crease |= two & sharp(f1, f2)
    a, b = ue[:, 0], ue[:, 1]
    ep = np.where(crease[:, None], (P[a] + P[b]) / 2,
                  3 / 8 * (P[a] + P[b]) + 1 / 8 * (P[opp[o1]] + P[opp[o2]]))
    ea = (A[a] + A[b]) / 2
    # Sommets d'origine.
    val = np.zeros(n); nsum = np.zeros((n, 3))
    np.add.at(val, a, 1); np.add.at(val, b, 1)
    np.add.at(nsum, a, P[b]); np.add.at(nsum, b, P[a])
    cval = np.zeros(n); csum = np.zeros((n, 3))
    ca, cb = a[crease], b[crease]
    np.add.at(cval, ca, 1); np.add.at(cval, cb, 1)
    np.add.at(csum, ca, P[cb]); np.add.at(csum, cb, P[ca])
    beta = np.where(val > 3, 3 / (8 * np.maximum(val, 1)), 3 / 16)
    vp = (1 - val * beta)[:, None] * P + beta[:, None] * nsum
    vp = np.where((cval == 2)[:, None], 0.75 * P + csum / 8, vp)
    vp = np.where(((cval == 1) | (cval > 2))[:, None], P, vp)
    P2 = np.concatenate([vp, ep])
    A2 = np.concatenate([A, ea])
    e = (n + einv).reshape(3, m)  # e[0] : arête 01, e[1] : 12, e[2] : 20
    v0, v1, v2 = F[:, 0], F[:, 1], F[:, 2]
    F2 = np.concatenate([np.stack([v0, e[0], e[2]], 1), np.stack([v1, e[1], e[0]], 1),
                         np.stack([v2, e[2], e[1]], 1), np.stack([e[0], e[1], e[2]], 1)])
    parent = np.tile(np.arange(m), 4)
    return P2, F2, A2, parent


def corner_normals(P, F, smooth_deg=50.0):
    """Normale par coin de triangle : moyenne (pondérée par l'angle) des triangles voisins
    dont l'orientation diffère de moins de smooth_deg. Renvoie (m, 3, 3)."""
    m = len(F)
    fn = face_normals(P, F)
    c_v = F.reshape(-1)
    c_f = np.repeat(np.arange(m), 3)
    # Angle de chaque coin.
    p0, p1, p2 = P[F[:, 0]], P[F[:, 1]], P[F[:, 2]]
    def ang(o, u, v):
        x = u - o; y = v - o
        c = (x * y).sum(1) / (np.linalg.norm(x, axis=1) * np.linalg.norm(y, axis=1) + 1e-12)
        return np.arccos(np.clip(c, -1, 1))
    c_a = np.stack([ang(p0, p1, p2), ang(p1, p2, p0), ang(p2, p0, p1)], 1).reshape(-1)
    order = np.argsort(c_v, kind='stable')
    sv = c_v[order]
    _, gstart, gsize = np.unique(sv, return_index=True, return_counts=True)
    gs_of = np.repeat(gstart, gsize)  # début du groupe de chaque coin trié
    k_of = np.repeat(gsize, gsize)
    total = k_of.sum()
    ci = np.repeat(np.arange(len(sv)), k_of)
    off = np.arange(total) - np.repeat(np.cumsum(k_of) - k_of, k_of)
    cj = gs_of[ci] + off
    A_, B_ = order[ci], order[cj]
    fa, fb = c_f[A_], c_f[B_]
    ok = (fn[fa] * fn[fb]).sum(1) > np.cos(np.radians(smooth_deg))
    acc = np.zeros((3 * m, 3))
    np.add.at(acc, A_[ok], fn[fb[ok]] * c_a[B_[ok]][:, None])
    acc /= np.linalg.norm(acc, axis=1, keepdims=True) + 1e-12
    return acc.reshape(m, 3, 3)


def ambient_occlusion(pos, nor, rays=40, dist=0.22, seed=7):
    """Occlusion ambiante par sommet d'une soupe de triangles (pos, nor : (3m, 3)), par
    lancer de rayons (embree via trimesh). Renvoie la part de ciel visible (0..1)."""
    import trimesh
    tri = np.arange(len(pos)).reshape(-1, 3)
    mesh = trimesh.Trimesh(vertices=pos, faces=tri, process=False)
    # Sommets confondus (même position, même normale) : un seul calcul.
    key = np.round(np.concatenate([pos / 1e-4, nor * 50], 1)).astype(np.int64)
    _, first, inv = np.unique(key, axis=0, return_index=True, return_inverse=True)
    inv = inv.reshape(-1)
    o = pos[first]; nn = nor[first]
    rng = np.random.default_rng(seed)
    # Directions en cosinus autour de la normale (base locale par sommet).
    t = np.where(np.abs(nn[:, 1:2]) < 0.9, np.array([[0, 1, 0]]), np.array([[1, 0, 0]]))
    u = np.cross(nn, t); u /= np.linalg.norm(u, axis=1, keepdims=True)
    v = np.cross(nn, u)
    occ = np.zeros(len(o))
    for k in range(rays):
        r1, r2 = rng.random(len(o)), rng.random(len(o))
        r = np.sqrt(r1); ph = 2 * np.pi * r2
        d = u * (r * np.cos(ph))[:, None] + v * (r * np.sin(ph))[:, None] + nn * np.sqrt(1 - r1)[:, None]
        org = o + nn * 2e-3
        loc, ri, _ = mesh.ray.intersects_location(org, d, multiple_hits=False)
        if len(ri):
            dd = np.linalg.norm(loc - org[ri], axis=1)
            w = np.clip(1 - dd / dist, 0, 1)
            np.add.at(occ, ri, w)
    vis = 1 - occ / rays
    return vis[inv]
