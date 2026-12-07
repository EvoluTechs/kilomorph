"""Squelette et peau du compagnon test « Citrouille » (modèle GLB Pixabay, sans squelette).

Coordonnées d'origine du GLB (après la rotation du nœud) : y vers le haut, le
personnage regarde vers +z. Les articulations ont été relevées sur des coupes du
maillage (voir README). Chaque sommet suit au plus deux os.
"""
import numpy as np

# Rôles (identiques à export.js / Rig.kt).
ROOT, SPINE, CHEST, NECK, HEAD = 0, 1, 2, 3, 4
LEG_UP, LEG_LOW, FOOT = 13, 14, 18
ARM_UP, ARM_LOW, HAND = 19, 20, 21

V = lambda x, y, z: np.array([x, y, z], dtype=np.float64)

J = {
    'root': V(-0.05, 0.22, -0.01), 'spine': V(-0.05, 0.30, -0.02), 'chest': V(-0.05, 0.40, -0.02),
    'neck': V(-0.05, 0.48, -0.03), 'head': V(-0.05, 0.53, -0.05), 'headTop': V(-0.03, 0.95, -0.08),
    # jambe gauche (x > 0, en avant) et droite (x < 0, en arrière)
    'hipL': V(0.035, 0.21, 0.02), 'kneeL': V(0.05, 0.145, 0.08), 'ankleL': V(0.065, 0.075, 0.125), 'toeL': V(0.07, 0.12, 0.2),
    'hipR': V(-0.13, 0.21, -0.04), 'kneeR': V(-0.135, 0.13, -0.08), 'ankleR': V(-0.14, 0.045, -0.105), 'toeR': V(-0.15, 0.03, -0.05),
    # ligne médiane des chaussures (talon → pointe), pour la peau du pied
    'heelL': V(0.07, 0.06, 0.11), 'heelR': V(-0.15, 0.03, -0.15),
    # bras gauche (lanterne) et droit
    'shoulderL': V(0.02, 0.46, -0.02), 'elbowL': V(0.09, 0.475, -0.03), 'wristL': V(0.15, 0.50, 0.02), 'tipL': V(0.19, 0.51, 0.05),
    'shoulderR': V(-0.15, 0.44, -0.03), 'elbowR': V(-0.21, 0.345, -0.03), 'wristR': V(-0.25, 0.275, -0.02), 'tipR': V(-0.285, 0.21, -0.02),
}

# Os : nom, parent, rôle, rang, pivot, extrémité (pour la peau).
BONES = [
    ('root', None, ROOT, 0, 'root', 'spine'),
    ('spine', 'root', SPINE, 0, 'spine', 'chest'),
    ('chest', 'spine', CHEST, 0, 'chest', 'neck'),
    ('neck', 'chest', NECK, 0, 'neck', 'head'),
    ('head', 'neck', HEAD, 0, 'head', 'headTop'),
    ('thighL', 'root', LEG_UP, 0, 'hipL', 'kneeL'), ('shinL', 'thighL', LEG_LOW, 0, 'kneeL', 'ankleL'), ('footL', 'shinL', FOOT, 0, 'ankleL', 'toeL'),
    ('thighR', 'root', LEG_UP, 1, 'hipR', 'kneeR'), ('shinR', 'thighR', LEG_LOW, 1, 'kneeR', 'ankleR'), ('footR', 'shinR', FOOT, 1, 'ankleR', 'toeR'),
    ('armL', 'chest', ARM_UP, 0, 'shoulderL', 'elbowL'), ('foreL', 'armL', ARM_LOW, 0, 'elbowL', 'wristL'), ('handL', 'foreL', HAND, 0, 'wristL', 'tipL'),
    ('armR', 'chest', ARM_UP, 1, 'shoulderR', 'elbowR'), ('foreR', 'armR', ARM_LOW, 1, 'elbowR', 'wristR'), ('handR', 'foreR', HAND, 1, 'wristR', 'tipR'),
]
IDX = {b[0]: i for i, b in enumerate(BONES)}
CHILD = {}
for b in BONES:
    if b[1] is not None and b[1] not in CHILD: CHILD[b[1]] = b[0]
