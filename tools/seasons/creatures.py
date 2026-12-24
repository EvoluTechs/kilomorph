"""Les compagnons de saison, dessins originaux : un renard polaire (hiver), une lapine fleurie
(printemps), un lionceau soleil (été) et un écureuil à queue d'érable (automne).

    pip install numpy scikit-image
    python3 creatures.py [boreal petale solal noisette]   # écrit app/src/main/assets/models/<id>.kmm
"""
import os
import sys

import numpy as np

from sculpt import *

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../app/src/main/assets/models')
X, Y, Z = (lambda p: p[:, 0]), (lambda p: p[:, 1]), (lambda p: p[:, 2])
SIDES = (('L', 0, -1), ('R', 1, 1))  # gauche en -z


def sym(p):
    """Replie les deux moitiés du corps sur la droite."""
    q = p.copy(); q[:, 2] = np.abs(q[:, 2]); return q


# ---------- Morceaux communs ----------
def biped(c, arms=(0, 1)):
    """Squelette du bipède : tronc, jambes, bras ; hauteur de tête à 0,56. arms : rang des bras (voir Rig.kt)."""
    c.bone('root', None, ROOT, 0, (0, .25, 0), (0, .30, 0), .11)
    c.bone('spine', 'root', SPINE, 0, (0, .32, 0), (0, .37, 0), .12)
    c.bone('chest', 'spine', CHEST, 0, (0, .41, 0), (0, .47, 0), .11)
    c.bone('neck', 'chest', NECK, 0, (0, .515, 0), (0, .54, 0), .08)
    c.bone('head', 'neck', HEAD, 0, (0, .56, 0), (.01, .74, 0), .20)
    for s, r, z in SIDES:
        c.bone('thigh' + s, 'root', LEG_UP, r, (0, .235, .068 * z), (.014, .14, .072 * z), .055)
        c.bone('shin' + s, 'thigh' + s, LEG_LOW, r, (.014, .14, .072 * z), (-.006, .055, .074 * z), .045)
        c.bone('foot' + s, 'shin' + s, FOOT, r, (-.006, .055, .074 * z), (.07, .03, .078 * z), .035)
    for (s, r, z), rank in zip(SIDES, arms):
        el, wr = ((.0, .375, .172), (.018, .285, .19)) if rank < 2 else ((.035, .36, .17), (.13, .385, .118))
        el, wr = np.array(el) * [1, 1, z], np.array(wr) * [1, 1, z]
        c.bone('arm' + s, 'chest', ARM_UP, rank, (0, .465, .105 * z), el, .045)
        c.bone('fore' + s, 'arm' + s, ARM_LOW, rank, el, wr, .038)
        c.bone('hand' + s, 'fore' + s, HAND, rank, wr, wr + (wr - el) * .4, .04)


def biped_flesh(c, arms=(0, 1), belly=1.0):
    """Chair du bipède, sans la tête : distance signée, fondue aux articulations."""
    def f(p):
        q = sym(p)
        d = join(.07, ell(p, (0, .315, 0), (.125 * belly, .125, .135 * belly)), ell(p, (0, .42, 0), (.1, .11, .112)))
        d = join(.05, d, cone(p, (0, .46, 0), (.005, .62, 0), .072, .08))
        leg = tube(q, [(0, .235, .068), (.014, .14, .072), (-.004, .06, .074)], (.068, .054, .043), .03)
        leg = join(.035, leg, ell(q, (.034, .036, .079), (.078, .036, .048)))
        d = join(.045, d, leg)
        for (s, r, z), rank in zip(SIDES, arms):
            b = c.bones[c.index['arm' + s]]; e = c.bones[c.index['fore' + s]]
            a = tube(p, [b['a'], b['b'], e['b']], (.05, .041, .036), .02)
            d = join(.03, d, join(.02, a, ell(p, e['b'] + (e['b'] - e['a']) * .16, (.044,) * 3)))
        return d
    return f


BODY = ['root', 'spine', 'chest', 'neck', 'head', 'thighL', 'shinL', 'footL', 'thighR', 'shinR', 'footR',
        'armL', 'foreL', 'handL', 'armR', 'foreR', 'handR']


belly = lambda p: step(1.12, .88, np.hypot((Y(p) - .345) / .150, Z(p) / .088)) * step(.0, .05, X(p))


