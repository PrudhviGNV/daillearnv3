package com.diallearn.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Pure PCM synthesized xylophone/marimba notes & playful sound FX routed on USAGE_ALARM.
 * Zero audio files needed -> keeps APK ultra-lightweight while making every tap musical!
 */
object MusicalTonePlayer {

    // Pleasant C-major pentatonic / scale frequencies for keys 0..9
    private val digitFreqs = mapOf(
        '1' to 523.25, // C5
        '2' to 587.33, // D5
        '3' to 659.25, // E5
        '4' to 698.46, // F5
        '5' to 783.99, // G5
        '6' to 880.00, // A5
        '7' to 987.77, // B5
        '8' to 1046.50, // C6
        '9' to 1174.66, // D6
        '0' to 440.00  // A4
    )

    fun playDigitNote(digit: Char) {
        val freq = digitFreqs[digit] ?: 523.25
        playToneAsync(freq, 130, 0.35)
    }

    fun playPopSparkle() {
        playToneAsync(880.0, 90, 0.28, slideToFreq = 1320.0)
    }

    fun playHappyArpeggio() {
        thread(start = true, isDaemon = true) {
            val notes = listOf(523.25, 659.25, 783.99, 1046.50)
            for (f in notes) {
                playToneBlocking(f, 95, 0.32)
            }
        }
    }

    fun playRingRing() {
        thread(start = true, isDaemon = true) {
            playToneBlocking(659.25, 110, 0.35)
            playToneBlocking(783.99, 110, 0.35)
            Thread.sleep(70)
            playToneBlocking(659.25, 110, 0.35)
            playToneBlocking(1046.50, 150, 0.38)
        }
    }

    private fun playToneAsync(freqHz: Double, durationMs: Int, gain: Double, slideToFreq: Double? = null) {
        thread(start = true, isDaemon = true) {
            playToneBlocking(freqHz, durationMs, gain, slideToFreq)
        }
    }

    private fun playToneBlocking(freqHz: Double, durationMs: Int, gain: Double, slideToFreq: Double? = null) {
        val sampleRate = 22050
        val count = (sampleRate * durationMs / 1000).coerceAtLeast(1)
        val pcm = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val progress = i.toDouble() / count.toDouble()
            val curFreq = if (slideToFreq != null) {
                freqHz + (slideToFreq - freqHz) * progress
            } else freqHz
            // Soft marimba exponential decay envelope
            val env = exp(-5.0 * progress) * (if (i < 120) i / 120.0 else 1.0)
            val sample = (sin(phase) + 0.25 * sin(2.0 * phase)) * env * gain
            pcm[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            phase += 2.0 * PI * curFreq / sampleRate
        }

        var track: AudioTrack? = null
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val fmt = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            val minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(fmt)
                .setBufferSizeInBytes(maxOf(minBuf, pcm.size * 2))
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep(durationMs.toLong() + 25L)
        } catch (_: Exception) {
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Exception) {
            }
        }
    }
}
