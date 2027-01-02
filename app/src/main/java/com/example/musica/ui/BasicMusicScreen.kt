package com.example.musica.ui

import androidx.compose.foundation.combinedClickable
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBar
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.musica.data.Download
import com.example.musica.data.DownloadStatus
import com.example.musica.data.ListeningStat
import com.example.musica.data.Playlist
import com.example.musica.data.equalizer.EqCapabilities
import com.example.musica.data.equalizer.EqSettings
import com.example.musica.data.extractor.Song
import com.example.musica.data.podcast.Podcast
import androidx.compose.material3.FilterChip
import com.example.musica.player.PlayerState
import com.example.musica.ui.theme.ThemeMode

data class MusicUiState(
    val results: List<Song> = emptyList(),
    val currentSong: Song? = null,
    val isSearching: Boolean = false,
    val error: String? = null
)

data class PodcastUiState(
    val results: List<Podcast> = emptyList(),
    val open: Podcast? = null,
    val episodes: List<Song> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

private enum class Overlay { NONE, PLAYER, QUEUE, SETTINGS, WRAPPED, ARTIST, VIDEO }

private enum class Tab(val label: String, val emptyText: String) {
    HOME("Inicio", ""),
    SEARCH("Buscar", ""),
    FAVORITES("Favoritos", "Todavía no tenés favoritos"),
    HISTORY("Historial", "Todavía no escuchaste nada"),
    PLAYLISTS("Playlists", "Todavía no tenés playlists"),
    DOWNLOADS("Descargas", "Todavía no descargaste nada")
}

private fun Tab.icon(): ImageVector = when (this) {
    Tab.HOME -> Icons.Home
    Tab.SEARCH -> Icons.Search
    Tab.FAVORITES -> Icons.HeartOutline
    Tab.HISTORY -> Icons.History
    Tab.PLAYLISTS -> Icons.Queue
    Tab.DOWNLOADS -> Icons.Download
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BasicMusicScreen(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    state: MusicUiState,
    player: PlayerState,
    favorites: List<Song>,
    history: List<Song>,
    listeningStats: List<ListeningStat>,
    artistPage: ArtistPageState,
    shelves: List<com.example.musica.data.Shelf>?,
    videoPage: VideoPageState?,
    playlists: List<Playlist>,
    onCreatePlaylist: (String, Song?) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onAddToPlaylist: (String, Song) -> Unit,
    onRemoveFromPlaylist: (String, String) -> Unit,
    onRenamePlaylist: (String, String) -> Unit,
    onMoveInPlaylist: (String, Int, Int) -> Unit,
    onSearch: (String) -> Unit,
    onOpenArtist: (Song) -> Unit,
    onOpenVideo: (Song) -> Unit,
    onSongClick: (List<Song>, Int) -> Unit,
    onToggleFavorite: (Song) -> Unit,
    onPlayPause: () -> Unit,
    onEnqueue: (Song, Boolean) -> Unit,
    onSeek: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onSkipTo: (Int, String) -> Unit,
    onRemoveFromQueue: (Int, String) -> Unit,
    cacheMessage: String?,
    onClearHistory: () -> Unit,
    onClearWrapped: () -> Unit,
    onClearCache: () -> Unit,
    onDismissCacheMessage: () -> Unit,
    downloads: Map<String, Download>,
    onDownload: (Song) -> Unit,
    onRemoveDownload: (String) -> Unit,
    lyrics: LyricsState,
    onLoadLyrics: (Song) -> Unit,
    equalizer: EqSettings,
    equalizerCapabilities: EqCapabilities?,
    equalizerActions: EqualizerActions,
    podcasts: PodcastUiState,
    onSearchPodcasts: (String) -> Unit,
    onOpenPodcast: (Podcast) -> Unit,
    onClosePodcast: () -> Unit,
    positionMs: () -> Long
) {
    var podcastMode by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    // Los accesos directos del ícono indican en qué pestaña abrir
    val start = (androidx.compose.ui.platform.LocalContext.current as? android.app.Activity)?.intent?.getStringExtra("tab")
    var tab by rememberSaveable { mutableStateOf(Tab.values().firstOrNull { it.name == start } ?: Tab.HOME) }
    val focus = LocalFocusManager.current
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var songToAdd by remember { mutableStateOf<Song?>(null) }
    var creating by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Playlist?>(null) }
    var downloadToDelete by remember { mutableStateOf<Song?>(null) }
    // Borrar un archivo descargado pide confirmación; cancelar o descartar un error, no
    val removeDownload: (Song) -> Unit = { song ->
        if (downloads[song.url]?.status == DownloadStatus.DONE) downloadToDelete = song
        else onRemoveDownload(song.url)
    }
    val open = playlists.firstOrNull { it.id == openId }.takeIf { tab == Tab.PLAYLISTS }
    var reorderingId by rememberSaveable { mutableStateOf<String?>(null) }
    var toRename by remember { mutableStateOf<Playlist?>(null) }
    val reordering = open != null && reorderingId == open.id
    // Atrás sale primero del modo reordenar y después de la playlist
    BackHandler(enabled = open != null) {
        if (reordering) reorderingId = null else openId = null
    }
    var overlay by rememberSaveable { mutableStateOf(Overlay.NONE) }
    var artistReturnOverlay by rememberSaveable { mutableStateOf(Overlay.NONE) }
    var videoReturnOverlay by rememberSaveable { mutableStateOf(Overlay.NONE) }
    val showArtist: (Song) -> Unit = {
        // De un artista a otro, "atrás" sigue volviendo a la pantalla original
        if (overlay != Overlay.ARTIST) artistReturnOverlay = overlay
        onOpenArtist(it)
        overlay = Overlay.ARTIST
    }
    val showVideo: (Song) -> Unit = {
        videoReturnOverlay = overlay
        onOpenVideo(it)
        overlay = Overlay.VIDEO
    }
    // Se dibuja encima de Ajustes o del reproductor y, al cerrarlo, se vuelve ahí
    var showEqualizer by rememberSaveable { mutableStateOf(false) }
    val covered = showEqualizer || overlay == Overlay.SETTINGS || overlay == Overlay.WRAPPED ||
        overlay == Overlay.ARTIST || overlay == Overlay.VIDEO ||
        (overlay != Overlay.NONE && state.currentSong != null)
    RequestNotificationPermissionOnFirstPlay(player.playWhenReady)
    val allSongs = when (tab) {
        Tab.HOME -> emptyList()
        Tab.PLAYLISTS -> open?.songs.orEmpty()
        Tab.SEARCH -> if (podcastMode) podcasts.episodes else state.results
        Tab.FAVORITES -> favorites
        Tab.HISTORY -> history
        // Lo más nuevo primero
        Tab.DOWNLOADS -> downloads.values.map { it.song }.asReversed()
    }
    val homeContext = androidx.compose.ui.platform.LocalContext.current
    var filter by rememberSaveable(tab, openId) { mutableStateOf("") }
    val filterable = (tab == Tab.FAVORITES || open != null) && !reordering
    val songs = if (!filterable || filter.isBlank()) allSongs else allSongs.filter {
        it.title.contains(filter.trim(), ignoreCase = true) || it.artist.contains(filter.trim(), ignoreCase = true)
    }
    val favoriteUrls = remember(favorites) { favorites.mapTo(HashSet()) { it.url } }
    val submit = {
        focus.clearFocus()
        if (podcastMode) onSearchPodcasts(query) else onSearch(query)
    }
    BackHandler(enabled = tab == Tab.SEARCH && podcastMode && podcasts.open != null) { onClosePodcast() }

    Box(Modifier.fillMaxSize()) {
        Surface(
            Modifier
                .fillMaxSize()
                // Mientras hay una pantalla encima, TalkBack no debe leer la de abajo
                .then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)
        ) {
            val glow = MaterialTheme.colorScheme.primaryContainer
            Column(
                Modifier
                    .background(
                        Brush.verticalGradient(
                            0f to glow.copy(alpha = 0.55f),
                            0.35f to Color.Transparent
                        )
                    )
                    .systemBarsPadding()
                    .imePadding()
            ) {
                Row(
                    Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f)) { Wordmark(Modifier.height(30.dp)) }
                    IconButton(onClick = {
                        focus.clearFocus()
                        overlay = Overlay.SETTINGS
                    }) { Icon(Icons.Settings, "Ajustes") }
                    ThemeMenu(themeMode, onThemeModeChange)
                }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        when (tab) {
                            Tab.HOME -> greeting()
                            Tab.SEARCH -> "¿Qué querés escuchar?"
                            else -> tab.label
                        },
                        style = MaterialTheme.typography.headlineMedium
                    )
                    if (tab == Tab.HOME) {
                        Text(
                            if (history.isEmpty()) "Tus canciones y colecciones favoritas."
                            else "Seguí donde lo dejaste.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else if (tab == Tab.SEARCH) {
                        Text(
                            "Buscá una canción, artista o momento.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                if (tab == Tab.SEARCH) Row(
                    Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text(if (podcastMode) "Nombre del podcast" else "Canción o artista") },
                        leadingIcon = { Icon(Icons.Search, contentDescription = null) },
                        shape = RoundedCornerShape(28.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit() })
                    )
                    Button(onClick = { submit() }) { Text("Buscar") }
                }

                if (tab == Tab.SEARCH) Row(
                    Modifier.padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(!podcastMode, { podcastMode = false }, { Text("Canciones") })
                    FilterChip(podcastMode, { podcastMode = true }, { Text("Podcasts") })
                }

                val searching = if (podcastMode) podcasts.isLoading else state.isSearching
                if (tab == Tab.SEARCH && searching) LinearProgressIndicator(Modifier.fillMaxWidth())

                (player.error ?: (if (podcastMode) podcasts.error else state.error).takeIf { tab == Tab.SEARCH })?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                if (tab == Tab.PLAYLISTS) {
                    if (open == null) {
                        Button(onClick = { creating = true }, Modifier.padding(horizontal = 12.dp)) {
                            Text("Nueva playlist")
                        }
                    } else {
                        PlaylistHeader(
                            playlist = open,
                            reordering = reordering,
                            onBack = {
                                reorderingId = null
                                openId = null
                            },
                            onRename = { toRename = open },
                            onToggleReorder = {
                                reorderingId = if (reordering) null else open.id
                            },
                            onPlay = { onSongClick(open.songs, 0) },
                            onDownloadAll = {
                                open.songs.filter { downloads[it.url]?.status != DownloadStatus.DONE }
                                    .forEach(onDownload)
                            }
                        )
                    }
                }

                if (filterable && allSongs.isNotEmpty()) OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    singleLine = true,
                    placeholder = { Text("Filtrar por canción o artista") },
                    shape = RoundedCornerShape(28.dp)
                )

                if (tab == Tab.DOWNLOADS && songs.isNotEmpty()) {
                    val done = downloads.values.filter { it.status == DownloadStatus.DONE }
                    Text(
                        "Disponibles sin conexión: ${done.size} · " +
                            formatSize(done.sumOf { it.bytes }),
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                LazyColumn(Modifier.weight(1f)) {
                    if (tab == Tab.HOME) {
                        val artists = (history + favorites).filter { it.artist.isNotBlank() }
                            .distinctBy { it.artist }.take(10)
                        if (artists.isNotEmpty()) {
                            item { HomeSectionHeader("Tus artistas", null) {} }
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(artists, key = { it.artist }) { ArtistCircle(it) { showArtist(it) } }
                                }
                            }
                        }
                        if (shelves.isNullOrEmpty()) {
                            item {
                                Text(
                                    if (shelves == null) "Buscando recomendaciones…"
                                    else "No hay recomendaciones sin conexión.",
                                    Modifier.padding(16.dp)
                                )
                            }
                        }
                        val blocked = com.example.musica.data.Blocked.all(homeContext)
                        shelves.orEmpty().map { it.copy(songs = it.songs.filter { s -> s.artist.trim().lowercase() !in blocked }) }
                            .filter { it.songs.isNotEmpty() }.forEach { shelf ->
                            item { HomeSectionHeader(shelf.title, "Reproducir") { onSongClick(shelf.songs, 0) } }
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    itemsIndexed(shelf.songs, key = { _, song -> song.url }) { index, song ->
                                        HomeSongCard(song) { onSongClick(shelf.songs, index) }
                                    }
                                }
                            }
                        }
                        item {
                            HomeSectionHeader(
                                title = "Escuchado recientemente",
                                actionLabel = if (history.isNotEmpty()) "Ver todo" else null,
                                onAction = { tab = Tab.HISTORY }
                            )
                        }
                        if (history.isEmpty()) {
                            item { Text("Lo que reproduzcas aparecerá acá.", Modifier.padding(horizontal = 16.dp)) }
                        } else {
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    itemsIndexed(history.take(8), key = { _, song -> song.url }) { index, song ->
                                        HomeSongCard(song) { onSongClick(history, index) }
                                    }
                                }
                            }
                        }
                        item {
                            HomeSectionHeader(
                                title = "Tus favoritos",
                                actionLabel = if (favorites.isNotEmpty()) "Ver todo" else null,
                                onAction = { tab = Tab.FAVORITES }
                            )
                        }
                        if (favorites.isEmpty()) {
                            item { Text("Guardá canciones con el corazón para encontrarlas acá.", Modifier.padding(horizontal = 16.dp)) }
                        } else {
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    itemsIndexed(favorites.take(8), key = { _, song -> song.url }) { index, song ->
                                        HomeSongCard(song) { onSongClick(favorites, index) }
                                    }
                                }
                            }
                        }
                        item {
                            HomeSectionHeader(
                                title = "Tus playlists",
                                actionLabel = if (playlists.isNotEmpty()) "Ver todo" else "Crear",
                                onAction = {
                                    tab = Tab.PLAYLISTS
                                    if (playlists.isEmpty()) creating = true
                                }
                            )
                        }
                        if (playlists.isEmpty()) {
                            item { Text("Armá una playlist para tener tu música organizada.", Modifier.padding(horizontal = 16.dp)) }
                        } else {
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(playlists.take(8), key = { it.id }) { playlist ->
                                        HomePlaylistCard(playlist) {
                                            tab = Tab.PLAYLISTS
                                            openId = playlist.id
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (tab == Tab.PLAYLISTS && open == null) {
                        items(playlists.chunked(2), key = { it.first().id }) { pair ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pair.forEach { playlist ->
                                    PlaylistCard(
                                        playlist = playlist,
                                        onClick = {
                                            reorderingId = null
                                            openId = playlist.id
                                        },
                                        onDelete = { toDelete = playlist },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    if (tab == Tab.SEARCH && !podcastMode && state.results.isEmpty() && !state.isSearching) {
                        item { EmptyState(Icons.Search, "Buscá una canción o un artista") }
                    }
                    if (tab == Tab.SEARCH && podcastMode) {
                        val opened = podcasts.open
                        if (opened != null) {
                            item {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = onClosePodcast) { Icon(Icons.Back, "Volver") }
                                    Text(opened.title, style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        } else if (podcasts.results.isEmpty() && !podcasts.isLoading) {
                            item { EmptyState(Icons.Search, "Buscá un podcast") }
                        } else {
                            items(podcasts.results, key = { it.id }) { podcast ->
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            focus.clearFocus()
                                            onOpenPodcast(podcast)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Cover(podcast.thumbnailUrl, 56.dp)
                                    Column {
                                        Text(podcast.title, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            podcast.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    val empty = when {
                        tab == Tab.SEARCH || tab == Tab.HOME -> false
                        tab != Tab.PLAYLISTS -> songs.isEmpty()
                        open != null -> songs.isEmpty()
                        else -> playlists.isEmpty()
                    }
                    if (empty) {
                        item {
                            EmptyState(
                                tab.icon(),
                                if (open != null) "Esta playlist está vacía" else tab.emptyText
                            )
                        }
                    }
                    if (open != null && reordering) {
                        itemsIndexed(songs) { index, song ->
                            ReorderRow(
                                song = song,
                                canMoveUp = index > 0,
                                canMoveDown = index < songs.lastIndex,
                                onMoveUp = { onMoveInPlaylist(open.id, index, index - 1) },
                                onMoveDown = { onMoveInPlaylist(open.id, index, index + 1) },
                                onRemove = { onRemoveFromPlaylist(open.id, song.url) }
                            )
                        }
                    } else {
                        itemsIndexed(songs) { index, song ->
                            val download = downloads[song.url]
                            SongRow(
                                song = song,
                                download = download,
                                onDownload = { onDownload(song) },
                                onRemoveDownload = { removeDownload(song) },
                                selected = song.url == state.currentSong?.url,
                                favorite = song.url in favoriteUrls,
                                onToggleFavorite = { onToggleFavorite(song) },
                                menu = { close ->
                                    val context = androidx.compose.ui.platform.LocalContext.current
                                    MenuItem("Reproducir a continuación", Icons.Next) {
                                        close()
                                        onEnqueue(song, true)
                                    }
                                    MenuItem("Agregar a la cola", Icons.PlaylistAdd) {
                                        close()
                                        onEnqueue(song, false)
                                    }
                                    MenuItem("No recomendar este artista", Icons.More) {
                                        close()
                                        com.example.musica.data.Blocked.add(context, song.artist)
                                        android.widget.Toast.makeText(
                                            context, "No aparecerá en el Inicio ni en la radio", android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    MenuItem("Compartir", Icons.More) {
                                        close()
                                        val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                                            .setType("text/plain")
                                            .putExtra(android.content.Intent.EXTRA_TEXT, "${song.title} - ${song.artist}\n${song.url}")
                                        context.startActivity(android.content.Intent.createChooser(send, "Compartir canción"))
                                    }
                                    MenuItem("Página del artista", Icons.History) {
                                        close()
                                        showArtist(song)
                                    }
                                    MenuItem("Ver video musical", Icons.Play) {
                                        close()
                                        showVideo(song)
                                    }
                                    if (download == null) {
                                        MenuItem("Descargar", Icons.Download) {
                                            close()
                                            onDownload(song)
                                        }
                                    }
                                    if (open == null) {
                                        MenuItem("Agregar a playlist", Icons.PlaylistAdd) {
                                            close()
                                            songToAdd = song
                                        }
                                    } else {
                                        MenuItem("Quitar de la playlist", Icons.Remove) {
                                            close()
                                            onRemoveFromPlaylist(open.id, song.url)
                                        }
                                    }
                                    if (tab == Tab.DOWNLOADS && download?.status == DownloadStatus.ERROR) {
                                        MenuItem("Quitar de descargas", Icons.Delete) {
                                            close()
                                            onRemoveDownload(song.url)
                                        }
                                    }
                                }
                            ) {
                                focus.clearFocus()
                                if (tab != Tab.DOWNLOADS) onSongClick(songs, index)
                                else {
                                    // La cola sin conexión solo lleva lo que ya está en el teléfono
                                    val offline = songs.filter {
                                        downloads[it.url]?.status == DownloadStatus.DONE
                                    }
                                    val start = offline.indexOf(song)
                                    if (start >= 0) onSongClick(offline, start)
                                    else onSongClick(listOf(song), 0)
                                }
                            }
                        }
                    }
                }

                state.currentSong?.let {
                    MiniPlayer(
                        positionMs = positionMs,
                        song = it,
                        player = player,
                        favorite = it.url in favoriteUrls,
                        onToggleFavorite = { onToggleFavorite(it) },
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        onOpen = {
                            focus.clearFocus()
                            overlay = Overlay.PLAYER
                        }
                    )
                }

                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Tab.entries.forEach {
                        NavigationBarItem(
                            selected = tab == it,
                            onClick = {
                                focus.clearFocus()
                                tab = it
                            },
                            icon = { Icon(it.icon(), contentDescription = null) },
                            label = { Text(it.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
        }

        val current = state.currentSong
        if (current != null && overlay == Overlay.PLAYER) {
            NowPlayingScreen(
                positionMs = positionMs,
                song = current,
                player = player,
                favorite = current.url in favoriteUrls,
                onClose = { overlay = Overlay.NONE },
                onOpenQueue = { overlay = Overlay.QUEUE },
                onOpenEqualizer = { showEqualizer = true },
                onOpenArtist = showArtist,
                onOpenVideo = showVideo,
                onToggleFavorite = { onToggleFavorite(current) },
                onAddToPlaylist = { songToAdd = current },
                download = downloads[current.url],
                onDownload = { onDownload(current) },
                onRemoveDownload = { removeDownload(current) },
            lyrics = lyrics,
            onLoadLyrics = onLoadLyrics,
                onPlayPause = onPlayPause,
                onSeek = onSeek,
                onPrevious = onPrevious,
                onNext = onNext,
                onShuffle = onShuffle,
                onRepeat = onRepeat
            )
        }
        if (current != null && overlay == Overlay.QUEUE) {
            QueueScreen(
                player = player,
                onClose = { overlay = Overlay.PLAYER },
                onSkipTo = onSkipTo,
                onRemove = { index, url ->
                    if (player.queue.size <= 1) overlay = Overlay.NONE
                    onRemoveFromQueue(index, url)
                }
            )
        }
        if (overlay == Overlay.SETTINGS) {
            SettingsScreen(
                onOpenEqualizer = { showEqualizer = true },
                wrappedPlayCount = listeningStats.sumOf { it.plays },
                onOpenWrapped = { overlay = Overlay.WRAPPED },
                onClearWrapped = onClearWrapped,
                historyCount = history.size,
                cacheMessage = cacheMessage,
                onClearHistory = onClearHistory,
                onClearCache = onClearCache,
                onClose = {
                    overlay = Overlay.NONE
                    onDismissCacheMessage()
                }
            )
        }
        if (overlay == Overlay.WRAPPED) {
            WrappedScreen(listeningStats) { overlay = Overlay.SETTINGS }
        }
        if (overlay == Overlay.ARTIST) {
            ArtistPageScreen(
                state = artistPage,
                favorites = favorites,
                onOpenArtist = showArtist,
                onClose = { overlay = artistReturnOverlay },
                onPlaySong = onSongClick,
                onOpenVideo = showVideo
            )
        }
        if (overlay == Overlay.VIDEO) {
            videoPage?.let { page ->
                VideoPlayerScreen(
                    song = page.song,
                    video = page.video,
                    isLoading = page.isLoading,
                    error = page.error,
                    onClose = { overlay = videoReturnOverlay }
                )
            }
        }
        if (showEqualizer) {
            EqualizerScreen(
                settings = equalizer,
                capabilities = equalizerCapabilities,
                actions = equalizerActions,
                onClose = { showEqualizer = false }
            )
        }
    }

    songToAdd?.let { song ->
        AddToPlaylistDialog(
            song = song,
            playlists = playlists,
            onPick = {
                onAddToPlaylist(it, song)
                songToAdd = null
            },
            onCreate = {
                onCreatePlaylist(it, song)
                songToAdd = null
            },
            onDismiss = { songToAdd = null }
        )
    }

    if (creating) {
        PlaylistNameDialog(
            title = "Nueva playlist",
            confirmLabel = "Crear",
            initialName = "",
            onConfirm = {
                onCreatePlaylist(it, null)
                creating = false
            },
            onDismiss = { creating = false }
        )
    }

    downloadToDelete?.let { song ->
        AlertDialog(
            onDismissRequest = { downloadToDelete = null },
            title = { Text("¿Borrar la descarga?") },
            text = { Text("\"${song.title}\" va a necesitar conexión para sonar.") },
            confirmButton = {
                TextButton(onClick = {
                    onRemoveDownload(song.url)
                    downloadToDelete = null
                }) { Text("Borrar") }
            },
            dismissButton = {
                TextButton(onClick = { downloadToDelete = null }) { Text("Cancelar") }
            }
        )
    }

    toRename?.let { playlist ->
        PlaylistNameDialog(
            title = "Renombrar playlist",
            confirmLabel = "Guardar",
            initialName = playlist.name,
            onConfirm = {
                onRenamePlaylist(playlist.id, it)
                toRename = null
            },
            onDismiss = { toRename = null }
        )
    }

    toDelete?.let { playlist ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("¿Borrar \"${playlist.name}\"?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeletePlaylist(playlist.id)
                    toDelete = null
                }) { Text("Borrar") }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun ThemeMenu(mode: ThemeMode, onChange: (ThemeMode) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) { Icon(Icons.Theme, "Cambiar tema") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ThemeMode.entries.forEach {
                DropdownMenuItem(
                    text = { Text(if (it == mode) "${it.label} ✓" else it.label) },
                    onClick = {
                        onChange(it)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun HomeSectionHeader(title: String, actionLabel: String?, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        if (actionLabel != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
private fun HomeSongCard(song: Song, onClick: () -> Unit) {
    Column(
        Modifier.width(144.dp).clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick).padding(8.dp)
    ) {
        Cover(song.thumbnailUrl, 128.dp)
        Text(
            song.title,
            Modifier.padding(top = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            song.artist,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun HomePlaylistCard(playlist: Playlist, onClick: () -> Unit) {
    Column(
        Modifier.width(144.dp).clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick).padding(8.dp)
    ) {
        AsyncImage(
            model = playlist.songs.firstOrNull()?.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Text(
            playlist.name,
            Modifier.padding(top = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            "${playlist.songs.size} canciones",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun PlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(Modifier.clickable(onClick = onClick)) {
            AsyncImage(
                model = playlist.songs.firstOrNull()?.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            Row(
                Modifier.padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(
                        playlist.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        "Canciones: ${playlist.songs.size}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                IconButton(onClick = onDelete) { Icon(Icons.Delete, "Borrar playlist") }
            }
        }
    }
}

@Composable
private fun EmptyState(icon: ImageVector, message: String) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.padding(28.dp).size(48.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Text(message, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun MenuItem(label: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick
    )
}

@Composable
private fun PlaylistHeader(
    playlist: Playlist,
    reordering: Boolean,
    onBack: () -> Unit,
    onRename: () -> Unit,
    onToggleReorder: () -> Unit,
    onPlay: () -> Unit,
    onDownloadAll: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Back, "Volver") }
            Text(
                playlist.name,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium
            )
            IconButton(onClick = onRename) { Icon(Icons.Edit, "Renombrar playlist") }
        }
        Row(
            Modifier.padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = onPlay, enabled = playlist.songs.isNotEmpty()) {
                Text("Reproducir")
            }
            OutlinedButton(
                onClick = onToggleReorder,
                enabled = reordering || playlist.songs.size > 1
            ) { Text(if (reordering) "Listo" else "Reordenar") }
            TextButton(onClick = onDownloadAll, enabled = playlist.songs.isNotEmpty()) { Text("Descargar") }
        }
    }
}

@Composable
private fun ReorderRow(
    song: Song,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                song.artist,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall
            )
        }
        IconButton(onClick = onMoveUp, enabled = canMoveUp) {
            Icon(Icons.Up, "Subir ${song.title}")
        }
        IconButton(onClick = onMoveDown, enabled = canMoveDown) {
            Icon(Icons.Down, "Bajar ${song.title}")
        }
        IconButton(onClick = onRemove) { Icon(Icons.Remove, "Quitar de la playlist") }
    }
}

@Composable
private fun AddToPlaylistDialog(
    song: Song,
    playlists: List<Playlist>,
    onPick: (String) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agregar a playlist") },
        text = {
            Column {
                LazyColumn(Modifier.heightIn(max = 240.dp)) {
                    items(playlists, key = { it.id }) { playlist ->
                        val added = playlist.songs.any { it.url == song.url }
                        TextButton(
                            onClick = { onPick(playlist.id) },
                            enabled = !added,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (added) "${playlist.name} (ya está)" else playlist.name)
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text("Nueva playlist") }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name) }, enabled = name.isNotBlank()) {
                Text("Crear y agregar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun PlaylistNameDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text("Nombre") }
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) {
                Text(confirmLabel)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SongRow(
    song: Song,
    download: Download?,
    onDownload: () -> Unit,
    onRemoveDownload: () -> Unit,
    selected: Boolean,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    menu: @Composable (close: () -> Unit) -> Unit,
    onClick: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent
            )
            .combinedClickable(onClick = onClick, onLongClick = { expanded = true })
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Cover(song.thumbnailUrl, 60.dp)
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface
            )
            val failed = download?.status == DownloadStatus.ERROR
            Text(
                if (failed) download?.error ?: "Falló la descarga"
                else "${formatTime(song.durationSeconds * 1000)} · ${song.artist}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = if (failed) MaterialTheme.colorScheme.error else Color.Unspecified
            )
        }
        Row {
            // Solo se muestra cuando hay algo que informar
            if (download != null) DownloadButton(download, onDownload, onRemoveDownload)
            FavoriteButton(favorite, onToggleFavorite)
            Box {
                IconButton(onClick = { expanded = true }) { Icon(Icons.More, "Más opciones") }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    menu { expanded = false }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayer(
    song: Song,
    player: PlayerState,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onOpen: () -> Unit,
    positionMs: () -> Long
) {
    val playing = player.playWhenReady && player.error == null
    val progress = {
        if (player.durationMs > 0) (positionMs().toFloat() / player.durationMs).coerceIn(0f, 1f)
        else 0f
    }

    Surface(
        Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.clickable(onClickLabel = "Abrir reproductor", onClick = onOpen)) {
            Row(
                Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Cover(song.thumbnailUrl, 48.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        song.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        song.artist,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FavoriteButton(favorite, onToggleFavorite)
                Box(contentAlignment = Alignment.Center) {
                    IconButton(onClick = onPlayPause) {
                        Icon(
                            if (playing) Icons.Pause else Icons.Play,
                            if (playing) "Pausar" else "Reproducir"
                        )
                    }
                    if (player.isBuffering) CircularProgressIndicator(Modifier.size(40.dp))
                }
                IconButton(onClick = onNext) { Icon(Icons.Next, "Siguiente") }
            }
            LinearProgressIndicator(
                progress = progress,
                modifier = Modifier.fillMaxWidth().height(2.dp)
            )
        }
    }
}

/** Saludo según la hora del teléfono. */
private fun greeting(): String =
    when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) {
        in 6..11 -> "Buenos días"
        in 12..19 -> "Buenas tardes"
        else -> "Buenas noches"
    }
