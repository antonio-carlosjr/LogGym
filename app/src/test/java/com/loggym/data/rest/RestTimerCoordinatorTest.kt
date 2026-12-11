package com.loggym.data.rest

import com.loggym.FakeUserPreferences
import com.loggym.domain.logic.RestTimer
import com.loggym.domain.rest.ActiveRestTimer
import com.loggym.domain.rest.RestSoundPlayer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class RestTimerCoordinatorTest {

    private class MutableClock(var current: Instant = Instant.parse("2026-01-01T10:00:00Z")) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = current
        fun advanceSeconds(seconds: Long) { current = current.plusSeconds(seconds) }
    }

    private class FakeBridge : RestNotificationBridge {
        val started = mutableListOf<ActiveRestTimer>()
        val completed = mutableListOf<ActiveRestTimer>()
        var stopCount = 0
        var cancelCompletedCount = 0
        var permissionGranted = true

        override fun startOrUpdateOngoing(rest: ActiveRestTimer) { started.add(rest) }
        override fun stopOngoing() { stopCount++ }
        override fun showCompletedNotification(rest: ActiveRestTimer) { completed.add(rest) }
        override fun cancelCompletedNotification() { cancelCompletedCount++ }
        override fun hasNotificationPermission(): Boolean = permissionGranted
        override fun canPromptNotificationPermission(): Boolean = !permissionGranted
    }

    private class FakeSoundPlayer : RestSoundPlayer {
        var playCount = 0
        override fun playRestComplete() { playCount++ }
    }

    private class FakeVisibility(
        var foreground: Boolean = true,
        var interactive: Boolean = true,
    ) : AppVisibilityState {
        override fun isAppInForeground(): Boolean = foreground
        override fun isScreenInteractive(): Boolean = interactive
    }

    private fun createHarness(
        testScope: TestScope,
        clock: MutableClock = MutableClock(),
        preferences: FakeUserPreferences = FakeUserPreferences(),
        bridge: FakeBridge = FakeBridge(),
        sound: FakeSoundPlayer = FakeSoundPlayer(),
        visibility: FakeVisibility = FakeVisibility(),
    ): RestTimerCoordinator = RestTimerCoordinator(
        clock = clock,
        preferences = preferences,
        soundPlayer = sound,
        bridge = bridge,
        visibility = visibility,
        scope = testScope.backgroundScope,
    )

    @Test
    fun foregroundSessionCompletionPlaysSoundOnceAndEmitsUiFeedbackWithoutDuplicateNotification() = runTest {
        val clock = MutableClock()
        val bridge = FakeBridge()
        val sound = FakeSoundPlayer()
        val visibility = FakeVisibility(foreground = true, interactive = true)
        val coordinator = createHarness(this, clock = clock, bridge = bridge, sound = sound, visibility = visibility)
        coordinator.onSessionScreenVisibilityChanged(true)
        advanceUntilIdle()

        val timer = RestTimer.start(clock.instant(), Duration.ofSeconds(60))!!
        coordinator.onRestStarted(1L, "Treino A", "Supino reto", timer)
        assertEquals(1, bridge.started.size)
        assertEquals("Supino reto", bridge.started.single().exerciseName)

        clock.advanceSeconds(60)
        // Dispara múltiplos gatilhos (serviço + alarme + ticker) para o mesmo descanso.
        coordinator.onTimerDueSuspend(1L, timer.endsAt.toEpochMilli())
        coordinator.onTimerDueSuspend(1L, timer.endsAt.toEpochMilli())
        coordinator.onRestObserved(1L, "Treino A", timer)
        advanceUntilIdle()

        assertEquals(1, sound.playCount)
        assertTrue(bridge.completed.isEmpty())
        assertEquals(1, bridge.stopCount)
        val event = coordinator.pendingCompletionFeedback.value
        assertNotNull(event)
        assertEquals("Supino reto", event!!.exerciseName)
        coordinator.consumeCompletionFeedback(event.key)
        assertNull(coordinator.pendingCompletionFeedback.value)
    }

    @Test
    fun backgroundCompletionPostsNotificationWithExerciseAndPlaysSoundOnce() = runTest {
        val clock = MutableClock()
        val bridge = FakeBridge()
        val sound = FakeSoundPlayer()
        val visibility = FakeVisibility(foreground = false, interactive = true)
        val coordinator = createHarness(this, clock = clock, bridge = bridge, sound = sound, visibility = visibility)
        coordinator.onSessionScreenVisibilityChanged(false)
        advanceUntilIdle()

        val timer = RestTimer.start(clock.instant(), Duration.ofSeconds(45))!!
        coordinator.onRestStarted(2L, "Treino B", "Agachamento livre", timer)

        clock.advanceSeconds(45)
        coordinator.onTimerDueSuspend(2L, timer.endsAt.toEpochMilli())
        coordinator.onTimerDueSuspend(2L, timer.endsAt.toEpochMilli())
        advanceUntilIdle()

        assertEquals(1, sound.playCount)
        assertEquals(1, bridge.completed.size)
        assertEquals("Agachamento livre", bridge.completed.single().exerciseName)
        assertNull(coordinator.pendingCompletionFeedback.value)

        // Retornar à tela de sessão limpa a notificação de conclusão e não dispara novamente.
        visibility.foreground = true
        coordinator.onSessionScreenVisibilityChanged(true)
        coordinator.onRestObserved(2L, "Treino B", timer)
        advanceUntilIdle()

        assertEquals(1, sound.playCount)
        assertEquals(1, bridge.completed.size)
        assertTrue(bridge.cancelCompletedCount >= 2)
    }

    @Test
    fun lockedScreenCompletionPostsNotificationAndPlaysSoundOnce() = runTest {
        val clock = MutableClock()
        val bridge = FakeBridge()
        val sound = FakeSoundPlayer()
        val visibility = FakeVisibility(foreground = true, interactive = false)
        val coordinator = createHarness(this, clock = clock, bridge = bridge, sound = sound, visibility = visibility)
        coordinator.onSessionScreenVisibilityChanged(true)
        advanceUntilIdle()

        val timer = RestTimer.start(clock.instant(), Duration.ofSeconds(30))!!
        coordinator.onRestStarted(3L, "Treino C", "Remada curvada", timer)

        clock.advanceSeconds(30)
        coordinator.onTimerDueSuspend(3L, timer.endsAt.toEpochMilli())
        advanceUntilIdle()

        assertEquals(1, sound.playCount)
        assertEquals(1, bridge.completed.size)
        assertEquals("Remada curvada", bridge.completed.single().exerciseName)
    }

    @Test
    fun manualSkipStopsOngoingAndNeverPlaysSoundOrPostsCompletion() = runTest {
        val clock = MutableClock()
        val bridge = FakeBridge()
        val sound = FakeSoundPlayer()
        val visibility = FakeVisibility(foreground = false, interactive = true)
        val coordinator = createHarness(this, clock = clock, bridge = bridge, sound = sound, visibility = visibility)
        advanceUntilIdle()

        val timer = RestTimer.start(clock.instant(), Duration.ofSeconds(60))!!
        coordinator.onRestStarted(4L, "Treino A", "Supino", timer)

        clock.advanceSeconds(15)
        coordinator.onRestCleared(4L)
        assertNull(coordinator.activeRest.value)
        assertEquals(1, bridge.stopCount)

        // Mesmo que um alarme atrasado chegue no horário antigo, nada dispara.
        clock.advanceSeconds(45)
        coordinator.onTimerDueSuspend(4L, timer.endsAt.toEpochMilli())
        advanceUntilIdle()

        assertEquals(0, sound.playCount)
        assertTrue(bridge.completed.isEmpty())
        assertNull(coordinator.pendingCompletionFeedback.value)
    }

    @Test
    fun swipeAwayFromRecentsCancelsTrackingAndDoesNotFireLater() = runTest {
        val clock = MutableClock()
        val bridge = FakeBridge()
        val sound = FakeSoundPlayer()
        val visibility = FakeVisibility(foreground = false, interactive = true)
        val coordinator = createHarness(this, clock = clock, bridge = bridge, sound = sound, visibility = visibility)
        advanceUntilIdle()

        val timer = RestTimer.start(clock.instant(), Duration.ofSeconds(60))!!
        coordinator.onRestStarted(5L, "Treino A", "Supino", timer)
        coordinator.onTaskRemoved()

        clock.advanceSeconds(120)
        coordinator.onTimerDueSuspend(5L, timer.endsAt.toEpochMilli())
        coordinator.onRestObserved(5L, "Treino A", timer)
        advanceUntilIdle()

        assertEquals(0, sound.playCount)
        assertTrue(bridge.completed.isEmpty())
        assertNull(coordinator.pendingCompletionFeedback.value)
    }

    @Test
    fun restSoundPreferenceControlsPlaybackInForegroundAndBackground() = runTest {
        val clock = MutableClock()
        val preferences = FakeUserPreferences()
        val bridge = FakeBridge()
        val sound = FakeSoundPlayer()
        val visibility = FakeVisibility(foreground = false, interactive = true)
        val coordinator = createHarness(this, clock = clock, preferences = preferences, bridge = bridge, sound = sound, visibility = visibility)
        advanceUntilIdle()

        // Desabilita som nas configurações.
        preferences.setRestSoundEnabled(false)
        advanceUntilIdle()

        val firstTimer = RestTimer.start(clock.instant(), Duration.ofSeconds(30))!!
        coordinator.onRestStarted(6L, "Treino A", "Rosca direta", firstTimer)
        clock.advanceSeconds(30)
        coordinator.onTimerDueSuspend(6L, firstTimer.endsAt.toEpochMilli())
        advanceUntilIdle()

        assertEquals(0, sound.playCount)
        assertEquals(1, bridge.completed.size)

        // Reabilita som e conclui novo descanso em primeiro plano.
        preferences.setRestSoundEnabled(true)
        visibility.foreground = true
        coordinator.onSessionScreenVisibilityChanged(true)
        advanceUntilIdle()

        val secondTimer = RestTimer.start(clock.instant(), Duration.ofSeconds(30))!!
        coordinator.onRestStarted(6L, "Treino A", "Tríceps corda", secondTimer)
        clock.advanceSeconds(30)
        coordinator.onTimerDueSuspend(6L, secondTimer.endsAt.toEpochMilli())
        advanceUntilIdle()

        assertEquals(1, sound.playCount)
        assertNotNull(coordinator.pendingCompletionFeedback.value)
    }

    @Test
    fun returningToSessionBeforeCompletionTransitionsCleanlyToForegroundFeedback() = runTest {
        val clock = MutableClock()
        val bridge = FakeBridge()
        val sound = FakeSoundPlayer()
        val visibility = FakeVisibility(foreground = false, interactive = true)
        val coordinator = createHarness(this, clock = clock, bridge = bridge, sound = sound, visibility = visibility)
        advanceUntilIdle()

        val timer = RestTimer.start(clock.instant(), Duration.ofSeconds(60))!!
        coordinator.onRestStarted(7L, "Treino A", "Leg press", timer)

        // Usuário retorna ao app faltando 20s.
        clock.advanceSeconds(40)
        visibility.foreground = true
        coordinator.onSessionScreenVisibilityChanged(true)
        coordinator.onRestObserved(7L, "Treino A", timer)
        advanceUntilIdle()
        assertEquals(0, sound.playCount)
        assertTrue(bridge.completed.isEmpty())

        // Descanso termina com a tela aberta.
        clock.advanceSeconds(20)
        coordinator.onTimerDueSuspend(7L, timer.endsAt.toEpochMilli())
        advanceUntilIdle()

        assertEquals(1, sound.playCount)
        assertTrue(bridge.completed.isEmpty())
        assertNotNull(coordinator.pendingCompletionFeedback.value)
    }

    @Test
    fun replacingRestIgnoresPreviousTimerKey() = runTest {
        val clock = MutableClock()
        val bridge = FakeBridge()
        val sound = FakeSoundPlayer()
        val visibility = FakeVisibility(foreground = true, interactive = true)
        val coordinator = createHarness(this, clock = clock, bridge = bridge, sound = sound, visibility = visibility)
        coordinator.onSessionScreenVisibilityChanged(true)
        advanceUntilIdle()

        val first = RestTimer.start(clock.instant(), Duration.ofSeconds(30))!!
        coordinator.onRestStarted(8L, "Treino A", "Supino", first)

        clock.advanceSeconds(10)
        val second = RestTimer.start(clock.instant(), Duration.ofSeconds(60))!!
        coordinator.onRestStarted(8L, "Treino A", "Crucifixo", second)

        // Chega o horário do primeiro descanso: deve ser ignorado.
        clock.advanceSeconds(20)
        coordinator.onTimerDueSuspend(8L, first.endsAt.toEpochMilli())
        advanceUntilIdle()
        assertEquals(0, sound.playCount)
        assertNull(coordinator.pendingCompletionFeedback.value)

        // Chega o horário do segundo descanso: conclui normalmente uma única vez.
        clock.advanceSeconds(40)
        coordinator.onTimerDueSuspend(8L, second.endsAt.toEpochMilli())
        advanceUntilIdle()
        assertEquals(1, sound.playCount)
        assertEquals("Crucifixo", coordinator.pendingCompletionFeedback.value?.exerciseName)
    }
}
