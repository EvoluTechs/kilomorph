"""Import d'un personnage GLB déjà rigué (squelette « HumanArmature » des personnages
Quaternius CC0) comme compagnon bipède, décliné en plusieurs tenues.

Le maillage est posé dans la première image de l'animation « Idle » (bras le long du
corps), les 42 articulations du GLB sont regroupées sur les 17 os du squelette bipède
de l'app (Rig.kt) et chaque sommet garde ses 2 os les plus lourds. Pas de texture :
chaque triangle reçoit une couleur (couleur du matériau, puis règles de la tenue :
manches courtes, short, chaussettes…), plus quelques pièces ajoutées (gilet
d'hydratation, flasques, bandeau…) fixées sur un os.

Usage : python3 skinned.py <femme.glb> <homme.glb>
  écrit /tmp/rig/<id>.json pour chaque tenue (pour export-external.js).
"""
import base64, json, os, struct, sys
import numpy as np
import smooth
from rig import ROOT, SPINE, CHEST, NECK, HEAD, LEG_UP, LEG_LOW, FOOT, ARM_UP, ARM_LOW, HAND


def quat_mat(q):
    x, y, z, w = q
    return np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                     [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                     [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])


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
        arr = np.frombuffer(self.d, dtype=dt, count=a['count'] * n, offset=off)
        if a.get('normalized') and dt != np.float32:
            arr = arr / np.iinfo(dt).max
        return arr.reshape(a['count'], n) if n > 1 else arr

    def pose(self, anim_suffix):
        """Matrices monde des nœuds dans la 1re image de l'animation choisie."""
        G = self.G
        trs = [dict(t=np.array(n.get('translation', [0, 0, 0]), float), r=np.array(n.get('rotation', [0, 0, 0, 1]), float),
                    s=np.array(n.get('scale', [1, 1, 1]), float)) for n in G['nodes']]
        an = next(a for a in G['animations'] if a['name'].endswith(anim_suffix))
        for ch in an['channels']:
            smp = an['samplers'][ch['sampler']]
            v = self.acc(smp['output'])[0]
            p = ch['target']['path']
            key = {'translation': 't', 'rotation': 'r', 'scale': 's'}.get(p)
            if key:
                trs[ch['target']['node']][key] = np.array(v, float)
        local = []
        for x in trs:
            M = np.eye(4); M[:3, :3] = quat_mat(x['r']) * x['s']; M[:3, 3] = x['t']; local.append(M)
        par = {c: i for i, n in enumerate(G['nodes']) for c in n.get('children', [])}
        world = [None] * len(G['nodes'])
        def w(i):
            if world[i] is None:
                world[i] = (w(par[i]) @ local[i]) if i in par else local[i]
            return world[i]
        for i in range(len(G['nodes'])):
            w(i)
        return world


# Os de l'app : (nom, parent, rôle, rang).
BONES = [('root', None, ROOT, 0), ('spine', 'root', SPINE, 0), ('chest', 'spine', CHEST, 0), ('neck', 'chest', NECK, 0),
         ('head', 'neck', HEAD, 0),
         ('thighL', 'root', LEG_UP, 0), ('shinL', 'thighL', LEG_LOW, 0), ('footL', 'shinL', FOOT, 0),
         ('thighR', 'root', LEG_UP, 1), ('shinR', 'thighR', LEG_LOW, 1), ('footR', 'shinR', FOOT, 1),
         ('armL', 'chest', ARM_UP, 0), ('foreL', 'armL', ARM_LOW, 0), ('handL', 'foreL', HAND, 0),
         ('armR', 'chest', ARM_UP, 1), ('foreR', 'armR', ARM_LOW, 1), ('handR', 'foreR', HAND, 1)]
BI = {b[0]: i for i, b in enumerate(BONES)}
# Passes de subdivision de Loop (1 : 4 fois plus de triangles).
LEVELS = int(os.environ.get('KM_LEVELS', '1'))
# Articulation du GLB -> os de l'app.
JMAP = {'Bone': 'root', 'Body': 'root', 'Hips': 'root', 'Abdomen': 'spine', 'Torso': 'chest', 'Neck': 'neck',
        'Head': 'head', 'Head_end': 'head'}
