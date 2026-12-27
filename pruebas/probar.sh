#!/bin/sh
# Pruebas de la lógica en el PC, sin móvil. Necesita además el paquete libandroid-json-java
set -e
cd "$(dirname "$0")/.."; A=/usr/lib/android-sdk/platforms/android-23/android.jar; D=$(mktemp -d); M=app/src/main
sed 's/<manifest /<manifest package="es.ivan.hop" /' $M/AndroidManifest.xml > $D/AndroidManifest.xml
sh app/libs/vlc/compilar.sh $D
aapt package -f -m -M $D/AndroidManifest.xml -S $M/res -I $A -J $D
javac -encoding UTF-8 -nowarn -Xlint:-options -cp $A:$D:app/libs/xz-1.9.jar -source 8 -target 8 -d $D $M/java/es/ivan/hop/*.java $D/es/ivan/hop/R.java pruebas/Pruebas.java
java -cp $D:app/libs/xz-1.9.jar:/usr/share/java/com.android.json.jar:$A es.ivan.hop.Pruebas
