package flypi

import javax.swing.JRadioButtonMenuItem
import javax.swing.JCheckBoxMenuItem
import com.example.musica.data.playback.SponsorBlock
import com.example.musica.data.playback.Segment
import com.example.musica.data.playback.PlaybackRules
import java.util.Collections
import java.security.MessageDigest
import java.io.File
import com.example.musica.data.extractor.MusicExtractor
import com.example.musica.data.extractor.Song
import com.example.musica.data.podcast.Podcast
import com.example.musica.data.podcast.PodcastRepository
import com.example.musica.data.wrappedSummary
import com.formdev.flatlaf.FlatDarkLaf
import com.formdev.flatlaf.FlatLaf
import com.formdev.flatlaf.FlatLightLaf
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridLayout
import java.awt.Image
import java.awt.RenderingHints
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.WindowAdapter
import java.awt.geom.Path2D
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.Calendar
import javax.imageio.ImageIO
import javax.swing.*
import kotlinx.coroutines.*
import kotlinx.coroutines.swing.Swing
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter

private val LIME = Color(0x1ED760)
private val INK = Color(0x121212)

private var darkMode = true
private fun frameColor() = if (darkMode) Color(0x000000) else Color(0xEDEDED)
private fun hoverColor() = if (darkMode) Color(0x26272B) else Color(0xE7E9DF)

fun applyTheme(dark: Boolean) {
    darkMode = dark
    val card = if (dark) "#121212" else "#FFFFFF"
    FlatLaf.setGlobalExtraDefaults(
        mapOf(
            "@accentColor" to if (dark) "#1ED760" else "#1ED760",
            "@background" to card,
            "List.background" to card, "TabbedPane.background" to card,
            "List.selectionBackground" to if (dark) "#2A2B30" else "#E6E6DF",
            "List.selectionForeground" to if (dark) "#FFFFFF" else "#121212",
            "List.selectionInactiveBackground" to if (dark) "#2A2B30" else "#E6E6DF",
            "Component.arc" to "999", "Button.arc" to "999", "TextComponent.arc" to "999",
            "Component.focusWidth" to "0", "ScrollPane.border" to "0,0,0,0",
            "Slider.trackWidth" to "4", "Slider.thumbSize" to "12,12",
            "ScrollBar.width" to "8", "ScrollBar.thumbArc" to "999", "ScrollBar.track" to card,
            "List.selectionArc" to "12", "List.selectionInsets" to "2,4,2,4",
            "TabbedPane.underlineColor" to "#1ED760",
            "Slider.trackWidth" to "4", "Slider.thumbSize" to "12,12",
            "Slider.thumbColor" to "#1ED760", "Slider.trackValueColor" to "#1ED760",
            "Component.focusColor" to "#1ED760", "TextComponent.arc" to "999", "TabbedPane.tabHeight" to "38",
            "PopupMenu.borderCornerRadius" to "10", "Button.margin" to "6,14,6,14"
        )
    )
    if (dark) FlatDarkLaf.setup() else FlatLightLaf.setup()
}

/** Panel con esquinas redondeadas sobre el fondo de la ventana. */
private class Card(private val tinted: Boolean = false) : JPanel(BorderLayout(0, 10)) {
    init { isOpaque = false; border = BorderFactory.createEmptyBorder(16, 16, 16, 16) }
    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = UIManager.getColor("Panel.background")
        g2.fillRoundRect(0, 0, width, height, 16, 16)
        if (tinted) {
            g2.paint = java.awt.GradientPaint(0f, 0f, Color(30, 215, 96, 80), 0f, 220f, Color(30, 215, 96, 0))
            g2.fillRoundRect(0, 0, width, minOf(height, 220), 16, 16)
        }
        g2.dispose()
    }
}

/** Íconos de línea para la barra lateral. */
private class NavIcon(private val name: String) : Icon {
    override fun getIconWidth() = 20
    override fun getIconHeight() = 20
    override fun paintIcon(c: Component, g: Graphics, x: Int, y: Int) {
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.translate(x, y)
        val selected = (c as? JToggleButton)?.isSelected == true
        g2.color = if (selected) LIME else c.foreground
        g2.stroke = java.awt.BasicStroke(1.8f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND)
        fun line(a: Int, b: Int, d: Int, e: Int) = g2.drawLine(a, b, d, e)
        when (name) {
            "Inicio" -> { line(2, 9, 10, 2); line(10, 2, 18, 9); g2.drawRect(4, 9, 12, 9) }
            "Buscar" -> { g2.drawOval(3, 3, 11, 11); line(13, 13, 17, 17) }
            "Podcasts" -> { g2.drawRoundRect(7, 2, 6, 11, 6, 6); g2.drawArc(4, 5, 12, 11, 180, 180); line(10, 16, 10, 18) }
            "Favoritos" -> {
                g2.drawArc(2, 4, 8, 8, 0, 225); g2.drawArc(10, 4, 8, 8, -45, 225)
                line(3, 11, 10, 17); line(17, 11, 10, 17)
            }
            "Historial" -> { g2.drawOval(2, 2, 16, 16); line(10, 6, 10, 10); line(10, 10, 13, 12) }
            "Playlists" -> { line(3, 5, 17, 5); line(3, 10, 17, 10); line(3, 15, 11, 15) }
            else -> { line(4, 17, 4, 11); line(10, 17, 10, 4); line(16, 17, 16, 8) }
        }
        g2.dispose()
    }
}

/** Botón circular blanco (negro en tema claro) para reproducir. */
private class RoundButton(icon: Icon) : JButton(icon) {
    init {
        isContentAreaFilled = false; isBorderPainted = false; isFocusPainted = false
        preferredSize = Dimension(40, 40)
    }
    override fun getForeground(): Color = INK
    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = LIME
        g2.fillOval((width - 38) / 2, (height - 38) / 2, 38, 38)
        g2.dispose()
        icon.paintIcon(this, g, (width - icon.iconWidth) / 2, (height - icon.iconHeight) / 2)
    }
}

private fun transparent(c: Component) {
    if (c is JPanel || c is JSlider) (c as JComponent).isOpaque = false
    if (c is java.awt.Container) c.components.forEach(::transparent)
}

private enum class Shape { PLAY, PAUSE, PREVIOUS, NEXT, SHUFFLE, REPEAT, HEART }
private data class WrappedEntry(val title: String, val detail: String)
private data class HomeEntry(val title: String, val detail: String, val heading: Boolean)