for s in 'LR':
    JMAP.update({f'Shoulder.{s}': 'chest', f'UpperArm.{s}': 'arm' + s, f'LowerArm.{s}': 'fore' + s,
                 f'UpperLeg.{s}': 'thigh' + s, f'LowerLeg.{s}': 'shin' + s, f'LowerLeg.{s}_end': 'shin' + s,
                 f'Foot.{s}': 'foot' + s, f'Foot.{s}_end': 'foot' + s, f'PoleTarget.{s}': 'root', f'PoleTarget.{s}_end': 'root'})
    for k in ['Palm', 'MiddleHand', 'Fingers', 'Fingers_end', 'Thumb1', 'Thumb2', 'Thumb2_end']:
        JMAP[f'{k.split("_")[0]}.{s}' + ('_end' if k.endswith('_end') else '')] = 'hand' + s
# Pivot de chaque os : position d'une articulation du GLB.
PIVOT = {'root': 'Hips', 'spine': 'Abdomen', 'chest': 'Torso', 'neck': 'Neck', 'head': 'Head'}
for s in 'LR':
    PIVOT.update({'thigh' + s: f'UpperLeg.{s}', 'shin' + s: f'LowerLeg.{s}', 'foot' + s: f'LowerLeg.{s}_end',
                  'arm' + s: f'UpperArm.{s}', 'fore' + s: f'LowerArm.{s}', 'hand' + s: f'Palm.{s}'})


def load(path):
    g = Glb(path); G = g.G
    W = g.pose('_Idle')
    skin = G['skins'][0]
    joints = skin['joints']
    ibm = g.acc(skin['inverseBindMatrices']).reshape(-1, 4, 4).transpose(0, 2, 1)
    Jm = np.array([W[j] @ ibm[k] for k, j in enumerate(joints)])
    jname = [G['nodes'][j]['name'] for j in joints]
    jbone = np.array([BI[JMAP[n]] for n in jname])
    P, ACC, MAT = [], [], []
    for prim in G['meshes'][0]['primitives']:
        a = prim['attributes']
        p = g.acc(a['POSITION']).astype(float)
        js = g.acc(a['JOINTS_0']).astype(int); ws = g.acc(a['WEIGHTS_0']).astype(float)
        ws = ws / ws.sum(1, keepdims=True)
        M = np.einsum('vk,vkij->vij', ws, Jm[js])
        ph = np.concatenate([p, np.ones((len(p), 1))], 1)
        pp = np.einsum('vij,vj->vi', M, ph)[:, :3]
        # Poids regroupés par os de l'app (les 2 plus lourds sont choisis après l'affinage).
        acc = np.zeros((len(p), len(BONES)))
        for k in range(4):
            np.add.at(acc, (np.arange(len(p)), jbone[js[:, k]]), ws[:, k])
        I = g.acc(prim['indices']).astype(int).reshape(-1, 3)
        base = sum(len(x) for x in P)
        P.append(pp); ACC.append(acc)
        MAT.append((G['materials'][prim['material']]['name'], I + base))
    P = np.concatenate(P); ACC = np.concatenate(ACC)
    F = np.concatenate([m[1] for m in MAT]); fmat = np.concatenate([[m[0]] * len(m[1]) for m in MAT])
    # Affinage : sommets soudés, subdivision de Loop (arêtes vives gardées), normales lissées.
    P, F, _, first = smooth.weld(P, F)
    ACC = ACC[first]
    for _ in range(LEVELS):
        P, F, ACC, parent = smooth.loop(P, F, ACC)
        fmat = fmat[parent]
    Nc = smooth.corner_normals(P, F)
    # Soupe de triangles (un sommet par coin) : cut() et dress() travaillent triangle par triangle.
    ACC = ACC[F].reshape(-1, len(BONES)); P = P[F].reshape(-1, 3); N = Nc.reshape(-1, 3)
    F = np.arange(len(P)).reshape(-1, 3)
    order = np.argsort(-ACC, 1)
    b0 = order[:, 0]; b1 = order[:, 1]
    w0 = ACC[np.arange(len(P)), b0]; w1 = ACC[np.arange(len(P)), b1]
    b1 = np.where(w1 < 1e-4, b0, b1); w = w0 / np.maximum(w0 + w1, 1e-9)
    piv = {b: W[next(j for j in joints if G['nodes'][j]['name'] == PIVOT[b])][:3, 3] for b in PIVOT}
    toe = {s: W[next(j for j in joints if G['nodes'][j]['name'] == f'Foot.{s}_end')][:3, 3] for s in 'LR'}
    # Échelle : hauteur 1, pieds au sol, bassin à l'aplomb de l'origine.
    lo, hi = P[:, 1].min(), P[:, 1].max(); sc = 1.0 / (hi - lo)
    sh = np.array([piv['root'][0], lo, piv['root'][2]])
    P = (P - sh) * sc
    piv = {k: (v - sh) * sc for k, v in piv.items()}
    toe = {k: (v - sh) * sc for k, v in toe.items()}
    matcol = {mt['name']: mt['pbrMetallicRoughness'].get('baseColorFactor', [1, 1, 1, 1]) for mt in G['materials']}
    return dict(matcol=matcol, P=P, N=N, F=F, fmat=fmat, b0=b0, b1=b1, w=w, piv=piv, toe=toe)


