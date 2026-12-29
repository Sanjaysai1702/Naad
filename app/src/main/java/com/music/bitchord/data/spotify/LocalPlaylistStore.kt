package com.music.bitchord.data.spotify

import android.content.Context
import com.music.bitchord.data.canRestorePlaylist
import android.content.SharedPreferences
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class LocalPlaylist(
    val id: String,
    val title: String,
    val songs: List<Song>,
    val deletedAt: Long? = null,
) {
    val browseId: String get() = "local:playlist:$id"
}

object LocalPlaylistStore {
    private const val PREF_NAME = "bitchord_local_playlists"
    private const val KEY_PLAYLISTS = "playlists_json"

    private lateinit var prefs: SharedPreferences
    private var appContext: Context? = null

    private val _playlists = MutableStateFlow<List<LocalPlaylist>>(emptyList())
    val playlists = _playlists.asStateFlow()
    private val _deleted = MutableStateFlow<List<LocalPlaylist>>(emptyList())
    val deleted = _deleted.asStateFlow()

    private fun publish(all: List<LocalPlaylist>, save: Boolean = true) {
        val kept = all.filter { it.deletedAt == null || canRestorePlaylist(it.deletedAt) }
        _playlists.value = kept.filter { it.deletedAt == null }
        _deleted.value = kept.filter { it.deletedAt != null }
        if (save || all.size != kept.size) persist(kept)
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        load()
    }

    private fun load() {
        if (!this::prefs.isInitialized) return
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return
        runCatching {
            val list = mutableListOf<LocalPlaylist>()
            val jsonArray = JSONArray(raw)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val id = obj.getString("id")
                val title = obj.getString("title")
                val songsArray = obj.getJSONArray("songs")
                val songs = mutableListOf<Song>()
                for (j in 0 until songsArray.length()) {
                    val sObj = songsArray.getJSONObject(j)
                    val song = Song(
                        videoId = sObj.optString("videoId", ""),
                        title = sObj.optString("title", ""),
                        artist = sObj.optString("artist", ""),
                        thumbnailUrl = sObj.optString("thumbnailUrl", null).takeIf { !it.isNullOrBlank() && it != "null" },
                        durationText = sObj.optString("durationText", null).takeIf { !it.isNullOrBlank() && it != "null" },
                        artistId = sObj.optString("artistId", null).takeIf { !it.isNullOrBlank() && it != "null" },
                        albumId = sObj.optString("albumId", null).takeIf { !it.isNullOrBlank() && it != "null" },
                        albumName = sObj.optString("albumName", null).takeIf { !it.isNullOrBlank() && it != "null" },
                        isVideo = sObj.optBoolean("isVideo", false),
                    )
                    songs.add(song)
                }
                list.add(LocalPlaylist(id, title, songs, obj.optLong("deletedAt").takeIf { it > 0 }))
            }
            publish(list, save = false)
        }
    }

    @Synchronized
    fun savePlaylist(title: String, songs: List<Song>): LocalPlaylist {
        val playlist = LocalPlaylist("sp_local_" + java.util.UUID.randomUUID(), title, songs)
        publish(listOf(playlist) + _playlists.value + _deleted.value)
        return playlist
    }

    @Synchronized
    private fun change(id: String, edit: (LocalPlaylist) -> LocalPlaylist) {
        val current = getPlaylist(id) ?: return
        val updated = edit(current)
        if (updated != current) publish(_playlists.value.map { if (it == current) updated else it } + _deleted.value)
    }

    fun deletePlaylist(id: String) = change(id) { it.copy(deletedAt = System.currentTimeMillis()) }

    @Synchronized
    fun restore(id: String) {
        publish(_playlists.value + _deleted.value.map {
            if (it.id == id && canRestorePlaylist(it.deletedAt)) it.copy(deletedAt = null) else it
        })
    }

    @Synchronized
    fun prune() {
        val expired = _deleted.value.filter { !canRestorePlaylist(it.deletedAt) }
        if (expired.isNotEmpty()) {
            appContext?.let { ctx -> expired.forEach { com.music.bitchord.data.PlaylistCovers.clear(ctx, it.browseId) } }
            publish(_playlists.value + _deleted.value)
        }
    }

    fun renamePlaylist(id: String, newTitle: String) = change(id) { it.copy(title = newTitle) }

    fun removeSong(browseId: String, song: Song) = change(browseId) { playlist ->
        val index = playlist.songs.indexOfFirst { it.videoId == song.videoId }
        playlist.copy(songs = playlist.songs.filterIndexed { i, _ -> i != index })
    }

    fun addSong(browseId: String, song: Song) = change(browseId) { playlist ->
        if (playlist.songs.any { it.videoId == song.videoId }) playlist else playlist.copy(songs = playlist.songs + song)
    }

    // Reject stale changes if the playlist changed while the user was choosing a match.
    @Synchronized
    fun applyEdits(original: LocalPlaylist, songs: List<Song>): Boolean {
        if (getPlaylist(original.id) != original || songs.isEmpty()) return false
        change(original.id) { it.copy(songs = songs) }
        return true
    }

    fun getPlaylist(id: String): LocalPlaylist? {
        val cleanId = id.removePrefix("local:playlist:").removePrefix("VL")
        return _playlists.value.firstOrNull { it.id == cleanId || it.id == id || it.browseId == id }
    }

    private fun persist(list: List<LocalPlaylist>) {
        if (!this::prefs.isInitialized) return
        runCatching {
            val jsonArray = JSONArray()
            for (playlist in list) {
                val pObj = JSONObject()
                pObj.put("id", playlist.id)
                pObj.put("title", playlist.title)
                pObj.putOpt("deletedAt", playlist.deletedAt)
                val songsArray = JSONArray()
                for (song in playlist.songs) {
                    val sObj = JSONObject()
                    sObj.put("videoId", song.videoId)
                    sObj.put("title", song.title)
                    sObj.put("artist", song.artist)
                    sObj.put("thumbnailUrl", song.thumbnailUrl)
                    sObj.put("durationText", song.durationText)
                    sObj.put("artistId", song.artistId)
                    sObj.put("albumId", song.albumId)
                    sObj.put("albumName", song.albumName)
                    sObj.put("isVideo", song.isVideo)
                    songsArray.put(sObj)
                }
                pObj.put("songs", songsArray)
                jsonArray.put(pObj)
            }
            prefs.edit().putString(KEY_PLAYLISTS, jsonArray.toString()).apply()
        }
    }
}
