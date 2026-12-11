package com.loggym.data.rest

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.loggym.domain.rest.RestTimerController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Recebe o despertar agendado via AlarmManager para concluir o descanso no horário esperado
 * mesmo com a tela bloqueada, delegando ao [RestTimerCoordinator] idempotente.
 */
@AndroidEntryPoint
class RestTimerAlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var controller: RestTimerController

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REST_DUE) return
        val sessionId = intent.getLongExtra(EXTRA_SESSION_ID, -1L)
        val endsAtMillis = intent.getLongExtra(EXTRA_ENDS_AT, -1L)
        if (sessionId <= 0L || endsAtMillis <= 0L) return

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                controller.onTimerDueSuspend(sessionId, endsAtMillis)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val ACTION_REST_DUE = "com.loggym.action.REST_DUE"
        private const val EXTRA_SESSION_ID = "session_id"
        private const val EXTRA_ENDS_AT = "ends_at"

        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        fun alarmIntent(context: Context, sessionId: Long, endsAtMillis: Long): Intent =
            Intent(context, RestTimerAlarmReceiver::class.java).apply {
                action = ACTION_REST_DUE
                putExtra(EXTRA_SESSION_ID, sessionId)
                putExtra(EXTRA_ENDS_AT, endsAtMillis)
            }
    }
}
