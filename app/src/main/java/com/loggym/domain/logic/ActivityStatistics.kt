package com.loggym.domain.logic

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Célula do mapa de frequência; [status] nulo = sem treino, [future] = dia ainda não chegou. */
data class ActivityCell(val date: LocalDate, val status: TrainingDayStatus?, val future: Boolean)

/** Resumo de frequência exibido nas Estatísticas. */
data class ActivitySummary(
    /** Colunas = semanas (segunda a domingo), da mais antiga à atual. */
    val weeks: List<List<ActivityCell>>,
    val thisWeekDays: Int,
    /** Semanas consecutivas com ao menos um dia treinado; a semana atual vazia não quebra a sequência. */
    val weekStreak: Int,
    /** Dias treinados por semana nas [AVERAGE_WEEKS] semanas completas anteriores à atual. */
    val averageDaysPerWeek: Double,
    val trainedDaysInGrid: Int,
)

/** Regras puras de frequência sobre os dias treinados (já agrupados no fuso local por [TrainingDays]). */
object ActivityStatistics {
    const val GRID_WEEKS = 17
    const val AVERAGE_WEEKS = 4

    fun weekStart(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun summary(days: Map<LocalDate, TrainingDayStatus>, today: LocalDate, gridWeeks: Int = GRID_WEEKS): ActivitySummary {
        val currentWeek = weekStart(today)
        val firstWeek = currentWeek.minusWeeks((gridWeeks - 1).toLong())
        val weeks = (0 until gridWeeks).map { w ->
            val start = firstWeek.plusWeeks(w.toLong())
            (0 until 7).map { d ->
                val date = start.plusDays(d.toLong())
                ActivityCell(date, days[date], date.isAfter(today))
            }
        }
        val trainedWeeks = days.keys.filter { !it.isAfter(today) }.map(::weekStart).toSet()
        var cursor = if (currentWeek in trainedWeeks) currentWeek else currentWeek.minusWeeks(1)
        var streak = 0
        while (cursor in trainedWeeks) { streak++; cursor = cursor.minusWeeks(1) }
        val averageFrom = currentWeek.minusWeeks(AVERAGE_WEEKS.toLong())
        val averageDays = days.keys.count { !it.isBefore(averageFrom) && it.isBefore(currentWeek) }
        return ActivitySummary(
            weeks = weeks,
            thisWeekDays = days.keys.count { !it.isBefore(currentWeek) && !it.isAfter(today) },
            weekStreak = streak,
            averageDaysPerWeek = averageDays.toDouble() / AVERAGE_WEEKS,
            trainedDaysInGrid = weeks.sumOf { week -> week.count { it.status != null } },
        )
    }
}
