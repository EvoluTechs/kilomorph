"""Description des compagnons importés : repères (coordonnées de prep.py : y en haut,
regard vers +z, gauche du personnage en +x), os, régions du maillage.

Genres : 1 quadrupède, 3 bipède, 4 flottant (fantôme, nuage), 5 dandineur (pieds sans
jambes). Rang des bras : pair = gauche, impair = droite ; 0-1 libre, 2-3 lanterne
(pendule), 4-5 tient un objet (bras peu mobile).
"""
import numpy as np
from rig import ss, ROOT, SPINE, CHEST, NECK, HEAD, TAIL, LEG_UP, LEG_LOW, WING_L, WING_R, FOOT, ARM_UP, ARM_LOW, HAND

X = lambda P: P[:, 0]
Y = lambda P: P[:, 1]
Z = lambda P: P[:, 2]


def trunk(J, x, z, ys, top):
    """Bassin, colonne, poitrail, cou, tête à la verticale de (x, z)."""
    for k, y in zip(['root', 'spine', 'chest', 'neck', 'head'], ys):
        J[k] = (x, y, z)
    J['headTop'] = (x, top, z)
    return [('root', None, ROOT, 0, 'root', 'spine'), ('spine', 'root', SPINE, 0, 'spine', 'chest'),
            ('chest', 'spine', CHEST, 0, 'chest', 'neck'), ('neck', 'chest', NECK, 0, 'neck', 'head'),
            ('head', 'neck', HEAD, 0, 'head', 'headTop')]


def leg(J, s, rank, parent, x, z, hip, knee, ankle, heel, toe, sole=0.015):
    J['hip' + s] = (x, hip, z); J['knee' + s] = (x, knee, z); J['ankle' + s] = (x, ankle, z)
    J['heel' + s] = (x, sole, heel); J['toe' + s] = (x, sole, toe)
    return [('thigh' + s, parent, LEG_UP, rank, 'hip' + s, 'knee' + s), ('shin' + s, 'thigh' + s, LEG_LOW, rank, 'knee' + s, 'ankle' + s),
            ('foot' + s, 'shin' + s, FOOT, rank, 'ankle' + s, 'toe' + s)]


def arm(J, s, rank, pts):
    for k, p in zip(['shoulder', 'elbow', 'wrist', 'tip'], pts):
        J[k + s] = p
    return [('arm' + s, 'chest', ARM_UP, rank, 'shoulder' + s, 'elbow' + s), ('fore' + s, 'arm' + s, ARM_LOW, rank, 'elbow' + s, 'wrist' + s),
            ('hand' + s, 'fore' + s, HAND, rank, 'wrist' + s, 'tip' + s)]


def tail(J, pts, parent='root'):
    for i, p in enumerate(pts):
        J[f't{i}'] = p
    return [(f'tail{i}', parent if i == 0 else f'tail{i - 1}', TAIL, i, f't{i}', f't{i + 1}') for i in range(len(pts) - 1)]


def foot_seg(*sides):
    return {'foot' + s: ('heel' + s, 'toe' + s) for s in sides}


def biped_chains(arms=('L', 'R'), tail_n=0):
    c = {'legL': ['thighL', 'shinL', 'footL'], 'legR': ['thighR', 'shinR', 'footR']}
    for s in arms:
        c['arm' + s] = ['arm' + s, 'fore' + s, 'hand' + s]
    if tail_n:
        c['tail'] = [f'tail{i}' for i in range(tail_n)]
    return c


MODELS = {}

# ---------- Raton laveur en peignoir, gobelet de café à la main gauche ----------
J = {}
B = trunk(J, 0.02, 0.04, [0.16, 0.30, 0.45, 0.57, 0.64], 0.84)
B += leg(J, 'L', 0, 'root', 0.09, 0.05, 0.17, 0.09, 0.035, 0.0, 0.13)
B += leg(J, 'R', 1, 'root', -0.045, 0.05, 0.17, 0.09, 0.035, 0.0, 0.13)
B += arm(J, 'L', 4, [(0.11, 0.55, 0.05), (0.17, 0.37, 0.07), (0.20, 0.42, 0.19), (0.22, 0.52, 0.24)])
B += tail(J, [(-0.02, 0.22, -0.06), (-0.08, 0.16, -0.15), (-0.15, 0.09, -0.25), (-0.25, 0.02, -0.38)])
MODELS['raton'] = dict(
    kind=3, J=J, bones=B, seg=foot_seg('L', 'R'),
    bands=[('root', 0.16), ('spine', 0.30), ('chest', 0.45), ('neck', 0.57), ('head', 0.64)],
    regions=[('legL', lambda P: (Y(P) < 0.09) & (X(P) > 0.02) & (Z(P) > -0.03)),
             ('legR', lambda P: (Y(P) < 0.09) & (X(P) <= 0.02) & (Z(P) > -0.03)),
             ('tail', lambda P: (Z(P) < -0.065) & (Y(P) < 0.32) & (X(P) < 0.06)),
             ('armL', lambda P: (X(P) > 0.12) & (Y(P) > 0.33) & (Y(P) < 0.6))],
    chains=biped_chains(arms=('L',), tail_n=3),
)

