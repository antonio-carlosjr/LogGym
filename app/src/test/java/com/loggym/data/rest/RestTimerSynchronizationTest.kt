package com.loggym.data.rest

import com.loggym.domain.logic.RestTimer
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

/**
 * Garante correspondência exata entre o contador do rodapé ([RestTimer.displayRemainingSeconds])
 * e o Chronometer regressivo da notificação 4101 ([RestTimerNotifications.chronometerWhenMillis])
 * em todas as APIs suportadas (API 26–33 e API 34–37) para múltiplas durações.
 */
class RestTimerSynchronizationTest {

    private val baseStart = Instant.parse("2026-01-01T10:00:00.350Z")

    @Test
    fun footerAndNotificationCountdownMatchExactlyAcrossDurationsAndApis() {
        val durations = listOf(5L, 10L, 30L, 60L, 180L)

        for (durationSeconds in durations) {
            val timer = RestTimer.start(baseStart, Duration.ofSeconds(durationSeconds))!!
            val startedAtMillis = timer.startedAt.toEpochMilli()
            val endsAtMillis = timer.endsAt.toEpochMilli()
            val initialRemaining = RestTimer.remainingMillis(endsAtMillis, startedAtMillis)
            val initialWhenApi34 = RestTimerNotifications.chronometerWhenMillis(
                nowMillis = startedAtMillis,
                remainingMillis = initialRemaining,
                sdkInt = 34,
            )
            val initialWhenLegacy = RestTimerNotifications.chronometerWhenMillis(
                nowMillis = startedAtMillis,
                remainingMillis = initialRemaining,
                sdkInt = 33,
            )

            // Verifica cada segundo inteiro e pontos intermediários (incluindo +999ms) da contagem regressiva.
            for (elapsedSeconds in 0L until durationSeconds) {
                val expectedSeconds = durationSeconds - elapsedSeconds
                for (subMillis in listOf(0L, 1L, 250L, 500L, 750L, 998L, 999L)) {
                    val nowMillis = startedAtMillis + elapsedSeconds * 1_000L + subMillis
                    val footerSeconds = RestTimer.displayRemainingSeconds(endsAtMillis, nowMillis)
                    val api34Seconds = RestTimerNotifications.simulateChronometerCountdownSecondsApi34(
                        whenMillis = initialWhenApi34,
                        nowMillis = nowMillis,
                    )
                    val legacySeconds = RestTimerNotifications.simulateChronometerCountdownSecondsLegacy(
                        whenMillis = initialWhenLegacy,
                        nowMillis = nowMillis,
                    )

                    assertEquals(
                        "footer duration=${durationSeconds}s elapsed=${elapsedSeconds}s+${subMillis}ms",
                        expectedSeconds,
                        footerSeconds,
                    )
                    assertEquals(
                        "notification(API34+) duration=${durationSeconds}s elapsed=${elapsedSeconds}s+${subMillis}ms",
                        footerSeconds,
                        api34Seconds,
                    )
                    assertEquals(
                        "notification(API26-33) duration=${durationSeconds}s elapsed=${elapsedSeconds}s+${subMillis}ms",
                        footerSeconds,
                        legacySeconds,
                    )
                }
            }

            // No instante exato de conclusão e em eventual latência de remoção do SO (até +998 ms),
            // ambos marcam 0 e a notificação nunca exibe valor negativo (-00:01).
            for (postExpiryMillis in listOf(0L, 10L, 250L, 500L, 998L)) {
                val nowMillis = endsAtMillis + postExpiryMillis
                assertEquals(0L, RestTimer.displayRemainingSeconds(endsAtMillis, nowMillis))
                assertEquals(
                    0L,
                    RestTimerNotifications.simulateChronometerCountdownSecondsApi34(initialWhenApi34, nowMillis),
                )
                assertEquals(
                    0L,
                    RestTimerNotifications.simulateChronometerCountdownSecondsLegacy(initialWhenLegacy, nowMillis),
                )
            }
        }
    }

    @Test
    fun rebuildingNotificationAfterBackgroundOrUnlockKeepsIdenticalWhenAndDisplayedSecond() {
        val timer = RestTimer.start(baseStart, Duration.ofSeconds(30))!!
        val startedAtMillis = timer.startedAt.toEpochMilli()
        val endsAtMillis = timer.endsAt.toEpochMilli()
        val expectedWhenApi34 = endsAtMillis + RestTimerNotifications.CHRONOMETER_CEIL_ALIGNMENT_API34_MILLIS
        val expectedWhenLegacy = endsAtMillis + RestTimerNotifications.CHRONOMETER_CEIL_ALIGNMENT_LEGACY_MILLIS

        for (elapsedMillis in listOf(0L, 123L, 1_000L, 9_999L, 10_000L, 15_432L, 29_000L, 29_999L)) {
            val nowMillis = startedAtMillis + elapsedMillis
            val remainingMillis = RestTimer.remainingMillis(endsAtMillis, nowMillis)
            val rebuiltWhenApi34 = RestTimerNotifications.chronometerWhenMillis(nowMillis, remainingMillis, sdkInt = 34)
            val rebuiltWhenLegacy = RestTimerNotifications.chronometerWhenMillis(nowMillis, remainingMillis, sdkInt = 33)

            assertEquals(expectedWhenApi34, rebuiltWhenApi34)
            assertEquals(expectedWhenLegacy, rebuiltWhenLegacy)

            val footer = RestTimer.displayRemainingSeconds(endsAtMillis, nowMillis)
            assertEquals(
                footer,
                RestTimerNotifications.simulateChronometerCountdownSecondsApi34(rebuiltWhenApi34, nowMillis),
            )
            assertEquals(
                footer,
                RestTimerNotifications.simulateChronometerCountdownSecondsLegacy(rebuiltWhenLegacy, nowMillis),
            )
        }
    }
}
