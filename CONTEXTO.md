# App de música Flypi Music (com.flypimusic.music): contexto para continuar

## Qué es
App Android sin anuncios, tipo YT Music. Kotlin, Jetpack Compose, Media3 1.11.1,
NewPipeExtractor v0.27.2, OkHttp, Coil. minSdk 24, compile/target 36, AGP 8.13.2,
Kotlin 2.5.0, Gradle 8.14.3, con desugaring (obligatorio para NewPipeExtractor).

## Estado
- El código de los Turnos 1 a 7 nunca se compiló en el entorno donde se escribió
  (sin SDK de Android ni acceso a YouTube). Se revisaron las APIs principales contra
  el código fuente de las librerías. El usuario indica que lo tiene funcionando.
- APK en la nube: `.github/workflows/apk.yml` (GitHub Actions, artefacto `musica-debug`).
- La PC del usuario (Windows 7, 3 GB de RAM) no corre el Android Studio actual.

## Archivos (app/src/main/java/com/example/musica)
| Archivo | Contenido |
|---|---|
| `data/extractor/MusicExtractor.kt` | `Song`, `PlayableAudio` (con `userAgent`), interfaz `MusicExtractor`, `NewPipeMusicExtractor` |
| `data/LibraryStore.kt` | Favoritos, historial (50) y playlists en `SharedPreferences("library")`, con StateFlow |
| `player/MusicPlaybackService.kt` | `MediaSessionService`, `StreamResolver`, `ResolvingAudioDataSource`, `RecoveryListener`, `HistoryRecorder`, `SimpleCache` |
| `player/QueueStore.kt` | Cola, índice, posición, shuffle y repeat en `SharedPreferences("queue")` |
| `player/MediaControllerManager.kt` | `PlayerState` (StateFlow) y órdenes vía `MediaController` |
| `ui/BasicMusicScreen.kt` | `MusicUiState`, buscador, `SongRow`, `MiniPlayer`, íconos propios |
| `MainActivity.kt` | Incluye `MusicViewModel` (no está en un archivo aparte) y `MainActivity` |

## Hecho por turno
1. Búsqueda en YouTube Music, extracción de solo audio (mayor bitrate, pista original) y reproducción.
2. Servicio en segundo plano, controles multimedia, cola, shuffle/repeat, prefetch de la
   siguiente, renovación ante 403/410 o URL vencida y reintento/salto ante errores.
3. Persistencia de la última sesión (se restaura en pausa, sin usar la red) y mini-reproductor.
4. Caché de audio en disco (LRU 512 MB, `cacheDir/audio`).
5. Favoritos e historial, con chips Buscar, Favoritos e Historial.
6. Playlists locales: crear, borrar, agregar y quitar canciones (sin duplicados) y reproducir como cola.
7. Identidad Flypi Music (`applicationId`/`namespace` com.flypimusic.music, código en paquetes
   com.example.musica), tema claro/oscuro/sistema (`ui/theme/`) e ícono adaptativo.
8. Now Playing a pantalla completa, cola editable, ajustes (borrar historial, vaciar caché, permiso de notificaciones) y logos propios; se quitó una `}` sobrante en `BasicMusicScreen.kt` (Turno 8 sin compilar).
9. Descargas offline en `filesDir/downloads` (`data/DownloadStore.kt`), pestaña Descargas, botón con estado y reproducción local primero (`player/LocalFirstDataSource.kt`); solo descarga mientras la app siga viva (Turno 9 sin compilar).
10. Edición de playlists: renombrar, quitar temas y reordenar con subir/bajar (Turno 10 sin compilar).
11. Letras desde LRCLIB (`data/lyrics/`, `ui/LyricsPanel.kt`) en Now Playing, con LRC básico y caché en memoria y `cacheDir/lyrics` (Turno 11 sin compilar).
12. Ecualizador y refuerzo de graves (`player/AudioEffectsController.kt`, `data/equalizer/`, `ui/EqualizerScreen.kt`), accesible desde Now Playing y Ajustes (Turno 12 sin compilar).

## Compilación
- Kotlin 2.5.0 (lo exige NewPipeExtractor v0.27.2) con Gradle 8.14.3 (fijado en `gradle/wrapper/`) y AGP 8.13.2.

## Cosas que no hay que romper
- El `User-Agent` es propio de cada canción (`PlayableAudio.userAgent`).
- `mediaId` = URL de la canción. La URL firmada del audio nunca se guarda.
- La clave de caché es la URL de la canción. `ResolvingAudioDataSource.getUri()` devuelve
  esa URL estable, y si cambia el formato del stream se borra la entrada antes de mezclar bytes.
- `onDestroy`: primero se libera el player, después la caché y la base de datos.
- El controller no envía la URI; `SessionCallback.onAddMediaItems` la reconstruye.
- No hay dependencia `material-icons`: los íconos son `ImageVector` en `BasicMusicScreen.kt`.

## Pendiente
- Más adelante: rediseño de la UI (hay mockups en la
  cuenta original: Buscar, Reproductor, Cola y Letra; no viajan en este zip).

## Notas
- Si fallan la búsqueda o la reproducción de un día para otro, actualizar NewPipeExtractor.
- NewPipeExtractor es GPLv3, y el uso va contra los términos de YouTube (no apto para Play Store).

## Rediseño de navegación
- Secciones en barra inferior, título por sección y mini-reproductor compacto (buscar en la canción, anterior, aleatorio, repetir y agregar a playlist quedan en Now Playing). Identidad propia, sin funciones nuevas. Sin compilar.
