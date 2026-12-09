"""Éléments de décor des biomes (GLB) -> props.js pour tools/companion-render/trail.js.

Chaque modèle est lu en entier (tous les nœuds, toutes les primitives), réduit en nombre de
triangles, posé au sol (y = 0), centré, ramené à une hauteur de 1, puis colorié face par face
(couleur du matériau, ou couleur de la texture au centre de la face) : le rendu à facettes
s'accorde ainsi aux paysages procéduraux.

Usage : python3 deco.py <sortie props.js> nom=fichier.glb:triangles[:teinte] [...]
Teintes : rouge (roche du canyon), noir (bois calciné des Terres de Feu), f=RRGGBB (feuillage seul).
"""
import io, json, os, struct, sys
import numpy as np
from PIL import Image


def quat_mat(q):
    x, y, z, w = q
    return np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                     [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                     [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])


def node_matrix(n):
    if 'matrix' in n:
        return np.array(n['matrix'], dtype=np.float64).reshape(4, 4).T
    M = np.eye(4)
    M[:3, :3] = quat_mat(n.get('rotation', [0, 0, 0, 1])) * np.array(n.get('scale', [1, 1, 1]))
    M[:3, 3] = n.get('translation', [0, 0, 0])
    return M


def lin2srgb(c):
    c = np.clip(c, 0, 1)
    return np.where(c <= 0.0031308, c * 12.92, 1.055 * np.power(c, 1 / 2.4) - 0.055)


def load(path):
    """Renvoie une liste de groupes (P, I, UV ou None, couleur sRGB, texture RGBA ou None, découpe alpha)."""
    d = open(path, 'rb').read()
    jl = struct.unpack('<I', d[12:16])[0]
    G = json.loads(d[20:20 + jl])
    b0 = 20 + jl + 8

    def acc(i):
        a = G['accessors'][i]
        bv = G['bufferViews'][a['bufferView']]
        off = b0 + bv.get('byteOffset', 0) + a.get('byteOffset', 0)
        n = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4}[a['type']]
        dt = {5126: np.float32, 5125: np.uint32, 5123: np.uint16, 5121: np.uint8}[a['componentType']]
        stride = bv.get('byteStride')
        if stride and stride != n * np.dtype(dt).itemsize:
            raw = np.frombuffer(d, dtype=np.uint8, count=stride * a['count'], offset=off).reshape(a['count'], stride)
            arr = raw[:, :n * np.dtype(dt).itemsize].copy().view(dt)
        else:
            arr = np.frombuffer(d, dtype=dt, count=a['count'] * n, offset=off)
        return arr.reshape(a['count'], n) if n > 1 else arr

    texs = {}

    def texture(ti):
        if ti not in texs:
            img = G['images'][G['textures'][ti]['source']]
            bv = G['bufferViews'][img['bufferView']]
            o = b0 + bv.get('byteOffset', 0)
            t = Image.open(io.BytesIO(d[o:o + bv['byteLength']])).convert('RGBA')
            t.thumbnail((512, 512))
            texs[ti] = np.asarray(t, dtype=np.float64) / 255.0
        return texs[ti]

    groups = []

    def walk(ni, parent):
        n = G['nodes'][ni]
        M = parent @ node_matrix(n)
        if 'mesh' in n:
            for prim in G['meshes'][n['mesh']]['primitives']:
                if prim.get('mode', 4) != 4:
                    continue
                P = acc(prim['attributes']['POSITION']).astype(np.float64)
                P = P @ M[:3, :3].T + M[:3, 3]
                I = acc(prim['indices']).astype(np.int64).reshape(-1, 3) if 'indices' in prim else np.arange(len(P)).reshape(-1, 3)
                if np.linalg.det(M[:3, :3]) < 0:
                    I = I[:, ::-1]
                mat = G['materials'][prim['material']] if 'material' in prim else {}
                pbr = mat.get('pbrMetallicRoughness', {})
                col = lin2srgb(np.array(pbr.get('baseColorFactor', [1, 1, 1, 1])[:3]))
                uv = tex = None
                if 'baseColorTexture' in pbr and 'TEXCOORD_0' in prim['attributes']:
                    uv = acc(prim['attributes']['TEXCOORD_0']).astype(np.float64)
                    tex = texture(pbr['baseColorTexture']['index'])
                groups.append((P, I, uv, col, tex, mat.get('alphaMode') in ('MASK', 'BLEND')))
        for c in n.get('children', []):
            walk(c, M)

    for ni in G['scenes'][G.get('scene', 0)]['nodes']:
        walk(ni, np.eye(4))
    return groups


