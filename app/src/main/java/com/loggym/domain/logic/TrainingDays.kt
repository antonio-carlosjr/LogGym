package com.loggym.domain.logic

import com.loggym.domain.model.SessionSummary
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** S15: presença diária derivada de treinos concluídos. Parcial só quando todos os treinos do dia são parciais. */
enum class TrainingDayStatus { COMPLETE, PARTIAL }

/** S16: dia treinado com a cor da divisão principal e a intensidade (1–4) para o mapa e o calendário. */
data class TrainingDay(val status: TrainingDayStatus, val color: Int, val workoutName: String, val level: Int)

/** S15: regras puras de agrupamento por dia local, compartilhadas por histórico e estatísticas. */
object TrainingDays {
    fun dayOf(instant: Instant, zone: ZoneId): LocalDate = instant.atZone(zone).toLocalDate()

    fun statuses(sessions: List<SessionSummary>, zone: ZoneId): Map<LocalDate, TrainingDayStatus> =
        sessions.groupBy { dayOf(it.startedAt, zone) }.mapValues { (_, day) ->
            if (day.all { it.isPartial }) TrainingDayStatus.PARTIAL else TrainingDayStatus.COMPLETE
        }

    /**
     * S16: divisão principal do dia (maior volume; sem volume, mais séries; empate, a mais recente) e intensidade
     * 1–4 pelos quartis dos dias treinados ([levels]). Parcial fica no nível mínimo.
     */
    fun details(sessions: List<SessionSummary>, zone: ZoneId): Map<LocalDate, TrainingDay> {
        val byDay = sessions.groupBy { dayOf(it.startedAt, zone) }
        val load = byDay.mapValues { (_, day) -> DayLoad(day.mapNotNull { it.volumeKg }.takeIf { it.isNotEmpty() }?.sum(),
            day.sumOf { it.completedSetCount }) }
        val levels = levels(load)
        return byDay.mapValues { (date, day) ->
            val main = day.sortedWith(compareByDescending<SessionSummary> { it.volumeKg ?: -1.0 }
                .thenByDescending { it.completedSetCount }.thenByDescending { it.startedAt }).first()
            val partial = day.all { it.isPartial }
            TrainingDay(if (partial) TrainingDayStatus.PARTIAL else TrainingDayStatus.COMPLETE, main.workoutColor,
                main.workoutName, if (partial) 1 else levels.getValue(date))
        }
    }

    data class DayLoad(val volumeKg: Double?, val sets: Int)

    /**
     * Nível 1–4 de cada dia: dias com volume comparados entre si pelos quartis do volume; dias sem volume
     * (só tempo) pelos quartis das séries. Um único dia ou valores iguais ficam no nível máximo.
     */
    fun levels(load: Map<LocalDate, DayLoad>): Map<LocalDate, Int> {
        val (withVolume, withoutVolume) = load.entries.partition { it.value.volumeKg != null }
        fun rank(entries: List<Map.Entry<LocalDate, DayLoad>>, metric: (DayLoad) -> Double): Map<LocalDate, Int> {
            val values = entries.map { metric(it.value) }.sorted()
            if (values.isEmpty()) return emptyMap()
            val cuts = listOf(0.25, 0.5, 0.75).map { quantile(values, it) }
            return entries.associate { (date, day) ->
                val value = metric(day)
                date to if (values.first() == values.last()) 4 else (1 + cuts.count { value > it }).coerceIn(1, 4)
            }
        }
        return rank(withVolume) { it.volumeKg!! } + rank(withoutVolume) { it.sets.toDouble() }
    }

    private fun quantile(sorted: List<Double>, q: Double): Double {
        val position = q * (sorted.size - 1)
        val lower = sorted[position.toInt()]
        val upper = sorted[minOf(position.toInt() + 1, sorted.lastIndex)]
        return lower + (upper - lower) * (position - position.toInt())
    }

    fun inMonth(sessions: List<SessionSummary>, month: YearMonth, zone: ZoneId): List<SessionSummary> =
        sessions.filter { YearMonth.from(dayOf(it.startedAt, zone)) == month }

    fun onDay(sessions: List<SessionSummary>, day: LocalDate, zone: ZoneId): List<SessionSummary> =
        sessions.filter { dayOf(it.startedAt, zone) == day }

    /** Intervalo navegável: do mês do treino mais antigo até o mês atual (nunca meses futuros). */
    fun monthRange(sessions: List<SessionSummary>, today: LocalDate, zone: ZoneId): ClosedRange<YearMonth> {
        val current = YearMonth.from(today)
        val first = sessions.minOfOrNull { YearMonth.from(dayOf(it.startedAt, zone)) }?.coerceAtMost(current) ?: current
        return first..current
    }
}
