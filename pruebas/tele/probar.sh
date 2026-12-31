#!/bin/sh
# Prueba lo de ver en la tele contra una de mentira. Necesita openssl y python3
set -e
cd "$(dirname "$0")/../.."; A=/usr/lib/android-sdk/platforms/android-23/android.jar; J=/usr/share/java/com.android.json.jar; D=$(mktemp -d); F=app/src/main/java/es/ivan/hop
openssl req -x509 -newkey rsa:2048 -nodes -keyout $D/k -out $D/c -days 2 -subj /CN=tele 2>/dev/null; cat $D/k $D/c > $D/t.pem
javac -encoding UTF-8 -nowarn -Xlint:-options -cp $J:$A -source 8 -target 8 -d $D $F/Cast.java $F/Emisor.java $F/Srt.java $F/Buscador.java pruebas/tele/*.java
java -cp $D:$J es.ivan.hop.ProbarBuscador
head -c 3000000 /dev/urandom > $D/v.mkv
python3 pruebas/tele/tele_falsa.py $D/t.pem 18009 $1 & T=$!
sleep 1; java -cp $D:$J es.ivan.hop.ProbarTele 18009 $D/v.mkv; kill $T; rm -rf $D
