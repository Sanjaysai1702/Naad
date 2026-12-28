package com.music.bitchord.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.MonthlyAudio
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.canRestorePlaylist
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylistStore
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.stats.ReplayPeriod
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun LibraryTools(play: (List<Song>, Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var trash by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        TextButton(onClick = { open = true }) { Text("Smart playlists") }
        TextButton(onClick = { trash = true }) { Text("Recently deleted") }
    }
    if (trash) TrashDialog { trash = false }
    if (open) {
        val context = LocalContext.current
        val usage by MonthlyAudio.usage.collectAsStateWithLifecycle()
        val groups by produceState<Map<String, List<Song>>?>(null) {
            MonthlyAudio.flush()
            value = withContext(Dispatchers.Default) {
                val ranked = ListeningStats.summary(ReplayPeriod.ALL_TIME).songs.sortedByDescending { it.plays }
                val recent = ListeningStats.summary(ReplayPeriod.THIS_WEEK).songs
                buildMap {
                    put("Most played", ranked.take(50).map { it.song })
                    put("This week", recent.take(50).map { it.song })
                    ranked.map { it.song }.groupBy { musicLanguageTag(it) }.forEach { (tag, songs) ->
                        if (tag != null) put(tag, songs.take(50))
                    }
                }
            }
        }
        AlertDialog(onDismissRequest = { open = false }, title = { Text("Smart playlists") }, text = {
            LazyColumn {
                item { Text("Based on listening on this device and language tags in song or album titles.") }
                if (groups == null) item { Text("Loading…") }
                groups.orEmpty().forEach { (title, songs) ->
                    item {
                        TrackLine(title, if (songs.isEmpty()) "No plays yet" else "Play • " + songs.size + " songs",
                            Modifier.clickable(enabled = songs.isNotEmpty()) { open = false; play(songs, 0) })
                    }
                }
                item {
                    HorizontalDivider()
                    TrackLine("Audio data • " + usage.month,
                        "Streamed " + Formatter.formatShortFileSize(context, usage.streamed) +
                            " • Downloaded " + Formatter.formatShortFileSize(context, usage.downloaded))
                    Text("Estimated audio transfers since this update. Artwork, optional models and other traffic excluded.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }, confirmButton = { TextButton(onClick = { open = false }) { Text("Done") } })
    }
}

internal val languageTag = Regex("""\b(Telugu|Hindi|Tamil|Malayalam|Kannada|Punjabi|English|Bengali|Marathi|Gujarati|Korean|Spanish|Japanese|French|Bhojpuri)\b""", RegexOption.IGNORE_CASE)
internal fun musicLanguageTag(song: Song): String? =
    languageTag.find(song.title + " " + song.albumName.orEmpty())?.value?.lowercase()?.replaceFirstChar { it.uppercase() }

@Composable
private fun TrashDialog(close: () -> Unit) {
    val local by LocalPlaylistStore.deleted.collectAsStateWithLifecycle()
    val device by OfflinePlaylists.deleted.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { LocalPlaylistStore.prune(); OfflinePlaylists.prune() }
    val rows = (local.map { Triple(it.title, it.deletedAt, { LocalPlaylistStore.restore(it.id) }) } +
        device.map { Triple(it.title, it.deletedAt, { OfflinePlaylists.restore(it.id) }) })
        .filter { canRestorePlaylist(it.second) }.sortedByDescending { it.second }
    AlertDialog(onDismissRequest = close, title = { Text("Recently deleted") }, text = {
        LazyColumn {
            item {
                Text("Local playlists can be restored for 30 days. Deleted audio files are not restored.")
                if (rows.isEmpty()) Text("No deleted playlists.", Modifier.padding(top = 16.dp))
            }
            items(rows) { (name, date, restore) ->
                Row(Modifier.fillMaxWidth()) {
                    TrackLine(name, DateFormat.getDateInstance().format(Date(requireNotNull(date))), Modifier.weight(1f))
                    TextButton(onClick = restore) { Text("Restore") }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = close) { Text("Done") } })
}