# ---------- Petite squelette en robe, qui serre un fantôme dans ses bras ----------
J = {}
B = trunk(J, 0.01, -0.02, [0.33, 0.42, 0.52, 0.64, 0.72], 1.12)
B += leg(J, 'L', 0, 'root', 0.055, -0.02, 0.33, 0.16, 0.04, -0.06, 0.09)
B += leg(J, 'R', 1, 'root', -0.035, -0.02, 0.33, 0.16, 0.04, -0.06, 0.09)
skull = lambda P: ((X(P) + 0.05) / 0.30) ** 2 + ((Y(P) - 0.92) / 0.25) ** 2 + ((Z(P) + 0.07) / 0.23) ** 2 <= 1
MODELS['squelette'] = dict(
    kind=3, J=J, bones=B, seg=foot_seg('L', 'R'),
    bands=[('root', 0.33), ('spine', 0.42), ('chest', 0.52), ('neck', 0.66), ('head', 0.74)],
    regions=[('legL', lambda P: (Y(P) < 0.25) & (X(P) > 0.01) & (X(P) < 0.11)),
             ('legR', lambda P: (Y(P) < 0.25) & (X(P) <= 0.01) & (X(P) > -0.09)),
             ('ghost', lambda P: (Y(P) > 0.40) & (Y(P) < 0.82) & (Z(P) > -0.01) & (X(P) > -0.12) & ~skull(P)),
             ('skull', lambda P: skull(P) | (Y(P) > 1.0))],
    rigid={'ghost': 'chest', 'skull': 'head'},
    chains=biped_chains(arms=()),
)

# ---------- Robot jaune à antennes ----------
J = {}
B = trunk(J, 0.0, 0.0, [0.20, 0.28, 0.37, 0.44, 0.48], 0.78)
B += leg(J, 'L', 0, 'root', 0.07, 0.0, 0.19, 0.11, 0.045, -0.04, 0.08)
B += leg(J, 'R', 1, 'root', -0.07, 0.0, 0.19, 0.11, 0.045, -0.04, 0.08)
B += arm(J, 'L', 0, [(0.155, 0.40, 0.0), (0.20, 0.29, 0.0), (0.21, 0.19, 0.0), (0.21, 0.08, 0.0)])
B += arm(J, 'R', 1, [(-0.155, 0.40, 0.0), (-0.20, 0.29, 0.0), (-0.21, 0.19, 0.0), (-0.21, 0.08, 0.0)])
MODELS['inconnu'] = dict(
    kind=3, J=J, bones=B, seg=foot_seg('L', 'R'),
    bands=[('root', 0.20), ('spine', 0.28), ('chest', 0.37), ('neck', 0.44), ('head', 0.48)],
    regions=[('legL', lambda P: (Y(P) < 0.17) & (X(P) > 0) & (X(P) < 0.14)),
             ('legR', lambda P: (Y(P) < 0.17) & (X(P) <= 0) & (X(P) > -0.14)),
             ('armL', lambda P: (X(P) > 0.15) & (Y(P) < 0.45) & (Y(P) > 0.04)),
             ('armR', lambda P: (X(P) < -0.15) & (Y(P) < 0.45) & (Y(P) > 0.04))],
    chains=biped_chains(),
)

# ---------- Taureau trapu (quadrupède) ----------
J = {}
B = trunk(J, 0.0, -0.10, [0.25, 0.27, 0.30, 0.38, 0.42], 0.45)
J['spine'] = (0.0, 0.27, -0.04); J['chest'] = (0.0, 0.30, 0.04); J['neck'] = (0.0, 0.36, 0.20)
J['head'] = (0.0, 0.40, 0.24); J['headTop'] = (0.0, 0.42, 0.40)
B += leg(J, 'L', 0, 'chest', 0.095, 0.20, 0.15, 0.085, 0.03, 0.16, 0.25, 0.01)
B += leg(J, 'R', 1, 'chest', -0.095, 0.20, 0.15, 0.085, 0.03, 0.16, 0.25, 0.01)
B += leg(J, 'BL', 2, 'root', 0.095, -0.135, 0.15, 0.085, 0.03, -0.18, -0.09, 0.01)
B += leg(J, 'BR', 3, 'root', -0.095, -0.135, 0.15, 0.085, 0.03, -0.18, -0.09, 0.01)
B += tail(J, [(0.08, 0.10, -0.21), (0.16, 0.07, -0.22), (0.24, 0.10, -0.22), (0.33, 0.19, -0.22)])
def hooves(P):
    m = np.zeros(len(P), bool)
    for x in (0.095, -0.095):
        for z in (0.205, -0.135):
            m |= np.hypot(X(P) - x, Z(P) - z) < 0.075
    return m
