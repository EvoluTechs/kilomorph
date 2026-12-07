"""Lit un GLB (un seul maillage texturé), applique la rotation du nœud, pose le modèle
au sol, réduit le nombre de triangles (en gardant la texture) et enregistre le tout.

Usage : python3 prep.py <fichier.glb> <sortie.npz> <texture.webp> [triangles max]
"""
import io, json, struct, sys
import numpy as np
from PIL import Image


def quat_mat(q):
    x, y, z, w = q
    return np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                     [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                     [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])


def load(path):
    d = open(path, 'rb').read()
    jl = struct.unpack('<I', d[12:16])[0]
    G = json.loads(d[20:20 + jl])
    b0 = 20 + jl + 8

    def acc(i):
        a = G['accessors'][i]; bv = G['bufferViews'][a['bufferView']]
        off = b0 + bv.get('byteOffset', 0) + a.get('byteOffset', 0)
        n = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3}[a['type']]
        dt = {5126: np.float32, 5125: np.uint32, 5123: np.uint16}[a['componentType']]
        arr = np.frombuffer(d, dtype=dt, count=a['count'] * n, offset=off)
        return arr.reshape(a['count'], n) if n > 1 else arr
    node = G['nodes'][G['scenes'][G.get('scene', 0)]['nodes'][0]]
    prim = G['meshes'][node['mesh']]['primitives'][0]
    P = acc(prim['attributes']['POSITION']).astype(np.float64)
    UV = acc(prim['attributes']['TEXCOORD_0']).astype(np.float64)
    I = acc(prim['indices']).astype(np.int64).reshape(-1, 3)
    R = quat_mat(node.get('rotation', [0, 0, 0, 1]))
    S = np.array(node.get('scale', [1, 1, 1]))
    P = (P * S) @ R.T + np.array(node.get('translation', [0, 0, 0]))
    mat = G['materials'][prim['material']]
    img = G['images'][G['textures'][mat['pbrMetallicRoughness']['baseColorTexture']['index']]['source']]
    bv = G['bufferViews'][img['bufferView']]
    tex = Image.open(io.BytesIO(d[b0 + bv.get('byteOffset', 0): b0 + bv.get('byteOffset', 0) + bv['byteLength']])).convert('RGB')
    return P, UV, I, tex


def decimate(P, UV, I, target, tmp='/tmp/_dec'):
    """Réduction quadrique qui respecte les coutures de texture (via un OBJ temporaire)."""
    import os, pymeshlab
    os.makedirs(tmp, exist_ok=True)
    Image.new('RGB', (4, 4)).save(f'{tmp}/t.png')
    with open(f'{tmp}/m.mtl', 'w') as f:
        f.write('newmtl m\nmap_Kd t.png\n')
    with open(f'{tmp}/m.obj', 'w') as f:
        f.write('mtllib m.mtl\nusemtl m\n')
        f.write(''.join(f'v {a:.6f} {b:.6f} {c:.6f}\n' for a, b, c in P))
        f.write(''.join(f'vt {u:.6f} {1 - v:.6f}\n' for u, v in UV))
        f.write(''.join(f'f {a+1}/{a+1} {b+1}/{b+1} {c+1}/{c+1}\n' for a, b, c in I))
    ms = pymeshlab.MeshSet()
    ms.load_new_mesh(f'{tmp}/m.obj')
    ms.meshing_merge_close_vertices()
    if len(I) > target:
        ms.meshing_decimation_quadric_edge_collapse_with_texture(targetfacenum=int(target), qualitythr=0.6, preserveboundary=True, optimalplacement=True)
    ms.compute_normal_per_vertex()
    m = ms.current_mesh()
    W = m.wedge_tex_coord_matrix().reshape(-1, 3, 2).copy()
    W[..., 1] = 1 - W[..., 1]
    return m.vertex_matrix(), m.face_matrix(), W, m.vertex_normal_matrix()


if __name__ == '__main__':
    src, out, texout = sys.argv[1:4]
    target = int(sys.argv[4]) if len(sys.argv) > 4 else 30000
    P, UV, I, tex = load(src)
    P[:, 1] -= P[:, 1].min()
    V, F, W, N = decimate(P, UV, I, target)
    np.savez(out, V=V, F=F, W=W, N=N)
    tex.resize((2048, 2048), Image.LANCZOS).save(texout, 'WEBP', quality=86)
    print(src.split('/')[-1], 'triangles', len(I), '->', len(F), 'box', V.min(0).round(2), V.max(0).round(2))
