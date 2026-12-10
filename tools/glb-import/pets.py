#!/usr/bin/env python3
"""Familiers animés : maillage skinné + animations (marche, course, vol) tirés des GLB Quaternius.

Les animaux Quaternius sont livrés riggés avec leurs animations (Idle, Walk, Run/Gallop, Flying…).
Pour chaque familier on écrit :
  - assets/models/shop/<id>.kmm : KMM4, triangles à couleur par face, sommets en pose de liaison
    ramenés au repère de l'app (hauteur 1 au repos, base y = 0, centré), 2 os par sommet ;
  - assets/models/shop/<id>.kma : animations échantillonnées (matrices de peau 3x4 par os et par
    image, déjà dans le repère de l'app : le moteur n'a qu'à les envoyer au shader).

Le shader accepte 30 os : les articulations sans poids sont ignorées, les plus légères au-delà de 30
sont fusionnées dans leur parent.

    python3 pets.py <dossier des GLB> <dossier de sortie> <liste.tsv> [id ...]

Format KMA1 (petit-boutiste) : magic 'KMA1', nb_os, nb_clips, largeur, profondeur (pour une hauteur
de 1) ; puis par clip : type (0 repos, 1 marche, 2 course, 3 vol), nb_images, durée (s),
nb_images x nb_os x 12 flottants (3 lignes de 4).
"""
import io, json, os, struct, sys
import numpy as np
from PIL import Image

MAGIC_KMM = 0x344D4D4B
MAGIC_KMA = 0x31414D4B
MAX_BONES = 30
FRAMES = 24

# Animations recherchées, par type : (repos, marche, course, vol). Le préfixe d'espèce sert aux
# fichiers qui regroupent plusieurs animaux (dinosaures, serpent/araignée/guêpe).
CLIPS = {
    'idle': ['Idle', 'Slime_Idle', 'Snake_Idle', 'Flying', 'Bat_Flying', 'Dragon_Flying'],
    'walk': ['Walk', 'WalkSlow', 'Slime_Walk', 'Snake_Walk'],
    'run': ['Gallop', 'Run', 'Walk', 'Slime_Walk', 'Snake_Walk'],
    'fly': ['Flying', 'Bat_Flying', 'Dragon_Flying'],
}
SPECIES = {'pet_tricera': 'Triceratops_', 'pet_stego': 'Stegosaurus_', 'pet_trex': 'TRex_', 'pet_serpent': 'Snake_'}
FLY = {'pet_abeille', 'pet_guepe', 'pet_chauvesouris', 'pet_dragon', 'pet_dragon_or'}


def quat_mat(q):
    x, y, z, w = q
    return np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                     [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                     [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])


def lin2srgb(c):
    c = np.clip(c, 0, 1)
    return np.where(c <= 0.0031308, c * 12.92, 1.055 * np.power(c, 1 / 2.4) - 0.055)


