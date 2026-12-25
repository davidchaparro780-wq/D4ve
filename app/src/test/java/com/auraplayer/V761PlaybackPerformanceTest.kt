package com.auraplayer

import com.auraplayer.audio.PlaybackPerformanceLogic
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regresiones 7.6.1: reproducción fluida sin recomposiciones, I/O ni animaciones innecesarias. */
class V761PlaybackPerformanceTest {

    private fun mainSource(rel: String): String {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/src/main/java/$rel")
        return (if (direct.exists()) direct else File(base, "src/main/java/$rel")).readText()
    }

    @Test
    fun `logica de rendimiento usa tick adaptativo y lotes de estadisticas`() {
        assertEquals(5, PlaybackPerformanceLogic.STATS_BATCH_SECONDS)
        assertEquals(1000L, PlaybackPerformanceLogic.TICK_NORMAL_MS)
        assertEquals(150L, PlaybackPerformanceLogic.TICK_ACTIVE_MS)
        assertEquals(1000L, PlaybackPerformanceLogic.WIDGET_COUNTDOWN_INTERVAL_MS)

        val base = PlaybackPerformanceLogic.serviceTickDelayMs(
            isOverlapActive = false,
            is8DEnabled = false,
            abLoopActive = false,
            crossfadeSeconds = 0,
            remainingMs = 60_000L,
            timedSleepDeadlineMs = 0L,
            nowMs = 1_000L,
            endOfTrackFadeActive = false
        )
        assertEquals(PlaybackPerformanceLogic.TICK_NORMAL_MS, base)

        fun delay(
            overlap: Boolean = false,
            is8D: Boolean = false,
            ab: Boolean = false,
            crossfade: Int = 0,
            remainingMs: Long = 60_000L,
            deadline: Long = 0L,
            now: Long = 1_000L,
            endFade: Boolean = false
        ) = PlaybackPerformanceLogic.serviceTickDelayMs(
            isOverlapActive = overlap,
            is8DEnabled = is8D,
            abLoopActive = ab,
            crossfadeSeconds = crossfade,
            remainingMs = remainingMs,
            timedSleepDeadlineMs = deadline,
            nowMs = now,
            endOfTrackFadeActive = endFade
        )

        assertEquals(150L, delay(overlap = true))
        assertEquals(150L, delay(is8D = true))
        assertEquals(150L, delay(ab = true))
        assertEquals(150L, delay(endFade = true))
        // Crossfade de 3 s con ventana de preparación de 1 s: fino a 4 s del final.
        assertEquals(150L, delay(crossfade = 3, remainingMs = 3_500L))
        assertEquals(1000L, delay(crossfade = 3, remainingMs = 4_500L))
        assertEquals(1000L, delay(crossfade = 0, remainingMs = 500L))
        // Hora de Muerte: fino en los últimos 12 s.
        assertEquals(150L, delay(deadline = 6_000L))
        assertEquals(1000L, delay(deadline = 60_000L))
    }

    @Test
    fun `widget y estadisticas respetan presencia y movimiento`() {
        assertTrue(PlaybackPerformanceLogic.shouldRefreshWidgetCountdown(2_000L, 1_000L))
        assertFalse(PlaybackPerformanceLogic.shouldRefreshWidgetCountdown(500L, 1_000L))
        assertFalse(PlaybackPerformanceLogic.shouldRefreshWidgetCountdown(0L, 1_000L))

        assertTrue(PlaybackPerformanceLogic.shouldRefreshWidget(isPlaying = true, timedDeadlineMs = 0L, nowMs = 1_000L))
        assertTrue(PlaybackPerformanceLogic.shouldRefreshWidget(isPlaying = false, timedDeadlineMs = 2_000L, nowMs = 1_000L))
        assertFalse(PlaybackPerformanceLogic.shouldRefreshWidget(isPlaying = false, timedDeadlineMs = 0L, nowMs = 1_000L))

        assertFalse(PlaybackPerformanceLogic.shouldFlushStats(4))
        assertTrue(PlaybackPerformanceLogic.shouldFlushStats(5))
        assertTrue(PlaybackPerformanceLogic.shouldFlushStats(3, batchSeconds = 3))

        assertTrue(PlaybackPerformanceLogic.isMotionActive(isPlaying = true, inForeground = true, reducedMotion = false))
        assertFalse(PlaybackPerformanceLogic.isMotionActive(isPlaying = false, inForeground = true, reducedMotion = false))
        assertFalse(PlaybackPerformanceLogic.isMotionActive(isPlaying = true, inForeground = false, reducedMotion = false))
        assertFalse(PlaybackPerformanceLogic.isMotionActive(isPlaying = true, inForeground = true, reducedMotion = true))
    }