def hexc(h):
    h = h.lstrip('#'); return np.array([int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)])


def lin2srgb(c):
    c = np.clip(c, 0, 1); return np.where(c <= 0.0031308, c * 12.92, 1.055 * c ** (1 / 2.4) - 0.055)


# ---------- Pièces ajoutées (boîtes et cylindres fixés sur un os) ----------
def box(c, size, bone, color):
    c = np.array(c, float); h = np.array(size, float) / 2
    V, Nn = [], []
    for ax in range(3):
        for sg in (-1, 1):
            u, v = [a for a in range(3) if a != ax]
            q = []
            for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1)):
                p = c.copy(); p[ax] += sg * h[ax]; p[u] += a * h[u]; p[v] += b * h[v]; q.append(p)
            n = np.zeros(3); n[ax] = sg
            tri = [q[0], q[1], q[2], q[0], q[2], q[3]]
            # Sens direct vu de l'extérieur.
            if np.dot(np.cross(tri[1] - tri[0], tri[2] - tri[0]), n) < 0:
                tri = [q[0], q[2], q[1], q[0], q[3], q[2]]
            V += tri; Nn += [n] * 6
    return np.array(V), np.array(Nn), bone, color


def cyl(c, r, h, bone, color, seg=10, axis=1):
    c = np.array(c, float); V, Nn = [], []
    a = np.linspace(0, 2 * np.pi, seg + 1)
    def pt(t, y):
        p = np.zeros(3); u, v = [k for k in range(3) if k != axis]
        p[u] = r * np.cos(t); p[v] = r * np.sin(t); p[axis] = y; return p + c
    def nr(t):
        n = np.zeros(3); u, v = [k for k in range(3) if k != axis]; n[u] = np.cos(t); n[v] = np.sin(t); return n
    for i in range(seg):
        t0, t1 = a[i], a[i + 1]
        q = [pt(t0, -h / 2), pt(t1, -h / 2), pt(t1, h / 2), pt(t0, h / 2)]
        tri = [q[0], q[2], q[1], q[0], q[3], q[2]]
        n0, n1 = nr(t0), nr(t1)
        ns = [n0, n1, n1, n0, n0, n1]
        if np.dot(np.cross(tri[1] - tri[0], tri[2] - tri[0]), n0 + n1) < 0:
            tri = [q[0], q[1], q[2], q[0], q[2], q[3]]; ns = [n0, n1, n1, n0, n1, n0]
        V += tri; Nn += ns
        for y, sg in ((-h / 2, -1), (h / 2, 1)):
            cc = c.copy(); cc[axis] += y; n = np.zeros(3); n[axis] = sg
            tri = [cc, pt(t0, y), pt(t1, y)]
            if np.dot(np.cross(tri[1] - tri[0], tri[2] - tri[0]), n) < 0:
                tri = [cc, pt(t1, y), pt(t0, y)]
            V += tri; Nn += [n] * 3
    return np.array(V), np.array(Nn), bone, color


