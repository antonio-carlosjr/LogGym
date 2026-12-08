package com.loggym.ui.util

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DAY_MONTH_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM")
private val DAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val DATE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

sealed interface DraftStartDisplay {
    data class Today(val time: String) : DraftStartDisplay
    data class Yesterday(val time: String) : DraftStartDisplay
    data class OnDate(val date: String, val time: String) : DraftStartDisplay
}

/**
 * Classifica o horário de início de um rascunho em relação ao dia local de [now]:
 * - mesmo dia: apenas `HH:mm`
 * - dia anterior: "ontem" + `HH:mm`
 * - demais dias: `dd/MM` (mesmo ano) ou `dd/MM/yyyy` (outro ano) + `HH:mm`.
 */
fun Instant.draftStartDisplay(
    now: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
): DraftStartDisplay {
    val startedLocal = atZone(zone)
    val today = now.atZone(zone).toLocalDate()
    val startedDate = startedLocal.toLocalDate()
    val time = TIME_FORMATTER.format(startedLocal)
    return when (startedDate) {
        today -> DraftStartDisplay.Today(time)
        today.minusDays(1) -> DraftStartDisplay.Yesterday(time)
        else -> {
            val dateFormatter = if (startedDate.year == today.year) DAY_MONTH_FORMATTER else DAY_FORMATTER
            DraftStartDisplay.OnDate(dateFormatter.format(startedLocal), time)
        }
    }
}

fun Instant.formatDay(zone: ZoneId = ZoneId.systemDefault()): String =
    DAY_FORMATTER.withZone(zone).format(this)

fun Instant.formatSessionDate(zone: ZoneId = ZoneId.systemDefault()): String =
    DATE_TIME_FORMATTER.withZone(zone).format(this)

fun sessionDurationSeconds(startedAt: Instant, finishedAt: Instant?): Long? =
    finishedAt?.let { Duration.between(startedAt, it).takeUnless { duration -> duration.isNegative }?.seconds }
