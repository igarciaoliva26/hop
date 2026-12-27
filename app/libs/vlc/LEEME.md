# libVLC 3.7.6

El motor de VLC, de VideoLAN, con licencia LGPL 2.1 o posterior. Las bibliotecas están sin modificar y solo va lo del Xiaomi (arm64-v8a).

- Origen: https://repo1.maven.org/maven2/org/videolan/android/libvlc-all/3.7.6/
- Código completo: https://code.videolan.org/videolan/libvlcjni y https://code.videolan.org/videolan/vlc
- `apoyo/` son sustitutos mínimos de AndroidX y de las tres clases de pantalla de VLC, que Hop no usa. `compilar.sh` cambia además, al vuelo, las constantes de versiones de Android que el SDK 23 no conoce.