/** Íconos dibujados: no dependen de las fuentes instaladas. */
private class Glyph(var shape: Shape, private val size: Int, private val color: Color? = null) : Icon {
    override fun getIconWidth() = size
    override fun getIconHeight() = size
    override fun paintIcon(c: Component?, g: Graphics, x: Int, y: Int) {
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = color ?: c?.foreground ?: Color.GRAY
        g2.translate(x, y)
        val s = size.toDouble()
        fun triangle(x1: Double, x2: Double) = Path2D.Double().apply {
            moveTo(x1 * s, 0.15 * s); lineTo(x2 * s, 0.5 * s); lineTo(x1 * s, 0.85 * s); closePath()
        }
        fun bar(x1: Double, width: Double) =
            g2.fillRect((x1 * s).toInt(), (0.15 * s).toInt(), (width * s).toInt(), (0.7 * s).toInt())
        when (shape) {
            Shape.PLAY -> g2.fill(triangle(0.2, 0.9))
            Shape.PAUSE -> { bar(0.2, 0.22); bar(0.58, 0.22) }
            Shape.PREVIOUS -> { bar(0.1, 0.14); g2.fill(triangle(0.9, 0.28)) }
            Shape.NEXT -> { g2.fill(triangle(0.1, 0.72)); bar(0.76, 0.14) }
            Shape.SHUFFLE, Shape.REPEAT -> {
                g2.stroke = java.awt.BasicStroke((s * 0.1).toFloat())
                fun line(a: Double, b: Double, c: Double, d: Double) =
                    g2.draw(java.awt.geom.Line2D.Double(a * s, b * s, c * s, d * s))
                if (shape == Shape.SHUFFLE) {
                    line(0.05, 0.25, 0.3, 0.25); line(0.3, 0.25, 0.65, 0.75); line(0.65, 0.75, 0.9, 0.75)
                    line(0.05, 0.75, 0.3, 0.75); line(0.3, 0.75, 0.65, 0.25); line(0.65, 0.25, 0.9, 0.25)
                    line(0.78, 0.12, 0.93, 0.25); line(0.93, 0.25, 0.78, 0.38)
                    line(0.78, 0.62, 0.93, 0.75); line(0.93, 0.75, 0.78, 0.88)
                } else {
                    g2.drawRoundRect((0.08 * s).toInt(), (0.25 * s).toInt(), (0.84 * s).toInt(), (0.5 * s).toInt(), size / 3, size / 3)
                    line(0.55, 0.1, 0.72, 0.25); line(0.72, 0.25, 0.55, 0.4)
                }
            }
            Shape.HEART -> g2.fill(Path2D.Double().apply {
                moveTo(0.5 * s, 0.88 * s)
                curveTo(-0.3 * s, 0.35 * s, 0.25 * s, -0.1 * s, 0.5 * s, 0.28 * s)
                curveTo(0.75 * s, -0.1 * s, 1.3 * s, 0.35 * s, 0.5 * s, 0.88 * s)
            })
        }
        g2.dispose()
    }
}

/** Portadas en segundo plano; se guardan ya achicadas para no gastar memoria. */
private object Covers {
    private const val MAX_IN_MEMORY = 300
    private const val MAX_DISK_BYTES = 50L * 1024 * 1024

    // Las menos usadas salen primero
    private val cache = Collections.synchronizedMap(object : LinkedHashMap<String, ImageIcon>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageIcon>?) = size > MAX_IN_MEMORY
    })
    private val pending = ConcurrentHashMap.newKeySet<String>()
    private val failed = ConcurrentHashMap<String, Long>()

    /** Recorta al centro (sin deformar) y redondea las esquinas. */
    private fun rounded(image: java.awt.image.BufferedImage, size: Int): ImageIcon {
        val side = minOf(image.width, image.height)
        val crop = image.getSubimage((image.width - side) / 2, (image.height - side) / 2, side, side)
        val out = java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.fillRoundRect(0, 0, size, size, 10, 10)
        g.composite = java.awt.AlphaComposite.SrcIn
        // ImageIcon espera a que termine el escalado antes de dibujar
        g.drawImage(ImageIcon(crop.getScaledInstance(size, size, Image.SCALE_SMOOTH)).image, 0, 0, null)
        g.dispose()
        return ImageIcon(out)
    }
    private val pool = Executors.newFixedThreadPool(2) { Thread(it).apply { isDaemon = true } }
    private val folder = File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "FlypiMusic/portadas")

    init {
        pool.execute {
            var total = 0L
            folder.listFiles()?.sortedByDescending { it.lastModified() }?.forEach {
                total += it.length()
                if (total > MAX_DISK_BYTES) it.delete()
            }
        }
    }

    fun get(url: String?, size: Int, onReady: () -> Unit): Icon {
        if (url == null) return Placeholder(size)
        val key = "$size $url"
        cache[key]?.let { return it }
        // Si falló hace poco no se insiste en cada repintado
        val recent = failed[key]?.let { System.currentTimeMillis() - it < 60_000 } == true
        if (!recent && pending.add(key)) pool.execute {
            try {
                cache[key] = rounded(file(url), size)
                SwingUtilities.invokeLater(onReady)
            } catch (e: Exception) {
                failed[key] = System.currentTimeMillis()
            } finally {
                pending.remove(key)
            }
        }
        return Placeholder(size)
    }

    /** La portada en disco; si falta o está dañada, se baja. */
    private fun file(url: String): java.awt.image.BufferedImage {
        val name = MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        val file = File(folder, name)
        if (file.length() > 0) runCatching { ImageIO.read(file) }.getOrNull()?.let { return it }
        folder.mkdirs()
        val connection = URL(url).openConnection().apply { connectTimeout = 10_000; readTimeout = 15_000 }
        val temp = File.createTempFile("portada", null, folder)
        try {
            connection.getInputStream().use { input -> temp.outputStream().use { input.copyTo(it) } }
            temp.copyTo(file, overwrite = true)
        } finally {
            temp.delete()
        }
        return ImageIO.read(file) ?: error("Portada ilegible")
    }

    private class Placeholder(private val size: Int) : Icon {
        override fun getIconWidth() = size
        override fun getIconHeight() = size
        override fun paintIcon(c: Component?, g: Graphics, x: Int, y: Int) {
            g.color = Color(128, 128, 128, 60)
            g.fillRoundRect(x, y, size, size, 12, 12)
        }
    }
}

private fun time(seconds: Long) = "%d:%02d".format(seconds / 60, seconds % 60)

/** El texto de afuera nunca se interpreta como HTML. */
private fun plain(label: JLabel) = label.apply { putClientProperty("html.disable", true) }

