package com.auraplayer.util

/** Instantánea de los ajustes principales del ecualizador para comparar A/B. */
data class EqualizerSnapshot(
    val bands: List<Float>,
    val bassBoost: Float,
    val virtualizer: Float,
    val loudness: Float,
)

/** Estado de comparación A/B: qué ranura está activa y qué instantánea guarda cada una. */
data class EqAbState(
    val activeSlot: String = SLOT_A,
    val slotA: EqualizerSnapshot? = null,
    val slotB: EqualizerSnapshot? = null,
) {
    fun snapshotFor(slot: String): EqualizerSnapshot? =
        when (slot) {
            SLOT_A -> slotA
            SLOT_B -> slotB
            else -> null
        }

    companion object {
        const val SLOT_A = "A"
        const val SLOT_B = "B"
    }
}

/**
 * Lógica pura de comparación A/B del ecualizador.
 *
 * - Si se pulsa la ranura activa no ocurre nada.
 * - Al cambiar a otra ranura se guarda la configuración actual en la ranura
 *   activa y se carga la de destino. Si la ranura de destino aún no tenía
 *   instantánea se copia la actual para no perder el sonido que suena.
 */
object EqualizerAbLogic {
    fun select(
        state: EqAbState,
        targetSlot: String,
        current: EqualizerSnapshot,
    ): Pair<EqAbState, EqualizerSnapshot?> {
        val validTarget = targetSlot == EqAbState.SLOT_A || targetSlot == EqAbState.SLOT_B
        val result =
            if (!validTarget || targetSlot == state.activeSlot) {
                state to null
            } else {
                val savedCurrent =
                    EqualizerSnapshot(
                        bands = current.bands.toList(),
                        bassBoost = current.bassBoost,
                        virtualizer = current.virtualizer,
                        loudness = current.loudness,
                    )
                val updatedWithCurrent =
                    when (state.activeSlot) {
                        EqAbState.SLOT_A -> state.copy(slotA = savedCurrent)
                        else -> state.copy(slotB = savedCurrent)
                    }
                val targetSnapshot = updatedWithCurrent.snapshotFor(targetSlot)
                if (targetSnapshot != null) {
                    updatedWithCurrent.copy(activeSlot = targetSlot) to targetSnapshot
                } else {
                    val copied = savedCurrent.copy(bands = savedCurrent.bands.toList())
                    val withTarget =
                        when (targetSlot) {
                            EqAbState.SLOT_A -> updatedWithCurrent.copy(slotA = copied)
                            else -> updatedWithCurrent.copy(slotB = copied)
                        }
                    withTarget.copy(activeSlot = targetSlot) to copied
                }
            }
        return result
    }
}
