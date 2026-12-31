<p align="center">
  <img src="docs/icono.png" width="120" alt="Ícono de Flypi Music">
</p>
<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/logo_wordmark_dark.png">
    <img src="docs/logo_wordmark_light.png" width="320" alt="Flypi Music">
  </picture>
</p>
<p align="center">Tu música en Android, sin anuncios.</p>

## Funciones

| | |
|---|---|
| **Búsqueda** | Por canción o artista, con reproducción de solo audio |
| **Podcasts** | Buscar podcasts de YouTube Music y escuchar sus episodios, en Android y PC |
| **Inicio** | Atajos a escuchados recientemente, favoritos y playlists |
| **Artistas y videos** | Página del artista con más canciones y, en Android, video integrado; la música sigue sonando mientras el video va silenciado |
| **Segundo plano** | Controles multimedia fuera de la app |
| **Cola** | Aleatorio, repetir y edición; se recuerda la última sesión |
| **Biblioteca** | Favoritos, historial (50) y playlists |
| **Wrapped** | Reproducciones, tiempo escuchado y canciones/artista más escuchados del año; datos locales |
| **Sin conexión** | Descargas y caché de audio de hasta 512 MB |
| **Letras** | Desde [LRCLIB](https://lrclib.net), sincronizadas cuando están disponibles |
| **Sonido** | Ecualizador y refuerzo de graves (según el dispositivo) |
| **Apariencia** | Tema claro, oscuro o del sistema |

## Instalar

1. Abrí la pestaña **Actions** y entrá a la última ejecución en verde de **Compilar APK**.
2. Descargá el artefacto `flypi-music-debug` y descomprimilo.
3. Instalá `app-debug.apk` en el teléfono (Android 7.0 o superior).

Es una compilación de prueba (debug). Si al actualizar Android rechaza la instalación porque la firma no coincide, hay que desinstalar la versión anterior, y eso borra favoritos, playlists y descargas.

## Versión para PC (Windows 7 o superior, 64 bits)

1. En **Actions**, abrí la última ejecución en verde de **Compilar PC**.
2. Descargá `flypi-music-pc-windows` y descomprimilo.
3. Abrí `Flypi Music.bat`. Trae Java y VLC incluidos.

Tiene inicio personalizado, búsqueda, páginas de artista, reproducción, cola, aleatorio, repetir, favoritos, historial, playlists, Wrapped, letras y tema claro u oscuro. Todavía no tiene descargas ni ecualizador. Doble clic reproduce; clic derecho abre las opciones.

Wrapped empieza a contar desde esta versión y guarda las estadísticas en el dispositivo.
En PC, **Configurar Discord** activa Rich Presence con Discord abierto y la Application ID pública de una aplicación de Discord. Esta conexión no está disponible en Android.
En Android, el video depende de que la canción tenga un stream MP4 progresivo compatible; no todos los videos ofrecen ese formato.

## Compilar

Con JDK 17 y el SDK de Android:

```bash
./gradlew assembleDebug
```

## Tecnología

Kotlin · Jetpack Compose · Media3 · [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) · OkHttp · Coil

## Estructura

```
app/src/main/java/com/example/musica/
├── data/     búsqueda, biblioteca, descargas, letras y ecualizador
├── player/   servicio de reproducción, cola y efectos
└── ui/       pantallas y tema
```

## Avisos

- Proyecto personal, sin relación con YouTube ni Google.
- NewPipeExtractor se distribuye bajo GPLv3: si compartís la app, tenés que cumplir esa licencia.
- El uso de la extracción va contra los términos de YouTube; la app no es apta para Google Play.