def eyes(c, at, r, iris, head='head', yaw=.42, lid=None):
    """Grands yeux brillants posés sur la tête : iris, pupille, deux reflets. Ils clignent (os EYE)."""
    for (s, _, z), role in zip(SIDES, (EYE_L, EYE_R)):
        o = np.array(at) * [1, 1, z]; R = rot(yaw=-yaw * z)
        c.bone('eye' + s, head, role, 0, o, o + [.01, 0, 0], .01)
        fwd = R[:, 0]; rr = np.array([.45, 1.0, .80]) * r

        def col(p, o=o, R=R):
            q = (p - o) @ R / r
            rad = np.hypot(q[:, 1] * .92, q[:, 2] * 1.12)
            k = mix(ramp(q[:, 1], (-.9, iris[1]), (.5, iris[0])), 0x15110F, step(.56, .46, rad))
            k = mix(k, 0x1B1512, step(.76, .86, rad))
            return k
        box = lambda o, e: (o - e, o + e)
        c.part(lambda p, o=o, R=R, rr=rr: ell(p, o, rr, R), col, box(o, r * 1.2), r / 8, 'eye' + s, mat=250, ao=False)
        for dy, dz, k in ((.36, -.26, .27), (-.38, .26, .13)):
            g = o + R @ np.array([.45 * np.sqrt(max(0, 1 - dy ** 2 - (dz / .8) ** 2)) * r, dy * r, dz * r])
            c.part(lambda p, g=g, k=k, R=R: ell(p, g, np.array([.35, 1, 1]) * k * r, R), 0xFFFFFF, box(g, k * r * 1.3), k * r / 4, 'eye' + s, mat=60, em=.5, ao=False)


def mouth(c, at, w, head='head'):
    """Petite bouche ouverte, qui sourit plus ou moins (os MOUTH)."""
    o = np.array(at, float)
    c.bone('mouth', head, MOUTH, 0, o, o + [.01, 0, 0], .01)
    f = lambda p: ell(p, o, (.016, .024, w))
    col = lambda p: mix(0x6B1F24, 0xE8707A, step(o[1] - .004, o[1] - .016, Y(p)))
    c.part(f, col, (o - [.035, .05, w * 1.3], o + [.035, .045, w * 1.3]), .004, 'mouth', mat=60, ao=False)


def nose(c, at, r, col, head='head'):
    o = np.array(at, float)
    f = lambda p: join(.02, ell(p, o, np.array([.75, .62, 1]) * r), ell(p, o - [.004, r * .45, 0], np.array([.55, .6, .5]) * r))
    c.part(f, col, (o - r * 1.5, o + r * 1.5), r / 7, head, mat=235, ao=False)


def flower(c, at, r, R, bone, petals=0xFFFFFF, heart=0xFFC93C, n=6, tip=None):
    """Fleur dont le cœur regarde selon l'axe x du repère R."""
    o = np.array(at, float)

    def f(p):
        q = (p - o) @ R; a = np.arctan2(q[:, 2], q[:, 1]); w = 2 * np.pi / n
        a = (a + w / 2) % w - w / 2; m = np.hypot(q[:, 1], q[:, 2])
        return ell(np.stack([q[:, 0] - m * .22, m * np.cos(a), m * np.sin(a)], 1), (0, r * .58, 0), (r * .16, r * .46, r * .33))
    col = lambda p: ramp(np.linalg.norm(p - o, axis=1) / r, (.35, petals), (1, tip if tip is not None else petals))
    c.part(f, col, (o - r * 1.25, o + r * 1.25), r / 13, bone, mat=50)
    g = o + R[:, 0] * r * .07
    c.part(lambda p: ell(p, g, np.array([.7, 1, 1]) * r * .27, R), heart, (g - r * .4, g + r * .4), r / 16, bone, mat=40, em=.06)


def leaf_shape(p, o, R, length, width, thick=.012, bend=.0):
    """Feuille ou pétale : pointe selon y du repère R, à plat face à x."""
    q = (p - np.array(o)) @ R; t = np.clip(q[:, 1] / length, 0, 1)
    q = q - np.stack([bend * t * t, np.zeros(len(q)), np.zeros(len(q))], 1)
    half = width * np.sin(np.pi * np.clip(t, 0, 1) ** .75) ** .8 + 1e-4
    d2 = np.maximum(np.abs(q[:, 2]) - half, np.maximum(-q[:, 1], q[:, 1] - length)) * .72
    w = np.maximum(d2 + thick, 0); y = np.abs(q[:, 0])
    return np.where(d2 + thick > 0, np.hypot(w, y), y) * .85 - thick * .9


def collar(c, y, r, n, make, bone='chest'):
    for i in range(n): make(i, 2 * np.pi * (i + .5) / n)