def ring(c, r, h, bone, color, thick=0.012, seg=16):
    """Bandeau (anneau épais horizontal)."""
    c = np.array(c, float); V, Nn = [], []
    a = np.linspace(0, 2 * np.pi, seg + 1)
    a = a - np.pi
    r = np.broadcast_to(np.asarray(r, float), (seg + 1,))
    for off, sg in ((0.0, 1), (-thick, -1)):
        for i in range(seg):
            t0, t1 = a[i], a[i + 1]
            r0, r1 = r[i] + off, r[i + 1] + off
            q = [c + np.array([r0 * np.cos(t0), -h / 2, r0 * np.sin(t0)]), c + np.array([r1 * np.cos(t1), -h / 2, r1 * np.sin(t1)]),
                 c + np.array([r1 * np.cos(t1), h / 2, r1 * np.sin(t1)]), c + np.array([r0 * np.cos(t0), h / 2, r0 * np.sin(t0)])]
            n0 = sg * np.array([np.cos(t0), 0, np.sin(t0)]); n1 = sg * np.array([np.cos(t1), 0, np.sin(t1)])
            tri = [q[0], q[2], q[1], q[0], q[3], q[2]]; ns = [n0, n1, n1, n0, n0, n1]
            if np.dot(np.cross(tri[1] - tri[0], tri[2] - tri[0]), n0 + n1) < 0:
                tri = [q[0], q[1], q[2], q[0], q[2], q[3]]; ns = [n0, n1, n1, n0, n1, n0]
            V += tri; Nn += ns
    return np.array(V), np.array(Nn), bone, color


# Brillance par matériau (0 mat, 1 très brillant) pour l'éclairage des personnages.
GLOSS = {'Skin': 0.38, 'Eyes': 1.0, 'Hair': 0.55, 'Hair2': 0.55, 'HairBase': 0.45, 'Shirt': 0.32, 'Shirt2': 0.32,
         'Pants': 0.28, 'Socks': 0.1, 'Shoes': 0.6}

# ---------- Tenues ----------
# Couleurs en sRGB. Règles appliquées triangle par triangle (centre du triangle).
OUTFITS = {
    'coureuse_route': dict(src='femme', label='route', shirt='#C6F432', tank=0.088, shorts=0.335, socks='#F4F4F0',
                           pants='#1E2226', shoes='#FF4F8B', sole='#FFFFFF', bib=True, headband='#FF4F8B',
                           accent='#1E2226', midsole='#FFFFFF', laces='#FFFFFF', waist='#FF4F8B', waist_y=0.5, hem='#FF4F8B',
                           trim='#FF4F8B', watch='#1E2226', watch_face='#C6F432'),
    'coureuse_trail': dict(src='femme', label='trail', shirt='#E8743B', tights=0.125, pants='#2E3A3F', shoes='#3E8E7E',
                           sole='#F2C14E', vest='#2A6F68', flasks='#9AD7F0', pack='#2A6F68',
                           accent='#F2C14E', midsole='#E9E4D8', laces='#F2C14E', watch='#2E3A3F',
                           watch_face='#9AD7F0'),
    'coureur_route': dict(src='homme', label='route', shirt='#2F80ED', shorts=0.30, socks='#F4F4F0', pants='#15181C',
                          shoes='#FFD23F', sole='#FFFFFF', bib=True, headband=None,
                          accent='#2F80ED', midsole='#FFFFFF', laces='#15181C', waist='#2F80ED', waist_y=0.5, hem='#FFFFFF',
                          watch='#15181C', watch_face='#FFD23F'),
    'coureur_trail': dict(src='homme', label='trail', shirt='#6B7F3A', shirt2='#4F5E2A', shorts=0.285, calf='#2B2F33',
                          pants='#3B3F44', socks='#3B3F44', shoes='#E86A2C', sole='#3B3F44', vest='#B33A2E',
                          flasks='#F0E6C8', pack='#B33A2E',
                          accent='#3B3F44', midsole='#D9D4C7', laces='#3B3F44', waist='#4F5E2A', waist_y=0.5, hem='#4F5E2A',
                          trim='#4F5E2A', watch='#3B3F44', watch_face='#F0E6C8'),
}


