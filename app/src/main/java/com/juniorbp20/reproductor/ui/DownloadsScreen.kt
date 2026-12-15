package com.juniorbp20.reproductor.ui

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private data class MusicSite(val name: String, val description: String, val url: String)

/** Sitios cuya música se puede descargar legalmente (licencias libres o dominio público). */
private val sites = listOf(
    MusicSite(
        "Internet Archive",
        "Millones de grabaciones de dominio público y con licencia libre, conciertos y más.",
        "https://archive.org/details/audio?and[]=mediatype%3A%22audio%22",
    ),
    MusicSite(
        "Jamendo",
        "Música independiente con licencias Creative Commons para descargar gratis.",
        "https://www.jamendo.com/",
    ),
    MusicSite(
        "Free Music Archive",
        "Música libre seleccionada, organizada por géneros.",
        "https://freemusicarchive.org/",
    ),
)

private val audioExtensions = setOf("mp3", "m4a", "aac", "ogg", "oga", "opus", "flac", "wav")

@Composable
fun DownloadsScreen(onMenu: () -> Unit, miniPlayer: @Composable () -> Unit) {
    var siteUrl by rememberSaveable { mutableStateOf<String?>(null) }
    val url = siteUrl
    if (url == null) {
        SitePicker(onMenu, miniPlayer, onOpen = { siteUrl = it })
    } else {
        MusicBrowser(startUrl = url, allowDownloads = true, onClose = { siteUrl = null })
    }
}

/** YouTube dentro de la app, solo para ver y escuchar: las descargas están desactivadas. */
@Composable
fun YouTubeScreen(onClose: () -> Unit) {
    MusicBrowser(startUrl = "https://m.youtube.com/", allowDownloads = false, onClose = onClose)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SitePicker(
    onMenu: () -> Unit,
    miniPlayer: @Composable () -> Unit,
    onOpen: (String) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Descargas", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, contentDescription = "Menú") }
                },
            )
        },
        bottomBar = miniPlayer,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(
                "Elija un sitio de música libre. Al pulsar un enlace de descarga de un archivo de audio, " +
                    "se guardará en la carpeta Música del teléfono y aparecerá en su biblioteca.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            sites.forEach { site ->
                Card(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .clickable { onOpen(site.url) }
                ) {
                    ListItem(
                        leadingContent = { Icon(Icons.Filled.Public, contentDescription = null) },
                        headlineContent = { Text(site.name, fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text(site.description) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun MusicBrowser(startUrl: String, allowDownloads: Boolean, onClose: () -> Unit) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var progress by remember { mutableIntStateOf(0) }

    BackHandler {
        val wv = webView
        if (canGoBack && wv != null) wv.goBack() else onClose()
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(title.ifBlank { "Cargando…" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            val wv = webView
                            if (canGoBack && wv != null) wv.goBack() else onClose()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atrás")
                        }
                    },
                    actions = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.Filled.Close, contentDescription = "Cerrar navegador")
                        }
                    },
                )
                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    ) { padding ->
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    webChromeClient = object : android.webkit.WebChromeClient() {
                        override fun onProgressChanged(view: WebView, newProgress: Int) {
                            progress = newProgress
                        }

                        override fun onReceivedTitle(view: WebView, t: String?) {
                            title = t.orEmpty()
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest,
                        ): Boolean {
                            val link = request.url.toString()
                            // Los enlaces directos a audio se descargan en vez de abrirse.
                            if (allowDownloads && isAudioUrl(link, null)) {
                                startDownload(view.context, link, null, null, view.settings.userAgentString)
                                return true
                            }
                            return false
                        }

                        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                            canGoBack = view.canGoBack()
                        }
                    }
                    setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                        if (!allowDownloads) {
                            Toast.makeText(context, "Las descargas no están disponibles aquí", Toast.LENGTH_SHORT).show()
                        } else if (isAudioUrl(url, mimeType) ||
                            isAudioUrl(URLUtil.guessFileName(url, contentDisposition, mimeType), null)
                        ) {
                            startDownload(context, url, contentDisposition, mimeType, userAgent)
                        } else {
                            Toast.makeText(
                                context,
                                "Solo se pueden descargar archivos de audio",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    loadUrl(startUrl)
                    webView = this
                }
            },
            onRelease = { it.destroy() },
        )
    }
}

private fun isAudioUrl(url: String, mimeType: String?): Boolean {
    if (mimeType?.startsWith("audio/") == true) return true
    val path = Uri.parse(url).lastPathSegment ?: url
    return path.substringAfterLast('.', "").lowercase() in audioExtensions
}

private fun startDownload(
    context: Context,
    url: String,
    contentDisposition: String?,
    mimeType: String?,
    userAgent: String?,
) {
    val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
    val type = mimeType?.takeIf { it.startsWith("audio/") }
        ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(fileName.substringAfterLast('.').lowercase())
    try {
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(fileName)
            .setDescription("Descargando música")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_MUSIC, "Reproductor/$fileName")
        type?.let { request.setMimeType(it) }
        CookieManager.getInstance().getCookie(url)?.let { request.addRequestHeader("Cookie", it) }
        userAgent?.let { request.addRequestHeader("User-Agent", it) }
        context.getSystemService(DownloadManager::class.java).enqueue(request)
        Toast.makeText(context, "Descargando $fileName", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        Toast.makeText(context, "No se pudo descargar: ${e.message}", Toast.LENGTH_LONG).show()
    }
}
