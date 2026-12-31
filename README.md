<p align="center">
  <img src="docs/icono.png" width="120" alt="Ícono de Flypi Music">
</p>
<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/logo_wordmark_dark.png">
    <img src="docs/logo_wordmark_light.png" width="320" alt="Flypi Music">
  </picture>
</p>
<p align="center"><b>Tu música en Android y Windows, sin anuncios.</b></p>

<p align="center">
  <a href="https://github.com/flypi/flypi-music/releases/latest"><img src="https://img.shields.io/github/v/release/flypi/flypi-music?style=flat-square&label=versi%C3%B3n&color=4A6400" alt="Última versión"></a>
  <a href="https://github.com/flypi/flypi-music/releases"><img src="https://img.shields.io/github/downloads/flypi/flypi-music/total?style=flat-square&label=descargas&color=4A6400" alt="Descargas"></a>
  <a href="https://github.com/flypi/flypi-music/actions/workflows/apk.yml"><img src="https://img.shields.io/github/actions/workflow/status/flypi/flypi-music/apk.yml?branch=main&style=flat-square&label=APK" alt="Estado de la compilación del APK"></a>
  <a href="https://github.com/flypi/flypi-music/actions/workflows/pc.yml"><img src="https://img.shields.io/github/actions/workflow/status/flypi/flypi-music/pc.yml?branch=main&style=flat-square&label=PC" alt="Estado de la compilación de PC"></a>
</p>

<p align="center">
  <a href="https://github.com/flypi/flypi-music/releases/latest"><b>⬇ Descargar</b></a> ·
  <a href="#-funciones">Funciones</a> ·
  <a href="#-instalar">Instalar</a> ·
  <a href="#-compilar">Compilar</a>
</p>

---

## ✨ Funciones

| | | Android | PC |
|---|---|:---:|:---:|
| 🔎 **Búsqueda** | Por canción o artista, solo audio | ✅ | ✅ |
| 📃 **Cola** | Aleatorio, repetir y edición | ✅ | ✅ |
| ❤️ **Biblioteca** | Favoritos, historial y playlists | ✅ | ✅ |
| 🎤 **Letras** | De [LRCLIB](https://lrclib.net), sincronizadas si están disponibles | ✅ | ✅ |
| 🌗 **Apariencia** | Tema claro u oscuro | ✅ | ✅ |
| 📱 **Segundo plano** | Controles multimedia fuera de la app | ✅ | — |
| 📥 **Sin conexión** | Descargas y caché de hasta 512 MB | ✅ | — |
| 🎚️ **Sonido** | Ecualizador y graves (según el dispositivo) | ✅ | — |

## 📦 Instalar

Bajá los archivos de la [última versión](https://github.com/flypi/flypi-music/releases/latest).

**Android 7.0 o superior:** instalá el archivo `.apk` en el teléfono.

> [!WARNING]
> Es una compilación de prueba (debug) y cada versión puede salir con una firma distinta. Si Android rechaza la actualización, hay que desinstalar la anterior, y eso **borra favoritos, playlists y descargas**.

**Windows 7 o superior (64 bits):** descomprimí el `.zip` y abrí `Flypi Music.bat`. Trae Java y VLC incluidos. Doble clic reproduce; clic derecho abre las opciones.

## 🛠 Compilar

Con JDK 17 y el SDK de Android:

```bash
./gradlew assembleDebug
```

## 🧩 Tecnología

Kotlin · Jetpack Compose · Media3 · [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) · OkHttp · Coil

## 🗂 Estructura

```
app/src/main/java/com/example/musica/
├── data/     búsqueda, biblioteca, descargas, letras y ecualizador
├── player/   servicio de reproducción, cola y efectos
└── ui/       pantallas y tema
```

## ⚠️ Avisos

- Proyecto personal, sin relación con YouTube ni Google.
- NewPipeExtractor se distribuye bajo GPLv3: si compartís la app, tenés que cumplir esa licencia.
- El uso de la extracción va contra los términos de YouTube; la app no es apta para Google Play.

## 🚀 Publicar una versión

En **Releases → Draft a new release**, creá un tag que empiece con `v` (por ejemplo `v0.2`) y publicá. GitHub Actions compila las dos apps y le agrega los archivos a la release. Antes, actualizá `versionName` y `versionCode` en `app/build.gradle.kts`.
