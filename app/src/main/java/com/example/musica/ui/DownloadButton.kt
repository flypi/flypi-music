package com.example.musica.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.musica.data.Download
import com.example.musica.data.DownloadStatus

/**
 * Indicador y acción a la vez: descargar, cancelar (mientras baja), borrar (descargada)
 * o reintentar (error). [onRemove] pide confirmación solo si ya está descargada.
 */
@Composable
internal fun DownloadButton(download: Download?, onDownload: () -> Unit, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    when (download?.status) {
        null -> IconButton(onClick = onDownload) {
            Icon(Icons.Download, "Descargar", tint = colors.onSurfaceVariant)
        }
        DownloadStatus.DOWNLOADING -> IconButton(onClick = onRemove) {
            val modifier = Modifier
                .size(22.dp)
                .semantics { contentDescription = "Descargando. Tocar para cancelar" }
            val progress = download?.progress
            if (progress == null) CircularProgressIndicator(modifier, strokeWidth = 2.dp)
            else CircularProgressIndicator(
                progress = { progress },
                modifier = modifier,
                strokeWidth = 2.dp
            )
        }
        DownloadStatus.DONE -> IconButton(onClick = onRemove) {
            Icon(Icons.Downloaded, "Descargada. Tocar para borrar", tint = colors.primary)
        }
        DownloadStatus.ERROR -> IconButton(onClick = onDownload) {
            Icon(Icons.Retry, "Falló la descarga. Tocar para reintentar", tint = colors.error)
        }
    }
}
