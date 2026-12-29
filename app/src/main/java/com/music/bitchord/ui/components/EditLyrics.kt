package com.music.bitchord.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.lyrics.LyricEdits
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun EditLyrics(song: Song, onEdit: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val input = withContext(Dispatchers.IO) {
                runCatching {
                    require(uri.scheme == "content")
                    context.contentResolver.openInputStream(uri)?.use(LyricEdits::importText)
                        ?.takeIf { LyricEdits.parse(it) != null }
                }.getOrNull()
            }
            error = input == null
            if (input != null) draft = input
        }
    }
    AlertAction(label = "Edit lyrics for this song", emphasised = false, onClick = {
        draft = LyricEdits.read(context, song.videoId).orEmpty()
        error = false
        open = true
    })
    if (!open) return
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(song.title, maxLines = 2) },
        text = {
            androidx.compose.foundation.layout.Column {
                TextButton(onClick = { picker.launch(arrayOf("text/*", "application/octet-stream", "application/x-lrc")) }) { Text("Import LRC or text") }
                OutlinedTextField(value = draft, onValueChange = {
                    error = it.length > LyricEdits.LIMIT
                    if (!error) draft = it
                }, modifier = Modifier.heightIn(max = 230.dp), isError = error,
                    supportingText = { Text(if (error) "Check timestamps and UTF-8 text. Maximum 64 KB." else "Clear and save to restore automatic lyrics.") })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val value = draft.takeIf { it.isNotBlank() }
                error = runCatching { LyricEdits.save(context, song.videoId, value) }.isFailure
                if (!error) { onEdit(); open = false }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
    )
}
