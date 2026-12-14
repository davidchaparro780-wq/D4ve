package com.auraplayer.data.repository

import org.json.JSONArray
import org.json.JSONObject

internal fun validatePlaylists(lists: JSONArray) {
    val ids = hashSetOf<String>()
    for (i in 0 until lists.length()) {
        val list = lists.getJSONObject(i)
        val id = list.get("id") as String
        require(id.isNotBlank() && ids.add(id))
        require((list.get("name") as String).isNotBlank())
        val songs = list.getJSONArray("songs")
        val seen = hashSetOf<Long>()
        for (j in 0 until songs.length()) {
            val value = songs.get(j)
            require(value is Long || value is Int)
            require(seen.add(songs.getLong(j)))
        }
    }
}

internal fun validatePlaylistBackup(root: JSONObject) {
    if (root.has("version")) require(root.get("version") == 1)
    validatePlaylists(root.getJSONArray("playlists"))
    if (root.has("tags")) {
        val tags = root.getJSONObject("tags")
        for (key in tags.keys()) {
            require(key.startsWith("tag_") && key.removePrefix("tag_").toLongOrNull() != null)
            JSONObject(tags.get(key) as String)
        }
    }
    if (root.has("theme_accent")) require((root.get("theme_accent") as String).isNotBlank())
    if (root.has("crossfade_sec")) require((root.get("crossfade_sec") as Int) >= 0)
}

internal data class M3uTrack(val duration: Long, val artist: String, val title: String, val location: String)

internal fun formatM3u8(name: String, tracks: List<M3uTrack>): String = buildString {
    fun line(value: String) = value.replace('\r', ' ').replace('\n', ' ')
    require(tracks.isNotEmpty())
    appendLine("#EXTM3U")
    appendLine("#PLAYLIST:${line(name)}")
    for (track in tracks) {
        require(track.location.isNotBlank() && line(track.location) == track.location)
        appendLine("#EXTINF:${track.duration.coerceAtLeast(0) / 1000},${line(track.artist)} - ${line(track.title)}")
        appendLine(track.location)
    }
}
