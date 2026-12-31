@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.musica.player

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.TransferListener
import java.io.File
import java.io.FileNotFoundException

/**
 * Lee el archivo descargado si existe; si no, usa [remote] (caché LRU y red).
 *
 * La elección se hace en la primera apertura y queda fija: el reproductor reabre por
 * posición en bytes, y el archivo local y el stream pueden tener formatos distintos.
 */
internal class LocalFirstDataSource(
    private val localFile: (String) -> File?,
    private val remote: DataSource
) : DataSource {

    private val file = FileDataSource()
    private var useFile: Boolean? = null
    private var active: DataSource? = null
    private var songUri: Uri? = null

    override fun addTransferListener(transferListener: TransferListener) {
        file.addTransferListener(transferListener)
        remote.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val local = localFile(dataSpec.key ?: dataSpec.uri.toString())
        val fromFile = useFile ?: (local != null).also { useFile = it }
        songUri = dataSpec.uri
        if (!fromFile) {
            active = remote
            return remote.open(dataSpec)
        }
        // Se borró mientras sonaba: el reintento crea otra fuente, que va a la red
        if (local == null) throw FileNotFoundException("Se borró la descarga")
        active = file
        return file.open(dataSpec.withUri(Uri.fromFile(local)))
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        checkNotNull(active).read(buffer, offset, length)

    override fun getUri(): Uri? = if (active === file) songUri else active?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        active?.responseHeaders.orEmpty()

    override fun close() {
        try {
            active?.close()
        } finally {
            active = null
        }
    }
}
