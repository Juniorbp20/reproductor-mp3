package com.juniorbp20.reproductor

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val versionCode: Int,
    val name: String,
    val apkUrl: String,
    val notes: String,
)

/**
 * Busca en GitHub Releases la última versión compilada desde la rama principal
 * y, si es más nueva que la instalada, la descarga y abre el instalador.
 */
object Updater {

    private const val LATEST_RELEASE =
        "https://api.github.com/repos/Juniorbp20/reproductor-mp3/releases/latest"

    /** Devuelve la actualización disponible, o null si ya está al día o no hay conexión. */
    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(LATEST_RELEASE).openConnection() as HttpURLConnection).apply {
                setRequestProperty("Accept", "application/vnd.github+json")
                connectTimeout = 10_000
                readTimeout = 10_000
            }
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                // Las versiones se etiquetan "build-N", donde N es el versionCode.
                val code = json.getString("tag_name").removePrefix("build-").toIntOrNull()
                    ?: return@runCatching null
                if (code <= BuildConfig.VERSION_CODE) return@runCatching null
                val assets = json.getJSONArray("assets")
                val apkUrl = (0 until assets.length())
                    .map { assets.getJSONObject(it) }
                    .firstOrNull { it.getString("name").endsWith(".apk") }
                    ?.getString("browser_download_url")
                    ?: return@runCatching null
                UpdateInfo(
                    versionCode = code,
                    name = json.optString("name", "Versión $code"),
                    apkUrl = apkUrl,
                    notes = json.optString("body", ""),
                )
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    fun downloadAndInstall(context: Context, info: UpdateInfo) {
        val app = context.applicationContext
        val fileName = "Reproductor-${info.versionCode}.apk"
        val dir = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return
        dir.listFiles()?.forEach { it.delete() } // borra APKs de actualizaciones anteriores
        val target = File(dir, fileName)

        val dm = app.getSystemService(DownloadManager::class.java)
        val id = dm.enqueue(
            DownloadManager.Request(Uri.parse(info.apkUrl))
                .setTitle("Actualización del Reproductor")
                .setDescription(info.name)
                .setMimeType(APK_MIME)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationInExternalFilesDir(app, Environment.DIRECTORY_DOWNLOADS, fileName)
        )
        Toast.makeText(app, "Descargando la actualización…", Toast.LENGTH_SHORT).show()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return
                app.unregisterReceiver(this)
                if (target.exists() && target.length() > 0) {
                    install(app, target)
                } else {
                    Toast.makeText(app, "No se pudo descargar la actualización", Toast.LENGTH_LONG).show()
                }
            }
        }
        ContextCompat.registerReceiver(
            app,
            receiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    private fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private const val APK_MIME = "application/vnd.android.package-archive"
}