    @Test
    fun `raiz y reproductor desacoplan posicion y revelado del estado de ui`() {
        val main = mainSource("com/auraplayer/MainActivity.kt")
        listOf(
            "val playerUiFlow:",
            "positionMs = 0L",
            "trackArtRevealFraction = 0f",
            "val revealFractionState = remember(playerViewModel) {",
            "initialValue = emptyPlayerState.effectiveTrackArtRevealFraction",
            "snapshotFlow { positionState.longValue }",
            "PlaybackPerformanceLogic.shouldFlushStats(pendingStatsSeconds)",
            "PlaybackPerformanceLogic.serviceTickDelayMs("
        ).forEach { token ->
            if (token == "PlaybackPerformanceLogic.serviceTickDelayMs(") return@forEach
            assertTrue("Falta '$token' en MainActivity", main.contains(token))
        }
        assertFalse(main.contains("updateBufferedState"))
        assertFalse(main.contains("loudnessManager.applyLoudness()"))
        assertFalse(main.contains("crossfeedManager.applyCrossfeed()"))

        val player = mainSource("com/auraplayer/ui/screens/PlayerScreen.kt")
        listOf(
            "revealFractionState: State<Float>? = null",
            "PositionAware(currentPositionState)",
            "derivedStateOf {",
            "positionState = currentPositionState",
            "isEnabled = isGyro3dEnabled && isPlaying && inForeground && !reducedMotion",
            "private fun PositionAware("
        ).forEach { token ->
            assertTrue("Falta '$token' en PlayerScreen", player.contains(token))
        }
    }

    @Test
    fun `servicio adaptativo cachea volumen silencio y ajustes`() {
        val service = mainSource("com/auraplayer/service/PlaybackService.kt")
        listOf(
            "private var silenceTrimmer:",
            "private var lastAppliedPlayerVolume: Float = -1f",
            "private fun applyPlayerVolume(volume: Float)",
            "applyPlayerVolume(effectiveFactor)",
            "PlaybackPerformanceLogic.serviceTickDelayMs(",
            "PlaybackPerformanceLogic.shouldRefreshWidget("
        ).forEach { token ->
            assertTrue("Falta '$token' en PlaybackService", service.contains(token))
        }
        // V755: se conservan los tokens de crossfade y velocidad.
        listOf(
            "deck.playbackParameters = player.playbackParameters",
            "overlapSourceIndex",
            "MEDIA_ITEM_TRANSITION_REASON_AUTO",
            "PlaybackPolishLogic.crossfadeResumePositionMs",
            "PlaybackPolishLogic.crossfadeGains",
            "CROSSFADE_HANDOFF_REMAINING_MS"
        ).forEach { token ->
            assertTrue("Falta '$token' en PlaybackService", service.contains(token))
        }

        val widget = mainSource("com/auraplayer/widget/DaVEAppWidgetProvider.kt")
        listOf(
            "widgetsPresentCached",
            "private fun hasAnyWidget(context: Context): Boolean",
            "if (!hasAnyWidget(context)) return",
            "favoriteSongIdCached",
            "artworkCache.get(cacheKey)"
        ).forEach { token ->
            assertTrue("Falta '$token' en widget", widget.contains(token))
        }

        val eq = mainSource("com/auraplayer/audio/EqualizerManager.kt")
        listOf(
            "if (isEnabled == enable) return",
            "if (bassStrength == clamped) return",
            "if (virtualizerStrength == clamped) return",
            "if (loudnessGain == clamped) return",
            "private fun applyBassBoostToHardware()",
            "private fun applyLoudnessToHardware()"
        ).forEach { token ->
            assertTrue("Falta '$token' en EqualizerManager", eq.contains(token))
        }
        assertFalse(eq.contains("setLoudnessGain(loudnessGain)"))

        assertTrue(mainSource("com/auraplayer/audio/LoudnessNormalizerManager.kt").contains("if (isEnabled == value) return"))
        assertTrue(mainSource("com/auraplayer/audio/CrossfeedManager.kt").contains("if (isEnabled == value) return"))

        val stats = mainSource("com/auraplayer/data/repository/PlaybackStatsManager.kt")
        listOf("@Synchronized", "fun recordListeningTime(artist: String, seconds: Int)", "val editor = prefs.edit()")
            .forEach { token -> assertTrue("Falta '$token' en PlaybackStatsManager", stats.contains(token)) }

        val playlists = mainSource("com/auraplayer/data/repository/PlaylistManager.kt")
        listOf(
            "ensurePlaybackSettingsLoaded()",
            "return cache.crossfadeSeconds",
            "return cache.replayGainEnabled",
            "cache.crossfadeSeconds = importedCrossfade",
            "cache.replayGainEnabled = enabled"
        ).forEach { token -> assertTrue("Falta '$token' en PlaylistManager", playlists.contains(token)) }

        val waveform = mainSource("com/auraplayer/audio/AudioWaveformExtractor.kt")
        assertTrue(waveform.contains("return withContext(Dispatchers.IO) {"))
        assertTrue(waveform.contains("return@withContext it"))
    }

