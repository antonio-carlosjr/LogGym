package com.loggym.data.rest

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows

@RunWith(AndroidJUnit4::class)
class AndroidRestSoundPlayerTest {

    private class FakeAudioGateway(
        var audible: Boolean = true,
        var grantFocus: Boolean = true,
    ) : RestAudioGateway {
        val requestedAttributes = mutableListOf<AudioAttributes>()
        val activeTokens = mutableListOf<Any>()
        val abandonedTokens = mutableListOf<Any>()
        var lastFocusListener: ((Int) -> Unit)? = null

        override fun isMediaAudible(): Boolean = audible

        override fun requestTransientDuckFocus(
            attributes: AudioAttributes,
            onFocusChange: (Int) -> Unit,
        ): Any? {
            requestedAttributes.add(attributes)
            lastFocusListener = onFocusChange
            if (!grantFocus) return null
            val token = Any()
            activeTokens.add(token)
            return token
        }

        override fun abandonFocus(token: Any) {
            activeTokens.remove(token)
            abandonedTokens.add(token)
        }
    }

    private class FakeAudioClip : RestAudioClip {
        var started = false
        var released = false
        private var onCompleteCallback: (() -> Unit)? = null
        private var onErrorCallback: (() -> Unit)? = null

        override fun start(onComplete: () -> Unit, onError: () -> Unit) {
            started = true
            onCompleteCallback = onComplete
            onErrorCallback = onError
        }

        override fun stopAndRelease() {
            released = true
        }

        fun simulateComplete() {
            onCompleteCallback?.invoke()
        }

        fun simulateError() {
            onErrorCallback?.invoke()
        }
    }

    @Test
    fun audioAttributesUseMediaUsageAndSonificationContentType() {
        val attributes = AndroidRestSoundPlayer.createRestAudioAttributes()

        assertEquals(AudioAttributes.USAGE_MEDIA, attributes.usage)
        assertEquals(AudioAttributes.CONTENT_TYPE_SONIFICATION, attributes.contentType)
    }

    @Test
    fun audioFocusRequestUsesTransientMayDuckWithMediaAttributes() {
        val attributes = AndroidRestSoundPlayer.createRestAudioAttributes()
        val request = AndroidRestSoundPlayer.createRestAudioFocusRequest(attributes) {}

        assertEquals(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK, request.focusGain)
        assertEquals(AudioAttributes.USAGE_MEDIA, request.audioAttributes.usage)
        assertEquals(AudioAttributes.CONTENT_TYPE_SONIFICATION, request.audioAttributes.contentType)
        assertFalse(request.acceptsDelayedFocusGain())
        assertFalse(request.willPauseWhenDucked())
    }

    @Test
    fun androidGatewayAllowsPlaybackInSilentAndVibrateModesWhenMediaVolumeIsAudible() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val shadowAudio = Shadows.shadowOf(audioManager)
        val createdClips = mutableListOf<FakeAudioClip>()