def scarf(c, o, R, rad, col, bone, fat=.032, end=None):
    """Écharpe : un gros anneau, un nœud et un pan qui tombe."""
    o = np.array(o, float)

    def f(p):
        q = (p - o) @ R; a = np.arctan2(q[:, 2], q[:, 0])
        y = q[:, 1] + .008 * np.sin(2 * a + 1)
        return np.hypot(np.hypot(q[:, 0] / rad[0], q[:, 2] / rad[1]) * min(rad) - min(rad), y * .8) * .9 - fat * (1 + .05 * np.sin(a * 9))
    e = max(rad) + fat * 1.6
    c.part(f, col, (o - e, o + e), .0125, bone, mat=16)
    if end is not None:
        P = np.array(end, float); A, B = P[0], P[-1]

        def g(p):
            d = 1e9 * np.ones(len(p))
            for a, b in zip(P[:-1], P[1:]):
                ab = b - a; t = np.clip((p - a) @ ab / (ab @ ab), 0, 1); q = p - a - t[:, None] * ab
                d = np.minimum(d, np.hypot(np.maximum(np.abs(q[:, 2]) - .026, 0), np.hypot(q[:, 0], q[:, 1])) - .012)
            return np.minimum(d, ell(p, A, (.03, .036, .036)))
        c.part(g, col, (P.min(0) - .06, P.max(0) + .06), .008, bone, mat=16)


