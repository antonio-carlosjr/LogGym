package com.loggym.domain.logic

/**
 * Valores de uma série. S16: em séries de tempo a carga é opcional (referência, fora do volume). Em exercícios
 * unilaterais, sem [sidesSplit] os campos-base valem para cada lado; com divisão, os campos-base são a esquerda e
 * os `Right` a direita.
 */
data class SetValues(
    val weightKg: Double? = null,
    val reps: Int? = null,
    val durationSeconds: Int? = null,
    val sidesSplit: Boolean = false,
    val weightKgRight: Double? = null,
    val repsRight: Int? = null,
    val durationSecondsRight: Int? = null,
) {
    fun validate(type: com.loggym.domain.model.TrackingType, unilateral: Boolean = false) {
        for (weight in listOf(weightKg, weightKgRight)) require(weight == null || (weight.isFinite() && weight >= 0))
        for (count in listOf(reps, repsRight)) require(count == null || count >= 0)
        for (duration in listOf(durationSeconds, durationSecondsRight)) require(duration == null || duration > 0)
        if (type == com.loggym.domain.model.TrackingType.TIME) require(reps == null && repsRight == null)
        else require(durationSeconds == null && durationSecondsRight == null)
        if (!sidesSplit) require(weightKgRight == null && repsRight == null && durationSecondsRight == null)
        else require(unilateral) { "Divisão por lado só existe em exercício unilateral." }
    }
    fun isIncomplete(type: com.loggym.domain.model.TrackingType): Boolean =
        if (type == com.loggym.domain.model.TrackingType.TIME) durationSeconds == null || (sidesSplit && durationSecondsRight == null)
        else weightKg == null || reps == null || (sidesSplit && (weightKgRight == null || repsRight == null))

    /** Ajusta valores vindos de outro contexto (pré-preenchimento) ao modo do exercício atual. */
    fun fitTo(unilateral: Boolean): SetValues =
        if (unilateral || !sidesSplit) this else copy(sidesSplit = false, weightKgRight = null, repsRight = null, durationSecondsRight = null)

    companion object {
        val EMPTY = SetValues(weightKg = null, reps = null)
    }
}

/** Regras de pré-preenchimento das séries (seção 8). */
object SetPrefill {

    /**
     * Associa as séries da última sessão concluída às séries atuais pela posição ordinal (RF-69).
     * Faltantes começam vazias (RF-70, RF-72) e excedentes são ignoradas (RF-71).
     */
    fun build(targetSets: Int, previous: List<SetValues>): List<SetValues> =
        List(targetSets) { index -> previous.getOrNull(index) ?: SetValues.EMPTY }
}
