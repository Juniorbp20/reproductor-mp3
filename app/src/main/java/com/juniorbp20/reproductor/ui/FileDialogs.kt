package com.juniorbp20.reproductor.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.juniorbp20.reproductor.FileOps
import com.juniorbp20.reproductor.Song

enum class SongAction { PLAY_NEXT, ADD_QUEUE, ADD_PLAYLIST, FAVORITE, EDIT_TAGS, RENAME, MOVE, DELETE }

/** Diálogo abierto en ese momento para gestionar archivos o carpetas. */
sealed interface FileDialog {
    data class RenameSong(val song: Song) : FileDialog
    data class MoveSongs(val songs: List<Song>) : FileDialog
    data object NewFolder : FileDialog
    /** Elegir la carpeta destino de los archivos que se van a importar. */
    data class ImportTo(val sources: List<android.net.Uri>) : FileDialog
    data class RenameFolder(val folder: String) : FileDialog
    data class DeleteFolders(val folders: List<String>, val count: Int) : FileDialog
    data class AddToPlaylist(val songs: List<Song>) : FileDialog
    data class EditTags(val song: Song) : FileDialog
    data class NewPlaylist(val songs: List<Song>) : FileDialog
    data class RenamePlaylist(val id: String, val name: String) : FileDialog
    data class DeletePlaylist(val id: String, val name: String) : FileDialog
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String,
    label: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank() && text.trim() != initial,
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** Editar título, artista y álbum de una canción. */
@Composable
fun EditTagsDialog(song: Song, onConfirm: (title: String, artist: String, album: String) -> Unit, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(song.title) }
    var artist by remember { mutableStateOf(if (song.artist == "Artista desconocido") "" else song.artist) }
    var album by remember { mutableStateOf(song.album) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar etiquetas") },
        text = {
            Column {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Título") }, singleLine = true)
                OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("Artista") }, singleLine = true)
                OutlinedTextField(value = album, onValueChange = { album = it }, label = { Text("Álbum") }, singleLine = true)
                Text(
                    "Se guardan dentro del archivo; Android pedirá permiso para modificarlo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(title.trim(), artist.trim(), album.trim()) },
                enabled = title.isNotBlank(),
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun MoveDialog(
    folders: List<String>,
    currentFolder: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Mover a…",
) {
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        TextInputDialog(
            title = "Nueva carpeta en Música",
            initial = "",
            label = "Nombre de la carpeta",
            confirmLabel = "Elegir",
            onConfirm = { onPick("Music/$it") },
            onDismiss = { creating = false },
        )
        return
    }
    val targets = folders.filter { it != currentFolder && FileOps.isMovableTarget(it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 400.dp)) {
                item {
                    ListItem(
                        modifier = Modifier.clickable { creating = true },
                        leadingContent = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null) },
                        headlineContent = { Text("Nueva carpeta…") },
                    )
                }
                items(targets) { folder ->
                    ListItem(
                        modifier = Modifier.clickable { onPick(folder) },
                        leadingContent = { Icon(Icons.Filled.Folder, contentDescription = null) },
                        headlineContent = {
                            Text(folder.substringAfterLast('/'), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        supportingContent = {
                            Text(folder, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun ConfirmDeleteFolderDialog(
    folders: List<String>,
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (folders.size == 1) "¿Eliminar la carpeta?" else "¿Eliminar ${folders.size} carpetas?")
        },
        text = {
            Column {
                Text(folders.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                Text(
                    if (count == 0) "No contienen canciones."
                    else "Se eliminarán del teléfono $count canciones. No se puede deshacer."
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Eliminar", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