# ---------- Hiver : Boréal, renard polaire à la queue d'aurore ----------
def boreal():
    c = Creature(1, eyeR=.045)
    c.bone('root', None, ROOT, 0, (-.13, .30, 0), (-.10, .31, 0), .12)
    c.bone('spine', 'root', SPINE, 0, (-.05, .31, 0), (.0, .32, 0), .12)
    c.bone('chest', 'spine', CHEST, 0, (.05, .33, 0), (.12, .34, 0), .12)
    c.bone('neck', 'chest', NECK, 0, (.14, .41, 0), (.17, .46, 0), .08)
    c.bone('head', 'neck', HEAD, 0, (.18, .49, 0), (.22, .60, 0), .17)
    for s, r, z in SIDES:
        c.bone('thigh' + s, 'chest', LEG_UP, r, (.115, .27, .075 * z), (.105, .155, .08 * z), .055)
        c.bone('shin' + s, 'thigh' + s, LEG_LOW, r, (.105, .155, .08 * z), (.115, .05, .08 * z), .042)
        c.bone('foot' + s, 'shin' + s, FOOT, r, (.115, .05, .08 * z), (.165, .025, .08 * z), .035)
    for s, r, z in SIDES:
        c.bone('thighB' + s, 'root', LEG_UP, r + 2, (-.14, .27, .08 * z), (-.125, .16, .088 * z), .07)
        c.bone('shinB' + s, 'thighB' + s, LEG_LOW, r + 2, (-.125, .16, .088 * z), (-.155, .05, .086 * z), .042)
        c.bone('footB' + s, 'shinB' + s, FOOT, r + 2, (-.155, .05, .086 * z), (-.10, .025, .086 * z), .035)
    T = [(-.22, .33, 0), (-.34, .37, 0), (-.45, .48, 0), (-.50, .63, 0), (-.46, .79, 0)]
    for i in range(3): c.bone(f'tail{i}', 'root' if i == 0 else f'tail{i - 1}', TAIL, i, T[i], T[i + 1] if i < 2 else T[4], .10)
    H = np.array([.215, .60, 0])

    def body(p):
        q = sym(p)
        d = join(.08, ell(p, (-.10, .315, 0), (.16, .118, .115)), ell(p, (.075, .325, 0), (.14, .13, .115)))
        d = join(.06, d, cone(p, (.10, .36, 0), (.185, .50, 0), .105, .09))
        # Plastron en pointe, touffes du poitrail.
        d = join(.03, d, cone(p, (.175, .40, 0), (.215, .285, 0), .062, .010), cone(q, (.155, .39, .045), (.19, .29, .06), .05, .008))
        d = join(.045, d, tube(q, [(.115, .27, .075), (.105, .155, .08), (.115, .06, .08)], (.062, .046, .040)), ell(q, (.137, .033, .08), (.062, .034, .046)))
        d = join(.05, d, tube(q, [(-.14, .26, .08), (-.125, .165, .088), (-.153, .06, .086)], (.088, .055, .038)), ell(q, (-.128, .033, .086), (.062, .034, .046)))
        # Tête : crâne rond, joues en pointe, museau fin.
        d = join(.05, d, ell(p, H, (.155, .145, .172)))
        d = join(.045, d, cone(q, H + [.0, -.05, .10], H + [-.045, -.088, .232], .080, .012))
        d = join(.05, d, cone(p, H + [.10, -.045, 0], H + [.215, -.058, 0], .078, .032))
        # Oreilles : cônes aplatis, creusés devant.
        e = cone((q - (H + [-.03, .09, .098])) * [1.5, 1, 1], (0, 0, 0), (0, .185, .052), .078, .012)
        d = join(.035, d, e)
        return carve(.02, d, ell(q, H + [.024, .165, .118], (.034, .082, .040), rot(roll=.26)))

    def fur(p):
        q = sym(p); k = np.broadcast_to(rgb(0xF4F8FC), p.shape).copy()
        k = mix(k, 0xC3D7EC, step(.30, .44, Y(p)) * step(.13, .02, X(p)) * .75)               # dos bleuté
        k = mix(k, 0x47607F, step(.115, .065, Y(p)))                                        # chaussettes
        h = p - H; hq = q - H
        k = mix(k, 0xB9D0E8, step(.05, .13, h[:, 1]) * step(-.02, .06, .17 - hq[:, 2]) * step(.6, .75, Y(p) + .2) * .8)
        ear = step(.12, .17, h[:, 1])
        k = mix(k, 0x9FBEDD, ear); k = mix(k, 0x47607F, step(.215, .25, h[:, 1]))
        inner = step(.010, -.004, ell(q, H + [.024, .165, .118], (.034, .082, .040), rot(roll=.26)))
        k = mix(k, 0xF6B7C4, inner)
        blush = step(.055, .02, np.linalg.norm(q - (H + [.115, -.052, .108]), axis=1))
        return mix(k, 0xF7B9C8, blush * .55)
    names = [b['name'] for b in c.bones if not b['name'].startswith('tail')]
    c.part(body, fur, ((-.33, -.02, -.30), (.47, .97, .30)), .0140, names, mat=30)

    P = spline(T, 4); t = np.linspace(0, 1, len(P)); rad = .036 + .098 * np.sin(np.pi * t ** 1.05) ** .9 * (1 - .35 * t)

    def tail(p):
        d = tube(p, P, rad, .05)
        a = np.arctan2(Z(p), Y(p) - .55)
        for i, (k, z) in enumerate(((7, .07), (9, -.075), (11, .06), (12, -.05), (13, .03))):  # mèches
            b = P[k] + [-.02, .0, z]; d = join(.035, d, cone(p, b, b + [-.05 + .01 * i, .085, z * .75], .045, .006))
        return join(.03, d, cone(p, P[-2], P[-1] + [.05, .055, 0], .055, .006))

    def way(p):
        Q = spline(T, 40); i = np.concatenate([np.argmin(((c[:, None] - Q[None]) ** 2).sum(2), 1) for c in np.array_split(p, 40)])
        return i / (len(Q) - 1) + .07 * np.sin(Z(p) * 26 + Y(p) * 14)
    aurora = lambda p: ramp(way(p), (.10, 0xEAF3FB), (.34, 0xA8F0DC), (.55, 0x3FD9B4), (.76, 0x4C9BEA), (1, 0x9A5CE6))
    c.part(tail, aurora, ((-.75, .20, -.26), (-.10, 1.0, .26)), .0150, ['root', 'tail0', 'tail1', 'tail2'], mat=30, em=lambda p: .24 * step(.3, .75, way(p)))
    eyes(c, H + [.117, .012, .083], .047, (0x2E9FC9, 0x9FF0E4), yaw=.50)
    nose(c, H + [.243, -.045, 0], .024, 0x1E2733)
    mouth(c, H + [.150, -.106, 0], .024)
    red = lambda p: mix(0x2B3F8F, 0x7CE0D0, (np.sin(np.arctan2(Z(p), X(p) - .15) * 7) > .55) * 1.0)
    scarf(c, (.145, .435, 0), rot(pitch=-.62), (.125, .125), red, 'neck', .030, end=[(.225, .385, .075), (.245, .31, .098), (.235, .235, .108)])
    return c


