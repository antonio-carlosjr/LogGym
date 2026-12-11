package com.loggym.data.rest

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.loggym.domain.repository.SessionRepository
import com.loggym.domain.rest.ActiveRestTimer
import com.loggym.domain.rest.RestTimerController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

/**
 * Serviço em primeiro plano que mantém o acompanhamento do descanso ativo enquanto o app
 * está em uso ou em segundo plano, encerrando imediatamente se o usuário remover o app dos Recentes.
 */
@AndroidEntryPoint
class RestTimerService : Service() {

    @Inject lateinit var controller: RestTimerController
    @Inject lateinit var sessionRepository: SessionRepository
    @Inject lateinit var clock: Clock

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var countdownJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SKIP -> {
                val sessionId = intent.getLongExtra(EXTRA_SESSION_ID, -1L)
                countdownJob?.cancel()
                serviceScope.launch {
                    if (sessionId > 0L) {
                        runCatching { sessionRepository.skipRest(sessionId) }
                    } else {
                        controller.onRestCleared(null)
                    }
                    stopSelfSafely()
                }
                return START_NOT_STICKY
            }

            ACTION_STOP -> {
                countdownJob?.cancel()
                stopSelfSafely()
                return START_NOT_STICKY
            }

            ACTION_START_OR_UPDATE -> {
                val rest = intent.toActiveRestTimer() ?: controller.activeRest.value
                if (rest == null || rest.endsAtMillis <= clock.millis()) {
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                promoteToForeground(rest)
                scheduleCountdown(rest)
                return START_NOT_STICKY
            }

            else -> {
                val rest = controller.activeRest.value
                if (rest == null || rest.endsAtMillis <= clock.millis()) {
                    stopSelfSafely()
                } else {
                    promoteToForeground(rest)
                    scheduleCountdown(rest)
                }
                return START_NOT_STICKY
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        countdownJob?.cancel()
        controller.onTaskRemoved()
        stopSelfSafely()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        countdownJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun promoteToForeground(rest: ActiveRestTimer) {
        val notification = RestTimerNotifications.buildOngoingNotification(this, rest)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            RestTimerNotifications.NOTIFICATION_ONGOING_ID,
            notification,
            fgsType,
        )
    }

    private fun scheduleCountdown(rest: ActiveRestTimer) {
        countdownJob?.cancel()
        countdownJob = serviceScope.launch {
            while (true) {
                val remaining = rest.endsAtMillis - clock.millis()
                if (remaining <= 0L) break
                delay(remaining.coerceAtMost(MAX_DELAY_STEP_MILLIS))
            }
            controller.onTimerDueSuspend(rest.sessionId, rest.endsAtMillis)
            if (controller.activeRest.value?.key != rest.key) {
                stopSelfSafely()
            }
        }
    }

    private fun stopSelfSafely() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun Intent.toActiveRestTimer(): ActiveRestTimer? {
        val sessionId = getLongExtra(EXTRA_SESSION_ID, -1L)
        val startedAt = getLongExtra(EXTRA_STARTED_AT, -1L)
        val endsAt = getLongExtra(EXTRA_ENDS_AT, -1L)
        val workoutName = getStringExtra(EXTRA_WORKOUT_NAME) ?: return null
        if (sessionId <= 0L || startedAt < 0L || endsAt <= 0L) return null
        return ActiveRestTimer(
            sessionId = sessionId,
            workoutName = workoutName,
            exerciseName = getStringExtra(EXTRA_EXERCISE_NAME),
            startedAtMillis = startedAt,
            endsAtMillis = endsAt,
        )
    }

    companion object {
        private const val ACTION_START_OR_UPDATE = "com.loggym.action.REST_START_OR_UPDATE"
        private const val ACTION_SKIP = "com.loggym.action.REST_SKIP"
        private const val ACTION_STOP = "com.loggym.action.REST_STOP"

        private const val EXTRA_SESSION_ID = "session_id"
        private const val EXTRA_WORKOUT_NAME = "workout_name"
        private const val EXTRA_EXERCISE_NAME = "exercise_name"
        private const val EXTRA_STARTED_AT = "started_at"
        private const val EXTRA_ENDS_AT = "ends_at"

        private const val MAX_DELAY_STEP_MILLIS = 15_000L

        fun startOrUpdateIntent(context: Context, rest: ActiveRestTimer): Intent =
            Intent(context, RestTimerService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_SESSION_ID, rest.sessionId)
                putExtra(EXTRA_WORKOUT_NAME, rest.workoutName)
                putExtra(EXTRA_EXERCISE_NAME, rest.exerciseName)
                putExtra(EXTRA_STARTED_AT, rest.startedAtMillis)
                putExtra(EXTRA_ENDS_AT, rest.endsAtMillis)
            }

        fun skipIntent(context: Context, sessionId: Long): Intent =
            Intent(context, RestTimerService::class.java).apply {
                action = ACTION_SKIP
                putExtra(EXTRA_SESSION_ID, sessionId)
            }

        fun stopIntent(context: Context): Intent =
            Intent(context, RestTimerService::class.java).apply {
                action = ACTION_STOP
            }
    }
}
