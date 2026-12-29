package com.music.bitchord.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.PlaylistCovers
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.download.DownloadStore
import com.music.bitchord.download.Downloads
import com.music.bitchord.playback.AudioCache
import com.music.bitchord.ui.rankSearchRows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class PlaylistMatch(val title: String, val artist: String, val song: Song?)

internal fun duplicateRows(rows: List<PlaylistMatch>): Set<Int> {
    val seen = hashSetOf<String>()
    return rows.indices.filterTo(mutableSetOf()) { i ->
        val id = rows[i].song?.videoId
        !id.isNullOrBlank() && !seen.add(id)
    }
}

internal fun playlistExportText(id: String, songs: List<Song>): String {
    val cleanId = id.removePrefix("VL")
    val isRemote = cleanId.isNotBlank() &&
        !cleanId.startsWith("local:", ignoreCase = true) &&
        !cleanId.startsWith("offline:", ignoreCase = true) &&
        !cleanId.startsWith("spotify:", ignoreCase = true) &&
        !cleanId.startsWith("LM", ignoreCase = true)
    if (isRemote) return "https://music.youtube.com/playlist?list=$cleanId"
    return songs.mapNotNull { song ->
        song.videoId.takeIf { it.isNotBlank() }?.let { vid ->
            "${song.title} - ${song.artist}: https://music.youtube.com/watch?v=$vid"
        }
    }.joinToString("\n")
}

@Composable
internal fun PlaylistTools(id: String, songs: List<Song>) {
    val context = LocalContext.current
    val playlists by LocalPlaylistStore.playlists.collectAsStateWithLifecycle()
    val device by OfflinePlaylists.playlists.collectAsStateWithLifecycle()
    val local = playlists.firstOrNull { it.browseId == id }
    val all = local?.songs ?: device.firstOrNull { it.browseId == id }?.songs ?: songs
    var edit by remember(id) { mutableStateOf<LocalPlaylist?>(null) }
    var checking by remember(id) { mutableStateOf(false) }
    var coverOpen by remember(id) { mutableStateOf(false) }
    val exportText = remember(id, all) { playlistExportText(id, all) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        if (all.isNotEmpty()) TextButton(onClick = { checking = true }) { Text("Offline status") }
        TextButton(onClick = { coverOpen = true }) { Text("Cover") }
        if (exportText.isNotBlank()) TextButton(onClick = {
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, exportText)
            }, "Export playlist"))
        }) { Text("Export") }
        if (local != null) TextButton(onClick = { edit = local }) { Text("Repair playlist") }
    }
    if (checking) OfflineStatus(all) { checking = false }
    if (coverOpen) PlaylistCoverDialog(id) { coverOpen = false }
    edit?.let { snapshot ->
        val rows = remember(snapshot) { snapshot.songs.map { PlaylistMatch(it.title, it.artist, it) } }
        PlaylistEditor(rows, { edit = null }) {
            LocalPlaylistStore.applyEdits(snapshot, it).also { saved -> if (saved) edit = null }
        }
    }
}

@Composable
private fun PlaylistCoverDialog(playlistId: String, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val revision by PlaylistCovers.revision.collectAsStateWithLifecycle()
    val hasCover = remember(playlistId, revision) { PlaylistCovers.coverFile(context, playlistId) != null }
    var message by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        working = true
        message = null
        scope.launch {
            val saved = withContext(Dispatchers.IO) { PlaylistCovers.save(context, playlistId, uri) }
            working = false
            message = if (saved) "Custom cover saved on this device." else "Could not read that image. Try another photo."
        }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Playlist cover") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    message ?: if (hasCover) "Custom cover saved on this device." else "Using default playlist cover.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(enabled = !working, onClick = { picker.launch("image/*") }) { Text("Choose image") }
                if (hasCover) {
                    TextButton(enabled = !working, onClick = {
                        PlaylistCovers.clear(context, playlistId)
                        message = "Reset to default cover."
                    }) { Text("Reset cover") }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Done") } },
    )
}

@Composable
private fun OfflineStatus(songs: List<Song>, close: () -> Unit) {
    val context = LocalContext.current
    val saved by Downloads.saved.collectAsStateWithLifecycle()
    val revision by AudioCache.contentsChanged.collectAsStateWithLifecycle()
    val states by produceState<List<String>?>(null, songs, saved, revision) {
        value = withContext(Dispatchers.IO) {
            songs.map { song ->
                ensureActive()
                val copy = listOfNotNull(song.localUri, saved[song.videoId]).distinct().any {
                    val uri = Uri.parse(it)
                    uri.scheme in listOf("content", "file") && DownloadStore.exists(context, uri)
                }
                when {
                    copy -> "Saved on device"
                    runCatching { AudioCache.completeCopyOf(song.videoId) }.getOrNull() != null -> "Cached temporarily"
                    else -> "No verified local copy"
                }
            }
        }
    }
    AlertDialog(onDismissRequest = close, title = { Text("Offline status") }, text = {
        val status = states?.takeIf { it.size == songs.size }
        if (status == null) Text("Checking local files…") else Column {
            Text("${status.count { it == "Saved on device" }} of ${songs.size} saved • ${status.count { it == "Cached temporarily" }} cached")
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                itemsIndexed(songs) { i, song -> TrackLine(song.title, status[i]) }
            }
        }
    }, confirmButton = { TextButton(onClick = close) { Text("Done") } })
}