class Glb:
    def __init__(self, path):
        d = open(path, 'rb').read()
        jl = struct.unpack('<I', d[12:16])[0]
        self.G = json.loads(d[20:20 + jl]); self.d = d; self.b0 = 20 + jl + 8

    def acc(self, i):
        G = self.G; a = G['accessors'][i]; bv = G['bufferViews'][a['bufferView']]
        off = self.b0 + bv.get('byteOffset', 0) + a.get('byteOffset', 0)
        n = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4, 'MAT4': 16}[a['type']]
        dt = {5126: np.float32, 5125: np.uint32, 5123: np.uint16, 5121: np.uint8}[a['componentType']]
        isz = np.dtype(dt).itemsize
        stride = bv.get('byteStride')
        if stride and stride != n * isz:
            raw = np.frombuffer(self.d, dtype=np.uint8, count=stride * a['count'], offset=off).reshape(a['count'], stride)
            arr = raw[:, :n * isz].copy().view(dt)
        else:
            arr = np.frombuffer(self.d, dtype=dt, count=a['count'] * n, offset=off)
        if a.get('normalized') and dt != np.float32:
            arr = arr / np.iinfo(dt).max
        return arr.reshape(a['count'], n) if n > 1 else arr

    def image(self, ti):
        G = self.G
        img = G['images'][G['textures'][ti]['source']]
        bv = G['bufferViews'][img['bufferView']]
        o = self.b0 + bv.get('byteOffset', 0)
        t = Image.open(io.BytesIO(self.d[o:o + bv['byteLength']])).convert('RGB')
        t.thumbnail((512, 512))
        return np.asarray(t, dtype=np.float64) / 255.0

    def rest_trs(self):
        return [dict(t=np.array(n.get('translation', [0, 0, 0]), float), r=np.array(n.get('rotation', [0, 0, 0, 1]), float),
                     s=np.array(n.get('scale', [1, 1, 1]), float), m=n.get('matrix')) for n in self.G['nodes']]

    def world(self, trs):
        local = []
        for x in trs:
            if x['m'] is not None:
                local.append(np.array(x['m'], float).reshape(4, 4).T)
                continue
            M = np.eye(4); M[:3, :3] = quat_mat(x['r']) * x['s']; M[:3, 3] = x['t']; local.append(M)
        par = {c: i for i, n in enumerate(self.G['nodes']) for c in n.get('children', [])}
        world = [None] * len(local)

        def w(i):
            if world[i] is None:
                world[i] = (w(par[i]) @ local[i]) if i in par else local[i]
            return world[i]
        for i in range(len(local)):
            w(i)
        return world

    def sample(self, an, t):
        """Matrices monde des nœuds à l'instant t de l'animation an."""
        trs = self.rest_trs()
        for ch in an['channels']:
            smp = an['samplers'][ch['sampler']]
            p = ch['target']['path']
            key = {'translation': 't', 'rotation': 'r', 'scale': 's'}.get(p)
            if not key:
                continue
            ts = np.asarray(self.acc(smp['input']), float).reshape(-1)
            vs = np.asarray(self.acc(smp['output']), float)
            if vs.ndim == 1:
                vs = vs.reshape(len(ts) * (3 if smp.get('interpolation') == 'CUBICSPLINE' else 1), -1)
            if smp.get('interpolation') == 'CUBICSPLINE':
                vs = vs.reshape(len(ts), 3, -1)[:, 1]
            if t <= ts[0]:
                v = vs[0]
            elif t >= ts[-1]:
                v = vs[-1]
            else:
                k = int(np.searchsorted(ts, t) - 1)
                f = (t - ts[k]) / max(ts[k + 1] - ts[k], 1e-9)
                if smp.get('interpolation') == 'STEP':
                    v = vs[k]
                elif key == 'r':
                    a, b = vs[k], vs[k + 1]
                    if np.dot(a, b) < 0:
                        b = -b
                    v = a * (1 - f) + b * f
                    v = v / np.linalg.norm(v)
                else:
                    v = vs[k] * (1 - f) + vs[k + 1] * f
            node = trs[ch['target']['node']]
            node[key] = np.array(v, float)
            node['m'] = None
        return self.world(trs)


def find_clip(G, joints, names, prefix=''):
    """Animation dont le nom finit par un des noms (dans l'ordre), et qui anime ce squelette."""
    js = set(joints)
    best = None
    for want in names:
        if prefix and not want.startswith(prefix):
            want = prefix + want.split('_')[-1] if '_' in want else prefix + want
        cands = []
        for a in G['animations']:
            short = a['name'].split('|')[-1]
            base = short.split('.')[0]
            if base == want:
                hit = sum(1 for ch in a['channels'] if ch['target']['node'] in js)
                cands.append((hit, a))
        cands = [c for c in cands if c[0] > 0]
        if cands:
            best = max(cands, key=lambda c: c[0])[1]
            return best
    return None


def clip_duration(g, an):
    return max(float(np.max(g.acc(an['samplers'][ch['sampler']]['input']))) for ch in an['channels'])