def decimate(P, I, UV, target, tmp='/tmp/_deco', keep_border=True):
    import pymeshlab
    os.makedirs(tmp, exist_ok=True)
    ms = pymeshlab.MeshSet()
    if UV is None:
        ms.add_mesh(pymeshlab.Mesh(vertex_matrix=P, face_matrix=I.astype(np.int32)))
        ms.meshing_merge_close_vertices()
        if len(I) > target:
            ms.meshing_decimation_quadric_edge_collapse(targetfacenum=int(target), qualitythr=0.3, preserveboundary=False,
                                                         optimalplacement=True)
        m = ms.current_mesh()
        return m.vertex_matrix(), m.face_matrix(), None
    Image.new('RGB', (4, 4)).save(f'{tmp}/t.png')
    with open(f'{tmp}/m.mtl', 'w') as f:
        f.write('newmtl m\nmap_Kd t.png\n')
    with open(f'{tmp}/m.obj', 'w') as f:
        f.write('mtllib m.mtl\nusemtl m\n')
        f.write(''.join(f'v {a:.6f} {b:.6f} {c:.6f}\n' for a, b, c in P))
        f.write(''.join(f'vt {u:.6f} {1 - v:.6f}\n' for u, v in UV))
        f.write(''.join(f'f {a+1}/{a+1} {b+1}/{b+1} {c+1}/{c+1}\n' for a, b, c in I))
    ms.load_new_mesh(f'{tmp}/m.obj')
    ms.meshing_merge_close_vertices()
    if len(I) > target:
        ms.meshing_decimation_quadric_edge_collapse_with_texture(targetfacenum=int(target), qualitythr=0.5,
                                                                 preserveboundary=keep_border, optimalplacement=True)
    m = ms.current_mesh()
    W = m.wedge_tex_coord_matrix().reshape(-1, 3, 2).copy()
    W[..., 1] = 1 - W[..., 1]
    return m.vertex_matrix(), m.face_matrix(), W


def components(P, I):
    """Pièces séparées du maillage (faces reliées par des sommets à la même position)."""
    key = np.round(P / (np.abs(P).max() * 1e-5 + 1e-12)).astype(np.int64)
    _, vid = np.unique(key, axis=0, return_inverse=True)
    vid = vid.reshape(-1)
    parent = np.arange(vid.max() + 1)

    def find(a):
        while parent[a] != a:
            parent[a] = parent[parent[a]]
            a = parent[a]
        return a
    for a, b, c in vid[I]:
        ra, rb, rc = find(a), find(b), find(c)
        parent[rb] = ra
        parent[find(rc)] = ra
    roots = np.array([find(v) for v in vid[I[:, 0]]])
    _, comp = np.unique(roots, return_inverse=True)
    return comp


def thin(P, I, target, seed=3):
    """Feuillage fait de milliers de petites feuilles : on en garde une partie, agrandies
    pour couvrir à peu près la même surface (la silhouette de l'arbre reste la même)."""
    comp = components(P, I)
    n = comp.max() + 1
    per = len(I) / n
    keep_n = max(1, int(target / per))
    if keep_n >= n:
        return P[I]
    rng = np.random.default_rng(seed)
    keep = rng.choice(n, keep_n, replace=False)
    grow = np.sqrt(n / keep_n)
    out = []
    for k in keep:
        tri = P[I[comp == k]]
        c = tri.reshape(-1, 3).mean(0)
        out.append(c + (tri - c) * grow)
    return np.concatenate(out)


