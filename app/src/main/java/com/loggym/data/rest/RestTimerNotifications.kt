package com.loggym.data.rest

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.loggym.MainActivity
import com.loggym.R
import com.loggym.domain.rest.ActiveRestTimer

internal object RestTimerNotifications {
    const val CHANNEL_ONGOING_ID = "rest_timer_ongoing"
    const val CHANNEL_FINISHED_ID = "rest_timer_finished"

    const val NOTIFICATION_ONGOING_ID = 4101
    const val NOTIFICATION_FINISHED_ID = 4102

    const val REQUEST_OPEN_SESSION_ONGOING = 4201
    const val REQUEST_OPEN_SESSION_FINISHED = 4202
    const val REQUEST_SKIP_REST = 4203
    const val REQUEST_ALARM_DUE = 4204

    private const val EXPIRED_FALLBACK_TIMEOUT_MILLIS = 1_000L

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING_ID,
            context.getString(R.string.rest_channel_ongoing_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.rest_channel_ongoing_description)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

        // Canal silencioso: o aviso sonoro é controlado centralmente pelo RestSoundPlayer
        // em fluxo de mídia para respeitar a preferência do usuário sem duplicação.
        val finishedChannel = NotificationChannel(
            CHANNEL_FINISHED_ID,
            context.getString(R.string.rest_channel_finished_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.rest_channel_finished_description)
            setSound(null, null)
            enableVibration(true)
            setShowBadge(true)
        }

        manager.createNotificationChannel(ongoingChannel)
        manager.createNotificationChannel(finishedChannel)
    }

    fun buildOngoingNotification(
        context: Context,
        rest: ActiveRestTimer,
        nowMillis: Long = System.currentTimeMillis(),
    ): Notification {
        ensureChannels(context)
        val contentText = if (!rest.exerciseName.isNullOrBlank()) {
            context.getString(R.string.rest_notification_ongoing_exercise, rest.exerciseName, rest.workoutName)
        } else {
            rest.workoutName
        }

        val skipIntent = RestTimerService.skipIntent(context, rest.sessionId)
        val skipPendingIntent = PendingIntent.getService(
            context,
            REQUEST_SKIP_REST,
            skipIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val remainingMillis = (rest.endsAtMillis - nowMillis).coerceAtLeast(0L)
        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING_ID)
            .setSmallIcon(R.drawable.ic_notification_loggym)
            .setContentTitle(context.getString(R.string.rest_notification_ongoing_title))
            .setContentText(contentText)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openSessionPendingIntent(context, REQUEST_OPEN_SESSION_ONGOING))
            .addAction(
                0,
                context.getString(R.string.rest_notification_ongoing_skip),
                skipPendingIntent,
            )

        if (remainingMillis > 0L) {
            // Mantém o chronometer alinhado ao restante positivo e define timeout de segurança
            // no NotificationManager para impedir contagem negativa caso o processo atrase.
            builder
                .setWhen(nowMillis + remainingMillis)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setTimeoutAfter(remainingMillis)
        } else {
            // Nunca inicia um chronometer regressivo com instante vencido (evita exibir -00:01).
            builder
                .setShowWhen(false)
                .setUsesChronometer(false)
                .setTimeoutAfter(EXPIRED_FALLBACK_TIMEOUT_MILLIS)
        }

        return builder.build()
    }

    fun buildFinishedNotification(context: Context, rest: ActiveRestTimer): Notification {
        ensureChannels(context)
        val contentText = if (!rest.exerciseName.isNullOrBlank()) {
            context.getString(R.string.rest_notification_finished_exercise, rest.exerciseName)
        } else {
            context.getString(R.string.rest_notification_finished_generic)
        }

        return NotificationCompat.Builder(context, CHANNEL_FINISHED_ID)
            .setSmallIcon(R.drawable.ic_notification_loggym)
            .setContentTitle(context.getString(R.string.rest_notification_finished_title))
            .setContentText(contentText)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openSessionPendingIntent(context, REQUEST_OPEN_SESSION_FINISHED))
            .build()
    }

    private fun openSessionPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_SESSION, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
