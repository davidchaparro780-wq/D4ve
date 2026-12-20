package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.model.OnlineTrack
import com.auraplayer.data.model.RepeatMode
import com.auraplayer.data.model.TrackMetadata
import com.auraplayer.data.model.toTrackMetadata
import com.auraplayer.data.repository.SourceChainConfig
import com.auraplayer.ui.deathnote.DeathNoteLogic
import com.auraplayer.ui.motion.MotionPreferences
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class Phase3Transport : PlayerTransport {
    override fun play() {}
    override fun pause() {}
    override fun seekTo(positionMs: Long) {}
    override fun skipNext() {}
    override fun skipPrevious() {}
    override fun selectTrack(track: MediaModel, index: Int) {}
    override fun setShuffle(enabled: Boolean) {}
    override fun setRepeatMode(mode: RepeatMode) {}
    override fun setAudioFx(speed: Float, pitch: Float) {}
}

@OptIn(ExperimentalCoroutinesApi::class)
class DeathNotePhase3Test {

    private lateinit var vm: PlayerViewModel

    private fun media(
        id: Long = 1L,
        title: String = "Pista",
        artist: String = "Artista",
        durationMs: Long = 180_000L
    ) = MediaModel(
        id = id,
        title = title,
        artist = artist,
        album = "Test Album",
        duration = durationMs,
        uri = TestUri("test://track/$id"),
        path = "https://cdn.example.com/track.mp3",
        source = "Audius",
        realSourceName = "audius",
        bitrateKbps = 320,
        audioFormat = "mp3",
        rawTrackId = "raw_$id",
        streamUrl = "https://cdn.example.com/track.mp3"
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

    // ------------------------------------------------------------------
    // 1) Shinigami Eyes
    // ------------------------------------------------------------------

    @Test
    fun `shinigami eyes creator default on and non-creator default off with manual toggle`() {
        assertTrue(DeathNoteLogic.resolveShinigamiEyes(null, isCreator = true))
        assertFalse(DeathNoteLogic.resolveShinigamiEyes(null, isCreator = false))
        assertFalse(DeathNoteLogic.resolveShinigamiEyes(false, isCreator = true))
        assertTrue(DeathNoteLogic.resolveShinigamiEyes(true, isCreator = false))
    }

    @Test
    fun `shinigami eyes exposes technical metadata when enabled and hides when off`() {
        val metadata = TrackMetadata(
            id = "yt_abc123",
            title = "Track",
            artist = "Artist",
            source = "YouTube",
            realSourceName = "youtube",
            bitrateKbps = 256,
            format = "m4a",
            isPreview = true,
            isDownloadable = false,
            rawTrackId = "abc123"
        )
        val lines = DeathNoteLogic.shinigamiMetadataLines(metadata, enabled = true)
        val map = lines.toMap()
        assertEquals("youtube", map["REAL_SOURCE"])
        assertEquals("256 kbps", map["BITRATE"])
        assertEquals("M4A", map["FORMAT"])
        assertEquals("true", map["IS_PREVIEW"])
        assertEquals("false", map["IS_DOWNLOADABLE"])
        assertEquals("abc123", map["RAW_TRACK_ID"])

        assertTrue(DeathNoteLogic.shinigamiMetadataLines(metadata, enabled = false).isEmpty())
        assertTrue(DeathNoteLogic.shinigamiMetadataLines(null, enabled = true).isEmpty())
    }

    @Test
    fun `online track toTrackMetadata preserves source fields consumed by shinigami eyes`() {
        val track = OnlineTrack(
            id = "deezer_42",
            title = "Preview",
            artist = "Artist",
            album = "Album",
            durationSec = 30,
            audioUrl = "https://cdnt-preview.dzcdn.net/api/1/1/x.mp3",
            coverUrl = "",
            format = "MP3",
            bitrateKbps = 128,
            source = "Deezer",
            isDownloadable = false,
            realSourceName = "deezer-preview",
            rawTrackId = "dz_42"
        )
        val meta = track.toTrackMetadata()
        val map = DeathNoteLogic.shinigamiMetadataLines(meta, enabled = true).toMap()
        assertEquals("deezer-preview", map["REAL_SOURCE"])
        assertEquals("128 kbps", map["BITRATE"])
        assertEquals("MP3", map["FORMAT"])
        assertEquals("true", map["IS_PREVIEW"])
        assertEquals("false", map["IS_DOWNLOADABLE"])
        assertEquals("dz_42", map["RAW_TRACK_ID"])
    }

    // ------------------------------------------------------------------
    // 2) Regla de 40 segundos / línea de muerte
    // ------------------------------------------------------------------

    @Test
    fun `forty second rule counts down and marks sealed after threshold`() {
        assertEquals(40, DeathNoteLogic.deathSecondsRemaining(0L))
        assertEquals(39, DeathNoteLogic.deathSecondsRemaining(1_000L))
        assertEquals(1, DeathNoteLogic.deathSecondsRemaining(39_500L))
        assertEquals(0, DeathNoteLogic.deathSecondsRemaining(40_000L))
        assertEquals(0, DeathNoteLogic.deathSecondsRemaining(99_000L))

        val before = DeathNoteLogic.deathTimerState(positionMs = 12_000L, fortySecondMarkReached = false)
        assertTrue(before.visible)
        assertFalse(before.sealed)
        assertEquals(28, before.secondsRemaining)
        assertEquals("TIEMPO DE MUERTE: 28s", before.label)

        val sealed = DeathNoteLogic.deathTimerState(positionMs = 45_000L, fortySecondMarkReached = true)
        assertFalse(sealed.visible)
        assertTrue(sealed.sealed)
        assertEquals("SELLADO", sealed.label)
    }

    @Test
    fun `forty second rule emits skip event before mark and hides timer once mark reached`() = runTest {
        val events = mutableListOf<PlayerEvent>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.skipBeforeFortySeconds.collect { events += it }
        }
        val transport = Phase3Transport()
        vm.bindTransport(transport)
        val track = media(id = 50L, title = "Early", durationMs = 200_000L)
        vm.updateMedia(track, 200_000L)
        vm.updatePlaybackState(isPlaying = true, positionMs = 10_000L)
        vm.skipNext()
        runCurrent()
        assertEquals(1, events.size)
        val event = events.single() as PlayerEvent.SkipBeforeFortySeconds
        assertEquals("raw_50", event.trackId)
        assertEquals(10_000L, event.positionMs)
        assertEquals("TIEMPO DE MUERTE: 30s", DeathNoteLogic.skipEventTimerText(event))
        job.cancel()

        // Al alcanzar los 40s en la siguiente pista, la línea de muerte desaparece y muestra SELLADO.
        val next = media(id = 51L, title = "Late", durationMs = 200_000L)
        vm.updateMedia(next, 200_000L)
        vm.updatePlaybackState(isPlaying = true, positionMs = 41_000L)
        assertTrue(vm.uiState.value.fortySecondMarkReached)
        val state = DeathNoteLogic.deathTimerState(
            positionMs = 41_000L,
            fortySecondMarkReached = vm.uiState.value.fortySecondMarkReached
        )
        assertFalse(state.visible)
        assertTrue(state.sealed)
        assertEquals("SELLADO", state.label)
    }

