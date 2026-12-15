package com.juniorbp20.reproductor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.juniorbp20.reproductor.PlayerState
import com.juniorbp20.reproductor.PlayerViewModel

/** Letra de la canción que suena. Si está sincronizada, resalta la línea actual. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LyricsScreen(
    state: PlayerState,
    lyrics: PlayerViewModel.LyricsState?,
    onLoad: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    LaunchedEffect(state.currentSongId) { state.currentSongId?.let(onLoad) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Cerrar letra")
                    }
                },
                title = {
                    Column {
                        Text(state.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            state.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            val current = lyrics?.takeIf { it.songId == state.currentSongId }
            val text = current?.lyrics
            when {
                current == null || current.loading ->
                    CircularProgressIndicator(Modifier.align(Alignment.Center))

                text == null -> Text(
                    "Esta canción no tiene la letra guardada en el archivo.\n\n" +
                        "Puede añadirla con un editor de etiquetas (campo «Letra» o «Lyrics»); " +
                        "admite letras sincronizadas en formato LRC.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                )

                text.synced != null -> SyncedLyrics(text.synced, state.positionMs, onSeek)

                else -> Text(
                    text.text,
                    style = MaterialTheme.typography.titleMedium,
                    lineHeight = MaterialTheme.typography.titleMedium.lineHeight * 1.3f,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                )
            }
        }
    }
}

@Composable
private fun SyncedLyrics(
    lines: List<com.juniorbp20.reproductor.LrcLine>,
    positionMs: Long,
    onSeek: (Long) -> Unit,
) {
    val listState = rememberLazyListState()
    val currentIndex = remember(positionMs, lines) {
        lines.indexOfLast { it.timeMs <= positionMs + 300 }
    }
    LaunchedEffect(currentIndex) {
        if (currentIndex >= 0) listState.animateScrollToItem((currentIndex - 3).coerceAtLeast(0))
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(vertical = 48.dp, horizontal = 24.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(lines) { i, line ->
            val active = i == currentIndex
            Text(
                line.text.ifBlank { "♪" },
                style = if (active) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                color = if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (i < currentIndex) 0.5f else 0.8f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSeek(line.timeMs) }
                    .padding(vertical = 8.dp),
            )
        }
    }
}