        // Celular no modo silencioso e volume de notificação zerado, mas mídia audível.
        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
        audioManager.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 0, 0)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0)
        shadowAudio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)

        val player = AndroidRestSoundPlayer(
            audioGateway = AndroidRestAudioGateway(context),
            clipFactory = { _, _ -> FakeAudioClip().also(createdClips::add) },
        )

        player.playRestComplete()
        assertEquals(1, createdClips.size)
        assertTrue(createdClips.single().started)
        val lastRequest = shadowAudio.lastAudioFocusRequest
        assertNotNull(lastRequest)
        assertEquals(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK, lastRequest.durationHint)
        val frameworkRequest = lastRequest.audioFocusRequest
        assertNotNull(frameworkRequest)
        assertEquals(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK, frameworkRequest.focusGain)
        assertEquals(AudioAttributes.USAGE_MEDIA, frameworkRequest.audioAttributes.usage)

        createdClips.single().simulateComplete()
        assertTrue(createdClips.single().released)
        assertEquals(frameworkRequest, shadowAudio.lastAbandonedAudioFocusRequest)

        // Também deve reproduzir no modo vibrar quando volume de mídia está audível.
        audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        shadowAudio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        player.playRestComplete()
        assertEquals(2, createdClips.size)
        assertTrue(createdClips.last().started)
        createdClips.last().simulateComplete()
    }

    @Test
    fun zeroMediaVolumeDoesNotPlayOrRequestAudioFocus() {
        val gateway = FakeAudioGateway(audible = false)
        var factoryCalls = 0
        val player = AndroidRestSoundPlayer(
            audioGateway = gateway,
            clipFactory = { _, _ ->
                factoryCalls++
                FakeAudioClip()
            },
        )

        player.playRestComplete()

        assertEquals(0, factoryCalls)
        assertTrue(gateway.requestedAttributes.isEmpty())
        assertTrue(gateway.activeTokens.isEmpty())
        assertTrue(gateway.abandonedTokens.isEmpty())
    }

    @Test
    fun androidGatewayTreatsZeroMediaVolumeAsNotAudibleEvenInNormalRingerMode() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        audioManager.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 5, 0)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)

        val gateway = AndroidRestAudioGateway(context)
        assertFalse(gateway.isMediaAudible())
    }

    @Test
    fun deniedAudioFocusReleasesClipWithoutStartingPlayback() {
        val gateway = FakeAudioGateway(audible = true, grantFocus = false)
        val clip = FakeAudioClip()
        val player = AndroidRestSoundPlayer(
            audioGateway = gateway,
            clipFactory = { _, _ -> clip },
        )

        player.playRestComplete()

        assertEquals(1, gateway.requestedAttributes.size)
        assertEquals(AudioAttributes.USAGE_MEDIA, gateway.requestedAttributes.single().usage)
        assertFalse(clip.started)
        assertTrue(clip.released)
        assertTrue(gateway.activeTokens.isEmpty())
        assertTrue(gateway.abandonedTokens.isEmpty())
    }

    @Test
    fun completionAndErrorImmediatelyAbandonAudioFocusAndReleaseClip() {
        val gateway = FakeAudioGateway(audible = true, grantFocus = true)
        val clips = mutableListOf<FakeAudioClip>()
        val player = AndroidRestSoundPlayer(
            audioGateway = gateway,
            clipFactory = { _, _ -> FakeAudioClip().also(clips::add) },
        )

        // Nenhum foco é solicitado antes da conclusão do descanso.
        assertTrue(gateway.requestedAttributes.isEmpty())

        // Término normal.
        player.playRestComplete()
        assertEquals(1, gateway.activeTokens.size)
        clips[0].simulateComplete()
        assertTrue(clips[0].released)
        assertTrue(gateway.activeTokens.isEmpty())
        assertEquals(1, gateway.abandonedTokens.size)

        // Término por erro também libera imediatamente sem vazar foco.
        player.playRestComplete()
        assertEquals(1, gateway.activeTokens.size)
        clips[1].simulateError()
        assertTrue(clips[1].released)
        assertTrue(gateway.activeTokens.isEmpty())
        assertEquals(2, gateway.abandonedTokens.size)
    }

    @Test
    fun permanentOrTransientFocusLossStopsPlaybackAndReleasesFocus() {
        val gateway = FakeAudioGateway(audible = true, grantFocus = true)
        val clip = FakeAudioClip()
        val player = AndroidRestSoundPlayer(
            audioGateway = gateway,
            clipFactory = { _, _ -> clip },
        )

        player.playRestComplete()
        assertEquals(1, gateway.activeTokens.size)

        gateway.lastFocusListener?.invoke(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)

        assertTrue(clip.released)
        assertTrue(gateway.activeTokens.isEmpty())
        assertEquals(1, gateway.abandonedTokens.size)
    }
}
