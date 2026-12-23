package com.auraplayer.audio

/**
 * Fachada legacy del bucle A-B. La única fuente de verdad es [ABRepeatManager],
 * que es la que PlaybackService consulta en cada tick para repetir el segmento.
 */
class AbLooperManager private constructor() {

    companion object {
        val instance: AbLooperManager by lazy { AbLooperManager() }
    }

    val isEnabled: Boolean
        get() = ABRepeatManager.instance.isActive.value

    val pointAMs: Long?
        get() = ABRepeatManager.instance.pointA.value

    val pointBMs: Long?
        get() = ABRepeatManager.instance.pointB.value

    fun setPointA(posMs: Long) = ABRepeatManager.instance.setPointA(posMs)

    fun setPointB(posMs: Long) = ABRepeatManager.instance.setPointB(posMs)

    fun clear() = ABRepeatManager.instance.clear()

    fun toggle() = ABRepeatManager.instance.toggleActive()

    fun checkAndLoop(currentPosMs: Long, seekTo: (Long) -> Unit) {
        ABRepeatManager.instance.checkPositionAndLoop(currentPosMs, seekTo)
    }
}
