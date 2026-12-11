package com.loggym.data.rest

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.util.Log
import com.loggym.R
import com.loggym.domain.rest.RestSoundPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reproduz um aviso sonoro curto em `USAGE_NOTIFICATION` para respeitar
 * modo silencioso/não perturbe sem interromper permanentemente a música do usuário.
 */
@Singleton
class AndroidRestSoundPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
) : RestSoundPlayer {

    private val lock = Any()
    private var activePlayer: MediaPlayer? = null

    override fun playRestComplete() {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager != null) {
            val ringerMode = audioManager.ringerMode
            if (ringerMode == AudioManager.RINGER_MODE_SILENT || ringerMode == AudioManager.RINGER_MODE_VIBRATE) {
                return
            }
            if (audioManager.getStreamVolume(AudioManager.STREAM_NOTIFICATION) <= 0) {
                return
            }
        }

        synchronized(lock) {
            releaseLocked()
            runCatching {
                val afd = context.resources.openRawResourceFd(R.raw.rest_complete) ?: return
                val player = MediaPlayer()
                try {
                    player.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    afd.close()
                    player.setOnCompletionListener { mp ->
                        synchronized(lock) {
                            if (activePlayer === mp) activePlayer = null
                        }
                        runCatching { mp.release() }
                    }
                    player.setOnErrorListener { mp, _, _ ->
                        synchronized(lock) {
                            if (activePlayer === mp) activePlayer = null
                        }
                        runCatching { mp.release() }
                        true
                    }
                    player.prepare()
                    activePlayer = player
                    player.start()
                } catch (error: Throwable) {
                    runCatching { afd.close() }
                    runCatching { player.release() }
                    throw error
                }
            }.onFailure { error ->
                Log.w(TAG, "Falha ao reproduzir som de conclusão de descanso", error)
            }
        }
    }

    private fun releaseLocked() {
        activePlayer?.let { current ->
            runCatching {
                if (current.isPlaying) current.stop()
            }
            runCatching { current.release() }
            activePlayer = null
        }
    }

    private companion object {
        const val TAG = "AndroidRestSoundPlayer"
    }
}
