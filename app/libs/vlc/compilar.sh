#!/bin/sh
# Compila la parte Java de libVLC para Java 8, que es lo que admite dalvik-exchange. Uso: compilar.sh <carpeta de salida>
set -e
V=$(cd "$(dirname "$0")" && pwd); T=$(mktemp -d)
unzip -q "$V/libvlc-all-3.7.6-sources.jar" 'org/*' -d "$T"
sed -i 's/VERSION_CODES\.R\b/VERSION_CODES.M + 7/;s/VERSION_CODES\.P\b/VERSION_CODES.M + 5/;s/VERSION_CODES\.O\b/VERSION_CODES.M + 3/;s/VERSION_CODES\.N_MR1\b/VERSION_CODES.M + 2/;s/VERSION_CODES\.N\b/VERSION_CODES.M + 1/' "$T/org/videolan/libvlc/util/AndroidUtil.java"
rm "$T/org/videolan/libvlc/VideoHelper.java" "$T/org/videolan/libvlc/util/VLCVideoLayout.java" "$T/org/videolan/libvlc/util/DisplayManager.java"
javac -encoding UTF-8 -nowarn -Xlint:none -source 8 -target 8 -bootclasspath /usr/lib/android-sdk/platforms/android-23/android.jar -d "$1" $(find "$T" "$V/apoyo" -name '*.java')
rm -rf "$T"
