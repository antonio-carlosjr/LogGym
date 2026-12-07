package com.loggym.ui.util

import java.time.Instant
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())

fun Instant.formatTime(): String = timeFormatter.format(this)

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
    val time = DateTimeFormatter.ofPattern("HH:mm").format(startedLocal)
    return when (startedDate) {
        today -> DraftStartDisplay.Today(time)
        today.minusDays(1) -> DraftStartDisplay.Yesterday(time)
        else -> {
            val datePattern = if (startedDate.year == today.year) "dd/MM" else "dd/MM/yyyy"
            DraftStartDisplay.OnDate(DateTimeFormatter.ofPattern(datePattern).format(startedLocal), time)
        }
    }
}

fun Instant.formatSessionDate(zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(zone).format(this)

fun sessionDurationSeconds(startedAt: Instant, finishedAt: Instant?): Long? =
    finishedAt?.let { Duration.between(startedAt, it).takeUnless { duration -> duration.isNegative }?.seconds }