CHILD.update({'thighL': 'shinL', 'shinL': 'footL', 'thighR': 'shinR', 'shinR': 'footR',
              'armL': 'foreL', 'foreL': 'handL', 'armR': 'foreR', 'foreR': 'handR', 'neck': 'head'})
CHILD.pop('root', None); CHILD.pop('chest', None)
CHILD['root'] = 'spine'; CHILD['spine'] = 'chest'; CHILD['chest'] = 'neck'


def seg_t(P, a, b):
    ab = b - a
    t = ((P - a) @ ab) / max(1e-9, ab @ ab)
    tc = np.clip(t, 0, 1)
    d = np.linalg.norm(P - (a + tc[:, None] * ab), axis=1)
    return t, d


def ss(x):
    x = np.clip(x, 0, 1); return x * x * (3 - 2 * x)


def label(P):
    """Partie du corps de chaque sommet."""
    x, y, z = P[:, 0], P[:, 1], P[:, 2]
    head = ((x + 0.03) / 0.33) ** 2 + ((y - 0.735) / 0.27) ** 2 + ((z + 0.075) / 0.28) ** 2 <= 1.0
    head |= (y > 0.9)  # tige, mèches
    lantern = (x > 0.155) & ~head
    lab = np.full(len(P), 'torso', dtype=object)
    lab[head] = 'head'
    lab[(y > 0.49) & (y <= 0.56) & ~head & ~lantern & (x > -0.17) & (x < 0.07)] = 'neck'
    lab[lantern] = 'handL'
    armL = ~head & ~lantern & (x > 0.045) & (y > 0.42) & (y < 0.56)
    lab[armL] = 'armLchain'
    armR = ~head & (x < -0.155) & (y > 0.18) & (y < 0.5) & ((x < -0.195) | (y > 0.34))
    lab[armR] = 'armRchain'
    legs = (y < 0.215) & ~armR
    lab[legs & (x >= -0.05)] = 'legLchain'
    lab[legs & (x < -0.05)] = 'legRchain'
    return lab


def weights(P):
    lab = label(P)
    n = len(P)
    b0 = np.zeros(n, int); b1 = np.zeros(n, int); w0 = np.ones(n)
    def chain(mask, names, tau=0.22):
        idx = np.where(mask)[0]
        Q = P[idx]
        ts, ds = [], []
        for nm in names:
            b = BONES[IDX[nm]]
            a = J['heel' + nm[-1]] if nm.startswith('foot') else J[b[4]]
            t, d = seg_t(Q, a, J[b[5]])
            ts.append(t); ds.append(d)
        ds = np.array(ds); ts = np.array(ts)
        best = np.argmin(ds, axis=0)
        for k, i in enumerate(idx):
            j = best[k]; t = ts[j, k]
            own = IDX[names[j]]
            if names[j].startswith('foot'):
                b0[i] = b1[i] = own; w0[i] = 1.0
            elif j > 0 and t < tau:
                b0[i] = own; b1[i] = IDX[names[j - 1]]; w0[i] = 0.5 + 0.5 * ss(t / tau)
            elif j < len(names) - 1 and t > 1 - tau:
                b0[i] = own; b1[i] = IDX[names[j + 1]]; w0[i] = 0.5 + 0.5 * ss((1 - t) / tau)
            else:
                b0[i] = b1[i] = own; w0[i] = 1.0
        return best
    chain(lab == 'legLchain', ['thighL', 'shinL', 'footL'])
    chain(lab == 'legRchain', ['thighR', 'shinR', 'footR'])
    chain(lab == 'armLchain', ['armL', 'foreL', 'handL'])
    chain(lab == 'armRchain', ['armR', 'foreR', 'handR'])
    m = lab == 'handL'; b0[m] = b1[m] = IDX['handL']
    m = lab == 'head'; b0[m] = b1[m] = IDX['head']
    m = lab == 'neck'; b0[m] = IDX['neck']; b1[m] = IDX['head']; w0[m] = 1 - ss((P[m, 1] - 0.50) / 0.06) * 0.6
    # Tronc : bassin, milieu, poitrail ; le haut des cuisses se fond dans le bassin.
    m = np.where(lab == 'torso')[0]
    y = P[m, 1]
    for i, yy in zip(m, y):
        if yy < 0.26:
            b0[i] = b1[i] = IDX['root']
        elif yy < 0.33:
            b0[i] = IDX['root']; b1[i] = IDX['spine']; w0[i] = 1 - ss((yy - 0.26) / 0.07)
        elif yy < 0.40:
            b0[i] = IDX['spine']; b1[i] = IDX['chest']; w0[i] = 1 - ss((yy - 0.33) / 0.07)
        else:
            b0[i] = b1[i] = IDX['chest']
    # Haut des cuisses : mélange avec le bassin.
    for side in 'LR':
        m = np.where((b0 == IDX['thigh' + side]) & (P[:, 1] > 0.17))[0]
        for i in m:
            u = ss((P[i, 1] - 0.17) / 0.05)
            b1[i] = IDX['root']; w0[i] = 1 - 0.5 * u
    return lab, b0, b1, w0