@Composable
internal fun TrackLine(title: String, detail: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 9.dp)) {
        Text(title, maxLines = 2, style = MaterialTheme.typography.titleSmall)
        Text(detail, maxLines = 2, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun PlaylistEditor(initial: List<PlaylistMatch>, onDismiss: () -> Unit, onSave: (List<Song>) -> Boolean) {
    var rows by remember(initial) { mutableStateOf(initial) }
    var editing by remember { mutableStateOf<Int?>(null) }
    var stale by remember { mutableStateOf(false) }
    val missing = rows.count { it.song == null }
    var missingOnly by remember(initial) { mutableStateOf(missing > 0) }
    val duplicates = remember(rows) { duplicateRows(rows) }
    val index = editing
    if (index != null) {
        val row = rows.getOrNull(index)
        ReplacementSearch(listOfNotNull(row?.title, row?.artist).joinToString(" "), { editing = null }) { song ->
            rows = rows.toMutableList().apply {
                if (row == null) add(PlaylistMatch(song.title, song.artist, song))
                else this[index] = row.copy(song = song)
            }
            editing = null
        }
        return
    }
    val visible = rows.indices.filter { !missingOnly || rows[it].song == null }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Review playlist") }, text = {
        Column {
            Text(if (stale) "Playlist changed. Close and open it again." else
                "$missing missing • ${duplicates.size} duplicates. Tap a song to replace it.")
            Row(Modifier.fillMaxWidth()) {
                TextButton(onClick = { editing = rows.size }) { Text("Add a missing song") }
                if (missing > 0) TextButton(onClick = { missingOnly = !missingOnly }) {
                    Text(if (missingOnly) "Show all (${rows.size})" else "Missing only ($missing)")
                }
            }
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(visible.size, key = { visible[it] }) { pos ->
                    val i = visible[pos]
                    val row = rows[i]
                    val song = row.song
                    val label = when {
                        song == null -> "Missing"
                        i in duplicates -> "Duplicate"
                        else -> song.artist
                    }
                    Row(Modifier.fillMaxWidth()) {
                        TrackLine("${i + 1}. ${song?.title ?: row.title}",
                            if (song == null || song.title != row.title || song.artist != row.artist)
                                "$label • Original: ${row.title} / ${row.artist}" else label,
                            Modifier.weight(1f).clickable { editing = i })
                        if (i in duplicates) TextButton(onClick = {
                            rows = rows.filterIndexed { j, _ -> j != i }
                        }) { Text("Remove") }
                    }
                }
            }
        }
    }, confirmButton = {
        TextButton(enabled = !stale && rows.size > missing, onClick = { stale = !onSave(rows.mapNotNull { it.song }) }) {
            Text(if (missing > 0) "Save & skip $missing" else "Save")
        }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun ReplacementSearch(initial: String, close: () -> Unit, choose: (Song) -> Unit) {
    var query by remember { mutableStateOf(initial.trim().take(200)) }
    var request by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var results by remember { mutableStateOf(emptyList<Song>()) }
    var message by remember { mutableStateOf("") }
    LaunchedEffect(request) {
        val q = request?.first ?: return@LaunchedEffect
        results = emptyList()
        message = "Searching…"
        val response = YtMusicRepository.search(q, SearchFilter.SONGS)
        ensureActive()
        results = rankSearchRows(q, response.getOrNull().orEmpty(), showTopCard = false)
            .filterIsInstance<SearchResult.Track>().map { it.song }.distinctBy { it.videoId }
        message = when {
            response.isFailure -> "Search failed. Check your connection and try again."
            results.isEmpty() -> "No matches. Try a different title or artist."
            else -> ""
        }
    }
    AlertDialog(onDismissRequest = close, title = { Text("Choose a song") }, text = {
        Column {
            OutlinedTextField(query, {
                query = it.take(200)
                request = null
                results = emptyList()
                message = ""
            }, singleLine = true, label = { Text("Title and artist") })
            if (message.isNotEmpty()) Text(message)
            LazyColumn(Modifier.heightIn(max = 310.dp)) {
                itemsIndexed(results) { _, song ->
                    TrackLine(song.title, listOfNotNull(song.artist, song.durationText).joinToString(" • "),
                        Modifier.clickable { choose(song) })
                }
            }
        }
    }, confirmButton = {
        TextButton(enabled = query.isNotBlank(), onClick = { request = query.trim() to ((request?.second ?: 0) + 1) }) { Text("Search") }
    }, dismissButton = { TextButton(onClick = close) { Text("Back") } })
}