def cut(m, mats, axis, value):
    """Coupe les triangles des matériaux donnés par le plan p[axis] = value (bords nets
    entre deux couleurs au lieu de dents de scie)."""
    P, N, F, fmat = m['P'], m['N'], m['F'], m['fmat']
    b0, b1, w = m['b0'], m['b1'], m['w']
    P, N, b0, b1, w = list(P), list(N), list(b0), list(b1), list(w)
    newF, newM = [], []
    def mid(i, j):
        di, dj = P[i][axis] - value, P[j][axis] - value
        t = di / (di - dj)
        p = P[i] + t * (P[j] - P[i]); n = N[i] + t * (N[j] - N[i]); n = n / (np.linalg.norm(n) + 1e-12)
        k = i if t < 0.5 else j
        P.append(p); N.append(n); b0.append(b0[k]); b1.append(b1[k]); w.append(w[k])
        return len(P) - 1
    cache = {}
    def edge(i, j):
        key = (min(i, j), max(i, j))
        if key not in cache:
            cache[key] = mid(*key)
        return cache[key]
    for f, mt in zip(F, fmat):
        s = [np.sign(P[i][axis] - value) for i in f]
        if mt not in mats or s[0] == s[1] == s[2] or 0 in s:
            newF.append(f); newM.append(mt); continue
        # Sommet seul de son côté en premier (ordre cyclique conservé).
        k = next(i for i in range(3) if s[i] != s[(i + 1) % 3] and s[i] != s[(i + 2) % 3])
        a, b, c = f[k], f[(k + 1) % 3], f[(k + 2) % 3]
        ab, ac = edge(a, b), edge(a, c)
        newF += [[a, ab, ac], [ab, b, c], [ab, c, ac]]; newM += [mt] * 3
    m = dict(m)
    m.update(P=np.array(P), N=np.array(N), b0=np.array(b0), b1=np.array(b1), w=np.array(w), F=np.array(newF), fmat=np.array(newM))
    return m


def outfit_cuts(m, o):
    cl = ['Shirt', 'Shirt2']
    cuts = []
    for k in ('shorts', 'tights'):
        if o.get(k):
            cuts.append((['Pants'], 1, o[k]))
    if o.get('calf'):
        cuts += [(['Pants'], 1, 0.22), (['Pants'], 1, 0.075)]
    if o.get('socks') and o.get('shorts'):
        cuts.append((['Pants'], 1, 0.085))
    if o.get('waist'):
        cuts.append((['Pants'], 1, o['waist_y']))
    if o.get('hem') and o.get('shorts'):
        cuts.append((['Pants'], 1, o['shorts'] + 0.014))
    if o.get('tank'):
        cuts += [(cl, 0, o['tank']), (cl, 0, -o['tank'])]
    if o.get('vest'):
        zc = np.median(m['P'][m['F'][np.isin(m['fmat'], cl)]].reshape(-1, 3)[:, 2])
        m = dict(m); m['zc'] = zc
        cuts += [(cl, 2, zc), (cl, 0, 0.085), (cl, 0, -0.085), (cl, 1, 0.56)]
        cuts += [(cl, 0, x) for x in (0.035, 0.062, -0.035, -0.062)]
    if o.get('accent'):
        # Chaussures : plans de coupe pour semelle, talon, bout, laçage et bande latérale.
        sv = m['P'][m['F'][m['fmat'] == 'Shoes']].reshape(-1, 3)
        xc = {s: sv[np.sign(sv[:, 0]) == s][:, 0].mean() for s in (-1, 1)}
        m = dict(m); m['shoe_xc'] = xc
        sh = ['Shoes']
        cuts += [(sh, 1, v) for v in (0.008, 0.013, 0.016, 0.022, 0.027)]
        cuts += [(sh, 2, v) for v in (-0.045, -0.03, 0.03, 0.042)]
        for s_ in (-1, 1):
            cuts += [(sh, 0, xc[s_] + d) for d in (-0.024, -0.012, 0.012, 0.024)]
    for mats, ax, v in cuts:
        m = cut(m, mats, ax, v)
    return m


