package flypi

import com.example.musica.data.extractor.Song
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.SocketChannel
import java.util.UUID
import java.util.concurrent.Executors
import javax.swing.SwingUtilities
import org.json.JSONException
import org.json.JSONObject

internal class DiscordPresence(private val onStatus: (String) -> Unit) : Closeable {
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "flypi-discord-presence").apply { isDaemon = true }
    }

    private var applicationId: String? = null
    private var connection: RpcConnection? = null

    fun configure(id: String) {
        worker.execute {
            applicationId = id.takeIf { it.isNotBlank() }
            closeConnection()
            if (applicationId == null) {
                report("Discord: sin configurar")
                return@execute
            }
            try {
                connect()
                report("Discord: conectado")
            } catch (e: IOException) {
                report("Discord: no disponible (${e.message ?: "error de conexión"})")
            }
        }
    }

    fun setPlaying(song: Song?) {
        worker.execute {
            if (applicationId == null) return@execute
            try {
                val rpc = connection ?: connect()
                rpc.setActivity(song)
                report(if (song == null) "Discord: en pausa" else "Discord: reproduciendo")
            } catch (e: IOException) {
                closeConnection()
                report("Discord: no disponible (${e.message ?: "error de conexión"})")
            }
        }
    }

    private fun connect(): RpcConnection {
        val id = applicationId ?: throw IOException("falta la Application ID")
        val rpc = RpcConnection.open()
        try {
            rpc.handshake(id)
            connection = rpc
            return rpc
        } catch (e: IOException) {
            rpc.close()
            throw e
        }
    }

    private fun closeConnection() {
        connection?.close()
        connection = null
    }

    private fun report(message: String) {
        SwingUtilities.invokeLater { onStatus(message) }
    }

    override fun close() {
        worker.execute { closeConnection() }
        worker.shutdown()
    }
}

private class RpcConnection private constructor(
    private val input: DataInputStream,
    private val output: DataOutputStream,
    private val closeAction: () -> Unit
) : Closeable {

    fun handshake(applicationId: String) {
        writeFrame(OP_HANDSHAKE, JSONObject().put("v", 1).put("client_id", applicationId).toString())
        repeat(8) {
            val (opcode, payload) = readFrame()
            if (opcode == OP_PING) writeFrame(OP_PONG, payload.toString())
            if (payload.optString("evt") == "READY") return
            if (payload.optString("evt") == "ERROR") {
                throw IOException(payload.optString("message", "Discord rechazó la conexión"))
            }
        }
        throw IOException("Discord no confirmó la conexión")
    }

    fun setActivity(song: Song?) {
        val activity = song?.let {
            JSONObject()
                .put("details", it.title.take(MAX_ACTIVITY_TEXT))
                .put("state", it.artist.take(MAX_ACTIVITY_TEXT))
                .put("type", ACTIVITY_LISTENING)
                .put("instance", false)
                .apply {
                    // Lo ven los demás en tu perfil, no vos
                    if (it.url.startsWith("https://")) put(
                        "buttons", org.json.JSONArray().put(
                            JSONObject().put("label", "Escuchar en YouTube").put("url", it.url)
                        )
                    )
                }
        }
        val nonce = UUID.randomUUID().toString()
        val command = JSONObject()
            .put("cmd", "SET_ACTIVITY")
            .put(
                "args",
                JSONObject()
                    .put("pid", ProcessHandle.current().pid())
                    .put("activity", activity)
            )
            .put("nonce", nonce)
        writeFrame(OP_FRAME, command.toString())
        repeat(8) {
            val (opcode, payload) = readFrame()
            if (opcode == OP_PING) {
                writeFrame(OP_PONG, payload.toString())
            } else if (payload.optString("nonce") == nonce) {
                if (payload.optString("evt") == "ERROR") {
                    throw IOException(payload.optString("message", "Discord rechazó el estado"))
                }
                return
            }
        }
        throw IOException("Discord no confirmó el estado")
    }

    private fun writeFrame(opcode: Int, payload: String) {
        val bytes = payload.toByteArray(Charsets.UTF_8)
        output.writeInt(Integer.reverseBytes(opcode))
        output.writeInt(Integer.reverseBytes(bytes.size))
        output.write(bytes)
        output.flush()
    }

    private fun readFrame(): Pair<Int, JSONObject> {
        val opcode = Integer.reverseBytes(input.readInt())
        val length = Integer.reverseBytes(input.readInt())
        if (length !in 0..MAX_FRAME_SIZE) throw IOException("tamaño de respuesta RPC inválido")
        val bytes = ByteArray(length)
        input.readFully(bytes)
        val payload = try {
            JSONObject(String(bytes, Charsets.UTF_8))
        } catch (e: JSONException) {
            throw IOException("Discord devolvió una respuesta inválida", e)
        }
        return opcode to payload
    }

    override fun close() = closeAction()

    companion object {
        private const val OP_HANDSHAKE = 0
        private const val OP_FRAME = 1
        private const val OP_PING = 3
        private const val OP_PONG = 4
        private const val ACTIVITY_LISTENING = 2
        private const val MAX_FRAME_SIZE = 1_048_576
        private const val MAX_ACTIVITY_TEXT = 128

        fun open(): RpcConnection =
            if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
                openWindowsPipe()
            } else {
                openUnixSocket()
            }

        private fun openWindowsPipe(): RpcConnection {
            var lastError: IOException? = null
            for (index in 0..9) {
                try {
                    val pipe = RandomAccessFile("\\\\.\\pipe\\discord-ipc-$index", "rw")
                    val input = object : InputStream() {
                        override fun read(): Int = pipe.read()
                        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                            pipe.read(buffer, offset, length)
                    }
                    val output = object : OutputStream() {
                        override fun write(value: Int) = pipe.write(value)
                        override fun write(buffer: ByteArray, offset: Int, length: Int) =
                            pipe.write(buffer, offset, length)
                    }
                    return RpcConnection(
                        DataInputStream(input),
                        DataOutputStream(output),
                        pipe::close
                    )
                } catch (e: IOException) {
                    lastError = e
                }
            }
            throw IOException("no se encontró Discord abierto", lastError)
        }

        private fun openUnixSocket(): RpcConnection {
            val runtime = System.getenv("XDG_RUNTIME_DIR")
            val temp = System.getenv("TMPDIR") ?: System.getProperty("java.io.tmpdir")
            val directories = listOfNotNull(
                runtime,
                runtime?.let { "$it/app/com.discordapp.Discord" },
                temp,
                "/tmp"
            ).distinct()
            var lastError: IOException? = null
            for (directory in directories) {
                for (index in 0..9) {
                    val channel = SocketChannel.open(StandardProtocolFamily.UNIX)
                    try {
                        channel.connect(UnixDomainSocketAddress.of("$directory/discord-ipc-$index"))
                        return RpcConnection(
                            DataInputStream(Channels.newInputStream(channel)),
                            DataOutputStream(Channels.newOutputStream(channel)),
                            channel::close
                        )
                    } catch (e: IOException) {
                        channel.close()
                        lastError = e
                    }
                }
            }
            throw IOException("no se encontró Discord abierto", lastError)
        }
    }
}
