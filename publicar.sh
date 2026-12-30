#!/bin/sh
# Sube Hop-<versión>.apk a la rama descargas, que solo guarda la última versión. Uso: sh publicar.sh 1.13 "Qué cambia"
set -e
cd "$(dirname "$0")"
v="$1"; a="$PWD/Hop-$v.apk"; d=$(mktemp -d)
[ -f "$a" ] || { echo "Falta $a"; exit 1; }
git fetch -q origin descargas; antes=$(git rev-parse FETCH_HEAD)
git worktree add -q --detach "$d" "$antes"
trap 'git worktree remove --force "$d"' EXIT
cp pruebas/version.py "$d/../version-hop.py"
cd "$d"
git rm -rfq .
cp "$a" .
python3 "$d/../version-hop.py" "$v" "$2" > version.json
rm "$d/../version-hop.py"
git add -f "Hop-$v.apk" version.json
c=$(git -c user.name=Hop -c user.email=hop@localhost commit-tree "$(git write-tree)" -m "Hop $v")
git push -q --force-with-lease=descargas:"$antes" origin "$c:refs/heads/descargas"
echo "Subida: Hop $v"