# ---------- Printemps : Pétale, lapine aux oreilles en pétales ----------
def petale():
    c = Creature(3, eyeR=.05); biped(c); H = np.array([.015, .705, 0])
    ears = {}
    for s, r, z in SIDES:
        R = rot(roll=.20 * z, pitch=.10); o = H + np.array([-.02, .135, .078 * z]); ears[s] = (o, R)
        c.bone('ear' + s, 'head', WING_R if s == 'L' else WING_L, 0, o, o + R[:, 1] * .3, .04)
    flesh = biped_flesh(c, belly=1.0)

    def body(p):
        q = sym(p); d = flesh(p)
        d = join(.05, d, ell(p, H, (.172, .165, .188)))
        d = join(.05, d, ell(q, H + [.075, -.062, .085], (.085, .068, .085)))          # joues
        d = join(.03, d, ell(q, H + [.158, -.052, .024], (.036, .030, .034)))          # babines
        d = join(.03, d, cone(p, (-.115, .30, 0), (-.15, .315, 0), .05, .055))         # queue pompon
        for a in range(7): d = join(.02, d, ell(p, np.array([-.155, .315, 0]) + .035 * np.array([-.5, np.sin(a * .9), np.cos(a * .9)]), (.034,) * 3))
        return d

    def fur(p):
        q = sym(p); k = np.broadcast_to(rgb(0xFBE9E4), p.shape).copy()
        k = mix(k, 0xFFFDFA, belly(p))
        k = mix(k, 0xFFFFFF, step(-.10, -.13, X(p)) * step(.40, .36, Y(p)))
        k = mix(k, 0xF5AFC0, step(.075, .035, Y(p)))
        hand = np.minimum(np.linalg.norm(q - [.02, .27, .193], axis=1), 9); k = mix(k, 0xF5AFC0, step(.062, .042, hand))
        k = mix(k, 0xFFFFFF, step(.075, .04, np.linalg.norm(q - (H + [.165, -.058, .012]), axis=1)))
        return mix(k, 0xFF8FA8, step(.052, .015, np.linalg.norm(q - (H + [.128, -.052, .122]), axis=1)) * .75)
    c.part(body, fur, ((-.24, -.02, -.26), (.24, .93, .26)), .0140, BODY, mat=30)
    for s, r, z in SIDES:
        o, R = ears[s]
        f = lambda p, o=o, R=R: join(.02, leaf_shape(p, o - R[:, 1] * .05, R, .42, .078, .017, -.075), cone(p, o - R[:, 1] * .05, o + R[:, 1] * .05, .036, .03))

        def col(p, o=o, R=R):
            q = (p - o) @ R; t = q[:, 1] / .37
            k = ramp(t, (0, 0xFBE9E4), (.35, 0xFBC4D2), (.75, 0xF58BAA), (1, 0xE8618C))
            face = q[:, 0] + .075 * np.clip((q[:, 1] + .05) / .42, 0, 1) ** 2
            v = step(.016, .004, np.abs(np.abs(q[:, 2]) - .03 * np.sin(np.pi * np.clip(t, 0, 1)))) * .22 + step(.010, .002, np.abs(q[:, 2])) * .35
            k = mix(k, 0xFFE3EA, step(.002, .012, face) * step(.055, .025, np.abs(q[:, 2])) * step(.98, .6, t) * .75)
            return mix(k, 0xE8618C, v * step(.0, .012, face) * step(.02, .2, t))
        c.part(f, col, (o + [-.20, -.12, -.20], o + [.12, .46, .20]), .010, ['head', 'ear' + s], mat=36)
    eyes(c, H + [.142, .012, .088], .052, (0x8A4FC0, 0xF0A6D8), yaw=.50)
    nose(c, H + [.193, -.028, 0], .017, 0xEE6C8C)
    mouth(c, H + [.166, -.082, 0], .019)
    # Corolle : pétales roses sur feuilles vertes, autour du cou.
    def ruff(n, r0, L, W, y, tilt, cols, off):
        for i in range(n):
            a = 2 * np.pi * (i + off) / n; R = rot(yaw=-a) @ rot(pitch=-tilt)
            o = np.array([r0 * np.cos(a), y, r0 * np.sin(a)]); e = L + .04
            c.part(lambda p, o=o, R=R: leaf_shape(p, o, R, L, W, .011, .02), lambda p, o=o, R=R: ramp(((p - o) @ R)[:, 1] / L, (0, cols[0]), (1, cols[1])),
                   (o - e, o + e), .0110, ['neck', 'chest'], mat=40)
    ruff(9, .055, .155, .034, .527, 1.98, (0x3E9A4E, 0x8FD16A), .5)
    ruff(9, .050, .135, .046, .537, 1.80, (0xFFD9E4, 0xF46F9A), .0)
    flower(c, H + [.03, .150, -.118], .064, rot(yaw=.75, pitch=.62), 'head', 0xFFFFFF, 0xFFC93C, 7, 0xFFE9F1)
    flower(c, H + [-.045, .165, -.06], .040, rot(yaw=.6, pitch=.95), 'head', 0xFFD75E, 0xF08A24, 5)
    return c


