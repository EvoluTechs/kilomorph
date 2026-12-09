#!/usr/bin/env python3
"""Objets de boutique tirés de GLB (familiers, déco d'île, chapeaux rigolos).

Chaque objet devient un petit modèle KMM4 statique (assets/models/shop/<id>.kmm) : triangles à
couleur par face, hauteur ramenée à 1, base à y = 0, centré en x/z, tous les sommets liés à l'os 0.
L'app le pose et le met à l'échelle (gl/ShopModels.kt).

    python3 shop.py <dossier des GLB> <dossier de sortie> <liste.tsv>

liste.tsv : id <tab> fichier.glb <tab> triangles [<tab> rotation y en degrés]
"""
import os, struct, sys
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import deco  # noqa: E402

MAGIC = 0x344D4D4B


def write_kmm(path, V, C):
    n = len(V)
    tri = V.reshape(-1, 3, 3)
    nrm = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    nrm /= np.maximum(np.linalg.norm(nrm, axis=1, keepdims=True), 1e-12)
    raw = np.zeros((n, 24), np.uint8)
    raw[:, :12] = V.astype('<f4').view(np.uint8).reshape(n, 12)
    nb = np.repeat((nrm * 127).round().astype(np.int8), 3, axis=0)
    raw[:, 12:15] = nb.view(np.uint8)
    rgb = np.repeat(np.clip(C * 255 + 0.5, 0, 255).astype(np.uint8), 3, axis=0)
    raw[:, 16:19] = rgb
    raw[:, 22] = 255
    hdr = struct.pack('<iiiifffiffii', MAGIC, n, n, 0, 0.5, 3.0, 1.0, 0, 0.0, 0.0, 0, 0)
    with open(path, 'wb') as f:
        f.write(hdr)
        f.write(raw.tobytes())


def main():
    src, out, lst = sys.argv[1:4]
    os.makedirs(out, exist_ok=True)
    for line in open(lst, encoding='utf-8'):
        line = line.strip()
        if not line or line.startswith('#'):
            continue
        parts = line.split('\t')
        oid, fn, target = parts[0], parts[1], int(parts[2])
        rot = float(parts[3]) if len(parts) > 3 and parts[3] else 0.0
        mode = parts[4] if len(parts) > 4 and parts[4] else None
        p = deco.build(os.path.join(src, fn), target, mode)
        V = np.array(p['p'], dtype=np.float64).reshape(-1, 3)
        if rot:
            a = np.radians(rot)
            x, z = V[:, 0].copy(), V[:, 2].copy()
            V[:, 0] = x * np.cos(a) + z * np.sin(a)
            V[:, 2] = -x * np.sin(a) + z * np.cos(a)
        c = np.array(p['c'])
        C = np.stack([(c >> 16) & 255, (c >> 8) & 255, c & 255], 1) / 255.0
        write_kmm(os.path.join(out, oid + '.kmm'), V, C)
        print(f'{oid}: {len(C)} triangles, l={p["w"]} p={p["d"]}')


if __name__ == '__main__':
    main()
