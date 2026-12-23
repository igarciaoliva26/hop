# Hop 0.8

App y widget grande para el Xiaomi Mi 11 Lite 5G con LineageOS 24. Reúne series, anime, pelis, manga y cómic: por dónde vas, qué te falta, cuándo acabarás y cuántas horas le has dedicado. No se instala en Android 14 o anterior.

## Instalar en LineageOS

1. Instala VLC y Mihon. Abre VLC una vez y dale acceso a todos los archivos.
2. Instala `Hop-0.8.apk` y dale permiso para ver vídeos: "Permitir todo".
3. En Ajustes elige una carpeta por categoría, la carpeta de almacenamiento de Mihon (dentro tiene `autobackup`) y una carpeta para las copias. Android no deja elegir `Download` ni la raíz del móvil: crea carpetas dentro de `Movies` y `Documents`.
4. En Ajustes > Clave de TMDB, sigue los pasos para la clave gratuita de TMDB.
5. Widget: mantén pulsado un hueco del inicio > Widgets > "Hop", y estíralo.

## De dónde sale cada dato

| Qué | Fuente | Precisión |
| --- | --- | --- |
| Series, anime y pelis | VLC devuelve el minuto al cerrar | Exacta si abres el vídeo desde esta app o el widget |
| Manga y cómic | Copia automática de Mihon, cada 12 horas | Capítulo y tiempo exactos, con hasta 12 horas de retraso |
| Capítulos que existen, portadas y sinopsis | TMDB; portadas de manga, AniList | Se guardan en el móvil |
| Todo lo demás | Hoy > un día > "Apuntar algo de este día" | La que pongas |

A internet solo salen los títulos, para buscarlos en TMDB y AniList. Horas e historial no salen del móvil.

## Qué conserva los datos

- Actualizar LineageOS o la app: se conservan. Se instala encima, sin desinstalar. Antes de estrenar una versión, Hop guarda aparte la base de datos anterior (las dos últimas).
- Desinstalar, formatear o restablecer el móvil: se pierden. Para eso está la copia diaria, que hay que pasar al PC de vez en cuando.
- `app/pruebas.keystore` es la firma. Sin ella no se puede actualizar la app sin desinstalarla: guárdala.

## Código

| Archivo | Qué hace |
| --- | --- |
| `assets/index.html` | Todas las pantallas. Se dibujan con el visor web de Android, sin conexión |
| `Inicio.java` | Le pasa los datos a las pantallas y atiende los toques |
| `Widget.java` | El widget grande, nativo |
| `Calculo.java`, `Ritmo.java` | Qué falta, cuánto ocupa y cuándo acabas |
| `Catalogo.java` | TMDB y AniList |
| `Ver.java` | Abre el reproductor y apunta el minuto |
| `Datos.java` | Base de datos SQLite |
| `Fuentes.java` | Lee Mihon, hace la copia diaria y escribe "Me falta.txt" |
| `Nombres.java`, `Motor.java`, `Peticion.java`, `Mihon.java` | Entender archivos, decidir qué toca, entender frases y copias de Mihon |

Compilar: `./compilar.sh 0.8 8` en Ubuntu, o Android Studio (sin comprobar). Pruebas sin móvil: `pruebas/Pruebas.java` y `pruebas/pantallas.py`.

## Pendiente

1. Probar en el Xiaomi: nada se ha ejecutado aún en un móvil.
2. Manga en "Me falta": Mihon no dice en su copia qué capítulos están descargados.
3. IA local para entender frases.

## Publicar una versión

La firma (`app/pruebas.keystore`) no está en el repositorio a propósito: quien la tenga puede hacer pasar otra app por Hop. Hace falta para compilar, y si se pierde no se puede actualizar sin desinstalar.

1. Subir `versionCode` y `versionName` en `app/build.gradle`.
2. `./compilar.sh <versión> <código>` y pasar las pruebas: `sh pruebas/probar.sh` y `python3 pruebas/pantallas.py`.
3. Crear una Release con la etiqueta `v<versión>` y adjuntar el `.apk`. Obtainium la detecta solo.
