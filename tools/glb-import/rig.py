"""Squelette et peau génériques pour les compagnons importés (GLB sans squelette).

Chaque modèle est décrit dans models.py : repères des articulations (relevés sur les
vues de face, de profil et de dessus produites par views.py), liste des os, et règles
qui rangent chaque sommet dans une partie du corps. Chaque sommet suit au plus deux os.

Coordonnées d'entrée : celles de prep.py (y vers le haut, le personnage regarde vers
+z, sa gauche est en +x). En sortie, comme les autres compagnons : regard vers +x.

Usage : python3 rig.py <nom> [dossier assets/models]
  lit /tmp/rig/<nom>.npz et .webp, écrit /tmp/rig/<nom>.json (pour export-external.js)
  et copie la texture dans le dossier assets s'il est donné.
"""
import base64, json, shutil, sys
import numpy as np

# Rôles (identiques à export.js / Rig.kt).
ROOT, SPINE, CHEST, NECK, HEAD = 0, 1, 2, 3, 4
TAIL, LEG_UP, LEG_LOW, WING_L, WING_R, FOOT = 12, 13, 14, 15, 16, 18
ARM_UP, ARM_LOW, HAND = 19, 20, 21


def ss(x):
    x = np.clip(x, 0, 1); return x * x * (3 - 2 * x)


def seg_t(P, a, b):
    ab = b - a
    t = ((P - a) @ ab) / max(1e-9, ab @ ab)
    tc = np.clip(t, 0, 1)
    d = np.linalg.norm(P - (a + tc[:, None] * ab), axis=1)
    return t, d


class Rig:
    def __init__(self, cfg):
        self.cfg = cfg
        self.J = {k: np.array(v, float) for k, v in cfg['J'].items()}
        self.bones = cfg['bones']  # (nom, parent, rôle, rang, pivot, extrémité)
        self.idx = {b[0]: i for i, b in enumerate(self.bones)}
        self.parent = {b[0]: b[1] for b in self.bones}

    def seg(self, name):
        b = self.bones[self.idx[name]]
        s = self.cfg.get('seg', {}).get(name)
        return (self.J[s[0]], self.J[s[1]]) if s else (self.J[b[4]], self.J[b[5]])

    def weights(self, P):
        n = len(P)
        lab = np.full(n, 'body', dtype=object)
        for name, fn in self.cfg['regions']:
            lab[fn(P)] = name
        b0 = np.zeros(n, int); b1 = np.zeros(n, int); w0 = np.ones(n)
        I = self.idx
        # Tronc : bandes le long d'un axe (y debout, z pour un quadrupède).
        ax = self.cfg.get('axis', 1)
        bands = self.cfg['bands']  # [(os, position)], positions croissantes
        m = np.where(lab == 'body')[0]
        c = P[m, ax]
        pos = np.array([p for _, p in bands])
        for k, i in enumerate(m):
            j = np.searchsorted(pos, c[k])
            if j == 0:
                b0[i] = b1[i] = I[bands[0][0]]
            elif j >= len(pos):
                b0[i] = b1[i] = I[bands[-1][0]]
            else:
                u = ss((c[k] - pos[j - 1]) / (pos[j] - pos[j - 1]))
                b0[i] = I[bands[j - 1][0]]; b1[i] = I[bands[j][0]]; w0[i] = 1 - u
        # Parties rigides.
        for name, bone in self.cfg.get('rigid', {}).items():
            mm = lab == name; b0[mm] = b1[mm] = I[bone]; w0[mm] = 1
        # Fondus entre deux os le long d'un axe (cou épais, crinière…).
        for name, (ba, bb, axb, lo, hi) in self.cfg.get('blends', {}).items():
            mm = np.where(lab == name)[0]
            b0[mm] = I[ba]; b1[mm] = I[bb]; w0[mm] = 1 - ss((P[mm, axb] - lo) / (hi - lo))
        # Poids calculés (fonction propre au modèle) : (os a, os b, poids de a).
        for name, fn in self.cfg.get('custom', {}).items():
            mm = np.where(lab == name)[0]
            ba, bb, wa = fn(P[mm])
            b0[mm] = I[ba]; b1[mm] = I[bb]; w0[mm] = wa
        # Chaînes (pattes, bras, queue) : segment le plus proche, fondu aux articulations.
        tau = self.cfg.get('tau', 0.22)
        for name, names in self.cfg.get('chains', {}).items():
            idx = np.where(lab == name)[0]
            if len(idx) == 0:
                continue
            Q = P[idx]
            ts, ds = [], []
            for nm in names:
                a, b = self.seg(nm)
                t, d = seg_t(Q, a, b); ts.append(t); ds.append(d)
            ds = np.array(ds); ts = np.array(ts)
            best = np.argmin(ds, axis=0)
            first_par = self.parent[names[0]]
            for k, i in enumerate(idx):
                j = best[k]; t = ts[j, k]; nm = names[j]; own = I[nm]
                role = self.bones[own][2]
                if role == FOOT:
                    b0[i] = b1[i] = own; w0[i] = 1
                elif t < tau and (j > 0 or first_par):
                    prev = I[names[j - 1]] if j > 0 else I[first_par]
                    b0[i] = own; b1[i] = prev; w0[i] = 0.5 + 0.5 * ss(t / tau)
                elif j < len(names) - 1 and t > 1 - tau and self.bones[I[names[j + 1]]][2] != FOOT:
                    b0[i] = own; b1[i] = I[names[j + 1]]; w0[i] = 0.5 + 0.5 * ss((1 - t) / tau)
                else:
                    b0[i] = b1[i] = own; w0[i] = 1
        return lab, b0, b1, w0


