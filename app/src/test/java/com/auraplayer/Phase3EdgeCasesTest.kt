package com.auraplayer

import android.net.TestUri
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.model.RepeatMode
import com.auraplayer.data.repository.SourceChainConfig
import com.auraplayer.ui.deathnote.DeathNoteLogic
import com.auraplayer.ui.motion.MotionGate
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class EdgeCaseTransport : PlayerTransport {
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
class Phase3EdgeCasesTest {

    private lateinit var vm: PlayerViewModel

    private fun media(id: Long = 1L, title: String = "Pista", durationMs: Long = 300_000L) = MediaModel(
        id = id,
        title = title,
        artist = "Artista",
        album = "Test Album",
        duration = durationMs,
        uri = TestUri("test://edge/$id"),
        path = "https://cdn.example.com/edge$id.mp3",
        source = "Audius",
        realSourceName = "audius",
        bitrateKbps = 320,
        audioFormat = "mp3",
        rawTrackId = "raw_edge_$id",
        streamUrl = "https://cdn.example.com/edge$id.mp3"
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
    fun `seek ahead marks forty seconds but does not add listened reveal time`() {
        vm.updateMedia(media(id = 100L), 300_000L)
        vm.updatePlaybackState(isPlaying = true, positionMs = 10_000L)
        assertEquals(0f, vm.uiState.value.trackArtRevealFraction, 0.0001f)

        // Saltar de 10s a 100s no debe contar 90s escuchados.
        vm.seekTo(100_000L)
        assertTrue(vm.uiState.value.fortySecondMarkReached)
        assertEquals(0f, vm.uiState.value.trackArtRevealFraction, 0.0001f)
        vm.updatePlaybackState(isPlaying = true, positionMs = 100_000L)
        assertEquals(0f, vm.uiState.value.trackArtRevealFraction, 0.0001f)

        // Solo el tiempo real posterior al seek avanza el reveal (1s de 40s).
        vm.updatePlaybackState(isPlaying = true, positionMs = 101_000L)
        val afterOneSecond = vm.uiState.value.trackArtRevealFraction
        assertTrue(afterOneSecond > 0f)
        assertTrue(afterOneSecond <= 0.03f)

        // Otro seek no regala tiempo de escucha.
        vm.seekTo(250_000L)
        assertEquals(afterOneSecond, vm.uiState.value.trackArtRevealFraction, 0.0001f)
    }

    @Test
    fun `seek backward and pause do not regress or advance reveal`() {
        vm.updateMedia(media(id = 101L), 300_000L)
        vm.updatePlaybackState(isPlaying = true, positionMs = 50_000L)
        val revealed = vm.uiState.value.trackArtRevealFraction
        assertTrue(revealed > 0f)

        vm.seekTo(20_000L)
        assertEquals(revealed, vm.uiState.value.trackArtRevealFraction, 0.0001f)
        vm.updatePlaybackState(isPlaying = false, positionMs = 80_000L)
        assertEquals(revealed, vm.uiState.value.trackArtRevealFraction, 0.0001f)
    }

    @Test
    fun `early skip resets reveal and markers when moving to next track`() = runTest {
        val events = mutableListOf<PlayerEvent>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.skipBeforeFortySeconds.collect { events += it }
        }
        runCurrent()
        vm.bindTransport(EdgeCaseTransport())
        val first = media(id = 102L, title = "First")
        val second = media(id = 103L, title = "Second")
        vm.updateMedia(first, 300_000L)
        vm.updatePlaybackState(isPlaying = true, positionMs = 12_000L)

        vm.selectTrack(second, queue = listOf(first, second), index = 1)
        runCurrent()
        assertEquals(1, events.size)
        assertEquals("raw_edge_102", (events.single() as PlayerEvent.SkipBeforeFortySeconds).trackId)
        assertEquals(0f, vm.uiState.value.trackArtRevealFraction, 0.0001f)
        assertEquals(0f, vm.uiState.value.effectiveTrackArtRevealFraction, 0.0001f)
        assertFalse(vm.uiState.value.fortySecondMarkReached)
        assertEquals(0L, vm.uiState.value.positionMs)
        job.cancel()
    }

    @Test
    fun `skip after seek past forty does not emit early skip event`() = runTest {
        val events = mutableListOf<PlayerEvent>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.skipBeforeFortySeconds.collect { events += it }
        }
        vm.bindTransport(EdgeCaseTransport())
        vm.updateMedia(media(id = 104L, title = "Seeked"), 300_000L)
        vm.seekTo(45_000L)
        vm.skipNext()
        runCurrent()
        assertTrue(events.isEmpty())
        job.cancel()
    }

    @Test
    fun `motion gate disables and restores loops cleanly`() {
        MotionPreferences.setReducedMotionForTest(true)
        assertFalse(MotionGate.isInfiniteLoopEnabled(MotionPreferences.isReducedMotion))
        assertFalse(MotionGate.isLoopActive(MotionGate.SCANLINES, MotionPreferences.isReducedMotion))
        assertFalse(MotionGate.isLoopActive(MotionGate.VISUALIZER, MotionPreferences.isReducedMotion))
        assertFalse(MotionGate.isLoopActive(MotionGate.CREATOR_BADGE, MotionPreferences.isReducedMotion))
        assertFalse(MotionGate.flags(MotionPreferences.isReducedMotion).anyEnabled)
        assertEquals(0.05f, MotionGate.gatedValue(MotionPreferences.isReducedMotion, 0.05f, 0.10f), 0.0001f)

        MotionPreferences.setReducedMotionForTest(false)
        assertTrue(MotionGate.isInfiniteLoopEnabled(MotionPreferences.isReducedMotion))
        assertTrue(MotionGate.isLoopActive(MotionGate.SCANLINES, MotionPreferences.isReducedMotion))
        assertTrue(MotionGate.isLoopActive(MotionGate.VISUALIZER, MotionPreferences.isReducedMotion))
        assertTrue(MotionGate.isLoopActive(MotionGate.CREATOR_BADGE, MotionPreferences.isReducedMotion))
        assertTrue(MotionGate.flags(MotionPreferences.isReducedMotion).anyEnabled)
        assertTrue(MotionGate.flags(MotionPreferences.isReducedMotion).trackArtReveal)
        assertEquals(0.10f, MotionGate.gatedValue(MotionPreferences.isReducedMotion, 0.05f, 0.10f), 0.0001f)
    }

    @Test
    fun `reduced motion shows full art at zero and restores fractional reveal when disabled`() {
        MotionPreferences.setReducedMotionForTest(true)
        vm.updateMedia(media(id = 105L), 300_000L)
        assertEquals(0f, vm.uiState.value.trackArtRevealFraction, 0.0001f)
        assertEquals(1f, vm.uiState.value.effectiveTrackArtRevealFraction, 0.0001f)

        MotionPreferences.setReducedMotionForTest(false)
        assertEquals(0f, vm.uiState.value.effectiveTrackArtRevealFraction, 0.0001f)
        vm.updatePlaybackState(isPlaying = true, positionMs = 50_000L)
        assertEquals(0.25f, vm.uiState.value.trackArtRevealFraction, 0.0001f)
        assertEquals(0.25f, vm.uiState.value.effectiveTrackArtRevealFraction, 0.0001f)

        // Activar reduced motion de nuevo fuerza carátula completa sin alterar el valor crudo.
        MotionPreferences.setReducedMotionForTest(true)
        assertEquals(1f, vm.uiState.value.effectiveTrackArtRevealFraction, 0.0001f)
        assertEquals(0.25f, vm.uiState.value.trackArtRevealFraction, 0.0001f)

        MotionPreferences.setReducedMotionForTest(false)
        assertEquals(0.25f, vm.uiState.value.effectiveTrackArtRevealFraction, 0.0001f)
    }

    @Test
    fun `death timer and skip text cover boundary positions`() {
        val atZero = DeathNoteLogic.deathTimerState(positionMs = 0L, fortySecondMarkReached = false)
        assertTrue(atZero.visible)
        assertEquals(40, atZero.secondsRemaining)
        assertEquals("TIEMPO DE MUERTE: 40s", atZero.label)

        val almost = DeathNoteLogic.deathTimerState(positionMs = 39_999L, fortySecondMarkReached = false)
        assertTrue(almost.visible)
        assertEquals(1, almost.secondsRemaining)
        assertEquals("TIEMPO DE MUERTE: 01s", almost.label)

        val exact = DeathNoteLogic.deathTimerState(positionMs = 40_000L, fortySecondMarkReached = true)
        assertFalse(exact.visible)
        assertTrue(exact.sealed)
        assertEquals("SELLADO", exact.label)

        assertEquals(
            "TIEMPO DE MUERTE: 40s",
            DeathNoteLogic.skipEventTimerText(PlayerEvent.SkipBeforeFortySeconds("id", "t", 0L))
        )
        assertEquals(
            "TIEMPO DE MUERTE: 01s",
            DeathNoteLogic.skipEventTimerText(PlayerEvent.SkipBeforeFortySeconds("id", "t", 39_500L))
        )
    }
}
