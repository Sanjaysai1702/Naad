package com.music.bitchord.playback

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.EqualizerMode
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONObject

/** Uses the existing audio route only. No Bluetooth discovery or hardware identifiers. */
internal object OutputProfiles {
    private fun key(route: AudioOutputStatus.Snapshot) = route.routeKind.name + "/" + route.deviceName
    private fun prefs(context: Context) = context.getSharedPreferences("naad_output_eq", Context.MODE_PRIVATE)

    private fun capture() = with(AppSettings) {
        JSONObject().put("mode", equalizerMode.value.name).put("enabled", equalizerEnabled.value)
            .put("x", equalizerToneX.value).put("y", equalizerToneY.value)
            .put("focused", equalizerFocused.value).put("balance", equalizerBalance.value.toDouble())
            .put("bands", equalizerBands.value.joinToString(",")).toString()
    }

    private fun applyProfile(raw: String) = with(AppSettings) {
        runCatching {
            val profile = JSONObject(raw)
            val mode = EqualizerMode.valueOf(profile.getString("mode"))
            val levels = profile.getString("bands").split(",").map(String::toFloat)
            setEqualizerBands(levels)
            setEqualizerTone(profile.getInt("x"), profile.getInt("y"))
            setEqualizerFocused(profile.getBoolean("focused"))
            setEqualizerBalance(profile.getDouble("balance").toFloat())
            setEqualizerMode(mode)
            setEqualizerEnabled(profile.getBoolean("enabled"))
        }
    }

    suspend fun follow(context: Context) {
        AudioOutputStatus.current.map(::key).distinctUntilChanged().collect { route ->
            prefs(context).getString(route, null)?.let(::applyProfile)
        }
    }

    @Composable
    fun Controls(route: AudioOutputStatus.Snapshot) {
        val context = LocalContext.current
        val current = key(route)
        val store = remember { prefs(context) }
        var saved by remember(current) { mutableStateOf(store.contains(current)) }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text("Equalizer for " + route.deviceName)
            Row {
                TextButton(onClick = {
                    store.edit().putString(current, capture()).apply()
                    saved = true
                }) { Text(if (saved) "Update preset" else "Save preset") }
                if (saved) TextButton(onClick = {
                    store.edit().remove(current).apply()
                    saved = false
                }) { Text("Forget") }
            }
        }
    }
}
