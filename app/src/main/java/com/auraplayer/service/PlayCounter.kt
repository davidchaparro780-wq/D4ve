package com.auraplayer.service

/** A transition can arrive before playback starts, or during gapless playback. */
internal class PlayCounter(private val record: (Long) -> Unit) {
    private var counted = false

    fun update(mediaId: String?, transition: Boolean, playing: Boolean, ended: Boolean) {
        if (transition || ended) counted = false
        if (counted || !playing || ended) return
        val id = mediaId?.toLongOrNull()?.takeIf { it > 0 } ?: return
        counted = true
        record(id)
    }
}
