package com.example.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.audiofx.Equalizer
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AudioEqualizerEngine(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun getMediaVolumeRatio(): Float {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (current.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }

    fun setMediaVolumeRatio(ratio: Float) {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = (ratio.coerceIn(0f, 1f) * max).toInt().coerceIn(0, max)
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }
    }

    /**
     * Synthesizes a short tactical 3-step footstep + awareness audio cue through AudioTrack
     * and attaches an Android Equalizer effect configured with the user's 5-band millibel levels.
     */
    suspend fun playTestFootstepCue(bandMillibels: List<Int>) = withContext(Dispatchers.IO) {
        val sampleRate = 22050
        val durationSec = 0.85f
        val totalSamples = (sampleRate * durationSec).toInt()
        val pcm = ShortArray(totalSamples)

        // Generate 3 distinct tactical transient thumps + high-freq crisp click (footstep simulation)
        val stepStarts = listOf(0.05f, 0.32f, 0.58f)
        for (i in 0 until totalSamples) {
            val t = i.toFloat() / sampleRate
            var sample = 0.0
            for (stepIdx in stepStarts.indices) {
                val dt = t - stepStarts[stepIdx]
                if (dt in 0f..0.14f) {
                    val envLow = exp((-dt * 34f).toDouble())
                    val envHigh = exp((-dt * 65f).toDouble())
                    val lowTone = sin(2.0 * PI * 115.0 * dt) * envLow * 0.55
                    val midTone = sin(2.0 * PI * 860.0 * dt) * envHigh * 0.25
                    val highCue = sin(2.0 * PI * 3200.0 * dt) * envHigh * 0.22
                    sample += lowTone + midTone + highCue
                }
            }
            val clamped = (sample * Short.MAX_VALUE * 0.85).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            pcm[i] = clamped.toShort()
        }

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(pcm.size * 2)

        var track: AudioTrack? = null
        var equalizer: Equalizer? = null
        try {
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            equalizer = runCatching {
                Equalizer(0, track.audioSessionId).apply {
                    enabled = true
                    val bandsCount = numberOfBands.toInt().coerceAtMost(bandMillibels.size)
                    val range = bandLevelRange
                    val minLv = range[0]
                    val maxLv = range[1]
                    for (b in 0 until bandsCount) {
                        val target = bandMillibels[b].coerceIn(minLv.toInt(), maxLv.toInt()).toShort()
                        setBandLevel(b.toShort(), target)
                    }
                }
            }.getOrNull()

            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep(900L)
        } finally {
            runCatching { equalizer?.release() }
            runCatching {
                track?.stop()
                track?.release()
            }
        }
    }
}