def build(path, oid):
    g = Glb(path); G = g.G
    skin = G['skins'][0]
    joints = skin['joints']
    ibm = g.acc(skin['inverseBindMatrices']).reshape(-1, 4, 4).transpose(0, 2, 1)
    # Maillages liés à cette peau.
    P, J, W, C = [], [], [], []
    for n in G['nodes']:
        if 'mesh' not in n or n.get('skin', 0) != 0 or 'skin' not in n:
            continue
        for prim in G['meshes'][n['mesh']]['primitives']:
            a = prim['attributes']
            p = np.asarray(g.acc(a['POSITION']), float)
            js = np.asarray(g.acc(a['JOINTS_0']), int); ws = np.asarray(g.acc(a['WEIGHTS_0']), float)
            ws = ws / np.maximum(ws.sum(1, keepdims=True), 1e-9)
            I = np.asarray(g.acc(prim['indices']), int).reshape(-1, 3) if 'indices' in prim else np.arange(len(p)).reshape(-1, 3)
            mat = G['materials'][prim['material']] if 'material' in prim else {}
            pbr = mat.get('pbrMetallicRoughness', {})
            col = lin2srgb(np.array(pbr.get('baseColorFactor', [1, 1, 1, 1])[:3]))
            if 'baseColorTexture' in pbr and 'TEXCOORD_0' in a:
                uv = np.asarray(g.acc(a['TEXCOORD_0']), float)
                tex = g.image(pbr['baseColorTexture']['index'])
                c = uv[I].mean(1)
                h, w = tex.shape[:2]
                x = np.clip((c[:, 0] % 1.0) * w, 0, w - 1).astype(int)
                y = np.clip((c[:, 1] % 1.0) * h, 0, h - 1).astype(int)
                fc = tex[y, x] * col
            else:
                fc = np.tile(col, (len(I), 1))
            P.append(p[I].reshape(-1, 3)); J.append(js[I].reshape(-1, 4)); W.append(ws[I].reshape(-1, 4)); C.append(fc)
    # Maillages non skinnés accrochés à une articulation (yeux, cornes…) : rigides sur cet os.
    par0 = {c: i for i, n in enumerate(G['nodes']) for c in n.get('children', [])}
    jk = {j: k for k, j in enumerate(joints)}
    restW = g.world(g.rest_trs())
    for ni, n in enumerate(G['nodes']):
        if 'mesh' not in n or 'skin' in n:
            continue
        a_ = par0.get(ni)
        while a_ is not None and a_ not in jk:
            a_ = par0.get(a_)
        if a_ is None:
            continue
        k = jk[a_]
        L = np.linalg.inv(ibm[k]) @ np.linalg.inv(restW[a_]) @ restW[ni]
        for prim in G['meshes'][n['mesh']]['primitives']:
            a = prim['attributes']
            p = np.asarray(g.acc(a['POSITION']), float)
            p = p @ L[:3, :3].T + L[:3, 3]
            I = np.asarray(g.acc(prim['indices']), int).reshape(-1, 3) if 'indices' in prim else np.arange(len(p)).reshape(-1, 3)
            mat = G['materials'][prim['material']] if 'material' in prim else {}
            col = lin2srgb(np.array(mat.get('pbrMetallicRoughness', {}).get('baseColorFactor', [1, 1, 1, 1])[:3]))
            P.append(p[I].reshape(-1, 3))
            J.append(np.full((len(I) * 3, 4), k)); W.append(np.tile([1.0, 0, 0, 0], (len(I) * 3, 1)))
            C.append(np.tile(col, (len(I), 1)))
    P = np.concatenate(P); J = np.concatenate(J); W = np.concatenate(W); C = np.concatenate(C)

    # Os utiles : poids non nuls ; au-delà de 30, les plus légers rejoignent leur ancêtre gardé.
    nj = len(joints)
    tot = np.zeros(nj)
    np.add.at(tot, J.reshape(-1), W.reshape(-1))
    par = {c: i for i, n in enumerate(G['nodes']) for c in n.get('children', [])}
    keep = [k for k in range(nj) if tot[k] > 1e-6]
    while len(keep) > MAX_BONES:
        k = min(keep, key=lambda q: tot[q])
        keep.remove(k)
        tot[k] = 0
    kset = set(keep)
    jidx = {joints[k]: k for k in range(nj)}

    def target(k):
        node = joints[k]
        while k not in kset:
            node = par.get(node)
            if node is None:
                return keep[0]
            if node in jidx:
                k = jidx[node]
        return k
    remap = np.array([keep.index(target(k)) for k in range(nj)])
    nb = len(keep)
    acc = np.zeros((len(P), nb))
    for c in range(4):
        np.add.at(acc, (np.arange(len(P)), remap[J[:, c]]), W[:, c])
    order = np.argsort(-acc, 1)
    b0 = order[:, 0]; b1 = order[:, 1]
    w0 = acc[np.arange(len(P)), b0]; w1 = acc[np.arange(len(P)), b1]
    b1 = np.where(w1 < 1e-4, b0, b1)
    wq = np.clip(np.round(w0 / np.maximum(w0 + w1, 1e-9) * 255), 0, 255).astype(np.uint8)
    wf = wq / 255.0

    def skin_mats(world):
        # Matrices de peau des os gardés : celles des articulations « absorbées » sont ignorées
        # (leurs sommets suivent l'os gardé).
        return np.array([world[joints[k]] @ ibm[k] for k in keep])

    def pose(S):
        ph = np.concatenate([P, np.ones((len(P), 1))], 1)
        a = np.einsum('vij,vj->vi', S[b0], ph)[:, :3]
        b = np.einsum('vij,vj->vi', S[b1], ph)[:, :3]
        return a * wf[:, None] + b * (1 - wf[:, None])

    prefix = SPECIES.get(oid, '')
    fly = oid in FLY
    clips = {}
    for kind, names in CLIPS.items():
        if fly and kind in ('walk', 'run'):
            continue
        if not fly and kind == 'fly':
            continue
        nm = names if not fly else CLIPS['fly']
        an = find_clip(G, joints, nm, prefix)
        if an is not None:
            clips[kind] = an
    if not clips:
        raise SystemExit(f'{oid}: aucune animation trouvée')
    rest_an = clips.get('idle') or next(iter(clips.values()))
    # Repère de l'app à partir de la pose de repos : hauteur 1, base au sol, centré.
    R = pose(skin_mats(g.sample(rest_an, 0.0)))
    lo, hi = R.min(0), R.max(0)
    s = 1.0 / (hi[1] - lo[1])
    N = np.eye(4)
    N[:3, :3] *= s
    N[:3, 3] = -np.array([(lo[0] + hi[0]) / 2, lo[1], (lo[2] + hi[2]) / 2]) * s
    Ni = np.linalg.inv(N)

    # Sommets (pose de liaison) dans le repère de l'app.
    V = P @ N[:3, :3].T + N[:3, 3]
    kinds = {'idle': 0, 'walk': 1, 'run': 2, 'fly': 3}
    out = []
    for kind, an in clips.items():
        dur = clip_duration(g, an)
        frames = []
        for f in range(FRAMES):
            S = skin_mats(g.sample(an, dur * f / FRAMES))
            B = np.einsum('ij,bjk,kl->bil', N, S, Ni)
            frames.append(B[:, :3, :].reshape(nb, 12))
        out.append((kinds[kind], dur, np.array(frames, np.float32)))
    return V, C, b0, b1, wq, out, (hi[0] - lo[0]) * s, (hi[2] - lo[2]) * s, [k for k in clips]