legzone = lambda P, front: (Y(P) < 0.10) & (np.abs(X(P)) < 0.15) & ((Z(P) > 0.1) if front else ((Z(P) < 0.0) & (Z(P) > -0.21)))
MODELS['taureau'] = dict(
    kind=1, J=J, bones=B, seg=foot_seg('L', 'R', 'BL', 'BR'), axis=2,
    drop=lambda C, T: (T[:, :, 1].max(1) < 0.007) | ((C[:, 1] < 0.012) & ~hooves(C)),
    bands=[('root', -0.12), ('spine', -0.04), ('chest', 0.04)],
    regions=[('fore', lambda P: ((Z(P) > 0.04) & (Y(P) > 0.10)) | (Y(P) > 0.46)),
             ('legL', lambda P: legzone(P, True) & (X(P) > 0)), ('legR', lambda P: legzone(P, True) & (X(P) <= 0)),
             ('legBL', lambda P: legzone(P, False) & (X(P) > 0)), ('legBR', lambda P: legzone(P, False) & (X(P) <= 0)),
             ('tail', lambda P: (X(P) > 0.12) & (Z(P) < -0.17) & (Y(P) < 0.3))],
    # Tête : tout ce qui est haut (crinière, cornes, oreilles) ou en avant (museau).
    custom={'fore': lambda P: ('head', 'chest', np.maximum(ss((Z(P) - 0.16) / 0.10) * ss((Y(P) - 0.24) / 0.10), ss((Y(P) - 0.38) / 0.08)))},
    chains={'legL': ['thighL', 'shinL', 'footL'], 'legR': ['thighR', 'shinR', 'footR'],
            'legBL': ['thighBL', 'shinBL', 'footBL'], 'legBR': ['thighBR', 'shinBR', 'footBR'],
            'tail': ['tail0', 'tail1', 'tail2']},
)

# ---------- Esprit de la forêt (assis, se dandine sur ses pieds) ----------
J = {}
B = trunk(J, -0.05, 0.0, [0.12, 0.25, 0.38, 0.48, 0.55], 0.95)
for s, r, x in (('L', 0, 0.05), ('R', 1, -0.15)):
    J['foot' + s] = (x, 0.08, 0.12); J['toe' + s] = (x, 0.08, 0.30)
    B.append(('foot' + s, 'root', FOOT, r, 'foot' + s, 'toe' + s))
MODELS['esprit'] = dict(
    kind=5, J=J, bones=B,
    bands=[('root', 0.12), ('spine', 0.25), ('chest', 0.38), ('neck', 0.48), ('head', 0.55)],
    regions=[('footL', lambda P: (Z(P) > 0.13) & (Y(P) < 0.17) & (X(P) > -0.05) & (X(P) < 0.17)),
             ('footR', lambda P: (Z(P) > 0.13) & (Y(P) < 0.17) & (X(P) <= -0.05) & (X(P) > -0.27))],
    rigid={'footL': 'footL', 'footR': 'footR'},
)

# ---------- Poupée de toile à capuche, lanterne et besace ----------
J = {}
B = trunk(J, 0.02, 0.0, [0.12, 0.25, 0.40, 0.52, 0.58], 1.0)
for s, r, x in (('L', 0, 0.11), ('R', 1, -0.07)):
    J['foot' + s] = (x, 0.085, 0.0); J['toe' + s] = (x, 0.085, 0.15)
    B.append(('foot' + s, 'root', FOOT, r, 'foot' + s, 'toe' + s))
MODELS['poupee'] = dict(
    kind=5, J=J, bones=B,
    bands=[('root', 0.12), ('spine', 0.25), ('chest', 0.40), ('neck', 0.52), ('head', 0.58)],
    regions=[('footL', lambda P: (Y(P) < 0.083) & (X(P) > 0.02) & (np.abs(X(P)) < 0.22) & (Z(P) > -0.14)),
             ('footR', lambda P: (Y(P) < 0.083) & (X(P) <= 0.02) & (np.abs(X(P)) < 0.22) & (Z(P) > -0.14))],
    rigid={'footL': 'footL', 'footR': 'footR'},
)