class Window(
    private val library: Library,
    private val extractor: MusicExtractor,
    private val factory: MediaPlayerFactory?
) : JFrame("Flypi Music") {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)
    private val lyricsClient = LyricsClient()
    private val player: MediaPlayer? = factory?.mediaPlayers()?.newMediaPlayer()

    private var results = listOf<Song>()
    private val podcastRepository = PodcastRepository()
    private var podcasts = listOf<Podcast>()
    private var openPodcast: Podcast? = null
    private var episodes = listOf<Song>()
    private var podcastJob: Job? = null
    private var section = "Buscar"
    private var artistName = ""
    private var openPlaylist: Playlist? = null

    private var queue = mutableListOf<Song>()
    private var index = -1
    private var shuffle = false
    private var repeat = 0 // 0 no, 1 todo, 2 una
    private var retried = false
    private var pendingPlayCount = false
    private var resumeTo = 0L
    private val sponsorBlock = SponsorBlock()
    private var segments = listOf<Segment>()
    private var segmentsJob: Job? = null
    private var lastStatsPositionMs = 0L
    private var playJob: Job? = null
    private var lyricsJob: Job? = null
    private var lyrics: SongLyrics? = null
    private var activeLine = -1
    private var updatingSeek = false
    private var hover = -1
    private val libraryModel = DefaultListModel<Any>()
    private val libraryList = JList(libraryModel)

    private val model = DefaultListModel<Any>()
    private val list = JList(model)
    private val queueModel = DefaultListModel<Song>()
    private val queueList = JList(queueModel)
    private val lyricsModel = DefaultListModel<String>()
    private val lyricsList = JList(lyricsModel)

    private val search = JTextField()
    private val searchBar = JPanel(BorderLayout(8, 0))
    private val heading = plain(JLabel("Buscar"))
    private val artistCover = JLabel()
    private val actions = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 0))
    private val status = plain(JLabel(" "))
    private val nav = ButtonGroup()
    private val discordStatus = plain(JLabel("Discord: sin configurar"))
    private val discord = DiscordPresence { discordStatus.text = it }

    private val cover = JLabel()
    private val title = plain(JLabel("Nada sonando"))
    private val artist = plain(JLabel(" "))
    private val playGlyph = Glyph(Shape.PLAY, 16)
    private val playButton: JButton = RoundButton(playGlyph)
    private val favoriteButton = JToggleButton(Glyph(Shape.HEART, 16))
    private val seek = JSlider(0, 1000, 0)
    private val elapsed = JLabel("0:00")
    private val total = JLabel("0:00")

    init {
        defaultCloseOperation = EXIT_ON_CLOSE
        javaClass.getResource("/icono.png")?.let { iconImage = ImageIcon(it).image }
        minimumSize = Dimension(940, 560)
        setSize(1100, 680)
        setLocationRelativeTo(null)
        // Recuerda tamaño y posición, si la posición sigue dentro de la pantalla
        val place = java.util.prefs.Preferences.userRoot().node("flypi-music")
        val saved = java.awt.Rectangle(
            place.getInt("x", x), place.getInt("y", y), place.getInt("w", width), place.getInt("h", height)
        )
        val screen = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
        if (screen.contains(saved.x + 40, saved.y + 20)) bounds = saved
        addWindowListener(object : java.awt.event.WindowAdapter() {
            override fun windowClosing(e: java.awt.event.WindowEvent?) {
                if (extendedState != NORMAL) return
                place.putInt("x", x); place.putInt("y", y); place.putInt("w", width); place.putInt("h", height)
            }
        })

        contentPane = object : JPanel(BorderLayout(10, 10)) {
            override fun paintComponent(g: Graphics) { g.color = frameColor(); g.fillRect(0, 0, width, height) }
        }.apply { border = BorderFactory.createEmptyBorder(10, 10, 0, 10) }
        add(sidebar(), BorderLayout.WEST)
        add(center(), BorderLayout.CENTER)
        add(side(), BorderLayout.EAST)
        add(playerBar(), BorderLayout.SOUTH)
        shortcuts()
        checkUpdates(manual = false)
        if (library.discordApplicationId.isNotBlank()) {
            discord.configure(library.discordApplicationId)
        }
        addWindowListener(object : WindowAdapter() {
            override fun windowClosing(e: java.awt.event.WindowEvent?) {
                rememberPosition()
                library.save()
                discord.close()
            }
        })
        listen()
        show("Inicio")
        if (player == null) status.text = "No se pudo iniciar VLC: no va a sonar nada."
    }

    private fun sidebar() = Card().apply {
        preferredSize = Dimension(230, 0)
        val logo = JLabel()
        fun paintLogo() {
            val name = if (library.dark) "/logo_wordmark_dark.png" else "/logo_wordmark_light.png"
            logo.icon = ImageIcon(ImageIcon(javaClass.getResource(name)).image.getScaledInstance(150, 42, Image.SCALE_SMOOTH))
        }
        paintLogo()
        val buttons = JPanel(GridLayout(0, 1, 0, 4))
        for (name in listOf("Inicio", "Buscar", "Podcasts", "Favoritos", "Historial", "Playlists", "Wrapped")) {
            val button = JToggleButton(name, name == "Inicio")
            button.horizontalAlignment = SwingConstants.LEFT
            button.icon = NavIcon(name)
            button.iconTextGap = 14
            button.preferredSize = Dimension(0, 38)
            button.putClientProperty("JButton.buttonType", "toolBarButton")
            button.font = button.font.deriveFont(Font.BOLD, 14f)
            button.addActionListener { openPlaylist = null; show(name) }
            nav.add(button)
            buttons.add(button)
        }
        val top = JPanel(BorderLayout(0, 24))
        top.add(logo, BorderLayout.NORTH)
        top.add(buttons, BorderLayout.CENTER)
        add(top, BorderLayout.NORTH)
        val libraryHeading = JLabel("TU BIBLIOTECA")
        libraryHeading.font = libraryHeading.font.deriveFont(Font.BOLD, 11f)
        libraryHeading.foreground = UIManager.getColor("Label.disabledForeground")
        libraryList.fixedCellHeight = 52
        libraryList.cellRenderer = SongRenderer(40) { libraryList.repaint() }
        libraryList.addListSelectionListener {
            val chosen = libraryList.selectedValue as? Playlist
            if (!it.valueIsAdjusting && chosen != null) {
                section = "Playlists"; openPlaylist = chosen; nav.clearSelection()
                SwingUtilities.invokeLater { refresh() }
            }
        }
        add(JPanel(BorderLayout(0, 8)).apply {
            isOpaque = false
            border = BorderFactory.createEmptyBorder(18, 0, 8, 0)
            add(libraryHeading, BorderLayout.NORTH)
            add(JScrollPane(libraryList), BorderLayout.CENTER)
        }, BorderLayout.CENTER)
        val menu = javax.swing.JPopupMenu()
        fun option(text: String, action: () -> Unit) =
            menu.add(javax.swing.JMenuItem(text).apply { addActionListener { action() } })
        option("Cambiar tema") {
            library.dark = !library.dark
            library.save()
            applyTheme(library.dark)
            FlatLaf.updateUI()
            javax.swing.SwingUtilities.updateComponentTreeUI(menu)
            paintLogo()
        }
        option("Importar del celular") { importBackup() }
        option("Configurar Discord") { configureDiscord() }
        option("Contacto") { showContact() }
        option("Buscar actualizaciones") { checkUpdates(manual = true) }
        val footer = JPanel(GridLayout(0, 1, 0, 6)).apply {
            isOpaque = false
            add(discordStatus)
            add(JButton("Ajustes").apply {
                addActionListener { menu.show(this, 0, -menu.preferredSize.height) }
            })
        }
        add(footer, BorderLayout.SOUTH)
    }

    /** Espacio, Ctrl+flechas y Ctrl+F. No actúan mientras se escribe o hay un botón enfocado. */
    private fun shortcuts() {
        java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher { e ->
            val focus = e.component
            if (e.id != java.awt.event.KeyEvent.KEY_PRESSED || !isFocused) false
            else if (e.isControlDown && e.keyCode == java.awt.event.KeyEvent.VK_F) {
                nav.elements.toList().firstOrNull { it.actionCommand == "Buscar" || it.text == "Buscar" }?.doClick()
                search.requestFocusInWindow()
                true
            } else if (focus is javax.swing.text.JTextComponent) false
            else if (e.isControlDown && e.keyCode == java.awt.event.KeyEvent.VK_RIGHT) { advance(manual = true); true }
            else if (e.isControlDown && e.keyCode == java.awt.event.KeyEvent.VK_LEFT) { previous(); true }
            else if (e.keyCode == java.awt.event.KeyEvent.VK_SPACE && focus !is javax.swing.AbstractButton) {
                toggle(); true
            } else false
        }
    }

    /** Al abrir solo avisa si hay algo nuevo; desde el menú informa siempre. */
    private fun checkUpdates(manual: Boolean) {
        if (manual) status.text = "Buscando actualizaciones…"
        scope.launch {
            val release = withContext(Dispatchers.IO) { runCatching { latestRelease() }.getOrNull() }
            if (release == null) {
                if (manual) status.text = "No se pudo consultar GitHub."
            } else if (!release.isNewer()) {
                if (manual) status.text = "Ya tenés la última versión ($appVersion)."
            } else {
                val answer = JOptionPane.showConfirmDialog(
                    this@Window, "Hay una versión nueva: ${release.version}. ¿Abrir la descarga?",
                    "Actualización", JOptionPane.YES_NO_OPTION
                )
                if (answer == JOptionPane.YES_OPTION) {
                    runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(release.url)) }
                        .onFailure { status.text = "Descargala en ${release.url}" }
                }
            }
        }
    }

    private fun importBackup() {
        val chooser = javax.swing.JFileChooser()
        if (chooser.showOpenDialog(this) != javax.swing.JFileChooser.APPROVE_OPTION) return
        val ok = runCatching { library.importBackup(chooser.selectedFile.readText()) }.isSuccess
        refresh()
        status.text = if (ok) "Biblioteca importada." else "Ese archivo no es un respaldo válido."
    }

    private fun showContact() {
        val user = "flypi"
        val invite = "https://discord.gg/4gtWeN2btB"
        fun copy(text: String) = java.awt.Toolkit.getDefaultToolkit().systemClipboard
            .setContents(java.awt.datatransfer.StringSelection(text), null)
        val options = arrayOf<Any>("Unirme al servidor", "Copiar usuario", "Reportar un error", "Cerrar")
        val choice = JOptionPane.showOptionDialog(
            this, "Discord: $user\n$invite", "Contacto", JOptionPane.DEFAULT_OPTION,
            JOptionPane.PLAIN_MESSAGE, null, options, options[0]
        )
        if (choice == 0) {
            runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(invite)) }
                .onFailure { copy(invite); status.text = "No se pudo abrir el navegador: enlace copiado." }
        } else if (choice == 2) {
            copy("Flypi Music PC · ${System.getProperty("os.name")} · Java ${System.getProperty("java.version")}\nQué pasó: ")
            runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(invite)) }
            status.text = "Datos copiados: pegalos en el servidor y contá qué pasó."
        } else if (choice == 1) {
            copy(user)
            status.text = "Usuario de Discord copiado."
        }
    }

    private fun center() = Card(tinted = true).apply {
        search.putClientProperty("JTextField.placeholderText", "¿Qué querés escuchar?")
        search.putClientProperty("JTextField.leadingIcon", NavIcon("Buscar"))
        search.putClientProperty("JTextField.showClearButton", true)
        search.preferredSize = Dimension(0, 44)
        val go = JButton("Buscar")
        search.addActionListener { find() }
        go.addActionListener { find() }
        searchBar.add(search, BorderLayout.CENTER)
        searchBar.add(go, BorderLayout.EAST)

        heading.font = heading.font.deriveFont(Font.BOLD, 36f)
        artistCover.preferredSize = Dimension(88, 88)
        val header = JPanel(BorderLayout(14, 0)).apply { isOpaque = false }
        header.add(artistCover, BorderLayout.WEST)
        header.add(heading, BorderLayout.CENTER)
        header.add(actions, BorderLayout.EAST)
        val top = JPanel(BorderLayout(0, 14)).apply { isOpaque = false }
        top.add(header, BorderLayout.NORTH)
        top.add(searchBar, BorderLayout.SOUTH)

        list.fixedCellHeight = 60
        list.addMouseMotionListener(object : MouseAdapter() {
            override fun mouseMoved(e: MouseEvent) {
                val row = list.locationToIndex(e.point)
                if (row != hover) { hover = row; list.repaint() }
            }
        })
        list.addMouseListener(object : MouseAdapter() {
            override fun mouseExited(e: MouseEvent) { hover = -1; list.repaint() }
        })
        list.cellRenderer = SongRenderer(56 - 8) { list.repaint() }
        header.components.forEach { (it as? JPanel)?.isOpaque = false }
        searchBar.isOpaque = false
        actions.isOpaque = false
        add(top, BorderLayout.NORTH)
        add(JScrollPane(list), BorderLayout.CENTER)
        add(status, BorderLayout.SOUTH)
    }

    private fun side() = Card().apply {
        preferredSize = Dimension(330, 0)
        val tabs = JTabbedPane()
        queueList.fixedCellHeight = 52
        queueList.cellRenderer = SongRenderer(40) { queueList.repaint() }
        // Un área de texto permite que las líneas largas sigan abajo en vez de cortarse
        val area = javax.swing.JTextArea().apply { lineWrap = true; wrapStyleWord = true }
        lyricsList.cellRenderer = javax.swing.ListCellRenderer<String> { l, value, i, _, _ ->
            val current = i == activeLine
            area.text = value.ifEmpty { "♪" }
            area.font = l.font.deriveFont(Font.BOLD, if (current) 22f else 17f)
            area.foreground = when {
                current -> LIME
                i < activeLine -> Color(128, 128, 128)
                else -> l.foreground
            }
            area.background = l.background
            area.border = BorderFactory.createEmptyBorder(9, 14, 9, 14)
            area.setSize(maxOf(l.width, 200), Short.MAX_VALUE.toInt())
            area
        }
        lyricsList.fixedCellWidth = 10
        lyricsList.addComponentListener(object : java.awt.event.ComponentAdapter() {
            override fun componentResized(e: java.awt.event.ComponentEvent?) {
                // Al cambiar el ancho hay que volver a medir cada línea
                lyricsList.fixedCellHeight = 1
                lyricsList.fixedCellHeight = -1
            }
        })
        tabs.addTab("Cola", JScrollPane(queueList))
        tabs.addTab("Letra", JScrollPane(lyricsList))
        add(nowPlaying(), BorderLayout.NORTH)
        add(tabs, BorderLayout.CENTER)
    }

    private val nowCover by lazy { JLabel().apply { horizontalAlignment = SwingConstants.CENTER } }
    private val nowTitle by lazy { JLabel("Nada sonando", SwingConstants.CENTER) }
    private val nowArtist by lazy { JLabel("Elegí una canción", SwingConstants.CENTER) }

    /** Portada grande de la canción actual, arriba de la cola y la letra. */
    private fun nowPlaying() = JPanel(BorderLayout(0, 8)).apply {
        isOpaque = false
        border = BorderFactory.createEmptyBorder(8, 8, 4, 8)
        nowTitle.putClientProperty("html.disable", true)
        nowArtist.putClientProperty("html.disable", true)
        nowTitle.font = nowTitle.font.deriveFont(Font.BOLD, 16f)
        nowArtist.foreground = Color(0x8B8E97)
        add(nowCover, BorderLayout.CENTER)
        add(JPanel(GridLayout(0, 1, 0, 2)).apply {
            isOpaque = false
            add(nowTitle)
            add(nowArtist)
        }, BorderLayout.SOUTH)
    }

    private fun showNowPlaying(song: Song) {
        // Se pide la portada en mayor tamaño que la de las listas
        val url = song.thumbnailUrl?.replace(Regex("=w\\d+-h\\d+"), "=w400-h400")
        nowCover.icon = Covers.get(url, 200) {
            if (queue.getOrNull(index)?.url == song.url) showNowPlaying(song)
        }
        nowTitle.text = song.title
        nowTitle.toolTipText = song.title
        nowArtist.text = song.artist
    }

    private fun playerBar() = JPanel(BorderLayout(16, 0)).apply {
        border = BorderFactory.createEmptyBorder(4, 8, 10, 8)
        val info = JPanel(BorderLayout(10, 0))
        info.preferredSize = Dimension(280, 64)
        cover.preferredSize = Dimension(60, 60)
        val names = JPanel(GridLayout(2, 1))
        title.font = title.font.deriveFont(Font.BOLD, 14f)
        names.add(title)
        names.add(artist)
        info.add(cover, BorderLayout.WEST)
        info.add(names, BorderLayout.CENTER)

        val shuffleButton = JToggleButton(Glyph(Shape.SHUFFLE, 16))
        shuffleButton.toolTipText = "Aleatorio"
        shuffleButton.addActionListener {
            shuffle = shuffleButton.isSelected
            shuffleButton.foreground = UIManager.getColor(if (shuffle) "Component.accentColor" else "Button.foreground")
        }
        val previous = JButton(Glyph(Shape.PREVIOUS, 16))
        previous.toolTipText = "Anterior"
        previous.addActionListener { previous() }
        playButton.toolTipText = "Reproducir o pausar"
        playButton.addActionListener { toggle() }
        val next = JButton(Glyph(Shape.NEXT, 16))
        next.toolTipText = "Siguiente"
        next.addActionListener { advance(manual = true) }
        val repeatButton = JButton(Glyph(Shape.REPEAT, 16))
        repeatButton.toolTipText = "Repetir: no"
        repeatButton.addActionListener {
            repeat = (repeat + 1) % 3
            val mode = listOf("no", "todo", "una")[repeat]
            repeatButton.toolTipText = "Repetir: $mode"
            repeatButton.text = if (repeat == 2) "1" else ""
            repeatButton.foreground = UIManager.getColor(if (repeat == 0) "Button.foreground" else "Component.accentColor")
        }
        val controls = JPanel(FlowLayout(FlowLayout.CENTER, 8, 0))
        listOf(shuffleButton, previous, next, repeatButton).forEach { it.putClientProperty("JButton.buttonType", "toolBarButton") }
        favoriteButton.putClientProperty("JButton.buttonType", "toolBarButton")
        favoriteButton.toolTipText = "Favorito"
        listOf(shuffleButton, previous, playButton, next, repeatButton).forEach { controls.add(it) }
        val progress = JPanel(BorderLayout(8, 0))
        progress.add(elapsed, BorderLayout.WEST)
        progress.add(seek, BorderLayout.CENTER)
        progress.add(total, BorderLayout.EAST)
        val middle = JPanel(BorderLayout(0, 4))
        middle.add(controls, BorderLayout.NORTH)
        middle.add(progress, BorderLayout.SOUTH)

        favoriteButton.addActionListener {
            queue.getOrNull(index)?.let { library.toggleFavorite(it); refresh() }
            favoriteButton.isSelected = queue.getOrNull(index)?.let(library::isFavorite) == true
        }
        val volume = JSlider(0, 100, library.volume)
        volume.preferredSize = Dimension(110, 24)
        volume.toolTipText = "Volumen"
        volume.addChangeListener {
            library.volume = volume.value
            player?.audio()?.setVolume(volume.value)
            if (!volume.valueIsAdjusting) library.save()
        }
        val right = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 16))
        right.add(favoriteButton)
        val options = JButton("Opciones")
        options.toolTipText = "Velocidad, volumen y fundido"
        options.addActionListener { playbackMenu(options) }
        right.add(options)
        right.add(volume)
        artist.cursor = java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR)
        artist.toolTipText = "Abrir página del artista"
        artist.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                queue.getOrNull(index)?.let(::openArtist)
            }
        })

        add(info, BorderLayout.WEST)
        add(middle, BorderLayout.CENTER)
        add(right, BorderLayout.EAST)
        transparent(this)
    }

    private fun listen() {
        list.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (!SwingUtilities.isLeftMouseButton(e) || e.clickCount != 2) return
                open(list.locationToIndex(e.point))
            }
            override fun mousePressed(e: MouseEvent) = popup(e)
            override fun mouseReleased(e: MouseEvent) = popup(e)
        })
        list.inputMap.put(KeyStroke.getKeyStroke("ENTER"), "open")
        list.actionMap.put("open", object : AbstractAction() {
            override fun actionPerformed(e: java.awt.event.ActionEvent?) = open(list.selectedIndex)
        })
        queueList.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount == 2 && queueList.selectedIndex >= 0) play(queueList.selectedIndex)
            }
        })
        seek.addChangeListener {
            if (!updatingSeek && !seek.valueIsAdjusting) player?.controls()?.setPosition(seek.value / 1000f)
        }
        player?.events()?.addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun playing(mediaPlayer: MediaPlayer) = ui { playing(true) }
            override fun paused(mediaPlayer: MediaPlayer) = ui { playing(false) }
            override fun finished(mediaPlayer: MediaPlayer) = ui { advance(manual = false) }
            override fun error(mediaPlayer: MediaPlayer) = ui { failed() }
            override fun timeChanged(mediaPlayer: MediaPlayer, newTime: Long) = ui { tick(newTime) }
        })
    }

    private fun ui(block: () -> Unit) = SwingUtilities.invokeLater(block)

    private fun openArtist(song: Song) {
        artistName = song.artist
        section = "Artista"
        openPlaylist = null
        results = emptyList()
        status.text = "Cargando canciones de ${song.artist}…"
        refresh()
        scope.launch {
            try {
                val found = extractor.search(song.artist)
                // Si ya se cambió de pantalla o de artista, no se pisa lo que se ve
                if (section == "Artista" && artistName == song.artist) showResults(found)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status.text = "No se pudo cargar la página del artista: ${e.message}"
            }
        }
    }

    private fun configureDiscord() {
        val id = JOptionPane.showInputDialog(
            this,
            "Pegá la Application ID pública de tu aplicación en Discord Developer Portal.\n" +
                "No es un token ni una contraseña.",
            library.discordApplicationId
        )?.trim() ?: return
        if (id.isNotEmpty() && id.any { it !in '0'..'9' }) {
            JOptionPane.showMessageDialog(this, "La Application ID debe contener solo números.")
            return
        }
        library.discordApplicationId = id
        library.save()
        discord.configure(id)
        if (id.isNotEmpty() && player?.status()?.isPlaying == true) {
            queue.getOrNull(index)?.let(discord::setPlaying)
        }
    }

    private fun popup(e: MouseEvent) {
        if (!e.isPopupTrigger) return
        val row = list.locationToIndex(e.point)
        if (row < 0) return
        list.selectedIndex = row
        val menu = JPopupMenu()
        fun item(text: String, action: () -> Unit) =
            menu.add(JMenuItem(text).apply { putClientProperty("html.disable", true); addActionListener { action() } })
        when (val value = model[row]) {
            is Playlist -> item("Borrar playlist") {
                val answer = JOptionPane.showConfirmDialog(this, "¿Borrar la playlist?", "Flypi Music", JOptionPane.YES_NO_OPTION)
                if (answer == JOptionPane.YES_OPTION) { library.playlists.remove(value); library.save(); refresh() }
            }
            is Song -> {
                item("Ver página del artista") { openArtist(value) }
                item("Copiar enlace") {
                    java.awt.Toolkit.getDefaultToolkit().systemClipboard
                        .setContents(java.awt.datatransfer.StringSelection(value.url), null)
                    status.text = "Enlace copiado."
                }
                if (queue.isNotEmpty()) item("Guardar la cola como playlist") {
                    val songs = queue.distinctBy { it.url }
                    newPlaylist()?.let { it.songs.addAll(songs.filter { s -> it.songs.none { old -> old.url == s.url } }); library.save(); refresh() }
                }
                item(if (library.isFavorite(value)) "Quitar de favoritos" else "Agregar a favoritos") {
                    library.toggleFavorite(value); refresh()
                }
                val add = JMenu("Agregar a playlist")
                library.playlists.forEach { playlist ->
                    add.add(JMenuItem(playlist.name).apply {
                        putClientProperty("html.disable", true)
                        addActionListener { addTo(playlist, value) }
                    })
                }
                add.add(JMenuItem("Nueva playlist…").apply {
                    addActionListener { newPlaylist()?.let { addTo(it, value) } }
                })
                menu.add(add)
                openPlaylist?.let { playlist ->
                    item("Quitar de la playlist") {
                        playlist.songs.removeAll { it.url == value.url }; library.save(); refresh()
                    }
                }
            }
        }
        menu.show(list, e.x, e.y)
    }

    private fun addTo(playlist: Playlist, song: Song) {
        if (playlist.songs.none { it.url == song.url }) playlist.songs.add(song)
        library.save()
        refresh()
    }

    private fun newPlaylist(): Playlist? {
        val name = JOptionPane.showInputDialog(this, "Nombre de la playlist")?.trim()
        if (name.isNullOrEmpty()) return null
        return Playlist(name).also { library.playlists.add(it); library.save(); refresh() }
    }

    private fun show(name: String) {
        section = name
        status.text = " "
        refresh()
    }

    fun refresh() {
        val playlist = openPlaylist
        val home = playlist == null && section == "Inicio"
        val artistPage = section == "Artista"
        val wrapped = section == "Wrapped"
        artistCover.isVisible = artistPage
        if (artistPage) {
            artistCover.icon = Covers.get(results.firstOrNull()?.thumbnailUrl, 88) { artistCover.repaint() }
        }
        heading.text = playlist?.name
            ?: if (home) when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
                in 6..11 -> "Buenos días"
                in 12..19 -> "Buenas tardes"
                else -> "Buenas noches"
            }
            else if (section == "Podcasts") openPodcast?.title ?: section
            else if (wrapped) "Tu Wrapped ${Calendar.getInstance().get(Calendar.YEAR)}"
            else if (artistPage) artistName else section
        libraryModel.clear()
        library.playlists.forEach(libraryModel::addElement)
        searchBar.isVisible = section == "Buscar" || section == "Podcasts"
        actions.removeAll()
        if (wrapped) {
            actions.add(JButton("Borrar estadísticas").apply {
                addActionListener {
                    val answer = JOptionPane.showConfirmDialog(
                        this@Window,
                        "Se borrarán las estadísticas locales. El historial y las playlists no cambian.",
                        "Borrar Wrapped",
                        JOptionPane.YES_NO_OPTION
                    )
                    if (answer == JOptionPane.YES_OPTION) {
                        library.clearListeningStats()
                        refresh()
                    }
                }
            })
        }
        if (section == "Playlists" && playlist == null) {
            actions.add(JButton("Nueva playlist").apply { addActionListener { newPlaylist() } })
        }
        if (playlist != null) {
            actions.add(JButton("Volver").apply { addActionListener { openPlaylist = null; refresh() } })
            actions.add(JButton("Reproducir").apply {
                addActionListener { if (playlist.songs.isNotEmpty()) start(playlist.songs, 0) }
            })
        }
        if (section == "Podcasts" && openPodcast != null) {
            actions.add(JButton("Volver").apply { addActionListener { closePodcast() } })
        }
        val items: List<Any> = when {
            home -> buildList {
                if (library.history.isNotEmpty()) {
                    add(HomeEntry("Seguí escuchando", "Reproducido recientemente", true))
                    addAll(library.history.take(6))
                }
                if (library.favorites.isNotEmpty()) {
                    add(HomeEntry("Tus favoritos", "${library.favorites.size} canciones guardadas", true))
                    addAll(library.favorites.take(6))
                }
                if (library.playlists.isNotEmpty()) {
                    add(HomeEntry("Tus playlists", "${library.playlists.size} colecciones", true))
                    addAll(library.playlists.take(6))
                }
                if (isEmpty()) {
                    add(HomeEntry("Tu biblioteca está vacía", "Buscá música y guardala para encontrarla acá.", true))
                }
            }
            wrapped -> {
                val summary = library.listeningStats.wrappedSummary(Calendar.getInstance().get(Calendar.YEAR))
                status.text = "Se cuentan desde esta versión y se guardan solo en este dispositivo."
                buildList {
                    if (summary.totalPlays == 0) {
                        add(WrappedEntry("Aún no hay estadísticas", "Escuchá música para crear tu Wrapped"))
                    } else {
                        add(
                            WrappedEntry(
                                "${summary.listenedMs / 3_600_000} h " +
                                    "${(summary.listenedMs / 60_000) % 60} min escuchados",
                                "${summary.totalPlays} reproducciones · ${summary.uniqueSongs} canciones"
                            )
                        )
                        summary.topArtist?.let {
                            add(WrappedEntry("Artista top: $it", "${summary.topArtistPlays} reproducciones"))
                        }
                        summary.topSongs.forEachIndexed { index, song ->
                            add(
                                WrappedEntry(
                                    "${index + 1}. ${song.title}",
                                    "${song.artist} · ${song.plays} reproducciones"
                                )
                            )
                        }
                    }
                }
            }
            playlist != null -> playlist.songs
            section == "Favoritos" -> library.favorites
            section == "Historial" -> library.history
            section == "Playlists" -> library.playlists
            section == "Podcasts" -> if (openPodcast != null) episodes else podcasts
            else -> results
        }
        model.clear()
        items.forEach(model::addElement)
        actions.revalidate()
        actions.repaint()
    }

    private fun find() {
        val query = search.text.trim()
        if (query.isEmpty()) return
        if (section == "Podcasts") return findPodcasts(query)
        status.text = "Buscando…"
        scope.launch {
            try {
                showResults(extractor.search(query))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status.text = "Falló la búsqueda: ${e.message}"
            }
        }
    }

    private fun findPodcasts(query: String) = loadPodcasts("Buscando…") {
        podcasts = podcastRepository.search(query)
        openPodcast = null
        if (podcasts.isEmpty()) "Sin resultados" else "Doble clic para ver los episodios"
    }

    private fun showPodcast(podcast: Podcast) = loadPodcasts("Cargando episodios…") {
        episodes = podcastRepository.episodes(podcast)
        openPodcast = podcast
        if (episodes.isEmpty()) "Sin episodios" else "Doble clic para reproducir"
    }

    private fun closePodcast() {
        podcastJob?.cancel()
        openPodcast = null
        status.text = " "
        refresh()
    }

    private fun loadPodcasts(message: String, load: suspend () -> String) {
        podcastJob?.cancel()
        status.text = message
        podcastJob = scope.launch {
            try {
                status.text = load()
                if (section == "Podcasts") refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status.text = "Falló la carga: ${e.message}"
            }
        }
    }

    fun showResults(songs: List<Song>) {
        results = songs
        status.text = if (songs.isEmpty()) "Sin resultados" else "Doble clic para reproducir · clic derecho para más opciones"
        if (section == "Buscar" || section == "Artista") refresh()
    }

    private fun open(row: Int) {
        if (row < 0) return
        when (val value = model[row]) {
            is Playlist -> { openPlaylist = value; refresh() }
            is Podcast -> showPodcast(value)
            is Song -> {
                val songs = if (section == "Inicio") {
                    (0 until model.size).mapNotNull { model[it] as? Song }.distinctBy { it.url }
                } else {
                    (0 until model.size).mapNotNull { model[it] as? Song }
                }
                start(songs, songs.indexOfFirst { it.url == value.url }.coerceAtLeast(0))
            }
        }
    }

    private fun start(songs: List<Song>, at: Int) {
        queue = songs.toMutableList()
        queueModel.clear()
        queue.forEach(queueModel::addElement)
        play(at)
    }

    private fun play(at: Int, isRetry: Boolean = false) {
        val song = queue.getOrNull(at) ?: return
        rememberPosition()
        index = at
        resumeTo = library.resume[song.url] ?: 0
        loadSegments(song.url)
        retried = isRetry
        pendingPlayCount = !isRetry
        lastStatsPositionMs = 0
        playJob?.cancel()
        player?.controls()?.stop()
        showSong(song)
        status.text = "Cargando…"
        playJob = scope.launch {
            try {
                val audio = extractor.resolveAudio(song)
                status.text = " "
                val options = mutableListOf(":no-video", ":http-user-agent=${audio.userAgent}", ":http-reconnect")
                if (library.leveling) options += ":audio-filter=normvol"
                player?.media()?.play(audio.url, *options.toTypedArray())
                if (!isRetry) library.addToHistory(song)
                if (section == "Historial") refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status.text = "No se pudo reproducir: ${e.message}"
            }
        }
        showNowPlaying(song)
        loadLyrics(song)
    }

    fun showSong(song: Song) {
        title.text = song.title
        title.toolTipText = song.title
        artist.text = song.artist
        total.text = time(song.durationSeconds)
        elapsed.text = "0:00"
        updatingSeek = true
        seek.value = 0
        updatingSeek = false
        favoriteButton.isSelected = library.isFavorite(song)
        queueList.selectedIndex = index
        if (index >= 0) queueList.ensureIndexIsVisible(index)
        fun paintCover() {
            cover.icon = Covers.get(song.thumbnailUrl, 60) { if (title.text == song.title) paintCover() }
        }
        paintCover()
    }

    private fun loadLyrics(song: Song) {
        lyricsJob?.cancel()
        showLyrics(null, "Buscando la letra…")
        lyricsJob = scope.launch {
            try {
                val found = withContext(Dispatchers.IO) { lyricsClient.get(song) }
                ensureActive()
                showLyrics(found, "No encontramos la letra")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showLyrics(null, "No se pudo buscar la letra")
            }
        }
    }

    fun showLyrics(found: SongLyrics?, fallback: String) {
        lyrics = found
        activeLine = -1
        lyricsModel.clear()
        when {
            found == null -> lyricsModel.addElement(fallback)
            found.lines.isEmpty() -> found.plain.lines().forEach(lyricsModel::addElement)
            else -> found.lines.forEach { lyricsModel.addElement(it.text) }
        }
    }

    private fun toggle() {
        val controls = player?.controls() ?: return
        when {
            index < 0 -> open(list.selectedIndex.coerceAtLeast(0).takeIf { model.size > 0 } ?: -1)
            player.status().isPlaying -> controls.setPause(true)
            player.status().isPlayable -> controls.play()
            else -> play(index)
        }
    }

    private fun playing(value: Boolean) {
        playGlyph.shape = if (value) Shape.PAUSE else Shape.PLAY
        playButton.repaint()
        if (value) {
            player?.audio()?.setVolume(library.volume)
            player?.controls()?.setRate(library.speed)
            if (resumeTo > 0) {
                player?.controls()?.setTime(resumeTo)
                resumeTo = 0
            }
            if (pendingPlayCount) {
                queue.getOrNull(index)?.let(library::recordPlay)
                pendingPlayCount = false
            }
            queue.getOrNull(index)?.let(discord::setPlaying)
        } else {
            rememberPosition()
            discord.setPlaying(null)
        }
    }

    private fun previous() {
        if (player != null && player.status().time() > 3_000) player.controls().setTime(0)
        else if (index > 0) play(index - 1)
    }

    private fun advance(manual: Boolean) {
        playing(false)
        if (queue.isEmpty()) return
        val next = when {
            !manual && repeat == 2 -> index
            shuffle && queue.size > 1 -> (queue.indices - index).random()
            index < queue.lastIndex -> index + 1
            repeat == 1 -> 0
            else -> return
        }
        play(next)
    }

    /** La dirección del audio vence: se pide otra una vez y después se salta. */
    private fun failed() {
        playing(false)
        if (!retried) play(index, isRetry = true)
        else {
            status.text = "No se pudo reproducir esta canción"
            if (index < queue.lastIndex) play(index + 1)
        }
    }

    private fun tick(ms: Long) {
        val song = queue.getOrNull(index)
        val listenedMs = ms - lastStatsPositionMs
        if (player?.status()?.isPlaying == true && listenedMs in 1L..2_500L) {
            song?.let { library.recordListeningTime(it, listenedMs) }
        }
        lastStatsPositionMs = ms
        val length = player?.status()?.length() ?: 0
        if (library.fade && length > 0) {
            player?.audio()?.setVolume((library.volume * PlaybackRules.fade(ms, length)).toInt())
        }
        segments.firstOrNull { ms >= it.startMs && ms < it.endMs - 500 }
            ?.let { player?.controls()?.setTime(it.endMs) }
        elapsed.text = time(ms / 1000)
        val duration = player?.status()?.length() ?: 0
        if (duration > 0 && !seek.valueIsAdjusting) {
            updatingSeek = true
            seek.value = (ms * 1000 / duration).toInt()
            updatingSeek = false
        }
        setLine(ms)
    }

    private fun rememberPosition() {
        val song = queue.getOrNull(index) ?: return
        val status = player?.status() ?: return
        val length = status.length()
        if (!PlaybackRules.isLong(length)) return
        val point = PlaybackRules.resumePoint(status.time(), length)
        if (point == null) library.resume.remove(song.url) else library.resume[song.url] = point
    }

    private fun loadSegments(url: String) {
        segmentsJob?.cancel()
        segments = emptyList()
        if (!library.skipNonMusic) return
        segmentsJob = scope.launch {
            segments = withContext(Dispatchers.IO) { sponsorBlock.nonMusic(url) }
        }
    }

    private fun playbackMenu(button: JButton) {
        val menu = JPopupMenu()
        val speeds = JMenu("Velocidad")
        PlaybackRules.SPEEDS.forEach { value ->
            speeds.add(JRadioButtonMenuItem("${value}x", value == library.speed).apply {
                addActionListener { library.speed = value; library.save(); player?.controls()?.setRate(value) }
            })
        }
        menu.add(speeds)
        fun option(text: String, selected: Boolean, change: (Boolean) -> Unit) =
            menu.add(JCheckBoxMenuItem(text, selected).apply {
                addActionListener { change(isSelected); library.save() }
            })
        option("Volumen parejo (desde la próxima canción)", library.leveling) { library.leveling = it }
        option("Fundido entre canciones", library.fade) {
            library.fade = it
            if (!it) player?.audio()?.setVolume(library.volume)
        }
        option("Saltar partes sin música", library.skipNonMusic) {
            library.skipNonMusic = it
            queue.getOrNull(index)?.let { song -> loadSegments(song.url) }
        }
        menu.show(button, 0, -menu.preferredSize.height)
    }

    fun setLine(ms: Long) {
        val line = lyrics?.lines?.indexOfLast { it.timeMs <= ms } ?: -1
        if (line == activeLine) return
        activeLine = line
        // Recalcula la altura: la línea actual usa una letra más grande
        lyricsList.fixedCellHeight = 1
        lyricsList.fixedCellHeight = -1
        if (line >= 0) lyricsList.getCellBounds(line, line)?.let { cell ->
            // La línea que suena queda hacia el primer tercio
            val height = lyricsList.visibleRect.height
            lyricsList.scrollRectToVisible(java.awt.Rectangle(0, maxOf(0, cell.y - height / 3), 1, height))
        }
        lyricsList.repaint()
    }

    fun selectLyricsTab() {
        (lyricsList.parent.parent.parent as JTabbedPane).selectedIndex = 1
    }

    private inner class SongRenderer(private val coverSize: Int, private val repaintList: () -> Unit) :
        DefaultListCellRenderer() {
        override fun getListCellRendererComponent(
            l: JList<*>?, value: Any?, i: Int, selected: Boolean, focus: Boolean
        ): Component {
            super.getListCellRendererComponent(l, "", i, selected, focus)
            val (name, detail, url) = when (value) {
                is Song -> Triple(value.title, "${value.artist} · ${time(value.durationSeconds)}", value.thumbnailUrl)
                is Playlist -> Triple(value.name, "Canciones: ${value.songs.size}", value.songs.firstOrNull()?.thumbnailUrl)
                is WrappedEntry -> Triple(value.title, value.detail, null)
                is Podcast -> Triple(value.title, value.detail, value.thumbnailUrl)
                is HomeEntry -> Triple(value.title, value.detail, null)
                else -> Triple("", "", null)
            }
            fun safe(t: String) = t.replace("&", "&amp;").replace("<", "&lt;")
            val heart = if (value is Song && library.isFavorite(value)) " ♥" else ""
            text = if (value is HomeEntry) {
                if (value.heading) "<html><b>${safe(name)}</b><br><font color='#8B8E97'>${safe(detail)}</font></html>"
                else "<html>${safe(name)}<br><font color='#8B8E97'>${safe(detail)}</font></html>"
            } else {
                "<html><b>${safe(name)}</b>$heart<br><font color='#8B8E97'>${safe(detail)}</font></html>"
            }
            icon = if (value is HomeEntry) null else Covers.get(url, coverSize, repaintList)
            iconTextGap = 12
            border = BorderFactory.createEmptyBorder(
                if (value is HomeEntry && value.heading) 14 else 7,
                10,
                if (value is HomeEntry && value.heading) 8 else 7,
                10
            )
            if (value is HomeEntry && value.heading) {
                font = font.deriveFont(Font.BOLD, 14f)
                foreground = UIManager.getColor("Component.accentColor") ?: LIME
            }
            if (l === list && i == hover && !selected) background = hoverColor()
            if (value is Song && value.url == queue.getOrNull(index)?.url) foreground = LIME
            return this
        }
    }
}
