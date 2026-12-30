"""Escribe version.json para la rama descargas. Se ejecuta donde está el .apk."""
import hashlib, json, sys
b = open('Hop-%s.apk' % sys.argv[1], 'rb').read()
print(json.dumps({'version': sys.argv[1], 'sha256': hashlib.sha256(b).hexdigest(), 'bytes': len(b), 'notas': sys.argv[2]}, ensure_ascii=False, indent=1))
