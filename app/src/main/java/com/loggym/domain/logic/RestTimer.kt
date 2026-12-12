package com.loggym.domain.logic

import java.time.Duration
import java.time.Instant

/**
 * Cronômetro de descanso baseado em timestamp (seção 10, decisão técnica).
 * O instante final é persistido em milissegundos; o tempo restante e a exibição
 * em segundos são sempre recalculados a partir dessa única referência (RF-93, RF-94).
 */
data class RestTimer(
    val startedAt: Instant,
    val endsAt: Instant,
) {
    fun remainingMillis(now: Instant): Long =
        remainingMillis(endsAtMillis = endsAt.toEpochMilli(), nowMillis = now.toEpochMilli())

    fun remaining(now: Instant): Duration = Duration.ofMillis(remainingMillis(now))

    /**
     * Segundos restantes para exibição sincronizada entre rodapé e notificação (política de teto):
     * - Enquanto `remainingMillis > 0`, retorna `ceil(remainingMillis / 1000)` (`1..N`).
     * - Quando `remainingMillis == 0`, retorna `0` (concluído).
     */
    fun displayRemainingSeconds(now: Instant): Long =
        displayRemainingSeconds(endsAtMillis = endsAt.toEpochMilli(), nowMillis = now.toEpochMilli())

    /** RF-95: se o horário final já passou ou foi atingido, o descanso está concluído. */
    fun isFinished(now: Instant): Boolean =
        remainingMillis(endsAtMillis = endsAt.toEpochMilli(), nowMillis = now.toEpochMilli()) == 0L

    companion object {
        const val FINISHED_BANNER_DURATION_MILLIS = 5_000L

        /** RF-89: descanso zero não inicia cronômetro; normaliza em milissegundos para casar com Room/AlarmManager. */
        fun start(now: Instant, rest: Duration): RestTimer? {
            if (rest.isZero || rest.isNegative) return null
            val startedAt = Instant.ofEpochMilli(now.toEpochMilli())
            return RestTimer(startedAt = startedAt, endsAt = startedAt.plus(rest))
        }

        fun remainingMillis(endsAtMillis: Long, nowMillis: Long): Long =
            (endsAtMillis - nowMillis).coerceAtLeast(0L)

        fun displayRemainingSeconds(endsAtMillis: Long, nowMillis: Long): Long {
            val remaining = remainingMillis(endsAtMillis, nowMillis)
            if (remaining == 0L) return 0L
            return (remaining + 999L) / 1_000L
        }

        /**
         * Intervalo exato (em ms) até a próxima mudança visual do contador em segundos
         * ou até o encerramento do banner de conclusão (`+5s`), evitando drift de fase.
         */
        fun nextDisplayTickDelayMillis(
            endsAtMillis: Long,
            nowMillis: Long,
            finishedBannerMillis: Long = FINISHED_BANNER_DURATION_MILLIS,
        ): Long? {
            val remaining = endsAtMillis - nowMillis
            return if (remaining > 0L) {
                val mod = remaining % 1_000L
                if (mod == 0L) 1_000L else mod
            } else {
                val bannerRemaining = (endsAtMillis + finishedBannerMillis) - nowMillis
                if (bannerRemaining > 0L) bannerRemaining.coerceAtMost(1_000L) else null
            }
        }
    }
}