def write_kmm(path, V, C, b0, b1, wq):
    n = len(V)
    tri = V.reshape(-1, 3, 3)
    nrm = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    nrm /= np.maximum(np.linalg.norm(nrm, axis=1, keepdims=True), 1e-12)
    raw = np.zeros((n, 24), np.uint8)
    raw[:, :12] = V.astype('<f4').view(np.uint8).reshape(n, 12)
    raw[:, 12:15] = np.repeat((nrm * 127).round().astype(np.int8), 3, axis=0).view(np.uint8)
    raw[:, 16:19] = np.repeat(np.clip(C * 255 + 0.5, 0, 255).astype(np.uint8), 3, axis=0)
    raw[:, 20] = b0; raw[:, 21] = b1; raw[:, 22] = wq
    hdr = struct.pack('<iiiifffiffii', MAGIC_KMM, n, n, 0, 0.5, 3.0, 1.0, 0, 0.0, 0.0, 0, 0)
    with open(path, 'wb') as f:
        f.write(hdr); f.write(raw.tobytes())


def write_kma(path, nb, clips, w, d):
    with open(path, 'wb') as f:
        f.write(struct.pack('<iiiff', MAGIC_KMA, nb, len(clips), w, d))
        for kind, dur, fr in clips:
            f.write(struct.pack('<iif', kind, len(fr), dur))
            f.write(fr.astype('<f4').tobytes())


def main():
    src, out, lst = sys.argv[1:4]
    only = set(sys.argv[4:])
    for line in open(lst, encoding='utf-8'):
        parts = line.rstrip('\n').split('\t')
        if len(parts) < 2 or not parts[0].startswith('pet_') or (only and parts[0] not in only):
            continue
        oid, fn = parts[0], parts[1]
        p = os.path.join(src, fn)
        if not os.path.exists(p):
            print(f'{oid}: {fn} absent, modèle statique gardé')
            continue
        G = Glb(p).G
        if not G.get('skins') or not G.get('animations'):
            print(f'{oid}: pas de squelette animé, modèle statique gardé')
            continue
        V, C, b0, b1, wq, clips, w, d, names = build(p, oid)
        write_kmm(os.path.join(out, oid + '.kmm'), V, C, b0, b1, wq)
        nb = clips[0][2].shape[1]
        write_kma(os.path.join(out, oid + '.kma'), nb, clips, w, d)
        print(f'{oid}: {len(C)} triangles, {nb} os, clips {names}, l={w:.2f} p={d:.2f}')


if __name__ == '__main__':
    main()
