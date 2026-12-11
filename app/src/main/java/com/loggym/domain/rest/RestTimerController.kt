package com.loggym.domain.rest

import com.loggym.domain.logic.RestTimer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class RestTimerKey(
    val sessionId: Long,
    val endsAtMillis: Long,
)

data class ActiveRestTimer(
    val sessionId: Long,
    val workoutName: String,
    val exerciseName: String?,
    val startedAtMillis: Long,
    val endsAtMillis: Long,
) {
    val key: RestTimerKey get() = RestTimerKey(sessionId, endsAtMillis)
}

data class RestCompletionEvent(
    val sessionId: Long,
    val endsAtMillis: Long,
    val exerciseName: String?,
) {
    val key: RestTimerKey get() = RestTimerKey(sessionId, endsAtMillis)
}

/**
 * Coordena o ciclo de vida do temporizador de descanso entre UI, serviço em segundo plano,
 * notificações e aviso sonoro, garantindo disparo único por descanso concluído.
 */
interface RestTimerController {
    val activeRest: StateFlow<ActiveRestTimer?>
    val pendingCompletionFeedback: StateFlow<RestCompletionEvent?>

    fun onRestStarted(
        sessionId: Long,
        workoutName: String,
        exerciseName: String?,
        restTimer: RestTimer,
    )

    fun onRestObserved(
        sessionId: Long,
        workoutName: String,
        restTimer: RestTimer?,
    )

    fun onRestCleared(sessionId: Long? = null)

    fun onSessionScreenVisibilityChanged(visible: Boolean)

    fun onTimerDue(sessionId: Long, endsAtMillis: Long)

    suspend fun onTimerDueSuspend(sessionId: Long, endsAtMillis: Long)

    fun onTaskRemoved()

    fun consumeCompletionFeedback(key: RestTimerKey)

    fun shouldRequestNotificationPermission(): Boolean

    fun onNotificationPermissionRequested()
}

object NoOpRestTimerController : RestTimerController {
    override val activeRest: StateFlow<ActiveRestTimer?> = MutableStateFlow(null)
    override val pendingCompletionFeedback: StateFlow<RestCompletionEvent?> = MutableStateFlow(null)

    override fun onRestStarted(sessionId: Long, workoutName: String, exerciseName: String?, restTimer: RestTimer) = Unit
    override fun onRestObserved(sessionId: Long, workoutName: String, restTimer: RestTimer?) = Unit
    override fun onRestCleared(sessionId: Long?) = Unit
    override fun onSessionScreenVisibilityChanged(visible: Boolean) = Unit
    override fun onTimerDue(sessionId: Long, endsAtMillis: Long) = Unit
    override suspend fun onTimerDueSuspend(sessionId: Long, endsAtMillis: Long) = Unit
    override fun onTaskRemoved() = Unit
    override fun consumeCompletionFeedback(key: RestTimerKey) = Unit
    override fun shouldRequestNotificationPermission(): Boolean = false
    override fun onNotificationPermissionRequested() = Unit
}
