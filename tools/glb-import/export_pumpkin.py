"""Prépare le compagnon test « Citrouille » pour l'app : squelette, peau, pose neutre,
texture. Écrit /tmp/citrouille.json (lu par export-external.js) et la texture WebP.

Usage : python3 export_pumpkin.py <fichier.glb> <dossier assets/models>
"""
import io, json, struct, sys, base64
import numpy as np
from PIL import Image
from rig_pumpkin import BONES, IDX, J, weights, bake

glb, out = sys.argv[1], sys.argv[2]
d = open(glb, 'rb').read()
jl = struct.unpack('<I', d[12:16])[0]
G = json.loads(d[20:20 + jl])
b0f = 20 + jl + 8


def acc(i):
    a = G['accessors'][i]; bv = G['bufferViews'][a['bufferView']]
    off = b0f + bv.get('byteOffset', 0) + a.get('byteOffset', 0)
    n = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3}[a['type']]
    dt = {5126: np.float32, 5125: np.uint32, 5123: np.uint16}[a['componentType']]
    arr = np.frombuffer(d, dtype=dt, count=a['count'] * n, offset=off)
    return arr.reshape(a['count'], n) if n > 1 else arr


prim = G['meshes'][0]['primitives'][0]
P = acc(prim['attributes']['POSITION']).astype(np.float64)
N = acc(prim['attributes']['NORMAL']).astype(np.float64)
UV = acc(prim['attributes']['TEXCOORD_0']).astype(np.float64)
I = acc(prim['indices']).astype(np.int64)
# Rotation du nœud (+90° autour de x) : debout, regard vers +z.
P = np.stack([P[:, 0], -P[:, 2], P[:, 1]], 1)
N = np.stack([N[:, 0], -N[:, 2], N[:, 1]], 1)

lab, b0, b1, w0 = weights(P)
targets = {'L': np.array([0.05, 0.05, 0.03]), 'R': np.array([-0.14, 0.045, -0.02])}
P2, N2, piv = bake(P, N, b0, b1, w0, targets, {'L': 0.64, 'R': 0.0})

# Recentrage (bassin à l'aplomb de l'origine, semelles au sol), puis regard vers +x
# comme les autres compagnons : (x, y, z) -> (z, y, -x).
root = piv['root']
shift = np.array([root[0], P2[:, 1].min(), root[2]])
def fix(p): q = p - shift; return np.stack([q[..., 2], q[..., 1], -q[..., 0]], -1)
def fixn(n): return np.stack([n[..., 2], n[..., 1], -n[..., 0]], -1)
P3 = fix(P2); N3 = fixn(N2)

bones = []
for b in BONES:
    name, parent, role, rank, _, _ = b
    bones.append({'parent': IDX[parent] if parent else -1, 'role': role, 'rank': rank, 'p': fix(piv[name]).tolist()})

# Triangles dépliés (le moteur dessine sans index).
tri = I
V = lambda a: a[tri].astype(np.float32)
uv = np.clip(UV[tri], 0, 1)
data = {
    'pos': base64.b64encode(V(P3).tobytes()).decode(), 'nor': base64.b64encode(V(N3).tobytes()).decode(),
    'uv': base64.b64encode(uv.astype(np.float32).tobytes()).decode(),
    'b0': base64.b64encode(b0[tri].astype(np.uint8).tobytes()).decode(),
    'b1': base64.b64encode(b1[tri].astype(np.uint8).tobytes()).decode(),
    'w': base64.b64encode(w0[tri].astype(np.float32).tobytes()).decode(),
    'count': int(len(tri)), 'bones': bones, 'kind': 3,
    'eyeR': 0.0, 'headR': 0.3,
}
json.dump(data, open('/tmp/citrouille.json', 'w'))
# Texture de couleur, réduite à 2048 px.
img = G['images'][G['textures'][G['materials'][0]['pbrMetallicRoughness']['baseColorTexture']['index']]['source']]
bv = G['bufferViews'][img['bufferView']]
tex = Image.open(io.BytesIO(d[b0f + bv.get('byteOffset', 0): b0f + bv.get('byteOffset', 0) + bv['byteLength']])).convert('RGB')
tex.resize((2048, 2048), Image.LANCZOS).save(f'{out}/citrouille.webp', 'WEBP', quality=88)
print('sommets', len(tri), 'os', len(bones), 'hauteur', P3[:, 1].max())