# ---------- Été : Solal, lionceau à la crinière de soleil ----------
def solal():
    c = Creature(3, eyeR=.05); biped(c); H = np.array([.02, .705, 0])
    T = [(-.10, .27, 0), (-.20, .25, .02), (-.28, .33, .04), (-.30, .46, .05)]
    for i in range(3): c.bone(f'tail{i}', 'root' if i == 0 else f'tail{i - 1}', TAIL, i, T[i], T[i + 1], .025)
    flesh = biped_flesh(c, belly=1.02)

    def body(p):
        q = sym(p); d = flesh(p)
        d = join(.05, d, ell(p, H, (.178, .165, .185)))
        d = join(.04, d, ell(q, H + [.06, -.065, .085], (.09, .07, .08)))
        d = join(.03, d, ell(q, H + [.158, -.058, .038], (.054, .043, .048)), ell(p, H + [.13, -.10, 0], (.045, .035, .045)))
        d = join(.02, d, ell(p, H + [.15, -.01, 0], (.045, .04, .035)))
        d = join(.02, d, ell(q, H + [-.005, .155, .125], (.036, .062, .062), rot(roll=.6)))
        return join(.02, d, tube(p, spline(T, 4), np.full(12, .022), .035))

    def fur(p):
        q = sym(p); k = np.broadcast_to(rgb(0xF7B53C), p.shape).copy()
        k = mix(k, 0xFFE7B0, belly(p))
        k = mix(k, 0xFFE7B0, step(.045, .025, Y(p)))
        k = mix(k, 0xFFF0CC, step(.085, .055, np.linalg.norm((q - (H + [.165, -.072, .030])) * [1, 1.15, 1], axis=1)))
        k = mix(k, 0xFFF0CC, step(.036, .024, np.linalg.norm((q - (H + [.150, .078, .080])) * [.6, 1.3, 1], axis=1)) * .9)
        k = mix(k, 0xE8743B, step(.042, .026, np.linalg.norm(q - (H + [.025, .165, .130]), axis=1)))
        return mix(k, 0xFF7F50, step(.045, .012, np.linalg.norm(q - (H + [.135, -.045, .118]), axis=1)) * .6)
    c.part(body, fur, ((-.36, -.02, -.27), (.26, .96, .27)), .0140, BODY + ['tail0', 'tail1', 'tail2'], mat=30)

    # Crinière : trois couronnes de flammes, du cœur orangé aux pointes jaunes.
    def flames(n, r0, L, W, x, back, off, cols, em):
        for i in range(n):
            a = 2 * np.pi * (i + off) / n; l = L * (1 + .16 * np.cos(a)) * (1.12 if i % 2 else .94)
            u = np.array([-back, np.cos(a), np.sin(a)]); u /= np.linalg.norm(u); s = np.array([0, -np.sin(a), np.cos(a)]); f = np.cross(s, u)
            if f[0] < 0: f, s = -f, -s
            R = np.stack([f, u, np.cross(f, u)], 1); o = H + np.array([x, .01 + r0 * np.cos(a) * .95, r0 * np.sin(a) * 1.05])

            def g(p, o=o, R=R, l=l, i=i):
                q = (p - o) @ R; t = np.clip(q[:, 1] / l, 0, 1); q = q.copy(); q[:, 2] -= .022 * np.sin(t * 3.4) * (1 if i % 2 else -1)
                w = W * np.sqrt(np.clip(1 - t, 0, 1)) * (1 + .35 * np.sin(np.pi * t)) + .004
                r = np.hypot(q[:, 0] * 1.75, q[:, 2]) - w
                return np.maximum(r * .5, np.maximum(-q[:, 1] - .02, q[:, 1] - l) * .8)
            c.part(g, lambda p, o=o, R=R, l=l: ramp(((p - o) @ R)[:, 1] / l, (0, cols[0]), (.5, cols[1]), (1, cols[2])),
                   (o - (l + .05), o + (l + .05)), .0180, 'head', mat=36, em=lambda p, o=o, R=R, l=l: em * step(.1, 1, ((p - o) @ R)[:, 1] / l))
    flames(13, .125, .190, .066, -.075, .30, 0, (0xE8541E, 0xF9862A, 0xFFC83A), .26)
    flames(12, .125, .145, .058, -.030, .10, .5, (0xF07A22, 0xFFA92E, 0xFFE061), .24)
    flames(10, .055, .175, .075, -.125, .95, .2, (0xD9481C, 0xEE6A24, 0xFFB133), .18)
    # Plumeau de la queue : une petite flamme.
    F = np.array(T[3])
    c.part(lambda p: join(.03, ell(p, F + [0, .035, 0], (.05, .058, .05)), cone(p, F + [0, .06, 0], F + [.012, .155, 0], .036, .005), cone(p, F + [-.02, .04, .015], F + [-.055, .115, .03], .026, .004)),
           lambda p: ramp((Y(p) - F[1]) / .15, (0, 0xE8541E), (.45, 0xFF9A2B), (1, 0xFFE061)), (F - [.11, .05, .10], F + [.09, .20, .10]), .008, 'tail2', em=.24)
    eyes(c, H + [.148, .018, .082], .050, (0x1F8F7E, 0x8FE8C0), yaw=.46)
    nose(c, H + [.208, -.026, 0], .026, 0x7A3324)
    mouth(c, H + [.168, -.112, 0], .024)
    band = lambda p: mix(0x18A7B5, 0xFFF3D0, (np.sin(np.arctan2(Z(p), X(p)) * 8) > .72) * 1.0)
    scarf(c, (.005, .522, 0), rot(pitch=-.10), (.092, .098), band, ['neck', 'chest'], .024, end=[(.105, .50, .035), (.128, .45, .055), (.128, .395, .06)])
    return c


