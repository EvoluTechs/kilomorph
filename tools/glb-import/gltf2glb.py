"""Convertit un .gltf (+ .bin et textures PNG à côté) en .glb autonome, textures réduites.

Usage : python3 gltf2glb.py <dossier glTF> <dossier de sortie> [taille max des textures, 512]
Sert au Stylized Nature MegaKit de Quaternius (CC0), livré en .gltf.
"""
import glob, io, json, os, struct, sys
from PIL import Image

src, dst = sys.argv[1], sys.argv[2]
size = int(sys.argv[3]) if len(sys.argv) > 3 else 512
os.makedirs(dst, exist_ok=True)
for path in sorted(glob.glob(os.path.join(src, '*.gltf'))):
    G = json.load(open(path))
    base = os.path.dirname(path)
    blob = bytearray(open(os.path.join(base, G['buffers'][0]['uri']), 'rb').read())
    for img in G.get('images', []):
        im = Image.open(os.path.join(base, img.pop('uri')))
        im.thumbnail((size, size))
        b = io.BytesIO(); im.save(b, 'PNG', optimize=True)
        while len(blob) % 4:
            blob.append(0)
        G['bufferViews'].append({'buffer': 0, 'byteOffset': len(blob), 'byteLength': len(b.getvalue())})
        img['bufferView'] = len(G['bufferViews']) - 1
        img['mimeType'] = 'image/png'
        blob += b.getvalue()
    while len(blob) % 4:
        blob.append(0)
    G['buffers'] = [{'byteLength': len(blob)}]
    js = json.dumps(G, separators=(',', ':')).encode()
    js += b' ' * (-len(js) % 4)
    out = struct.pack('<III', 0x46546C67, 2, 12 + 8 + len(js) + 8 + len(blob))
    out += struct.pack('<II', len(js), 0x4E4F534A) + js + struct.pack('<II', len(blob), 0x004E4942) + bytes(blob)
    name = os.path.splitext(os.path.basename(path))[0]
    open(os.path.join(dst, name + '.glb'), 'wb').write(out)
    print(name, len(out) // 1024, 'Ko')
