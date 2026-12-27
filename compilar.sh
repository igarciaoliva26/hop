#!/bin/sh
# Compila sin Android Studio ni internet, con los paquetes de Ubuntu/Debian:
# aapt apksigner zipalign dalvik-exchange android-sdk-platform-23
set -e
cd "$(dirname "$0")"
J=/usr/lib/android-sdk/platforms/android-23/android.jar; M=app/src/main; B=$(mktemp -d); P=es.ivan.hop; V=${1:-0.1}
mkdir -p "$B/gen" "$B/cls"
sh app/libs/vlc/compilar.sh "$B/cls"
sed "s/<manifest /<manifest package=\"$P\" /" $M/AndroidManifest.xml > "$B/AndroidManifest.xml"
aapt package -f -M "$B/AndroidManifest.xml" -S $M/res -A $M/assets -I $J -J "$B/gen" -F "$B/a.apk" --min-sdk-version 35 --target-sdk-version 35 --version-code "${2:-1}" --version-name "$V" -0 arsc
javac -encoding UTF-8 -nowarn -Xlint:-options -cp "app/libs/xz-1.9.jar:$B/cls" -source 8 -target 8 -bootclasspath $J -d "$B/cls" $(find $M/java "$B/gen" -name '*.java')
(cd "$B/cls" && unzip -q "$OLDPWD/app/libs/xz-1.9.jar" 'org/*')
dalvik-exchange --dex --min-sdk-version=26 --output="$B/classes.dex" "$B/cls"
mkdir -p "$B/lib/arm64-v8a" && cp app/libs/vlc/arm64-v8a/*.so "$B/lib/arm64-v8a/" # comprimidas: Android las saca al instalar
(cd "$B" && zip -q -0 a.apk classes.dex && zip -q -9 -r a.apk lib)
zipalign -f 4 "$B/a.apk" "$B/b.apk"
apksigner sign --ks app/pruebas.keystore --ks-pass pass:android --min-sdk-version 28 --v4-signing-enabled false --out "Hop-$V.apk" "$B/b.apk"
rm -rf "$B"
echo "Hecho: Hop-$V.apk"
