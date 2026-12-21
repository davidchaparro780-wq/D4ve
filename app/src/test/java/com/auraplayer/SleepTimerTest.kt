package com.auraplayer

import com.auraplayer.audio.SleepTimerLogic
import com.auraplayer.audio.SleepTimerManager
import com.auraplayer.audio.SleepTimerMode
import com.auraplayer.audio.SleepTimerState
import com.auraplayer.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerTest {

    private fun TestScope.tick(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    // ---------------------------------------------------------------------
    // Lógica pura
    // ---------------------------------------------------------------------

    @Test
    fun `fade factor reaches zero in last 10 seconds`() {
        assertEquals(1f, SleepTimerLogic.fadeFactorForRemaining(20_000L), 0.0001f)
        assertEquals(1f, SleepTimerLogic.fadeFactorForRemaining(10_000L), 0.0001f)
        assertEquals(0.5f, SleepTimerLogic.fadeFactorForRemaining(5_000L), 0.0001f)
        assertEquals(0.1f, SleepTimerLogic.fadeFactorForRemaining(1_000L), 0.0001f)
        assertEquals(0f, SleepTimerLogic.fadeFactorForRemaining(0L), 0.0001f)
        assertFalse(SleepTimerLogic.isTimedFadeActive(SleepTimerMode.MIN_5, 10_001L))
        assertTrue(SleepTimerLogic.isTimedFadeActive(SleepTimerMode.MIN_5, 9_999L))
        assertFalse(SleepTimerLogic.isTimedFadeActive(SleepTimerMode.END_OF_TRACK, 5_000L))
    }

    @Test
    fun `end of track fade uses last 4 seconds and clamp`() {
        assertEquals(1f, SleepTimerLogic.endOfTrackFadeFactor(90_000L, 100_000L), 0.0001f)
        assertEquals(0.5f, SleepTimerLogic.endOfTrackFadeFactor(98_000L, 100_000L), 0.0001f)
        assertEquals(0f, SleepTimerLogic.endOfTrackFadeFactor(100_000L, 100_000L), 0.0001f)
        assertEquals(1f, SleepTimerLogic.endOfTrackFadeFactor(0L, 0L), 0.0001f)
        assertTrue(SleepTimerLogic.isEndOfTrackFadeActive(3_500L))
        assertFalse(SleepTimerLogic.isEndOfTrackFadeActive(4_001L))
        assertFalse(SleepTimerLogic.isEndOfTrackFadeActive(0L))
    }

    @Test
    fun `hud label formats mm ss in monospace`() {
        assertEquals("05:00", SleepTimerLogic.formatMmSs(300_000L))
        assertEquals("01:01", SleepTimerLogic.formatMmSs(61_000L))
        assertEquals("00:01", SleepTimerLogic.formatMmSs(999L))
        assertEquals("00:00", SleepTimerLogic.formatMmSs(0L))
        assertEquals("HORA DE MUERTE // 15:00", SleepTimerLogic.hudLabel(900_000L))
        assertEquals(
            listOf(SleepTimerMode.MIN_5, SleepTimerMode.MIN_15, SleepTimerMode.MIN_30, SleepTimerMode.MIN_45, SleepTimerMode.MIN_60),
            SleepTimerMode.PRESETS
        )
    }

    // ---------------------------------------------------------------------
    // Countdown + fade + cancel
    // ---------------------------------------------------------------------

    @Test
    fun `countdown ticks every second and fades to zero then pauses once`() = runTest {
        val base = 1_700_000_000_000L
        val manager = SleepTimerManager(
            scope = this,
            clock = { base + testScheduler.currentTime },
            tickMs = 1_000L
        )
        var finishes = 0
        manager.startTimer(5, onFinish = { finishes++ })
        runCurrent()

        assertEquals(SleepTimerMode.MIN_5, manager.state.value.sleepTimerMode)
        assertTrue(manager.state.value.isTimerActive)
        assertEquals(300_000L, manager.state.value.sleepTimerRemainingMs)
        assertEquals(300, manager.remainingSeconds.value)
        assertEquals(1f, manager.state.value.fadeFactor, 0.0001f)
        assertFalse(manager.state.value.isSleepFadeActive)
        assertEquals(base + 300_000L, SleepTimerManager.globalTimedDeadlineMs)

        tick(1_000L)
        assertEquals(299_000L, manager.state.value.sleepTimerRemainingMs)
        assertEquals(299, manager.remainingSeconds.value)

        tick(289_000L) // quedan 10_000 ms
        assertEquals(10_000L, manager.state.value.sleepTimerRemainingMs)
        assertTrue(manager.state.value.isSleepFadeActive)
        assertEquals(1f, manager.state.value.fadeFactor, 0.0001f)

        tick(1_000L) // quedan 9_000 ms
        assertTrue(manager.state.value.isSleepFadeActive)
        assertEquals(0.9f, manager.state.value.fadeFactor, 0.01f)
        assertEquals(0.9f, SleepTimerManager.globalFadeFactor, 0.01f)

        tick(9_000L) // llega a 0
        assertEquals(1, finishes)
        assertEquals(SleepTimerMode.OFF, manager.state.value.sleepTimerMode)
        assertFalse(manager.state.value.isTimerActive)
        assertFalse(manager.state.value.isSleepFadeActive)
        assertEquals(1f, manager.state.value.fadeFactor, 0.0001f)
        assertEquals(1f, SleepTimerManager.globalFadeFactor, 0.0001f)
        assertEquals(0L, SleepTimerManager.globalTimedDeadlineMs)
        assertEquals(0L, manager.state.value.sleepTimerRemainingMs)

        tick(10_000L)
        assertEquals("no debe volver a disparar la pausa", 1, finishes)
    }

    @Test
    fun `manual cancel restores volume and prevents finish callback`() = runTest {
        val base = 1_700_000_000_000L
        val manager = SleepTimerManager(
            scope = this,
            clock = { base + testScheduler.currentTime },
            tickMs = 1_000L
        )
        var finishes = 0
        manager.startTimer(15, onFinish = { finishes++ })
        tick(15 * 60_000L - 5_000L)
        assertTrue(manager.state.value.isSleepFadeActive)
        assertTrue(manager.state.value.fadeFactor < 1f)
        assertTrue(SleepTimerManager.globalFadeFactor < 1f)

        manager.cancelTimer()
        assertEquals(SleepTimerMode.OFF, manager.state.value.sleepTimerMode)
        assertFalse(manager.state.value.isTimerActive)
        assertEquals(1f, manager.state.value.fadeFactor, 0.0001f)
        assertEquals(1f, manager.fadeVolumeFactor.value, 0.0001f)
        assertEquals(1f, SleepTimerManager.globalFadeFactor, 0.0001f)
        assertEquals(0L, SleepTimerManager.globalTimedDeadlineMs)

        tick(20_000L)
        assertEquals(0, finishes)
    }

    @Test
    fun `extend timer adds minutes and resets fade`() = runTest {
        val base = 1_700_000_000_000L
        val manager = SleepTimerManager(
            scope = this,
            clock = { base + testScheduler.currentTime },
            tickMs = 1_000L
        )
        manager.startTimer(5, onFinish = {})
        tick(295_000L)
        assertEquals(5_000L, manager.state.value.sleepTimerRemainingMs)
        manager.extendTimer(10)
        assertEquals(605_000L, manager.state.value.sleepTimerRemainingMs)
        assertFalse(manager.state.value.isSleepFadeActive)
        assertEquals(1f, manager.state.value.fadeFactor, 0.0001f)
        manager.cancelTimer()
    }

    // ---------------------------------------------------------------------
    // End of track
    // ---------------------------------------------------------------------

    @Test
    fun `end of track fades last seconds and pauses exactly once without double advance`() = runTest {
        val manager = SleepTimerManager(scope = this)
        var finishes = 0
        manager.startEndOfTrackTimer { finishes++ }
        assertTrue(manager.state.value.sleepTimerEndOfTrack)
        assertEquals(SleepTimerMode.END_OF_TRACK, manager.state.value.sleepTimerMode)
        assertTrue(manager.isEndOfTrackActive.value)
        assertTrue(SleepTimerManager.globalEndOfTrackActive)

        manager.onPlaybackProgress(90_000L, 100_000L)
        assertEquals(10_000L, manager.state.value.sleepTimerRemainingMs)
        assertFalse(manager.state.value.isSleepFadeActive)

        manager.onPlaybackProgress(96_000L, 100_000L)
        assertEquals(4_000L, manager.state.value.sleepTimerRemainingMs)
        assertTrue(manager.state.value.isSleepFadeActive)
        assertEquals(1f, manager.state.value.fadeFactor, 0.0001f)

        manager.onPlaybackProgress(98_000L, 100_000L)
        assertEquals(2_000L, manager.state.value.sleepTimerRemainingMs)
        assertTrue(manager.state.value.isSleepFadeActive)
        assertEquals(0.5f, manager.state.value.fadeFactor, 0.01f)

        manager.onTrackEnded()
        manager.onTrackEnded() // doble disparo STATE_ENDED + AUTO
        assertEquals(1, finishes)
        assertEquals(SleepTimerMode.OFF, manager.state.value.sleepTimerMode)
        assertFalse(manager.state.value.sleepTimerEndOfTrack)
        assertFalse(manager.state.value.isSleepFadeActive)
        assertFalse(SleepTimerManager.globalEndOfTrackActive)
        assertEquals(1f, SleepTimerManager.globalFadeFactor, 0.0001f)
    }

    // ---------------------------------------------------------------------
    // Persistencia / background / ViewModel
    // ---------------------------------------------------------------------

    @Test
    fun `timer persists and restores across configuration change`() = runTest {
        val base = 1_700_000_000_000L
        val prefs = InMemorySharedPreferences()
        val scope1 = CoroutineScope(StandardTestDispatcher(testScheduler))
        val manager1 = SleepTimerManager(
            scope = scope1,
            clock = { base + testScheduler.currentTime },
            prefs = prefs
        )
        manager1.startTimer(30, onFinish = {})
        runCurrent()
        assertEquals("MIN_30", prefs.getString("mode", null))
        assertEquals(base + 30 * 60_000L, prefs.getLong("deadline_ms", 0L))
        scope1.cancel()

        val scope2 = CoroutineScope(StandardTestDispatcher(testScheduler))
        val manager2 = SleepTimerManager(
            scope = scope2,
            clock = { base + 60_000L + testScheduler.currentTime },
            prefs = prefs
        )
        runCurrent()
        assertEquals(SleepTimerMode.MIN_30, manager2.state.value.sleepTimerMode)
        assertTrue(manager2.state.value.isTimerActive)
        assertEquals(29 * 60_000L, manager2.state.value.sleepTimerRemainingMs)
        assertEquals(base + 30 * 60_000L, SleepTimerManager.globalTimedDeadlineMs)
        manager2.cancelTimer()
        scope2.cancel()
        assertEquals(null, prefs.getString("mode", null))
    }

    @Test
    fun `end of track mode also survives restore`() = runTest {
        val prefs = InMemorySharedPreferences()
        val scope1 = CoroutineScope(StandardTestDispatcher(testScheduler))
        val manager1 = SleepTimerManager(scope = scope1, prefs = prefs)
        manager1.startEndOfTrackTimer {}
        scope1.cancel()

        val scope2 = CoroutineScope(StandardTestDispatcher(testScheduler))
        val manager2 = SleepTimerManager(scope = scope2, prefs = prefs)
        assertTrue(manager2.state.value.sleepTimerEndOfTrack)
        assertTrue(SleepTimerManager.globalEndOfTrackActive)
        manager2.cancelTimer()
        scope2.cancel()
    }

    @Test
    fun `manual pause policy does not stop or reset wall clock timer`() = runTest {
        val base = 1_700_000_000_000L
        val vm = PlayerViewModel()
        val manager = SleepTimerManager(
            scope = this,
            clock = { base + testScheduler.currentTime },
            tickMs = 1_000L
        )
        var finishes = 0
        manager.startTimer(5, onFinish = { finishes++ })
        vm.updateSleepTimer(manager.state.value)
        assertEquals(SleepTimerMode.MIN_5, vm.uiState.value.sleepTimerMode)
        assertEquals(300_000L, vm.uiState.value.sleepTimerRemainingMs)
        assertFalse(vm.uiState.value.sleepTimerEndOfTrack)
        assertFalse(vm.uiState.value.isSleepFadeActive)

        // Pausa manual: el temporizador sigue con reloj real y dispara igual.
        vm.pause()
        tick(300_000L)
        assertEquals(1, finishes)
        vm.updateSleepTimer(manager.state.value)
        assertEquals(SleepTimerMode.OFF, vm.uiState.value.sleepTimerMode)
        assertEquals(0L, vm.uiState.value.sleepTimerRemainingMs)
    }

    @Test
    fun `player view model exposes sleep timer state fields`() {
        val vm = PlayerViewModel()
        val initial = vm.uiState.value
        assertEquals(SleepTimerMode.OFF, initial.sleepTimerMode)
        assertEquals(0L, initial.sleepTimerRemainingMs)
        assertFalse(initial.sleepTimerEndOfTrack)
        assertFalse(initial.isSleepFadeActive)

        vm.updateSleepTimer(
            SleepTimerState(
                sleepTimerMode = SleepTimerMode.END_OF_TRACK,
                sleepTimerRemainingMs = 12_345L,
                sleepTimerEndOfTrack = true,
                isSleepFadeActive = true
            )
        )
        val updated = vm.uiState.value
        assertEquals(SleepTimerMode.END_OF_TRACK, updated.sleepTimerMode)
        assertEquals(12_345L, updated.sleepTimerRemainingMs)
        assertTrue(updated.sleepTimerEndOfTrack)
        assertTrue(updated.isSleepFadeActive)
    }
}
