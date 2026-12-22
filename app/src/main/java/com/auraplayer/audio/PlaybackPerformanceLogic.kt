package com.auraplayer.audio

/**
 * Reglas puras para mantener fluida la reproducción sin sacrificar funciones:
 * - Los bucles de animación solo corren cuando hay reproducción, primer plano y sin reduced motion.
 * - El servicio usa un tick adaptativo: 150 ms solo cuando hay crossfade, 8D, bucle A-B o
 *   fade de sueño activo; 400 ms en reproducción normal.
 * - Las estadísticas se acumulan y se escriben en lote para evitar I/O cada segundo.
 * - El widget solo se refresca cada segundo mientras hay un countdown activo.
 */
object PlaybackPerformanceLogic {
    const val STATS_BATCH_SECONDS = 5
    const val TICK_NORMAL_MS = 400L
    const val TICK_ACTIVE_MS = 150L
    const val WIDGET_COUNTDOWN_INTERVAL_MS = 1000L
    const val SETTINGS_REFRESH_INTERVAL_MS = 2000L
    const val CROSSFADE_PREPARE_WINDOW_MS = 1000L
    const val SLEEP_FADE_PROXIMITY_MS = 12_000L

    fun isMotionActive(
        isPlaying: Boolean,
        inForeground: Boolean,
        reducedMotion: Boolean
    ): Boolean = isPlaying && inForeground && !reducedMotion

    fun serviceTickDelayMs(
        isOverlapActive: Boolean,
        is8DEnabled: Boolean,
        abLoopActive: Boolean,
        crossfadeSeconds: Int,
        remainingMs: Long,
        timedSleepDeadlineMs: Long,
        nowMs: Long,
        endOfTrackFadeActive: Boolean
    ): Long {
        val crossfadeSec = PlaybackPolishLogic.normalizeCrossfadeSeconds(crossfadeSeconds)
        val crossfadeApproaching = crossfadeSec > 0 &&
            remainingMs in 0..(crossfadeSec * 1000L + CROSSFADE_PREPARE_WINDOW_MS)
        val timedSleepNear = timedSleepDeadlineMs > 0L &&
            (timedSleepDeadlineMs - nowMs) in 0..SLEEP_FADE_PROXIMITY_MS
        val needsFineGrainedTick = isOverlapActive ||
            is8DEnabled ||
            abLoopActive ||
            crossfadeApproaching ||
            timedSleepNear ||
            endOfTrackFadeActive
        return if (needsFineGrainedTick) TICK_ACTIVE_MS else TICK_NORMAL_MS
    }

    fun shouldRefreshWidgetCountdown(timedDeadlineMs: Long, nowMs: Long): Boolean =
        timedDeadlineMs > nowMs

    /** El widget refresca progreso mientras reproduce y countdown si hay Hora de Muerte activa. */
    fun shouldRefreshWidget(isPlaying: Boolean, timedDeadlineMs: Long, nowMs: Long): Boolean =
        isPlaying || shouldRefreshWidgetCountdown(timedDeadlineMs, nowMs)

    fun shouldFlushStats(pendingSeconds: Int, batchSeconds: Int = STATS_BATCH_SECONDS): Boolean =
        pendingSeconds >= batchSeconds
}