# ---------- Pose neutre ----------
# Le modèle d'origine est figé en pleine foulée. On le remet debout (chevilles sous les
# hanches, semelles à plat) avec la même peau, pour que les animations partent d'un
# repos neutre, comme les autres compagnons.

def rot_x(a):
    c, s = np.cos(a), np.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def ang(v):
    """Angle d'un vecteur dans le plan (z vers l'avant, y vers le haut)."""
    return np.arctan2(v[1], v[2])


def two_bone(H, K, A, T, knee_forward=True):
    """Angles (autour de x) de la cuisse et de la jambe pour amener la cheville en T."""
    l1 = np.linalg.norm((K - H)[1:]); l2 = np.linalg.norm((A - K)[1:])
    d = T - H
    D = np.clip(np.hypot(d[1], d[2]), abs(l1 - l2) + 1e-4, (l1 + l2) * 0.999)
    phi = np.arctan2(d[1], d[2])
    al = np.arccos(np.clip((l1 * l1 + D * D - l2 * l2) / (2 * l1 * D), -1, 1))
    thU = phi + (al if knee_forward else -al)  # genou vers l'avant (+z)
    Kn = np.array([0, H[1] + l1 * np.sin(thU), H[2] + l1 * np.cos(thU)])
    Pn = np.array([0, H[1] + D * np.sin(phi), H[2] + D * np.cos(phi)])
    thL = np.arctan2(Pn[1] - Kn[1], Pn[2] - Kn[2])
    a0 = ang(K - H); a1 = ang(A - K)
    # Rx(a) tourne (z, y) dans le sens où l'angle atan2(y, z) diminue.
    up = -(thU - a0); low = -(thL - a1) - up
    return up, low


def bake(P, N, b0, b1, w0, targets, foot_angles):
    """Déforme le maillage vers la pose neutre. Renvoie positions, normales et pivots posés."""
    R = {b[0]: np.eye(3) for b in BONES}
    for side in 'LR':
        H, K, A = J['hip' + side], J['knee' + side], J['ankle' + side]
        up, low = two_bone(H, K, A, targets[side])
        R['thigh' + side] = rot_x(up); R['shin' + side] = rot_x(low); R['foot' + side] = rot_x(foot_angles[side] - up - low)
    W = {}
    for b in BONES:
        name, parent, _, _, piv, _ = b
        p = J[piv]
        loc = np.eye(4); loc[:3, :3] = R[name]; loc[:3, 3] = p - R[name] @ p
        W[name] = W[parent] @ loc if parent else loc
    Wl = [W[b[0]] for b in BONES]
    M0 = np.stack([Wl[i] for i in b0]); M1 = np.stack([Wl[i] for i in b1])
    Ph = np.c_[P, np.ones(len(P))]
    P2 = (np.einsum('nij,nj->ni', M0, Ph) * w0[:, None] + np.einsum('nij,nj->ni', M1, Ph) * (1 - w0[:, None]))[:, :3]
    N2 = np.einsum('nij,nj->ni', M0[:, :3, :3], N) * w0[:, None] + np.einsum('nij,nj->ni', M1[:, :3, :3], N) * (1 - w0[:, None])
    N2 /= np.maximum(1e-9, np.linalg.norm(N2, axis=1))[:, None]
    piv = {b[0]: (W[b[0]] @ np.r_[J[b[4]], 1])[:3] for b in BONES}
    return P2, N2, piv
