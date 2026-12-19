package com.loggym.domain.logic

import com.loggym.domain.model.SessionSet
import com.loggym.domain.model.TrackingType
import java.math.BigDecimal

/**
 * S16: volume (carga × repetições) de uma série concluída, fonte única para estatísticas e telas.
 * - bilateral: carga × reps;
 * - unilateral sem divisão: carga × reps × 2 (a carga anotada é a de um lado);
 * - unilateral com divisão: esquerda + direita; lado incompleto não contribui com a série;
 * - séries de tempo não entram (a carga ali é só referência).
 * `null` = a série não contribui; zero é contribuição válida. O SQL de `SessionDao.observeHistoryRows` replica a regra.
 */
object SetVolume {
    fun of(set: SessionSet, type: TrackingType, unilateral: Boolean): BigDecimal? {
        if (!set.isCompleted || type != TrackingType.WEIGHT_REPS) return null
        val left = product(set.weightKg, set.reps) ?: return null
        if (set.sidesSplit) return left.add(product(set.weightKgRight, set.repsRight) ?: return null)
        return if (unilateral) left.multiply(BigDecimal.valueOf(2)) else left
    }

    private fun product(weight: Double?, reps: Int?): BigDecimal? {
        if (weight == null || reps == null || !weight.isFinite() || weight < 0.0 || reps < 0) return null
        return BigDecimal.valueOf(if (weight == 0.0) 0.0 else weight).multiply(BigDecimal.valueOf(reps.toLong()))
    }
}