def build(name, cfg, out_assets=None):
    d = np.load(f'/tmp/rig/{name}.npz')
    V, F, W, N = d['V'].astype(float), d['F'], d['W'], d['N'].astype(float)
    if 'drop' in cfg:
        keep = ~cfg['drop'](V[F].mean(1), V[F])
        F, W = F[keep], W[keep]
    rig = Rig(cfg)
    lab, b0, b1, w0 = rig.weights(V)
    # Recentrage (bassin à l'aplomb de l'origine, base au sol), puis regard vers +x.
    root = rig.J[rig.bones[0][4]]
    used = np.unique(F)
    shift = np.array([root[0], V[used, 1].min(), root[2]])
    def fix(p): q = p - shift; return np.stack([q[..., 2], q[..., 1], -q[..., 0]], -1)
    def fixn(n): return np.stack([n[..., 2], n[..., 1], -n[..., 0]], -1)
    P3 = fix(V); N3 = fixn(N)
    bones = [{'parent': rig.idx[b[1]] if b[1] else -1, 'role': b[2], 'rank': b[3], 'p': fix(rig.J[b[4]]).tolist()} for b in rig.bones]
    tri = F.reshape(-1)
    f32 = lambda a: base64.b64encode(np.ascontiguousarray(a, dtype=np.float32).tobytes()).decode()
    u8 = lambda a: base64.b64encode(np.ascontiguousarray(a, dtype=np.uint8).tobytes()).decode()
    uv = np.clip(W.reshape(-1, 2), 0, 1)
    data = {
        'pos': f32(P3[tri]), 'nor': f32(N3[tri]), 'uv': f32(uv),
        'b0': u8(b0[tri]), 'b1': u8(b1[tri]), 'w': f32(w0[tri]),
        'count': int(len(tri)), 'bones': bones, 'kind': cfg['kind'], 'eyeR': 0.0, 'headR': cfg.get('headR', 0.3),
    }
    json.dump(data, open(f'/tmp/rig/{name}.json', 'w'))
    if out_assets:
        shutil.copy(f'/tmp/rig/{name}.webp', f'{out_assets}/{name}.webp')
    print(name, 'triangles', len(F), 'os', len(bones), 'hauteur', round(float(P3[used, 1].max()), 3),
          {k: int((lab == k).sum()) for k in np.unique(lab)})
    return V, F, lab, b0, b1, w0, rig


if __name__ == '__main__':
    from models import MODELS
    build(sys.argv[1], MODELS[sys.argv[1]], sys.argv[2] if len(sys.argv) > 2 else None)
