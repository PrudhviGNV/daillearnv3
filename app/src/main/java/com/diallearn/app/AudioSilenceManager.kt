package com.diallearn.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent

/**
 * Halts playback and mutes STREAM_MUSIC to 0 while locked so zero audio leaks
 * from blocked apps, while leaving STREAM_ALARM clear for DialLearn voice & notes.
 */
object AudioSilenceManager {

    private const val PREF_AUDIO = "diallearn_audio_state"
    private const val KEY_SAVED_VOL = "saved_music_vol"
    private const val KEY_IS_MUTED = "is_music_muted"

    private var focusRequest: AudioFocusRequest? = null
    private val focusListener = AudioManager.OnAudioFocusChangeListener { }

    fun silenceBlockedApps(context: Context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val prefs = context.getSharedPreferences(PREF_AUDIO, Context.MODE_PRIVATE)

        try {
            val now = SystemClock.uptimeMillis()
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
        } catch (_: Exception) {
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(focusListener)
                    .build()
                focusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            }
        } catch (_: Exception) {
        }

        try {
            val currentVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (!prefs.getBoolean(KEY_IS_MUTED, false)) {
                prefs.edit()
                    .putInt(KEY_SAVED_VOL, currentVol)
                    .putBoolean(KEY_IS_MUTED, true)
                    .apply()
            }
            if (currentVol > 0) {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
            }
        } catch (_: Exception) {
        }
    }

    fun restoreMediaAudio(context: Context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val prefs = context.getSharedPreferences(PREF_AUDIO, Context.MODE_PRIVATE)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusListener)
            }
        } catch (_: Exception) {
        }

        try {
            if (prefs.getBoolean(KEY_IS_MUTED, false)) {
                val saved = prefs.getInt(KEY_SAVED_VOL, -1)
                prefs.edit().putBoolean(KEY_IS_MUTED, false).apply()
                if (saved >= 0) {
                    val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, saved.coerceIn(0, maxVol), 0)
                }
            }
        } catch (_: Exception) {
        }
    }
}