# ---------- Fantôme griffu (flotte, traîne de fumée) ----------
J = {}
B = trunk(J, 0.0, 0.0, [0.42, 0.52, 0.65, 0.76, 0.82], 1.0)
B += arm(J, 'L', 0, [(0.12, 0.80, 0.0), (0.22, 0.75, 0.0), (0.30, 0.64, 0.0), (0.33, 0.45, 0.0)])
B += arm(J, 'R', 1, [(-0.12, 0.80, 0.0), (-0.22, 0.75, 0.0), (-0.30, 0.64, 0.0), (-0.33, 0.45, 0.0)])
B += tail(J, [(0.0, 0.42, -0.02), (-0.02, 0.30, -0.03), (-0.04, 0.18, -0.04), (-0.08, 0.02, -0.05)])
MODELS['fantome'] = dict(
    kind=4, J=J, bones=B,
    bands=[('root', 0.42), ('spine', 0.52), ('chest', 0.65), ('neck', 0.76), ('head', 0.82)],
    regions=[('tail', lambda P: Y(P) < 0.40),
             ('armL', lambda P: (X(P) > 0.14) & (Y(P) > 0.36) & (Y(P) < 0.86)),
             ('armR', lambda P: (X(P) < -0.14) & (Y(P) > 0.36) & (Y(P) < 0.86))],
    chains={'armL': ['armL', 'foreL', 'handL'], 'armR': ['armR', 'foreR', 'handR'], 'tail': ['tail0', 'tail1', 'tail2']},
)

# ---------- Petite faucheuse (flotte), faux et tasse ----------
J = {}
B = trunk(J, 0.0, 0.0, [0.20, 0.33, 0.46, 0.56, 0.62], 0.98)
sA, sB = np.array([-0.30, 0.12, -0.10]), np.array([0.33, 1.0, -0.32])
def scythe(P):
    ab = sB - sA; t = np.clip(((P - sA) @ ab) / (ab @ ab), 0, 1)
    d = np.linalg.norm(P - (sA + t[:, None] * ab), axis=1)
    return (d < 0.04) | ((X(P) > 0.28) & (Y(P) > 0.42)) | ((Y(P) > 0.85) & (Z(P) < -0.15))
MODELS['faucheuse'] = dict(
    kind=4, J=J, bones=B,
    bands=[('root', 0.20), ('spine', 0.33), ('chest', 0.46), ('neck', 0.56), ('head', 0.62)],
    regions=[('scythe', scythe)],
    rigid={'scythe': 'chest'},
)

# ---------- Bébé dragon sur son nuage (flotte, ailes, queue) ----------
J = {}
B = trunk(J, 0.0, 0.0, [0.30, 0.40, 0.55, 0.66, 0.72], 1.02)
J['wingL'] = (0.10, 0.66, -0.06); J['wingLtip'] = (0.45, 0.80, 0.0)
J['wingR'] = (-0.10, 0.66, -0.06); J['wingRtip'] = (-0.45, 0.80, 0.0)
B += [('wingL', 'chest', WING_L, 0, 'wingL', 'wingLtip'), ('wingR', 'chest', WING_R, 0, 'wingR', 'wingRtip')]
B += tail(J, [(0.0, 0.40, -0.12), (-0.03, 0.43, -0.24), (-0.08, 0.48, -0.35), (-0.18, 0.58, -0.47)], parent='spine')
wing = lambda P, s: (((s * X(P) > 0.2) & (Y(P) > 0.38) & (Y(P) < 0.88) & (Z(P) > -0.15)) |
                     ((s * X(P) > 0.1) & (s * X(P) <= 0.2) & (Y(P) > 0.45) & (Y(P) < 0.68) & (Z(P) < -0.03)))
MODELS['planete'] = dict(
    kind=4, J=J, bones=B,
    bands=[('root', 0.30), ('spine', 0.40), ('chest', 0.55), ('neck', 0.66), ('head', 0.72)],
    regions=[('cloud', lambda P: Y(P) < 0.335),
             ('tail', lambda P: (Z(P) < -0.16) & (Y(P) >= 0.335) & ((Y(P) < 0.52) | (Z(P) < -0.3))),
             ('wingL', lambda P: wing(P, 1)), ('wingR', lambda P: wing(P, -1))],
    rigid={'cloud': 'root', 'wingL': 'wingL', 'wingR': 'wingR'},
    chains={'tail': ['tail0', 'tail1', 'tail2']},
)
