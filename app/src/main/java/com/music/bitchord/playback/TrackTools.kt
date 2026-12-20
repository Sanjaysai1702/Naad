package com.music.bitchord.playback

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive

internal data class RepeatSection(val id: String, val start: Long, val end: Long? = null) {
    fun complete(position: Long): RepeatSection =
        if (position - start >= 1000L) copy(end = position) else this
}

internal object TrackTools {
    val loop = MutableStateFlow<RepeatSection?>(null)

    suspend fun follow(player: () -> Player?) {
        loop.collectLatest { section ->
            val b = section?.end ?: return@collectLatest
            while (loop.value == section) {
                val current = player() ?: break
                if (current.currentMediaItem?.mediaId != section.id) break
                if (current.isPlaying && current.currentPosition >= b) current.seekTo(section.start)
                delay(if (current.isPlaying) 80L else 400L)
            }
        }
    }
}

private fun timeLabel(ms: Long) = "%d:%02d".format(ms / 60000, (ms / 1000) % 60)

@Composable
internal fun TrackToolsDialog(player: Player, close: () -> Unit) {
    val id = remember { player.currentMediaItem?.mediaId.orEmpty() }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("naad_moments", Context.MODE_PRIVATE) }
    var moments by remember(id) {
        mutableStateOf(prefs.getStringSet(id, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.sorted())
    }
    fun save(list: List<Long>) {
        moments = list.distinct().sorted()
        prefs.edit().putStringSet(id, moments.mapTo(mutableSetOf()) { it.toString() }).apply()
    }
    var position by remember { mutableLongStateOf(player.currentPosition.coerceAtLeast(0)) }
    val active by TrackTools.loop.collectAsState()
    val section = active?.takeIf { it.id == id }
    LaunchedEffect(player, id) {
        while (isActive && id.isNotBlank() && player.currentMediaItem?.mediaId == id) {
            position = player.currentPosition.coerceAtLeast(0)
            delay(150)
        }
        close()
    }
    AlertDialog(onDismissRequest = close, title = { Text("Repeat & bookmarks") }, text = {
        Column {
            Text("Now " + timeLabel(position))
            Text(if (section == null) "Choose the start, then the end at least one second later."
                else "A " + timeLabel(section.start) + "  •  B " + (section.end?.let(::timeLabel) ?: "…"))
            Row {
                TextButton(onClick = { TrackTools.loop.value = RepeatSection(id, position) }) { Text("Set A") }
                TextButton(enabled = section != null && position - section.start >= 1000, onClick = {
                    TrackTools.loop.value = section?.complete(position)
                }) { Text("Set B") }
                TextButton(enabled = section != null, onClick = { TrackTools.loop.value = null }) { Text("Clear") }
            }
            HorizontalDivider()
            TextButton(onClick = { save(moments + position) }) { Text("Bookmark this moment") }
            LazyColumn(Modifier.heightIn(max = 220.dp)) {
                items(moments) { ms ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = {
                            if (player.currentMediaItem?.mediaId == id) {
                                TrackTools.loop.value = null
                                player.seekTo(ms)
                            }
                        }) { Text("Jump to " + timeLabel(ms)) }
                        TextButton(onClick = { save(moments - ms) }) { Text("Remove") }
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = close) { Text("Done") } })
}