    @Test
    fun `skip pulse scales only without reduced motion`() {
        assertEquals(1f, DeathNoteLogic.deathPulseScale(reducedMotion = true, pulseAlpha = 1f), 0.0001f)
        assertTrue(DeathNoteLogic.deathPulseScale(reducedMotion = false, pulseAlpha = 1f) > 1f)
        assertEquals(1f, DeathNoteLogic.deathPulseScale(reducedMotion = false, pulseAlpha = 0f), 0.0001f)
    }

    // ------------------------------------------------------------------
    // 3) Carátula oculta (revelado y fallback reduced motion)
    // ------------------------------------------------------------------

    @Test
    fun `hidden album art reveal fraction starts at zero grows after forty and resets`() {
        val a = media(id = 60L, title = "Reveal", durationMs = 300_000L)
        vm.updateMedia(a, 300_000L)
        assertEquals(0f, vm.uiState.value.trackArtRevealFraction, 0.0001f)
        vm.updatePlaybackState(isPlaying = true, positionMs = 20_000L)
        assertEquals(0f, vm.uiState.value.trackArtRevealFraction, 0.0001f)
        vm.updatePlaybackState(isPlaying = true, positionMs = 45_000L)
        val first = vm.uiState.value.trackArtRevealFraction
        assertTrue(first > 0f)
        vm.updatePlaybackState(isPlaying = true, positionMs = 60_000L)
        assertTrue(vm.uiState.value.trackArtRevealFraction > first)

        // Reset al cambiar de pista
        val b = media(id = 61L, title = "Next", durationMs = 300_000L)
        vm.updateMedia(b, 300_000L)
        assertEquals(0f, vm.uiState.value.trackArtRevealFraction, 0.0001f)
        assertEquals(0f, vm.uiState.value.effectiveTrackArtRevealFraction, 0.0001f)
        assertFalse(vm.uiState.value.fortySecondMarkReached)
    }