# ---------- Automne : Noisette, écureuil à la queue en feuille d'érable ----------
MAPLE = [(0, 0), (.03, .10), (.24, .05), (.22, .13), (.47, .27), (.40, .32), (.44, .46), (.30, .43), (.26, .50), (.14, .37), (.19, .66), (.11, .62),
         (0, .86)]


def noisette():
    c = Creature(3, eyeR=.05); biped(c, arms=(4, 1)); H = np.array([.02, .70, 0])
    T = [(-.10, .26, 0), (-.215, .27, 0), (-.27, .47, 0), (-.29, .70, 0)]
    for i in range(3): c.bone(f'tail{i}', 'root' if i == 0 else f'tail{i - 1}', TAIL, i, T[i], T[i + 1], .06 if i else .03)
    flesh = biped_flesh(c, arms=(4, 1), belly=1.03)

    def body(p):
        q = sym(p); d = flesh(p)
        d = join(.05, d, ell(p, H, (.175, .158, .185)))
        d = join(.05, d, ell(q, H + [.07, -.066, .09], (.09, .072, .085)))
        d = join(.035, d, ell(p, H + [.150, -.050, 0], (.060, .044, .056)))
        d = join(.03, d, cone(q, H + [-.02, .11, .105], H + [-.035, .245, .150], .058, .012))
        d = join(.012, d, cone(q, H + [-.035, .225, .145], H + [-.06, .315, .172], .020, .007), cone(q, H + [-.03, .215, .140], H + [-.03, .30, .185], .018, .007))
        d = carve(.015, d, ell(q, H + [.035, .165, .125], (.030, .058, .026), rot(roll=.3)))
        return join(.02, d, tube(p, [T[0], T[1], (-.245, .32, 0)], (.035, .024, .02), .02))

    def fur(p):
        q = sym(p); h = q - H; k = np.broadcast_to(rgb(0xC4552A), p.shape).copy()
        cream = 0xFFEBCB
        k = mix(k, cream, belly(p))
        k = mix(k, cream, step(-.035, -.062, h[:, 1] + .25 * np.maximum(.09 - h[:, 2], 0) * -1) * step(-.02, .10, h[:, 0]) * step(.53, .56, Y(p)))
        k = mix(k, cream, step(.030, .018, np.linalg.norm((q - (H + [.148, .080, .080])) * [.5, 1.3, 1], axis=1)) * .9)
        k = mix(k, 0x6E2B18, step(.185, .235, h[:, 1]))
        k = mix(k, 0xFFD2A6, step(.006, -.004, ell(q, H + [.035, .165, .125], (.030, .058, .026), rot(roll=.3))))
        k = mix(k, 0x6E2B18, step(.075, .035, Y(p)))
        for (s, _, z) in SIDES:
            w = c.bones[c.index['fore' + s]]['b']; k = mix(k, 0x6E2B18, step(.062, .044, np.linalg.norm(p - w, axis=1)))
        return mix(k, 0xF2703D, step(.05, .015, np.linalg.norm(q - (H + [.138, -.045, .118]), axis=1)) * .55)
    c.part(body, fur, ((-.31, -.02, -.27), (.26, 1.06, .27)), .0135, BODY + ['tail0', 'tail1'], mat=30)

    # Feuille d'érable : contour à cinq lobes, bombée, nervures en relief ; ses côtés reviennent vers l'avant.
    half = np.array(MAPLE); V = np.concatenate([half, (half * [-1, 1])[1:-1][::-1]]) * .92
    O = np.array([-.245, .285, 0]); R = rot(pitch=.13)
    veins = [((0, 0), (0, .74)), ((0, .12), (.36, .27)), ((0, .12), (.17, .10)), ((0, .30), (.13, .53)), ((.18, .195), (.33, .39))]

    def flat(p):
        q = (p - O) @ R; q = q.copy(); q[:, 0] -= 1.05 * q[:, 2] ** 2 - .10 * np.sin(np.clip(q[:, 1], 0, 1) * 3.6)
        return q

    def vein(q):
        a = np.stack([np.abs(q[:, 2]), q[:, 1]], 1); d = np.full(len(q), 1e9)
        for s, e in veins:
            s, e = np.array(s), np.array(e); ab = e - s; t = np.clip((a - s) @ ab / (ab @ ab), 0, 1)
            d = np.minimum(d, np.linalg.norm(a - s - t[:, None] * ab, axis=1) + t * .007)
        return d

    def leaf(p):
        q = flat(p); d2 = poly2(np.stack([q[:, 2], q[:, 1]], 1), V)
        th = .012 + .030 * np.sqrt(np.clip(-d2 / .10, 0, 1)) - .007 * step(.016, .002, vein(q))
        w = np.maximum(d2 + .010, 0)
        return (np.hypot(w, np.maximum(np.abs(q[:, 0]) - np.maximum(th - .010, 0), 0)) - .010) * .72

    def tint(p):
        q = flat(p); d2 = poly2(np.stack([q[:, 2], q[:, 1]], 1), V); r = np.hypot(q[:, 2], q[:, 1] - .22)
        k = ramp(r + .03 * np.sin(q[:, 1] * 22 + np.abs(q[:, 2]) * 30), (.0, 0xFFC247), (.20, 0xF8902C), (.40, 0xE4552A), (.62, 0xC22F2B))
        k = mix(k, 0xB02A28, step(-.022, .0, d2) * .6)
        return mix(k, 0xFFE39A, step(.013, .004, vein(q)) * .85)
    c.part(leaf, tint, ((-.52, .22, -.52), (.10, 1.17, .52)), .0140, ['tail0', 'tail1', 'tail2'], mat=56, em=.05)

    A = c.bones[c.index['foreL']]['b'] + np.array([.045, .035, .035])
    R2 = rot(pitch=-.25)
    c.part(lambda p: join(.012, ell(p, A, (.050, .058, .050), R2), cone(p, A - R2[:, 1] * .045, A - R2[:, 1] * .074, .016, .002)),
           lambda p: ramp((p - A) @ R2[:, 1] / .05, (-1, 0xF0B357), (.6, 0xC97A2E)), (A - .11, A + .11), .008, 'handL', mat=170)

    def cap(p):
        q = (p - A) @ R2; d = np.maximum(ell(p, A + R2[:, 1] * .012, (.062, .062, .062), R2), -(q[:, 1] - .016))
        b = .0035 * np.cos(np.arctan2(q[:, 2], q[:, 0]) * 11) * np.cos(q[:, 1] * 190)
        return join(.01, (d - .004) * .8 + b * .8, cone(p, A + R2[:, 1] * .07, A + R2[:, 1] * .102 + [.008, 0, 0], .010, .008))
    c.part(cap, 0x7A4A28, (A - .10, A + .14), .0065, 'handL', mat=40)
    eyes(c, H + [.145, .015, .086], .052, (0x7A3E12, 0xF3B04A), yaw=.48)
    nose(c, H + [.208, -.026, 0], .021, 0x3A1A14)
    mouth(c, H + [.178, -.092, 0], .021)
    plaid = lambda p: mix(mix(0x2F6B4F, 0xF2C14E, (np.sin(np.arctan2(Z(p), X(p)) * 9) > .80) * 1.0), 0x1F4A3A, (np.abs(Y(p) - .527) < .006) * .8)
    scarf(c, (.005, .522, 0), rot(pitch=-.10), (.092, .100), plaid, ['neck', 'chest'], .026, end=[(.100, .50, .055), (.120, .44, .080), (.118, .37, .085)])
    return c


ALL = dict(boreal=boreal, petale=petale, solal=solal, noisette=noisette)

if __name__ == '__main__':
    for name in sys.argv[1:] or ALL:
        n, size = ALL[name]().save(os.path.join(OUT, name + '.kmm'))
        print(name, n, 'triangles', np.round(size, 3))
