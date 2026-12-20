package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.model.RepeatMode
import com.auraplayer.data.model.inferAudioFormat
import com.auraplayer.data.model.normalizeRealSourceName
import com.auraplayer.data.repository.SourceChainConfig
import com.auraplayer.ui.motion.MotionPreferences
import com.auraplayer.ui.viewmodel.FORTY_SECONDS_MS
import com.auraplayer.ui.viewmodel.PlayerEvent
import com.auraplayer.ui.viewmodel.PlayerTransport
import com.auraplayer.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class RecordingTransport : PlayerTransport {
    val calls = mutableListOf<String>()
    val seeks = mutableListOf<Long>()

    override fun play() { calls += "play" }
    override fun pause() { calls += "pause" }
    override fun seekTo(positionMs: Long) {
        calls += "seek"
        seeks += positionMs
    }
    override fun skipNext() { calls += "next" }
    override fun skipPrevious() { calls += "previous" }
    override fun selectTrack(track: MediaModel, index: Int) { calls += "select:$index" }
    override fun setShuffle(enabled: Boolean) { calls += "shuffle:$enabled" }
    override fun setRepeatMode(mode: RepeatMode) { calls += "repeat:$mode" }
    override fun setAudioFx(speed: Float, pitch: Float) { calls += "fx:$speed:$pitch" }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {

    private lateinit var vm: PlayerViewModel

    private fun media(
        id: Long = 1L,
        title: String = "Pista",
        artist: String = "Artista",
        durationMs: Long = 180_000L,
        streamUrl: String = "https://cdn.example.com/track.mp3",
        realSourceName: String = "audius",
        source: String = "Audius",
        rawTrackId: String = "raw_$id",
        bitrateKbps: Int = 320,
        audioFormat: String = "mp3",
        isPreview: Boolean = false,
        isDownloadable: Boolean = true
    ) = MediaModel(
        id = id,
        title = title,
        artist = artist,
        album = "Test Album",
        duration = durationMs,
        uri = TestUri("test://track/$id"),
        path = streamUrl,
        source = source,
        realSourceName = realSourceName,
        bitrateKbps = bitrateKbps,
        audioFormat = audioFormat,
        isPreview = isPreview,
        isDownloadable = isDownloadable,
        rawTrackId = rawTrackId,
        streamUrl = streamUrl
    )

    @Before
    fun setUp() {
        vm = PlayerViewModel()
        SourceChainConfig.clearAllCooldowns()
        SourceChainConfig.ORDERED_SOURCES.forEach { SourceChainConfig.setEnabled(it, true) }
        SourceChainConfig.recordSourceUsed("—")
        MotionPreferences.setReducedMotionForTest(false)
    }

    @After
    fun tearDown() {
        SourceChainConfig.clearAllCooldowns()
        SourceChainConfig.ORDERED_SOURCES.forEach { SourceChainConfig.setEnabled(it, true) }
        SourceChainConfig.recordSourceUsed("—")
        MotionPreferences.setReducedMotionForTest(false)
    }

    @Test
    fun `initial state is safe and queue defaults are empty`() {
        val state = vm.uiState.value
        assertNull(state.currentTrack)
        assertNull(state.currentMedia)
        assertFalse(state.isPlaying)
        assertEquals(0L, state.positionMs)
        assertEquals(0L, state.durationMs)
        assertEquals(0L, state.bufferedMs)
        assertFalse(state.isSeeking)
        assertEquals(-1, state.queue.currentIndex)
        assertTrue(state.queue.upNext.isEmpty())
        assertTrue(state.queue.history.isEmpty())
        assertFalse(state.fortySecondMarkReached)
        assertEquals(0f, state.trackArtRevealFraction, 0.0001f)
        assertFalse(state.isCreator)
        assertTrue(state.activeSources.isNotEmpty())
        assertNull(state.lastSourceUsed)
    }

    @Test
    fun `state reflects play pause seek and metadata`() {
        val transport = RecordingTransport()
        vm.bindTransport(transport)
        val track = media(
            id = -1L,
            title = "Neon Nights",
            artist = "Synthia",
            durationMs = 210_000L,
            streamUrl = "https://cdnt-preview.dzcdn.net/api/1/1/x.mp3",
            realSourceName = "deezer-preview",
            source = "Deezer",
            rawTrackId = "dz_123",
            bitrateKbps = 128,
            audioFormat = "mp3",
            isPreview = true,
            isDownloadable = true
        )
        vm.updateMedia(track, 210_000L)

        val metadata = vm.uiState.value.currentTrack
        assertNotNull(metadata)
        assertEquals("dz_123", metadata!!.id)
        assertEquals("Neon Nights", metadata.title)
        assertEquals("Synthia", metadata.artist)
        assertEquals("Deezer", metadata.source)
        assertEquals("deezer-preview", metadata.realSourceName)
        assertEquals(128, metadata.bitrateKbps)
        assertEquals("mp3", metadata.format)
        assertTrue(metadata.isPreview)
        assertTrue(metadata.isDownloadable)
        assertEquals("dz_123", metadata.rawTrackId)
        assertEquals("https://cdnt-preview.dzcdn.net/api/1/1/x.mp3", metadata.streamUrl)
        assertEquals(210_000L, vm.uiState.value.durationMs)

        vm.togglePlayPause()
        assertTrue(vm.uiState.value.isPlaying)
        assertEquals(listOf("play"), transport.calls)

        vm.updatePlaybackState(true, 12_000L, bufferedMs = 20_000L)
        assertEquals(12_000L, vm.uiState.value.positionMs)
        assertEquals(20_000L, vm.uiState.value.bufferedMs)

        vm.beginSeek()
        assertTrue(vm.uiState.value.isSeeking)
        vm.seekTo(75_000L)
        assertFalse(vm.uiState.value.isSeeking)
        assertEquals(75_000L, vm.uiState.value.positionMs)
        assertEquals(listOf(75_000L), transport.seeks)
        assertTrue(vm.uiState.value.fortySecondMarkReached)

        vm.togglePlayPause()
        assertFalse(vm.uiState.value.isPlaying)
        assertEquals(listOf("play", "seek", "pause"), transport.calls)
    }

    @Test
    fun `state reflects queue updates and track changes`() {
        val a = media(id = 1L, title = "A", streamUrl = "https://example.com/a.mp3")
        val b = media(id = 2L, title = "B", streamUrl = "https://example.com/b.mp3")
        val c = media(id = 3L, title = "C", streamUrl = "https://example.com/c.mp3")
        val previous = media(id = 9L, title = "Prev", streamUrl = "https://example.com/p.mp3")
        val queue = listOf(a, b, c)

        vm.updateQueue(queue, currentIndex = 1, history = listOf(previous))
        val q1 = vm.uiState.value.queue
        assertEquals(1, q1.currentIndex)
        assertEquals(listOf("C"), q1.upNext.map { it.title })
        assertEquals(listOf("Prev"), q1.history.map { it.title })

        vm.updateQueue(queue, currentIndex = 2)
        assertEquals(2, vm.uiState.value.queue.currentIndex)
        assertTrue(vm.uiState.value.queue.upNext.isEmpty())
        assertEquals(listOf("Prev"), vm.uiState.value.queue.history.map { it.title })

        vm.selectTrack(b, queue = queue, index = 1)
        val afterSelect = vm.uiState.value
        assertEquals("B", afterSelect.currentMedia?.title)
        assertEquals("B", afterSelect.currentTrack?.title)
        assertEquals(1, afterSelect.queue.currentIndex)
        assertEquals(listOf("C"), afterSelect.queue.upNext.map { it.title })

        vm.updateMedia(c, c.duration)
        assertEquals("C", vm.uiState.value.currentMedia?.title)
        assertEquals("C", vm.uiState.value.currentTrack?.title)

        vm.updateQueue(emptyList(), currentIndex = -1)
        assertEquals(-1, vm.uiState.value.queue.currentIndex)
        assertTrue(vm.uiState.value.queue.upNext.isEmpty())
    }

    @Test
    fun `forty second mark flips at 40s and resets on track change`() {
        val a = media(id = 10L, title = "Long A", durationMs = 180_000L)
        vm.updateMedia(a, 180_000L)

        vm.updatePlaybackState(isPlaying = true, positionMs = 39_999L)
        assertFalse(vm.uiState.value.fortySecondMarkReached)

        vm.updatePlaybackState(isPlaying = true, positionMs = FORTY_SECONDS_MS)
        assertTrue(vm.uiState.value.fortySecondMarkReached)

        vm.updatePlaybackState(isPlaying = true, positionMs = 45_000L)
        assertTrue(vm.uiState.value.fortySecondMarkReached)

        val b = media(id = 11L, title = "Long B", durationMs = 180_000L)
        vm.updateMedia(b, 180_000L)
        assertFalse(vm.uiState.value.fortySecondMarkReached)
    }

    @Test
    fun `skip before 40s emits once per track`() = runTest {
        val events = mutableListOf<PlayerEvent>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.events.collect { events += it }
        }
        runCurrent()

        val a = media(id = 20L, title = "Early A", durationMs = 180_000L)
        vm.updateMedia(a, 180_000L)
        vm.updatePlaybackState(isPlaying = true, positionMs = 12_000L)
        vm.skipNext()
        runCurrent()
        assertEquals(1, events.size)
        val first = events.single() as PlayerEvent.SkipBeforeFortySeconds
        assertEquals("raw_20", first.trackId)
        assertEquals("Early A", first.title)
        assertEquals(12_000L, first.positionMs)

        // Segundo skip en la misma pista: no debe reemitir.
        vm.skipNext()
        runCurrent()
        assertEquals(1, events.size)

        // Nueva pista => puede emitir una vez para esa pista.
        val b = media(id = 21L, title = "Early B", durationMs = 180_000L)
        vm.updateMedia(b, 180_000L)
        vm.updatePlaybackState(isPlaying = true, positionMs = 5_000L)
        vm.skipNext()
        runCurrent()
        assertEquals(2, events.size)
        assertEquals("raw_21", (events.last() as PlayerEvent.SkipBeforeFortySeconds).trackId)

        // Skip después de 40s: no emite evento.
        val c = media(id = 22L, title = "Late C", durationMs = 180_000L)
        vm.updateMedia(c, 180_000L)
        vm.updatePlaybackState(isPlaying = true, positionMs = 45_000L)
        vm.skipNext()
        runCurrent()
        assertEquals(2, events.size)
        job.cancel()
    }

    @Test
    fun `track art reveal fraction increases only after 40s and resets on track change`() {
        val a = media(id = 30L, title = "Reveal A", durationMs = 300_000L)
        vm.updateMedia(a, 300_000L)
        assertEquals(0f, vm.uiState.value.trackArtRevealFraction, 0.0001f)

        vm.updatePlaybackState(isPlaying = true, positionMs = 10_000L)
        assertEquals(0f, vm.uiState.value.trackArtRevealFraction, 0.0001f)
        vm.updatePlaybackState(isPlaying = true, positionMs = 39_500L)
        assertEquals(0f, vm.uiState.value.trackArtRevealFraction, 0.0001f)

        vm.updatePlaybackState(isPlaying = true, positionMs = 41_000L)
        val afterForty = vm.uiState.value.trackArtRevealFraction
        assertTrue("Debe empezar a revelar tras 40s", afterForty > 0f)
        assertTrue(vm.uiState.value.fortySecondMarkReached)

        vm.updatePlaybackState(isPlaying = true, positionMs = 51_000L)
        val afterMore = vm.uiState.value.trackArtRevealFraction
        assertTrue("Debe incrementar escuchando más allá de 40s", afterMore > afterForty)

        // Retroceder o pausar no incrementa el reveal.
        vm.updatePlaybackState(isPlaying = true, positionMs = 45_000L)
        assertEquals(afterMore, vm.uiState.value.trackArtRevealFraction, 0.0001f)
        vm.updatePlaybackState(isPlaying = false, positionMs = 90_000L)
        assertEquals(afterMore, vm.uiState.value.trackArtRevealFraction, 0.0001f)

        // Se mantiene acotado a 1f.
        vm.updatePlaybackState(isPlaying = true, positionMs = 250_000L)
        assertTrue(vm.uiState.value.trackArtRevealFraction <= 1f)

        // Cambio de pista: reset total de hooks.
        val b = media(id = 31L, title = "Reveal B", durationMs = 300_000L)
        vm.updateMedia(b, 300_000L)
        assertEquals(0f, vm.uiState.value.trackArtRevealFraction, 0.0001f)
        assertFalse(vm.uiState.value.fortySecondMarkReached)
    }

    @Test
    fun `phase 3 track metadata and source normalization are populated`() {
        val cases = mapOf(
            "YouTube" to "youtube",
            "Audius" to "audius",
            "Archive" to "archive",
            "ccMixter" to "ccmixter",
            "Jamendo" to "jamendo",
            "Soulseek" to "soulseek",
            "Deezer" to "deezer-preview"
        )
        cases.forEach { (source, expected) ->
            val track = OnlineTrack(
                id = "id_$source",
                title = "T",
                artist = "A",
                album = "Al",
                durationSec = 120,
                audioUrl = "https://example.com/file.mp3",
                coverUrl = "",
                source = source
            )
            assertEquals(expected, track.realSourceName)
            assertEquals("id_$source", track.rawTrackId)
            assertEquals("https://example.com/file.mp3", track.streamUrl)
            assertEquals("mp3", track.audioFormat)
            assertEquals(expected, normalizeRealSourceName(source))
        }
        assertEquals("mp3", inferAudioFormat("MP3", "https://x/y.mp3"))
        assertEquals("m4a", inferAudioFormat("M4A HQ", "https://www.youtube.com/watch?v=abc"))
        assertTrue(
            OnlineTrack(
                id = "dz_1",
                title = "T",
                artist = "A",
                album = "Al",
                durationSec = 30,
                audioUrl = "https://cdnt-preview.dzcdn.net/a.mp3",
                coverUrl = "",
                format = "Preview 30s",
                source = "Deezer"
            ).isPreview
        )
        val stream = media(
            id = -1L,
            streamUrl = "https://api.audius.co/v1/tracks/abc/stream",
            realSourceName = "audius",
            source = "Audius",
            rawTrackId = "abc",
            bitrateKbps = 320,
            audioFormat = "mp3"
        )
        vm.updateMedia(stream, stream.duration)
        val metadata = vm.uiState.value.currentTrack!!
        assertEquals("audius", metadata.realSourceName)
        assertEquals("abc", metadata.id)
        assertEquals(320, metadata.bitrateKbps)
        assertEquals("mp3", metadata.format)
        assertFalse(metadata.isPreview)
        assertTrue(metadata.isDownloadable)
        assertEquals("https://api.audius.co/v1/tracks/abc/stream", metadata.streamUrl)
    }

    @Test
    fun `source active state and creator-only cooldown clear are delegated to SourceChainConfig`() {
        val now = 1_000_000L
        SourceChainConfig.recordSourceUsed("Audius")
        SourceChainConfig.setCooldown(SourceChainConfig.YOUTUBE_SEARCH_KEY, 30_000L, "HTTP 429", now)
        vm.refreshSourceState(nowMs = now + 5_000L)

        val state = vm.uiState.value
        assertTrue(state.isYouTubeOnCooldown)
        assertEquals(25_000L, state.cooldownRemainingMs)
        assertEquals("Audius", state.lastSourceUsed)
        assertTrue(state.activeSources.contains("YouTube"))

        vm.updateCreator(displayName = "Creador", isCreator = false)
        assertFalse(vm.uiState.value.isCreator)
        vm.clearCooldown()
        assertTrue(vm.uiState.value.isYouTubeOnCooldown)

        vm.updateCreator(displayName = "Creador", isCreator = true)
        assertTrue(vm.uiState.value.isCreator)
        assertEquals("Creador", vm.uiState.value.creator.displayName)
        vm.clearCooldown()
        assertFalse(vm.uiState.value.isYouTubeOnCooldown)
        assertEquals(0L, vm.uiState.value.cooldownRemainingMs)

        vm.toggleSource("YouTube")
        assertFalse(vm.uiState.value.activeSources.contains("YouTube"))
        assertFalse(SourceChainConfig.isEnabled("YouTube"))
        vm.toggleSource("YouTube")
        assertTrue(vm.uiState.value.activeSources.contains("YouTube"))
        assertTrue(SourceChainConfig.isEnabled("YouTube"))
    }

    @Test
    fun `reduced motion gates phase 3 reveal hook to a static value`() {
        MotionPreferences.setReducedMotionForTest(true)
        val a = media(id = 40L, title = "Reduced", durationMs = 300_000L)
        vm.updateMedia(a, 300_000L)
        vm.updatePlaybackState(isPlaying = true, positionMs = 41_000L)
        assertEquals(1f, vm.uiState.value.trackArtRevealFraction, 0.0001f)
        assertEquals(1f, vm.uiState.value.effectiveTrackArtRevealFraction, 0.0001f)
        MotionPreferences.setReducedMotionForTest(false)
        vm.updateMedia(media(id = 41L, title = "Normal", durationMs = 300_000L), 300_000L)
        assertEquals(0f, vm.uiState.value.trackArtRevealFraction, 0.0001f)
    }
}
