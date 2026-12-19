package com.loggym.data.rest

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.util.Log
import com.loggym.R
import com.loggym.domain.rest.RestSoundPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

internal interface RestAudioGateway {
    fun isMediaAudible(): Boolean
    fun requestTransientDuckFocus(
        attributes: AudioAttributes,
        onFocusChange: (Int) -> Unit,
    ): Any?
    fun abandonFocus(token: Any)
}

internal interface RestAudioClip {
    fun start(onComplete: () -> Unit, onError: () -> Unit)
    fun stopAndRelease()
}

internal fun interface RestAudioClipFactory {
    fun createPrepared(attributes: AudioAttributes, sound: Int): RestAudioClip?
}

/**
 * Reproduz um aviso sonoro curto no fluxo de mídia (`USAGE_MEDIA`) com foco de áudio
 * temporário com ducking (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`).
 *
 * Com isso:
 * - respeita o volume de mídia do usuário (incluindo mudo/zero), mesmo com o aparelho no modo silencioso;
 * - reduz temporariamente o volume de músicas em andamento sem pausá-las;
 * - solicita foco apenas durante a reprodução do sinal e o libera imediatamente ao término.
 */
@Singleton
class AndroidRestSoundPlayer internal constructor(
    private val audioGateway: RestAudioGateway,
    private val clipFactory: RestAudioClipFactory,
    private val audioAttributesProvider: () -> AudioAttributes = ::createRestAudioAttributes,
) : RestSoundPlayer {

    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(
        audioGateway = AndroidRestAudioGateway(context),
        clipFactory = MediaPlayerRestAudioClipFactory(context),
    )

    private val lock = Any()
    private var activeClip: RestAudioClip? = null
    private var activeFocusToken: Any? = null

    override fun playRestComplete() = play(R.raw.rest_complete)

    override fun playWorkoutComplete() = play(R.raw.workout_complete)

    private fun play(sound: Int) {
        if (!audioGateway.isMediaAudible()) {
            return
        }

        val attributes = audioAttributesProvider()
        val previous = synchronized(lock) { detachActiveLocked() }
        cleanup(previous)

        val clip = runCatching { clipFactory.createPrepared(attributes, sound) }
            .onFailure { error ->
                Log.w(TAG, "Falha ao preparar som de conclusão de descanso", error)
            }
            .getOrNull() ?: return

        val focusToken = runCatching {
            audioGateway.requestTransientDuckFocus(attributes) { focusChange ->
                if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
                    focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                ) {
                    val interrupted = synchronized(lock) {
                        if (activeClip === clip) detachActiveLocked() else null
                    }
                    cleanup(interrupted)
                }
            }
        }.onFailure { error ->
            Log.w(TAG, "Falha ao solicitar foco de áudio para som de conclusão de descanso", error)
        }.getOrNull()

        if (focusToken == null) {
            runCatching { clip.stopAndRelease() }
            return
        }

        val replaced = synchronized(lock) {
            val prev = detachActiveLocked()
            activeClip = clip
            activeFocusToken = focusToken
            prev
        }
        cleanup(replaced)

        val started = runCatching {
            clip.start(
                onComplete = { finishClip(clip) },
                onError = { finishClip(clip) },
            )
        }
        if (started.isFailure) {
            Log.w(TAG, "Falha ao iniciar som de conclusão de descanso", started.exceptionOrNull())
            finishClip(clip)
        }
    }

    private fun finishClip(clip: RestAudioClip) {
        val finished = synchronized(lock) {
            if (activeClip === clip) detachActiveLocked() else null
        }
        cleanup(finished)
    }

    private fun detachActiveLocked(): Pair<RestAudioClip?, Any?>? {
        val clip = activeClip
        val focus = activeFocusToken
        if (clip == null && focus == null) return null
        activeClip = null
        activeFocusToken = null
        return clip to focus
    }

    private fun cleanup(pair: Pair<RestAudioClip?, Any?>?) {
        if (pair == null) return
        pair.first?.let { clip ->
            runCatching { clip.stopAndRelease() }
        }
        pair.second?.let { token ->
            runCatching { audioGateway.abandonFocus(token) }
        }
    }

    internal companion object {
        private const val TAG = "AndroidRestSoundPlayer"

        fun createRestAudioAttributes(): AudioAttributes =
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

        fun createRestAudioFocusRequest(
            attributes: AudioAttributes,
            onFocusChange: (Int) -> Unit,
        ): AudioFocusRequest =
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .setAcceptsDelayedFocusGain(false)
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(AudioManager.OnAudioFocusChangeListener(onFocusChange))
                .build()
    }
}

internal class AndroidRestAudioGateway(
    private val context: Context,
) : RestAudioGateway {

    private fun audioManager(): AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    override fun isMediaAudible(): Boolean {
        val manager = audioManager() ?: return false
        if (manager.isStreamMute(AudioManager.STREAM_MUSIC)) return false
        return manager.getStreamVolume(AudioManager.STREAM_MUSIC) > 0
    }

    override fun requestTransientDuckFocus(
        attributes: AudioAttributes,
        onFocusChange: (Int) -> Unit,
    ): Any? {
        val manager = audioManager() ?: return null
        val request = AndroidRestSoundPlayer.createRestAudioFocusRequest(attributes, onFocusChange)
        val granted = manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return if (granted) request else null
    }

    override fun abandonFocus(token: Any) {
        val request = token as? AudioFocusRequest ?: return
        audioManager()?.abandonAudioFocusRequest(request)
    }
}

private class MediaPlayerRestAudioClipFactory(
    private val context: Context,
) : RestAudioClipFactory {

    override fun createPrepared(attributes: AudioAttributes, sound: Int): RestAudioClip? {
        val afd = context.resources.openRawResourceFd(sound) ?: return null
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(attributes)
            player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            player.prepare()
            MediaPlayerRestAudioClip(player)
        } catch (error: Throwable) {
            runCatching { afd.close() }
            runCatching { player.release() }
            throw error
        }
    }
}

private class MediaPlayerRestAudioClip(
    private val player: MediaPlayer,
) : RestAudioClip {

    private val released = java.util.concurrent.atomic.AtomicBoolean(false)

    override fun start(onComplete: () -> Unit, onError: () -> Unit) {
        player.setOnCompletionListener { onComplete() }
        player.setOnErrorListener { _, _, _ ->
            onError()
            true
        }
        player.start()
    }

    override fun stopAndRelease() {
        if (!released.compareAndSet(false, true)) return
        runCatching {
            if (player.isPlaying) player.stop()
        }
        runCatching { player.release() }
    }
}
