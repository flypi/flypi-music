package com.example.musica

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.musica.data.findUpdate
import android.app.Application
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.musica.data.DownloadStore
import com.example.musica.data.LibraryStore
import com.example.musica.data.Shelf
import com.example.musica.data.recommend
import com.example.musica.data.topArtists
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import com.example.musica.data.equalizer.EqualizerStore
import com.example.musica.data.extractor.MusicExtractor
import com.example.musica.data.extractor.NewPipeMusicExtractor
import com.example.musica.data.extractor.Song
import com.example.musica.data.lyrics.LyricsRepository
import com.example.musica.data.podcast.Podcast
import com.example.musica.data.podcast.PodcastRepository
import com.example.musica.ui.PodcastUiState
import com.example.musica.player.MediaControllerManager
import com.example.musica.ui.BasicMusicScreen
import com.example.musica.ui.ArtistPageState
import com.example.musica.ui.EqualizerActions
import com.example.musica.ui.LyricsState
import com.example.musica.ui.MusicUiState
import com.example.musica.ui.VideoPageState
import com.example.musica.ui.theme.FlypiTheme
import com.example.musica.ui.theme.ThemeMode
import com.example.musica.ui.theme.ThemeStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MusicViewModel(app: Application) : AndroidViewModel(app) {

    private val extractor: MusicExtractor = NewPipeMusicExtractor()
    private val player = MediaControllerManager(app)
    private val library = LibraryStore.get(app)
    private val theme = ThemeStore(app)
    private val equalizerStore = EqualizerStore.get(app)
    val equalizer = equalizerStore.settings
    val equalizerCapabilities = equalizerStore.capabilities
    val equalizerActions = EqualizerActions(
        setEnabled = equalizerStore::setEnabled,
        setLevel = equalizerStore::setLevel,
        applyPreset = equalizerStore::applyPreset,
        setBass = equalizerStore::setBass,
        reset = equalizerStore::reset
    )
    private val downloadStore = DownloadStore.get(app)
    private val lyricsRepository = LyricsRepository(app)
    private var lyricsJob: Job? = null
    private val _lyrics = MutableStateFlow<LyricsState>(LyricsState.Idle)
    val lyrics = _lyrics.asStateFlow()

    val themeMode = theme.mode

    val favorites = library.favorites
    val history = library.history
    val listeningStats = library.listeningStats
    val playlists = library.playlists
    val downloads = downloadStore.downloads

    private val _ui = MutableStateFlow(MusicUiState())
    val playerState = player.state
    val position = player.position
    private val _artistPage = MutableStateFlow(ArtistPageState())
    val artistPage = _artistPage.asStateFlow()
    private val _videoPage = MutableStateFlow<VideoPageState?>(null)
    val videoPage = _videoPage.asStateFlow()

    // La canción actual sale de la cola del servicio, no de la UI
    val ui = combine(_ui, player.state) { ui, state ->
        ui.copy(currentSong = state.queue.getOrNull(state.currentIndex))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MusicUiState())

    private val _shelves = MutableStateFlow<List<Shelf>?>(null)
    val shelves = _shelves.asStateFlow()

    init {
        // Solo se vuelve a buscar cuando cambian los artistas preferidos
        viewModelScope.launch {
            combine(library.listeningStats, library.favorites, library.history) { s, f, h ->
                topArtists(s, f, h)
            }.distinctUntilChanged().collectLatest { artists ->
                val known = (library.history.value + library.favorites.value).mapTo(HashSet()) { it.url }
                // Sin conexión al abrir: reintenta antes de rendirse
                for (attempt in 1..3) {
                    val found = recommend(extractor, artists, known)
                    _shelves.value = found
                    if (found.isNotEmpty()) break
                    delay(attempt * 10_000L)
                }
            }
        }
    }

    private var searchJob: Job? = null
    private var artistJob: Job? = null
    private var videoJob: Job? = null

    fun openArtist(song: Song) {
        artistJob?.cancel()
        _artistPage.value = ArtistPageState(
            artist = song.artist,
            artworkUrl = song.thumbnailUrl,
            isLoading = true
        )
        artistJob = viewModelScope.launch {
            try {
                val found = extractor.search(song.artist)
                // Separa las canciones del artista de las de otros parecidos
                val (own, others) = found.partition { it.artist.contains(song.artist, ignoreCase = true) }
                _artistPage.value = _artistPage.value.copy(
                    songs = own.ifEmpty { found },
                    related = if (own.isEmpty()) emptyList()
                    else others.filter { it.artist.isNotBlank() }.distinctBy { it.artist }.take(8),
                    isLoading = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _artistPage.value = _artistPage.value.copy(
                    isLoading = false,
                    error = "No se pudo cargar la página del artista: ${e.message}"
                )
            }
        }
    }

    fun openVideo(song: Song) {
        videoJob?.cancel()
        _videoPage.value = VideoPageState(song)
        videoJob = viewModelScope.launch {
            try {
                val video = extractor.resolveVideo(song)
                _videoPage.value = VideoPageState(song, video = video, isLoading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _videoPage.value = VideoPageState(
                    song = song,
                    isLoading = false,
                    error = "No se pudo cargar el video: ${e.message}"
                )
            }
        }
    }

    private val _cacheMessage = MutableStateFlow<String?>(null)
    val cacheMessage = _cacheMessage.asStateFlow()

    fun search(query: String) {
        if (query.isBlank()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _ui.update { it.copy(isSearching = true, error = null) }
            try {
                val results = extractor.search(query.trim())
                _ui.update {
                    it.copy(
                        results = results,
                        isSearching = false,
                        error = if (results.isEmpty()) "Sin resultados" else null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(isSearching = false, error = "Falló la búsqueda: ${e.message}") }
            }
        }
    }

    private val podcastRepository = PodcastRepository()
    private var podcastJob: Job? = null
    private val _podcasts = MutableStateFlow(PodcastUiState())
    val podcasts = _podcasts.asStateFlow()

    fun searchPodcasts(query: String) {
        if (query.isBlank()) return
        loadPodcasts {
            val results = podcastRepository.search(query.trim())
            PodcastUiState(results = results, error = if (results.isEmpty()) "Sin resultados" else null)
        }
    }

    fun openPodcast(podcast: Podcast) = loadPodcasts {
        val episodes = podcastRepository.episodes(podcast)
        _podcasts.value.copy(
            open = podcast,
            episodes = episodes,
            isLoading = false,
            error = if (episodes.isEmpty()) "Sin episodios" else null
        )
    }

    fun closePodcast() {
        podcastJob?.cancel()
        _podcasts.update { it.copy(open = null, episodes = emptyList(), isLoading = false, error = null) }
    }

    private fun loadPodcasts(load: suspend () -> PodcastUiState) {
        podcastJob?.cancel()
        podcastJob = viewModelScope.launch {
            _podcasts.update { it.copy(isLoading = true, error = null) }
            try {
                _podcasts.value = load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _podcasts.update { it.copy(isLoading = false, error = "Falló la carga: ${e.message}") }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) = theme.setMode(mode)

    fun toggleFavorite(song: Song) = library.toggleFavorite(song)

    /** Si se indica una canción, queda agregada a la playlist nueva. */
    fun createPlaylist(name: String, firstSong: Song? = null) {
        val id = library.createPlaylist(name) ?: return
        firstSong?.let { library.addToPlaylist(id, it) }
    }

    fun deletePlaylist(id: String) = library.deletePlaylist(id)
    fun addToPlaylist(playlistId: String, song: Song) = library.addToPlaylist(playlistId, song)
    fun removeFromPlaylist(playlistId: String, url: String) =
        library.removeFromPlaylist(playlistId, url)
    fun renamePlaylist(id: String, name: String) = library.renamePlaylist(id, name)
    fun moveInPlaylist(playlistId: String, from: Int, to: Int) =
        library.moveInPlaylist(playlistId, from, to)

    fun playQueue(songs: List<Song>, startIndex: Int) = player.playQueue(songs, startIndex)
    fun enqueue(song: Song, next: Boolean) = player.enqueue(song, next)
    fun playPause() = player.togglePlayPause()
    fun next() = player.next()
    fun previous() = player.previous()
    fun seek(positionMs: Long) = player.seekTo(positionMs)
    fun toggleShuffle() = player.toggleShuffle()
    fun cycleRepeatMode() = player.cycleRepeatMode()

    fun skipTo(index: Int, url: String) = player.skipTo(index, url)
    fun removeFromQueue(index: Int, url: String) = player.removeFromQueue(index, url)
    fun clearHistory() = library.clearHistory()
    fun clearWrapped() = library.clearListeningStats()

    fun download(song: Song) = downloadStore.download(song)
    fun removeDownload(url: String) = downloadStore.remove(url)

    /** Solo consulta la letra: no toca el reproductor, la cola ni las descargas. */
    fun loadLyrics(song: Song) {
        val current = _lyrics.value
        if (current.songUrl == song.url && current !is LyricsState.Failed) return
        lyricsJob?.cancel()
        _lyrics.value = LyricsState.Loading(song.url)
        lyricsJob = viewModelScope.launch {
            _lyrics.value = try {
                LyricsState.Ready(song.url, lyricsRepository.get(song))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LyricsState.Failed(song.url)
            }
        }
    }

    fun clearCache() {
        _cacheMessage.value = "Vaciando la caché…"
        player.clearCache { freed ->
            _cacheMessage.value =
                if (freed == null) "No se pudo vaciar la caché"
                else "Se liberaron %.1f MB".format(freed / (1024f * 1024f))
        }
    }

    fun dismissCacheMessage() {
        _cacheMessage.value = null
    }

    override fun onCleared() = player.release()
}

class MainActivity : ComponentActivity() {

    private val viewModel: MusicViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.example.musica.data.CrashLog.install(this)
        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val dark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Los íconos de las barras siguen el tema elegido, no solo el del sistema
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(
                        Color.argb(0xE6, 0xFF, 0xFF, 0xFF),
                        Color.argb(0x80, 0x1B, 0x1B, 0x1B)
                    ) { dark }
                )
                onDispose {}
            }
            FlypiTheme(dark) {
                val ui by viewModel.ui.collectAsStateWithLifecycle()
                val player by viewModel.playerState.collectAsStateWithLifecycle()
                val favorites by viewModel.favorites.collectAsStateWithLifecycle()
                val history by viewModel.history.collectAsStateWithLifecycle()
                val listeningStats by viewModel.listeningStats.collectAsStateWithLifecycle()
                val artistPage by viewModel.artistPage.collectAsStateWithLifecycle()
                val shelves by viewModel.shelves.collectAsStateWithLifecycle()
                val videoPage by viewModel.videoPage.collectAsStateWithLifecycle()
                val playlists by viewModel.playlists.collectAsStateWithLifecycle()
                val cacheMessage by viewModel.cacheMessage.collectAsStateWithLifecycle()
                val downloads by viewModel.downloads.collectAsStateWithLifecycle()
                val lyrics by viewModel.lyrics.collectAsStateWithLifecycle()
                val equalizer by viewModel.equalizer.collectAsStateWithLifecycle()
                val equalizerCapabilities by
                    viewModel.equalizerCapabilities.collectAsStateWithLifecycle()
                val podcasts by viewModel.podcasts.collectAsStateWithLifecycle()
                // Se lee recién donde se dibuja, así solo esa parte se actualiza
                val position = viewModel.position.collectAsStateWithLifecycle()
                var update by remember { mutableStateOf<String?>(null) }
                val context = LocalContext.current
                LaunchedEffect(Unit) {
                    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
                    update = findUpdate(version.orEmpty())
                }
                update?.let { url ->
                    AlertDialog(
                        onDismissRequest = { update = null },
                        title = { Text("Hay una versión nueva") },
                        text = { Text("Exportá tu biblioteca antes de actualizar, desde Ajustes.") },
                        confirmButton = {
                            TextButton(onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                update = null
                            }) { Text("Descargar") }
                        },
                        dismissButton = { TextButton(onClick = { update = null }) { Text("Después") } }
                    )
                }
                BasicMusicScreen(
                    positionMs = { position.value },
                    podcasts = podcasts,
                    onSearchPodcasts = viewModel::searchPodcasts,
                    onOpenPodcast = viewModel::openPodcast,
                    onClosePodcast = viewModel::closePodcast,
                    themeMode = themeMode,
                    onThemeModeChange = viewModel::setThemeMode,
                    state = ui,
                    player = player,
                    favorites = favorites,
                    history = history,
                    listeningStats = listeningStats,
                    artistPage = artistPage,
                    shelves = shelves,
                    videoPage = videoPage,
                    playlists = playlists,
                    onCreatePlaylist = viewModel::createPlaylist,
                    onDeletePlaylist = viewModel::deletePlaylist,
                    onAddToPlaylist = viewModel::addToPlaylist,
                    onRemoveFromPlaylist = viewModel::removeFromPlaylist,
                    onRenamePlaylist = viewModel::renamePlaylist,
                    onMoveInPlaylist = viewModel::moveInPlaylist,
                    onSearch = viewModel::search,
                    onOpenArtist = viewModel::openArtist,
                    onOpenVideo = viewModel::openVideo,
                    onSongClick = viewModel::playQueue,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onPlayPause = viewModel::playPause,
                    onEnqueue = viewModel::enqueue,
                    onSeek = viewModel::seek,
                    onPrevious = viewModel::previous,
                    onNext = viewModel::next,
                    onShuffle = viewModel::toggleShuffle,
                    onRepeat = viewModel::cycleRepeatMode,
                    onSkipTo = viewModel::skipTo,
                    onRemoveFromQueue = viewModel::removeFromQueue,
                    cacheMessage = cacheMessage,
                    onClearHistory = viewModel::clearHistory,
                    onClearWrapped = viewModel::clearWrapped,
                    onClearCache = viewModel::clearCache,
                    onDismissCacheMessage = viewModel::dismissCacheMessage,
                    downloads = downloads,
                    onDownload = viewModel::download,
                    onRemoveDownload = viewModel::removeDownload,
                    lyrics = lyrics,
                    onLoadLyrics = viewModel::loadLyrics,
                    equalizer = equalizer,
                    equalizerCapabilities = equalizerCapabilities,
                    equalizerActions = viewModel.equalizerActions
                )
            }
        }
    }
}