def dress(m, o):
    P, F, fmat, b0 = m['P'], m['F'], m['fmat'], m['b0']
    c = P[F].mean(1)
    fb = b0[F[:, 0]]
    bname = np.array([b[0] for b in BONES])[fb]
    base = {}
    for mat, col in m['matcol'].items():
        base[mat] = lin2srgb(np.array(col[:3]))
    skin = base['Skin']
    C = np.array([base.get(x, np.ones(3)) for x in fmat])
    shirt = (fmat == 'Shirt') | (fmat == 'Shirt2')
    C[fmat == 'Shirt'] = hexc(o['shirt'])
    C[fmat == 'Shirt2'] = hexc(o.get('shirt2', o['shirt']))
    if o.get('tank'):
        arm = shirt & (np.isin(bname, ['armL', 'armR']) | (np.abs(c[:, 0]) > o['tank']))
        C[arm] = skin
    pants = fmat == 'Pants'
    C[pants] = hexc(o['pants'])
    y = c[:, 1]
    if o.get('shorts'):
        leg = pants & (y < o['shorts'])
        C[leg] = skin
        if o.get('calf'):
            C[pants & (y < 0.22) & (y > 0.075)] = hexc(o['calf'])
        if o.get('socks'):
            C[pants & (y < 0.085)] = hexc(o['socks'])
    if o.get('tights'):
        C[pants & (y < o['tights'])] = skin
    if 'socks' in o:
        C[fmat == 'Socks'] = hexc(o['socks'])
    shoes = fmat == 'Shoes'
    C[shoes] = hexc(o['shoes'])
    C[shoes & (y < 0.008)] = hexc(o['sole'])
    if o.get('vest'):
        torso = shirt & ~np.isin(bname, ['armL', 'armR']) & (y > 0.56)
        zc = m['zc']
        v = torso & (c[:, 2] < zc) & (np.abs(c[:, 0]) < 0.085)
        # Bretelles du gilet sur le devant.
        v |= torso & (c[:, 2] >= zc) & (np.abs(c[:, 0]) > 0.035) & (np.abs(c[:, 0]) < 0.062)
        C[v] = hexc(o['vest'])
    # ---------- Détails de la tenue (v0.28) ----------
    fnr = m['N'][F].mean(1); fnr /= np.linalg.norm(fnr, axis=1, keepdims=True) + 1e-12
    G = np.array([GLOSS.get(x, 0.3) for x in fmat])
    isskin = np.all(np.abs(C - skin) < 1e-6, 1)
    G[isskin] = GLOSS['Skin']
    # Chaussure : semelle intermédiaire plus haute, pare-pierres et talon d'une autre teinte,
    # laçage clair sur le dessus, bande latérale.
    if o.get('accent'):
        xc = m['shoe_xc']
        lx = c[:, 0] - np.where(c[:, 0] > 0, xc[1], xc[-1])
        C[shoes & (y < 0.013) & (y >= 0.008)] = hexc(o.get('midsole', o['sole']))
        up = shoes & (y >= 0.013)
        C[up & ((c[:, 2] > 0.042) | (c[:, 2] < -0.045))] = hexc(o['accent'])
        C[up & (y > 0.016) & (y < 0.022) & (np.abs(lx) > 0.024) & (c[:, 2] > -0.045) & (c[:, 2] < 0.03)] = hexc(o['accent'])
        C[up & (y > 0.027) & (np.abs(lx) < 0.012) & (c[:, 2] > -0.03) & (c[:, 2] < 0.03)] = hexc(o.get('laces', '#F4F4F0'))
        G[shoes & (y < 0.013)] = 0.2
    # Short : ceinture et ourlet (bords nets : plans de coupe dans outfit_cuts).
    if o.get('waist'):
        C[pants & (y > o['waist_y'])] = hexc(o['waist'])
    if o.get('hem') and o.get('shorts'):
        C[pants & ~isskin & (y > o['shorts']) & (y < o['shorts'] + 0.014)] = hexc(o['hem'])
    # Liserés du haut (encolure, emmanchures, manches) : bord du tissu contre la peau, couleur
    # posée par coin de triangle pour un bord fondu plutôt qu'en dents de scie.
    C3 = np.repeat(C[:, None], 3, 1)
    if o.get('trim'):
        from scipy.spatial import cKDTree
        sk = isskin & ~np.isin(fmat, ['Eyes', 'Hair', 'Hair2', 'HairBase'])
        cl = shirt & ~isskin & ~np.all(np.abs(C - hexc(o.get('vest', '#000000'))) < 1e-6, 1)
        if sk.any() and cl.any():
            sv = P[F[sk]].reshape(-1, 3)
            d, _ = cKDTree(sv).query(P[F[cl]].reshape(-1, 3))
            d = d.reshape(-1, 3)
            t = (d < o.get('trimw', 0.008))
            sub = C3[cl]; sub[t] = hexc(o['trim']); C3[cl] = sub
    extra = []
    sh = shirt & ~np.isin(bname, ['armL', 'armR'])
    def front(y0, y1, x0):
        k = sh & (y > y0) & (y < y1) & (np.abs(c[:, 0]) < x0)
        return P[F[k]].reshape(-1, 3)[:, 2].max()
    def back(y0, y1):
        k = sh & (y > y0) & (y < y1)
        return P[F[k]].reshape(-1, 3)[:, 2].min()
    if o.get('bib'):
        zf = front(0.60, 0.70, 0.05)
        extra.append(box((0, 0.655, zf - 0.004), (0.085, 0.065, 0.012), 'chest', '#FFFFFF'))
        extra.append(box((0, 0.679, zf + 0.0005), (0.085, 0.014, 0.004), 'chest', '#E53935'))
        for k, dx in enumerate((-0.018, 0, 0.018)):
            extra.append(box((dx, 0.648, zf + 0.0005), (0.011, 0.026, 0.004), 'chest', '#1E2226'))
    if o.get('pack'):
        zb = back(0.62, 0.76)
        extra.append(box((0, 0.69, zb - 0.026), (0.12, 0.15, 0.05), 'chest', o['pack']))
        extra.append(box((0, 0.71, zb - 0.052), (0.08, 0.06, 0.006), 'chest', '#1E2226'))
    if o.get('flasks'):
        zf = front(0.66, 0.74, 0.09)
        for dx in (-0.05, 0.05):
            extra.append(cyl((dx, 0.70, zf + 0.008), 0.017, 0.06, 'chest', o['flasks'], seg=8))
            extra.append(cyl((dx, 0.735, zf + 0.008), 0.009, 0.014, 'chest', '#1E2226', seg=6))
    if o.get('headband'):
        hp = m['piv']['head']
        hk = (fmat == 'Hair') | (fmat == 'HairBase') | (fmat == 'Skin')
        hk &= bname == 'head'
        hv = P[F[hk]].reshape(-1, 3)
        yb = 0.955
        ring_v = hv[np.abs(hv[:, 1] - yb) < 0.012]
        cx, cz = ring_v[:, 0].mean(), ring_v[:, 2].mean()
        ang = np.arctan2(ring_v[:, 2] - cz, ring_v[:, 0] - cx); rad = np.hypot(ring_v[:, 0] - cx, ring_v[:, 2] - cz)
        seg = 20; rr = np.zeros(seg + 1)
        for i in range(seg):
            a0 = -np.pi + 2 * np.pi * i / seg
            d = np.abs((ang - a0 - np.pi / seg + np.pi) % (2 * np.pi) - np.pi)
            rr[i] = rad[d < 2 * np.pi / seg].max() + 0.003
        rr[seg] = rr[0]
        rr = (np.roll(rr[:seg], 1) + 2 * rr[:seg] + np.roll(rr[:seg], -1)) / 4; rr = np.append(rr, rr[0])
        extra.append(ring((cx, yb, cz), rr, 0.022, 'head', o['headband'], thick=0.008, seg=seg))
    if o.get('watch'):
        # Montre GPS au poignet gauche : bracelet (anneau) et cadran.
        side = o.get('watch_side', 'L')
        fk = (fmat == 'Skin') & (bname == 'fore' + side)
        hy = m['piv']['hand' + side][1] + 0.032
        wv = P[F[fk]].reshape(-1, 3); wv = wv[np.abs(wv[:, 1] - hy) < 0.008]
        cx, cz = wv[:, 0].mean(), wv[:, 2].mean()
        r = np.hypot(wv[:, 0] - cx, wv[:, 2] - cz).max() + 0.002
        extra.append(ring((cx, hy, cz), np.full(17, r), 0.012, 'fore' + side, o['watch'], thick=0.004, seg=16) + (0.5,))
        sx = np.sign(cx)
        extra.append(cyl((cx + sx * (r + 0.002), hy, cz), 0.0085, 0.005, 'fore' + side, '#1E2226', seg=12, axis=0) + (0.9,))
        extra.append(cyl((cx + sx * (r + 0.0047), hy, cz), 0.0068, 0.0008, 'fore' + side, o.get('watch_face', '#7FD8F5'), seg=12, axis=0) + (1.0,))
    return C3, G, extra


