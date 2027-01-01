# Hop 1.39

App y widget grande para el Xiaomi Mi 11 Lite 5G con LineageOS 24. Reúne series, anime, pelis, manga, cómic y libros: por dónde vas, qué te falta, cuándo acabarás y cuántas horas le has dedicado. No se instala en Android 14 o anterior.

## Instalar en LineageOS

1. Instala `Hop-1.39.apk` y dale permiso para ver vídeos: "Permitir todo".
2. Pulsa Crear la carpeta Hop y, en lo que enseña Android, "Usar esta carpeta". Queda en `Documents/Hop`. Es la única: todo lo que copies ahí se puede ver y leer sin más. Dentro, Hop crea Series, Anime, Pelis, Libros y Copias.
3. En Ajustes, sigue los pasos de Clave de TMDB (portadas) y de Clave de SubDL (subtítulos). Las dos son gratuitas.
4. Widget: mantén pulsado un hueco del inicio > Widgets > "Hop", y estíralo.

## De dónde sale cada dato

| Qué | Fuente | Precisión |
| --- | --- | --- |
| Series, anime y pelis | El reproductor de Hop | Exacta. Se guarda cada cinco segundos y las pausas no cuentan |
| Manga y cómic (.cbz, .zip, .pdf) y libros (.epub sin protección) | El lector de Hop | Exacta. Se guarda en cada página |
| Subtítulos en español | SubDL y, de respaldo, OpenSubtitles, con sus claves gratuitas | Con wifi se bajan solos y se ponen como vienen. Al abrir el vídeo solo se ajustan si es cosa de menos de cinco segundos |
| Capítulos que existen, portadas y sinopsis | TMDB; portadas de manga, AniList | Se guardan en el móvil |
| Todo lo demás | Hoy > un día > "Apuntar algo de este día" | La que pongas |

A internet solo salen los títulos, para buscar portadas, datos y subtítulos, y la consulta a GitHub si hay versión nueva. Horas e historial no salen del móvil. Al ver algo en la tele, el móvil se lo sirve directamente por el wifi de casa.

## Qué conserva los datos

- Actualizar LineageOS o la app: se conservan. Se instala encima, sin desinstalar. Antes de estrenar una versión, Hop guarda aparte la base de datos anterior (las dos últimas).
- Desinstalar, formatear o restablecer el móvil: se pierden. Para eso está la copia diaria, que hay que pasar al PC de vez en cuando.
- `app/pruebas.keystore` es la firma. Sin ella no se puede actualizar la app sin desinstalarla: guárdala.

## Código

| Archivo | Qué hace |
| --- | --- |
| `assets/index.html` | Todas las pantallas. Se dibujan con el visor web de Android, sin conexión |
| `Inicio.java` | Le pasa los datos a las pantallas y atiende los toques |
| `Huecos.java` | Con qué se llena el widget según lo que haya |
| `Widget.java` | El widget grande, nativo. `pruebas/widget.py` lo dibuja en el PC a partir de sus XML |
| `Calculo.java`, `Ritmo.java` | Qué falta, cuánto ocupa y cuándo acabas |
| `Catalogo.java` | TMDB y AniList |
| `Reproductor.java` | El vídeo, por debajo de la página, que pone los mandos y los subtítulos |
| `Maquina.java`, `Vlc.java`, `Reloj.java` | Los dos motores: el de Android, que gasta menos, y el de VLC para lo que él no entiende (Dolby, DTS, formatos raros) |
| `Tele.java`, `Teles.java`, `Buscador.java`, `Cast.java`, `Emisor.java` | Ver en la tele: el motor, buscarlas en el wifi, hablar con ellas (Google Cast) y servirles el vídeo y los subtítulos. Se prueba con `pruebas/tele/probar.sh` |
| `Ver.java` | Último recurso: abrirlo en la app de VLC, si está instalada |
| `Datos.java` | Base de datos SQLite |
| `Fuentes.java`, `Orden.java` | La carpeta de Hop, el reparto por categorías, copia diaria y "Me falta.txt" |
| `Lecturas.java`, `Zip.java`, `Pdf.java`, `Comic.java`, `Epub.java` | Manga y libros. Del .epub solo pasa texto e imágenes, sin nada que se pueda ejecutar |
| `Srt.java`, `Mkv.java`, `Sincro.java`, `Dentro.java` | Leer subtítulos, los que lleva dentro un .mkv y recolocarlos con el sonido o con otro que ya encaje |
| `Subtitulos.java`, `Anime.java`, `Repaso.java` | Buscar subtítulos y repaso con wifi aunque no abras la app |
| `Actualizar.java`, `Instalado.java` | Buscar e instalar versiones nuevas |
| `Nombres.java`, `Motor.java`, `Peticion.java` | Entender archivos, decidir qué toca y entender frases |

Compilar: `./compilar.sh 1.39 49` en Ubuntu, o Android Studio (sin comprobar). Pruebas sin móvil: `pruebas/Pruebas.java` y `pruebas/pantallas.py`.

`app/libs/vlc` es libVLC 3.7.6, de VideoLAN, con licencia LGPL 2.1 o posterior. La letra de los subtítulos, dentro de `index.html`, es Open Sans, con licencia OFL 1.1.

## Pendiente

1. Probar en el Xiaomi: nada se ha ejecutado aún en un móvil.
2. Recolocar subtítulos por el sonido en vídeos Dolby o DTS: hoy solo se hace si el vídeo trae otros subtítulos dentro.
3. Diccionario en el lector de libros.
4. IA local para entender frases.

## Publicar una versión

La firma (`app/pruebas.keystore`) no está en el repositorio a propósito: quien la tenga puede hacer pasar otra app por Hop. Hace falta para compilar, y si se pierde no se puede actualizar sin desinstalar.

1. Subir `versionCode` y `versionName` en `app/build.gradle`.
2. `./compilar.sh <versión> <código>` y pasar las pruebas: `sh pruebas/probar.sh` y `python3 pruebas/pantallas.py`.
3. `sh publicar.sh <versión> "<qué cambia>"`. Deja el `.apk` en la rama `descargas`, en lugar del anterior, y Hop lo encuentra en Ajustes > Buscar actualizaciones.