def sample(tex, W, alpha=False):
    """Couleur moyenne de la texture sur chaque face (centre + milieux des sommets).
    Avec alpha=True : moyenne des seuls pixels opaques, et part opaque de la face."""
    h, w, _ = tex.shape
    fr = (0.6, 0.9) if alpha else (0.6,)
    pts = [W.mean(1)] + [(W[:, k] * f + W.mean(1) * (1 - f)) for f in fr for k in range(3)]
    acc, cov = 0, 0
    for p in pts:
        u = np.mod(p[:, 0], 1.0) * (w - 1)
        v = np.mod(p[:, 1], 1.0) * (h - 1)
        px = tex[v.astype(int), u.astype(int)]
        a = (px[:, 3:4] > 0.5) if alpha else 1
        acc = acc + px[:, :3] * a
        cov = cov + a
    if not alpha:
        return acc / len(pts)
    return acc / np.maximum(cov, 1), cov[:, 0] / len(pts)


def opaque_color(tex):
    m = tex[..., 3] > 0.5
    return tex[..., :3][m].mean(0)


def puffs(P, I, comp, target, base, seed=5):
    """Feuillage en cartes à découpe alpha (centaines de plans portant une grappe de feuilles) :
    les cartes sont regroupées en touffes, chaque touffe devient un volume à facettes (enveloppe
    convexe de quelques points), à la manière des arbres « low poly »."""
    from scipy.spatial import ConvexHull
    rng = np.random.default_rng(seed)
    n = comp.max() + 1
    cen = np.array([P[I[comp == k]].reshape(-1, 3).mean(0) for k in range(n)])
    k = int(np.clip(target // 34, 3, 24))
    C = cen[rng.choice(n, k, replace=False)]
    for _ in range(25):
        lab = ((cen[:, None] - C[None]) ** 2).sum(2).argmin(1)
        C = np.array([cen[lab == j].mean(0) if (lab == j).any() else C[j] for j in range(k)])
    tris, cols = [], []
    for j in range(k):
        cards = np.where(lab == j)[0]
        if len(cards) == 0:
            continue
        pts = []
        for c in cards:
            v = P[np.unique(I[comp == c])]
            m = v.mean(0)
            pts.append(m + (v - m) * 0.75)
        pts = np.concatenate(pts)
        # points les plus éloignés : une enveloppe à ~16 sommets, soit ~28 faces.
        sel = [int(((pts - pts.mean(0)) ** 2).sum(1).argmax())]
        dist = ((pts - pts[sel[0]]) ** 2).sum(1)
        for _ in range(min(15, len(pts) - 1)):
            sel.append(int(dist.argmax()))
            dist = np.minimum(dist, ((pts - pts[sel[-1]]) ** 2).sum(1))
        q = pts[sel]
        try:
            h = ConvexHull(q)
        except Exception:
            continue
        ctr = q.mean(0)
        for f in h.simplices:
            t = q[f]
            nrm = np.cross(t[1] - t[0], t[2] - t[0])
            if np.dot(nrm, t.mean(0) - ctr) < 0:
                t = t[::-1]
            tris.append(t)
        shade = base * (0.88 + 0.24 * rng.random())
        cols += [np.clip(shade * (0.94 + 0.12 * rng.random()), 0, 1) for _ in h.simplices]
    return np.array(tris), np.array(cols)


def tint_to(C, rgb):
    lum = (C * np.array([0.3, 0.59, 0.11])).sum(1, keepdims=True)
    ref = (rgb * np.array([0.3, 0.59, 0.11])).sum()
    return np.clip(rgb * lum / max(ref, 1e-3), 0, 1)


def tint(C, mode):
    """Recolore selon la luminosité de chaque face (garde le modelé, change la matière)."""
    lum = (C * np.array([0.3, 0.59, 0.11])).sum(1, keepdims=True)
    if mode == 'rouge':
        return np.clip(np.array([0.78, 0.36, 0.22]) * (0.55 + 0.9 * lum), 0, 1)
    if mode == 'noir':
        return np.clip(np.array([0.16, 0.13, 0.12]) + 0.22 * lum, 0, 1)
    raise ValueError('teinte inconnue : ' + mode)


def build(path, target, mode=None):
    leaf = None
    if mode and mode.startswith('f'):
        # Teinte du seul feuillage (cartes à découpe alpha), ex. f=E07A2E pour l'automne.
        leaf, mode = np.array([int(mode[2 + 2 * k:4 + 2 * k], 16) / 255 for k in range(3)]), None
    groups = load(path)
    # Le feuillage découpé (cartes alpha) pèse triple dans le partage du budget : l'écorce se
    # réduit bien, les touffes ont besoin de faces pour rester rondes.
    wt = [len(g[1]) * (3 if g[5] and g[2] is not None and g[4] is not None else 1) for g in groups]
    total = sum(wt)
    Vs, Cs = [], []
    for (P, I, UV, col, tex, cut), w in zip(groups, wt):
        t = max(12, int(target * w / total))
        if cut and tex is not None and UV is not None:
            comp = components(P, I)
            base = opaque_color(tex) * col if leaf is None else leaf
            ncomp = comp.max() + 1
            if ncomp > 150 or (ncomp >= 20 and len(I) / ncomp <= 2.5):
                # Cartes de feuilles (un quad par grappe).
                tri, C = puffs(P, I, comp, t, base)
            else:
                # Découpe alpha : on retire les faces presque transparentes, puis on réduit.
                _, cov = sample(tex, UV[I], alpha=True)
                I = I[cov >= 0.3]
                V, F, W = decimate(P, I, UV, t, keep_border=False)
                tri = V[F]
                C, cov = sample(tex, W, alpha=True)
                C[cov == 0] = base
                C = C * col
                if leaf is not None:
                    C = tint_to(C, leaf)
            Vs.append(tri.reshape(-1, 3))
            Cs.append(C)
            continue
        comp = components(P, I) if UV is None else None
        if comp is not None and comp.max() + 1 > 150 and len(I) / (comp.max() + 1) < 6:
            # Feuillage : beaucoup de petites pièces, qu'une réduction classique effacerait.
            tri, W = thin(P, I, t), None
            F = np.zeros((len(tri), 3), dtype=np.int64)
        else:
            V, F, W = decimate(P, I, UV, t)
            tri = V[F]
        if W is not None and tex is not None:
            C = sample(tex, W)[:, :3] * col
        else:
            C = np.tile(col, (len(F), 1))
        Vs.append(tri.reshape(-1, 3))
        Cs.append(C)
    V = np.concatenate(Vs)
    C = np.concatenate(Cs)
    if mode:
        C = tint(C, mode)
    lo, hi = V.min(0), V.max(0)
    V[:, 0] -= (lo[0] + hi[0]) / 2
    V[:, 2] -= (lo[2] + hi[2]) / 2
    V[:, 1] -= lo[1]
    V /= (hi[1] - lo[1])
    cols = [int(r * 255 + 0.5) << 16 | int(g * 255 + 0.5) << 8 | int(b * 255 + 0.5) for r, g, b in np.clip(C, 0, 1)]
    return {'p': [round(float(x), 4) for x in V.reshape(-1)], 'c': cols,
            'w': round(float((hi[0] - lo[0]) / (hi[1] - lo[1])), 3), 'd': round(float((hi[2] - lo[2]) / (hi[1] - lo[1])), 3)}


if __name__ == '__main__':
    out = sys.argv[1]
    props = {}
    for spec in sys.argv[2:]:
        name, rest = spec.split('=', 1)
        parts = rest.split(':')
        mode = None
        if not parts[-1].isdigit():
            mode = parts.pop()
        path, target = ':'.join(parts[:-1]), parts[-1]
        props[name] = build(path, int(target), mode)
        print(name, len(props[name]['c']), 'triangles, largeur', props[name]['w'], 'profondeur', props[name]['d'])
    with open(out, 'w') as f:
        f.write('// Généré par tools/glb-import/deco.py : décors GLB des biomes (triangles, couleur par face).\n')
        f.write('var TRAIL_PROPS = ' + json.dumps(props, separators=(',', ':')) + ';\n')