    @Test
    fun `hidden album art resets on early skip`() = runTest {
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.skipBeforeFortySeconds.collect { }
        }
        vm.bindTransport(Phase3Transport())
        val track = media(id = 62L, title = "Early", durationMs = 300_000L)
        vm.updateMedia(track, 300_000L)
        vm.updatePlaybackState(isPlaying = true, positionMs = 12_000L)
        vm.skipNext()
        runCurrent()
        assertEquals(0f, vm.uiState.value.trackArtRevealFraction, 0.0001f)
        assertFalse(vm.uiState.value.fortySecondMarkReached)
        job.cancel()
    }

    @Test
    fun `hidden album art shows full art immediately with reduced motion at zero progress`() {
        assertEquals(1f, DeathNoteLogic.resolveArtRevealFraction(0f, reducedMotion = true), 0.0001f)
        assertEquals(0.35f, DeathNoteLogic.resolveArtRevealFraction(0.35f, reducedMotion = false), 0.0001f)
        assertEquals(1f, DeathNoteLogic.resolveArtRevealFraction(3f, reducedMotion = false), 0.0001f)

        MotionPreferences.setReducedMotionForTest(true)
        vm.updateMedia(media(id = 63L, title = "Reduced", durationMs = 300_000L), 300_000L)
        assertEquals(0f, vm.uiState.value.trackArtRevealFraction, 0.0001f)
        assertEquals(1f, vm.uiState.value.effectiveTrackArtRevealFraction, 0.0001f)
        MotionPreferences.setReducedMotionForTest(false)
    }

    // ------------------------------------------------------------------
    // 4) Modo L y sello JUDGED
    // ------------------------------------------------------------------

    @Test
    fun `L mode resolves cold teal palette flags without breaking judged seal state`() {
        val light = DeathNoteLogic.visualFlags(lMode = false)
        assertEquals(DeathNoteLogic.ACCENT_RED_ARGB, light.accentArgb)
        assertTrue(light.showRedSeal)
        assertTrue(light.showRedAura)
        assertFalse(light.showHexOverlay)
        assertEquals(1.2f, light.grayscaleContrast, 0.0001f)

        val l = DeathNoteLogic.visualFlags(lMode = true)
        assertEquals(DeathNoteLogic.ACCENT_TEAL_ARGB, l.accentArgb)
        assertFalse(l.showRedSeal)
        assertFalse(l.showRedAura)
        assertTrue(l.showHexOverlay)
        assertTrue(l.forceMonochrome)
        assertEquals(1.3f, l.grayscaleContrast, 0.0001f)

        // El sello se oculta visualmente en modo L, pero el estado juzgado subyacente no cambia.
        assertTrue(DeathNoteLogic.sealVisible(judged = true, lMode = false))
        assertFalse(DeathNoteLogic.sealVisible(judged = true, lMode = true))
        assertFalse(DeathNoteLogic.sealVisible(judged = false, lMode = false))
    }

    @Test
    fun `judged seal persists after favorite is removed`() {
        // Marcar favorito => juzgado
        assertTrue(DeathNoteLogic.judgedAfterFavorite(currentJudged = false, becomingFavorite = true))
        // Quitar favorito => el juicio persiste
        assertTrue(DeathNoteLogic.judgedAfterFavorite(currentJudged = true, becomingFavorite = false))
        // Sin favorito ni juicio previo => no juzgado
        assertFalse(DeathNoteLogic.judgedAfterFavorite(currentJudged = false, becomingFavorite = false))
    }

    // ------------------------------------------------------------------
    // 5) Bienvenida de creador y lluvia de glifos
    // ------------------------------------------------------------------

    @Test
    fun `creator welcome shows once per day only for creator accounts`() {
        val today = "2026-12-20"
        assertTrue(DeathNoteLogic.shouldShowCreatorWelcome(true, null, today))
        assertFalse(DeathNoteLogic.shouldShowCreatorWelcome(true, today, today))
        assertTrue(DeathNoteLogic.shouldShowCreatorWelcome(true, "2026-12-19", today))
        assertFalse(DeathNoteLogic.shouldShowCreatorWelcome(false, null, today))
        assertFalse(DeathNoteLogic.shouldShowCreatorWelcome(false, "2026-12-19", today))
    }

    @Test
    fun `creator welcome respects reduced motion with opacity-only under 1200ms`() {
        val today = "2026-12-20"
        val normal = DeathNoteLogic.creatorWelcomeSpec(true, null, today, reducedMotion = false)
        assertTrue(normal.show)
        assertTrue(normal.totalDurationMs <= 1_200L)
        assertEquals(300L, normal.blinkDurationMs)
        assertFalse(normal.opacityOnly)

        val reduced = DeathNoteLogic.creatorWelcomeSpec(true, null, today, reducedMotion = true)
        assertTrue(reduced.show)
        assertTrue(reduced.totalDurationMs <= 1_200L)
        assertEquals(0L, reduced.blinkDurationMs)
        assertTrue(reduced.opacityOnly)

        val nonCreator = DeathNoteLogic.creatorWelcomeSpec(false, null, today, reducedMotion = false)
        assertFalse(nonCreator.show)
        assertEquals(0L, nonCreator.totalDurationMs)

        val alreadyShown = DeathNoteLogic.creatorWelcomeSpec(true, today, today, reducedMotion = false)
        assertFalse(alreadyShown.show)
    }

    @Test
    fun `glyph rain stays at alpha 008 near edges and disables with reduced motion`() {
        assertEquals(0f, DeathNoteLogic.glyphRainAlpha(0f, reducedMotion = false), 0.0001f)
        assertEquals(0f, DeathNoteLogic.glyphRainAlpha(1f, reducedMotion = false), 0.0001f)
        assertEquals(0f, DeathNoteLogic.glyphRainAlpha(0.5f, reducedMotion = true), 0.0001f)
        val mid = DeathNoteLogic.glyphRainAlpha(0.5f, reducedMotion = false)
        assertEquals(0.08f, mid, 0.0001f)
        assertTrue(DeathNoteLogic.glyphRainActive(reducedMotion = false, isStartingUp = true))
        assertFalse(DeathNoteLogic.glyphRainActive(reducedMotion = true, isStartingUp = true))
        assertFalse(DeathNoteLogic.glyphRainActive(reducedMotion = false, isStartingUp = false))
    }
}