def assemble(m, o):
    m = outfit_cuts(m, o)
    C, G, extra = dress(m, o)
    P, N, F = m['P'], m['N'], m['F']
    tri = F.reshape(-1)
    pos = [P[tri]]; nor = [N[tri]]; col = [C.reshape(-1, 3)]; gl = [np.repeat(G, 3)]
    b0 = [m['b0'][tri]]; b1 = [m['b1'][tri]]; w = [m['w'][tri]]
    for e in extra:
        V, Nn, bone, color = e[:4]
        pos.append(V); nor.append(Nn); col.append(np.tile(hexc(color), (len(V), 1)))
        gl.append(np.full(len(V), e[4] if len(e) > 4 else 0.3))
        b0.append(np.full(len(V), BI[bone])); b1.append(np.full(len(V), BI[bone])); w.append(np.ones(len(V)))
    pos, nor, col, gl, b0, b1, w = [np.concatenate(x) for x in (pos, nor, col, gl, b0, b1, w)]
    # Occlusion ambiante cuite (aisselles, cou, plis, dessous du gilet), en sRGB.
    vis = smooth.ambient_occlusion(pos, nor)
    ao = 0.42 + 0.58 * vis
    col = np.clip(col * (ao ** (1 / 2.2))[:, None], 0, 1)
    return pos, nor, col, b0, b1, w, gl


