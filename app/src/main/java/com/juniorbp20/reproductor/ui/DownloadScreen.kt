package com.juniorbp20.reproductor.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.juniorbp20.reproductor.download.BlockedSiteException
import com.juniorbp20.reproductor.download.DownloadFormat
import com.juniorbp20.reproductor.download.DownloadService
import com.juniorbp20.reproductor.download.DownloadTask
import com.juniorbp20.reproductor.download.MediaDownloader
import com.juniorbp20.reproductor.download.MediaKind
import com.juniorbp20.reproductor.download.MediaPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadScreen(
    sharedUrl: String?,
    onSharedUrlConsumed: () -> Unit,
    onMenu: () -> Unit,
    miniPlayer: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val tasks by DownloadService.tasks.collectAsStateWithLifecycle()

    var url by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<MediaPreview?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var showSheet by remember { mutableStateOf(false) }
    var overflowOpen by remember { mutableStateOf(false) }

    fun analyze() {
        val link = MediaDownloader.extractUrl(url.trim())
        if (link == null) {
            error = "Pegue un enlace válido (https://…)"
            return
        }
        if (MediaDownloader.isBlocked(link)) {
            error = BlockedSiteException().message
            preview = null
            return
        }
        url = link
        scope.launch {
            loading = true
            error = null
            preview = null
            runCatching { withContext(Dispatchers.IO) { MediaDownloader.fetchInfo(context, link) } }
                .onSuccess {
                    preview = it
                    showSheet = true
                }
                .onFailure { e ->
                    error = (e.message ?: "No se pudo leer el enlace").lineSequence()
                        .lastOrNull { it.isNotBlank() }?.take(300)
                }
            loading = false
        }
    }

    // Enlace recibido desde el menú «Compartir» de otra app.
    LaunchedEffect(sharedUrl) {
        if (sharedUrl != null) {
            url = sharedUrl
            onSharedUrlConsumed()
            analyze()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Descargar", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, contentDescription = "Menú") }
                },
                actions = {
                    Box {
                        IconButton(onClick = { overflowOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Más opciones")
                        }
                        DropdownMenu(expanded = overflowOpen, onDismissRequest = { overflowOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Actualizar yt-dlp") },
                                leadingIcon = { Icon(Icons.Filled.Update, contentDescription = null) },
                                onClick = {
                                    overflowOpen = false
                                    Toast.makeText(context, "Actualizando yt-dlp…", Toast.LENGTH_SHORT).show()
                                    scope.launch {
                                        val msg = runCatching {
                                            withContext(Dispatchers.IO) { MediaDownloader.updateEngine(context) }
                                        }.getOrElse { "No se pudo actualizar: ${it.message}" }
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = miniPlayer,
    ) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "Pegue un enlace o compártalo desde otra app. Funciona con SoundCloud, Bandcamp, " +
                        "Vimeo, Internet Archive, Jamendo y muchos sitios más. Los enlaces de YouTube no " +
                        "están permitidos. Descargue solo contenido que tenga derecho a guardar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Enlace") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { clipboard.getText()?.text?.let { url = it; error = null } }) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = "Pegar")
                        }
                    },
                    isError = error != null,
                    supportingText = error?.let { msg -> @Composable { Text(msg) } },
                )
            }
            item {
                Button(
                    onClick = { analyze() },
                    enabled = !loading && url.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (loading) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Obteniendo información…")
                    } else {
                        Icon(Icons.Filled.Search, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Analizar enlace")
                    }
                }
            }
            preview?.let { p ->
                item { PreviewCard(p, onDownload = { showSheet = true }) }
            }
            if (tasks.isNotEmpty()) {
                item {
                    Text(
                        "Descargas",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(tasks, key = { it.id }) { task ->
                    TaskRow(task, onCancel = { DownloadService.cancel(context, task.id) })
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    val p = preview
    if (showSheet && p != null) {
        ModalBottomSheet(onDismissRequest = { showSheet = false }) {
            FormatPicker(
                preview = p,
                onDownload = { format ->
                    showSheet = false
                    DownloadService.start(context, p.url, p.title, format)
                    Toast.makeText(context, "Descarga iniciada", Toast.LENGTH_SHORT).show()
                },
            )
        }
    }
}

@Composable
private fun PreviewCard(p: MediaPreview, onDownload: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column {
            if (p.thumbnail != null) {
                AsyncImage(
                    model = p.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                )
            }
            Column(Modifier.padding(16.dp)) {
                Text(p.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                val details = listOfNotNull(
                    p.uploader,
                    p.site,
                    p.durationSec.takeIf { it > 0 }?.let { "%d:%02d".format(it / 60, it % 60) },
                ).joinToString(" · ")
                if (details.isNotEmpty()) {
                    Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = onDownload) {
                    Icon(Icons.Filled.Download, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Elegir formato y descargar")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormatPicker(preview: MediaPreview, onDownload: (DownloadFormat) -> Unit) {
    var kind by rememberSaveable { mutableStateOf(MediaKind.AUDIO) }
    var format by rememberSaveable { mutableStateOf(DownloadFormat.MP3_320) }
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (preview.thumbnail != null) {
                AsyncImage(
                    model = preview.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.width(12.dp))
            }
            Text(preview.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(16.dp))
        Text("Tipo", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = kind == MediaKind.AUDIO,
                onClick = { kind = MediaKind.AUDIO; format = DownloadFormat.MP3_320 },
                label = { Text("Solo audio") },
                leadingIcon = { Icon(Icons.Filled.Audiotrack, contentDescription = null) },
            )
            FilterChip(
                selected = kind == MediaKind.VIDEO,
                onClick = { kind = MediaKind.VIDEO; format = DownloadFormat.MP4_BEST },
                label = { Text("Vídeo") },
                leadingIcon = { Icon(Icons.Filled.Movie, contentDescription = null) },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text("Formato y calidad", style = MaterialTheme.typography.titleSmall)
        DownloadFormat.entries.filter { it.kind == kind }.forEach { f ->
            ListItem(
                headlineContent = { Text(f.label) },
                leadingContent = { RadioButton(selected = format == f, onClick = { format = f }) },
                modifier = Modifier.padding(0.dp),
            )
        }
        Button(
            onClick = { onDownload(format) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
        ) {
            Icon(Icons.Filled.Download, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Descargar")
        }
    }
}

@Composable
private fun TaskRow(task: DownloadTask, onCancel: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(task.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    val status = when (task.status) {
                        DownloadTask.Status.QUEUED -> "En cola"
                        DownloadTask.Status.RUNNING -> "${(task.progress * 100).toInt()} %"
                        DownloadTask.Status.DONE -> task.message ?: "Completada"
                        DownloadTask.Status.FAILED -> task.message ?: "Error"
                        DownloadTask.Status.CANCELLED -> "Cancelada"
                    }
                    Text(
                        "${task.format.label} · $status",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (task.status == DownloadTask.Status.FAILED) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (task.status == DownloadTask.Status.RUNNING || task.status == DownloadTask.Status.QUEUED) {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Filled.Close, contentDescription = "Cancelar descarga")
                    }
                }
            }
            if (task.status == DownloadTask.Status.RUNNING) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { task.progress }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
