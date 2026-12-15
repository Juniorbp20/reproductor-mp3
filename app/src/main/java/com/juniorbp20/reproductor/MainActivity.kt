package com.juniorbp20.reproductor

import android.Manifest
import android.content.Intent
import com.juniorbp20.reproductor.download.MediaDownloader
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import com.juniorbp20.reproductor.ui.ReproductorApp
import com.juniorbp20.reproductor.ui.ReproductorTheme

class MainActivity : ComponentActivity() {
    private val vm: PlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleShareIntent(intent)
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            ReproductorTheme(theme = settings.theme, dynamicColor = settings.dynamicColor) {
                ReproductorApp(
                    vm = vm,
                    audioPermission = audioPermission(),
                    hasAudioPermission = { hasPermission(audioPermission()) },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
    }

    /** Enlace compartido desde otra app: se abre en la pantalla Descargar. */
    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val url = MediaDownloader.extractUrl(intent.getStringExtra(Intent.EXTRA_TEXT)) ?: return
        vm.setSharedUrl(url)
    }

    private fun audioPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
}