def to_app(p):
    """Regard vers +z, gauche en +x -> regard vers +x (comme les autres compagnons)."""
    return np.stack([p[..., 2], p[..., 1], -p[..., 0]], -1)


def export(m, o, name):
    pos, nor, col, b0, b1, w, gl = assemble(m, o)
    bones = []
    for nm, par, role, rank in BONES:
        p = m['piv'][nm]
        bones.append({'parent': BI[par] if par else -1, 'role': role, 'rank': rank, 'p': to_app(p).tolist()})
    f32 = lambda a: base64.b64encode(np.ascontiguousarray(a, dtype=np.float32).tobytes()).decode()
    u8 = lambda a: base64.b64encode(np.ascontiguousarray(a, dtype=np.uint8).tobytes()).decode()
    data = {'pos': f32(to_app(pos)), 'nor': f32(to_app(nor)), 'col': f32(col),
            'b0': u8(b0), 'b1': u8(b1), 'w': f32(w), 'count': int(len(pos)), 'bones': bones,
            # Matière (brillance 1..254, 0 = éclairage simple) et ombre au sol adoucie.
            'mat': u8(np.clip(np.round(1 + gl * 253), 1, 254)), 'softShadow': True,
            'kind': 6, 'eyeR': 0.0, 'headR': 0.12}
    os.makedirs('/tmp/rig', exist_ok=True)
    json.dump(data, open(f'/tmp/rig/{name}.json', 'w'))
    print(name, 'triangles', len(pos) // 3)
    return pos, nor, col


if __name__ == '__main__':
    src = {'femme': sys.argv[1], 'homme': sys.argv[2]}
    cache = {}
    for name, o in OUTFITS.items():
        if o['src'] not in cache:
            cache[o['src']] = load(src[o['src']])
        export(cache[o['src']], o, name)