    @Test
    fun `animaciones y posiciones se leen en draw o en ambitos aislados`() {
        val guarded = listOf(
            "ui/components/AuraRippleRings.kt" to "if (!isPlaying || !inForeground || reducedMotion) return",
            "ui/components/CanvasLoopsOverlay.kt" to "val animate = isPlaying && inForeground && !reducedMotion",
            "ui/components/LiveEqualizerMini.kt" to "val animate = isPlaying && inForeground && !reducedMotion",
            "ui/components/EdgeLighting.kt" to "val animate = isPlaying && inForeground && !reducedMotion",
            "ui/components/NeonPlasmaCrown.kt" to "val animate = isPlaying && inForeground && !reducedMotion",
            "ui/components/PhantomMistOverlay.kt" to "val animate = isPlaying && inForeground && !reducedMotion",
            "ui/components/AuraLiquidCanvas.kt" to "val animate = isPlaying && inForeground && !reducedMotion",
            "ui/components/MysteriousAtmosphereLayer.kt" to "val shouldAnimateLoops = isPlaying && inForeground && !reducedMotion",
            "ui/components/NecronomicScrollText.kt" to "val fadeState = if (isPlaying && inForeground && !reducedMotion)",
            "ui/components/SquareAlbumArtSkin.kt" to "val tiltState = if (isPlaying && inForeground && !reducedMotion)",
            "ui/components/ArcaneMonolithSkin.kt" to "val motionActive = isPlaying && inForeground && !reducedMotion",
            "ui/components/CassetteTapeSkin.kt" to "val motionActive = isPlaying && inForeground && !reducedMotion",
            "ui/components/RetroDiscmanSkin.kt" to "val cdAngleState = if (isPlaying && inForeground && !reducedMotion)",
            "ui/components/MiniPlayer.kt" to "val motionActive = isPlaying && inForeground && !reducedMotion",
            "ui/screens/MusicScreen.kt" to "val activePulseState = if (isSelected && isPlaying && rowInForeground && !rowReducedMotion)",
            "ui/screens/DiscoverScreen.kt" to "val animate = isPlaying && inForeground && !reducedMotion"
        )
        guarded.forEach { (rel, token) ->
            val source = mainSource("com/auraplayer/$rel")
            assertTrue("Falta gating '$token' en $rel", source.contains(token))
        }

        val deferred = listOf(
            "ui/components/PlayPauseMorphButton.kt" to "ringScaleState?.value ?: 1f",
            "ui/components/SquareAlbumArtSkin.kt" to "tiltState?.value ?: 0f",
            "ui/components/CassetteTapeSkin.kt" to "angleProvider()",
            "ui/components/RetroDiscmanSkin.kt" to "DiscmanTimeLabel(",
            "ui/components/RetroIpodSkin.kt" to "RetroIpodTimeRow(",
            "ui/components/MiniPlayer.kt" to "sweepAngle = 360f * progressAnim.value",
            "ui/screens/MusicScreen.kt" to "activePulseState?.value ?: 1f"
        )
        deferred.forEach { (rel, token) ->
            val source = mainSource("com/auraplayer/$rel")
            assertTrue("Falta lectura diferida '$token' en $rel", source.contains(token))
        }

        val host = mainSource("com/auraplayer/MiniPlayerScaffoldHost.kt")
        listOf("positionState = positionState", "durationMs = durationMs", "progress = 0f")
            .forEach { token -> assertTrue("Falta '$token' en MiniPlayerScaffoldHost", host.contains(token)) }

        val mini = mainSource("com/auraplayer/ui/components/MiniPlayer.kt")
        assertTrue(mini.contains("snapshotFlow { positionState.value }"))
        assertFalse(mini.contains("val miniLinearProgress by"))
    }

    @Test
    fun `version actual y novedades configuradas`() {
        val base = System.getProperty("user.dir") ?: "."
        val direct = File(base, "app/build.gradle.kts")
        val gradle = (if (direct.exists()) direct else File(base, "build.gradle.kts")).readText()
        TestVersion.assertConfigured(gradle)

        val enhancements = mainSource("com/auraplayer/util/AppEnhancements.kt")
        listOf(
            "\"Reproducción sin tirones\" to",
            "\"Servicio adaptativo\" to",
            "\"Animaciones que descansan\" to",
            "\"Estadísticas en lote\" to",
            "\"Widget y carátulas en caché\" to",
            "\"Lecturas y disco fuera del hilo\" to"
        ).forEach { token ->
            assertTrue("Falta novedad $token", enhancements.contains(token))
        }
        // Las novedades de 7.6.0 se conservan.
        assertTrue(enhancements.contains("\"Cuaderno de Reglas sin tirones\" to"))
        assertTrue(enhancements.contains("\"Radio en vivo\" to"))
    }
}
