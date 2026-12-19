package com.loggym.domain.logic

import com.loggym.domain.model.SessionSummary
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** S15: presença diária derivada de treinos concluídos. Parcial só quando todos os treinos do dia são parciais. */
enum class TrainingDayStatus { COMPLETE, PARTIAL }

/** S15: regras puras de agrupamento por dia local, compartilhadas por histórico e estatísticas. */
object TrainingDays {
    fun dayOf(instant: Instant, zone: ZoneId): LocalDate = instant.atZone(zone).toLocalDate()

    fun statuses(sessions: List<SessionSummary>, zone: ZoneId): Map<LocalDate, TrainingDayStatus> =
        sessions.groupBy { dayOf(it.startedAt, zone) }.mapValues { (_, day) ->
            if (day.all { it.isPartial }) TrainingDayStatus.PARTIAL else TrainingDayStatus.COMPLETE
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
