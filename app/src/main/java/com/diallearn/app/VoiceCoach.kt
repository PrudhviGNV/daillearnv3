package com.diallearn.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import java.io.File
import java.util.Locale

/**
 * Offline Voice Coach:
 * - Speaks Telugu prompts & warm praise by default
 * - ALWAYS speaks numbers (0-9) in English ONLY ("Zero".."Nine")
 * - Plays parent's own recorded Telugu voice clip if attached to a PhoneCard
 * - Routes over USAGE_ALARM so child hears clearly even when blocked apps' media is muted
 */
class VoiceCoach(
    private val context: Context,
    private val onReady: (() -> Unit)? = null
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null
    private var ready = false
    private var teluguAvailable = false
    private val prefs = PrefsManager(context)

    private val englishDigits = mapOf(
        '0' to "Zero", '1' to "One", '2' to "Two", '3' to "Three", '4' to "Four",
        '5' to "Five", '6' to "Six", '7' to "Seven", '8' to "Eight", '9' to "Nine"
    )

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ready = true
            tts?.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            tts?.setSpeechRate(0.86f)
            tts?.setPitch(1.04f)
            val teCheck = tts?.isLanguageAvailable(Locale("te", "IN")) ?: TextToSpeech.LANG_NOT_SUPPORTED
            teluguAvailable = teCheck >= TextToSpeech.LANG_AVAILABLE
            applyPreferredLocale(false)
            onReady?.invoke()
        }
    }

    fun isTeluguSupported(): Boolean = teluguAvailable

    private fun applyPreferredLocale(forceEnglish: Boolean) {
        val engine = tts ?: return
        val locale = if (forceEnglish || prefs.voiceMode == PrefsManager.VOICE_ENGLISH || !teluguAvailable) {
            Locale("en", "IN")
        } else {
            Locale("te", "IN")
        }
        val res = engine.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.US)
        }
    }

    private fun ensureAudibleAlarmStream() {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (am.getStreamVolume(AudioManager.STREAM_ALARM) == 0) {
                val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                am.setStreamVolume(AudioManager.STREAM_ALARM, (max * 0.6f).toInt().coerceAtLeast(1), 0)
            }
        } catch (_: Exception) {
        }
    }

    fun speakText(text: String, flush: Boolean = true, forceEnglish: Boolean = false) {
        if (!ready || text.isBlank()) return
        ensureAudibleAlarmStream()
        applyPreferredLocale(forceEnglish)
        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM)
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 0.92f)
        }
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        tts?.speak(text, mode, params, "dl_${System.nanoTime()}")
    }

    fun speakBilingual(teluguText: String, englishText: String) {
        if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH || !teluguAvailable) {
            speakText(englishText, flush = true, forceEnglish = true)
        } else {
            speakText(teluguText, flush = true, forceEnglish = false)
        }
    }

    fun digitsAsEnglish(num: String): String =
        num.mapNotNull { englishDigits[it] }.joinToString(", ")

    fun playCustomClipOrSpeak(audioPath: String, fallback: () -> Unit) {
        if (audioPath.isNotBlank()) {
            val file = File(audioPath)
            if (file.exists() && file.length() > 100) {
                try {
                    stopMediaPlayer()
                    ensureAudibleAlarmStream()
                    val mp = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        setDataSource(file.absolutePath)
                        setOnCompletionListener { stopMediaPlayer() }
                        prepare()
                        start()
                    }
                    mediaPlayer = mp
                    return
                } catch (_: Exception) {
                    stopMediaPlayer()
                }
            }
        }
        fallback()
    }

    private fun stopMediaPlayer() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    fun speakPhonePrompt(card: PhoneCard) {
        playCustomClipOrSpeak(card.customPromptAudioPath) {
            if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH || !teluguAvailable) {
                val txt = if (card.isEmergency) {
                    "Dial ${digitsAsEnglish(card.number)} for ${card.labelEn}!"
                } else {
                    "Type ${card.labelEn}'s phone number!"
                }
                speakText(txt, flush = true, forceEnglish = true)
            } else {
                if (card.isEmergency) {
                    speakText(card.meaningTe, flush = true, forceEnglish = false)
                    speakText(digitsAsEnglish(card.number), flush = false, forceEnglish = true)
                } else {
                    speakText("${card.labelTe} ఫోన్ నంబర్ కొట్టు!", flush = true, forceEnglish = false)
                }
            }
        }
    }

    fun speakRhythmChant(card: PhoneCard) {
        val num = card.number
        if (num.length == 10 && prefs.groupingMode == PrefsManager.GROUP_5_5) {
            speakText(digitsAsEnglish(num.substring(0, 5)), flush = true, forceEnglish = true)
            speakText(digitsAsEnglish(num.substring(5)), flush = false, forceEnglish = true)
        } else {
            speakText(digitsAsEnglish(num), flush = true, forceEnglish = true)
        }
    }

    /** ALWAYS English-only digit sound (0-9). */
    fun speakDigit(digit: Char) {
        speakText(englishDigits[digit] ?: digit.toString(), flush = true, forceEnglish = true)
    }

    fun speakNumberEnglish(n: Int) {
        speakText(n.toString(), flush = true, forceEnglish = true)
    }

    fun speakLetterEnglish(ch: Char) {
        speakText(ch.toString(), flush = true, forceEnglish = true)
    }

    fun speakHintChunk(chunk: String) {
        speakText(digitsAsEnglish(chunk), flush = true, forceEnglish = true)
    }

    fun speakTryAgain() {
        speakBilingual("పర్వాలేదు! మళ్ళీ కొట్టు!", "Oops, try again!")
    }

    fun speakGreenCallPrompt() {
        speakBilingual("ఇప్పుడు గ్రీన్ కాల్ బటన్ నొక్కు!", "Now press the green call button!")
    }

    fun speakPhoneSuccess(card: PhoneCard) {
        if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH || !teluguAvailable) {
            val msg = if (card.isEmergency) {
                "Great job! ${card.labelEn} is ${digitsAsEnglish(card.number)}!"
            } else {
                "Hello ${card.labelEn}! Great job!"
            }
            speakText(msg, flush = true, forceEnglish = true)
        } else {
            val msg = if (card.isEmergency) {
                "శభాష్! ${card.labelTe} నంబర్ నేర్చుకున్నావు!"
            } else {
                "హలో ${card.labelTe}! శభాష్! ఇది ${card.labelTe} ఫోన్ నంబర్!"
            }
            speakText(msg, flush = true, forceEnglish = false)
        }
    }

    fun speakGeneralSuccess() {
        speakBilingual("శభాష్! చాలా బాగా చేశావు!", "Awesome! You did a great job!")
    }

    fun speakTestSample() {
        if (prefs.voiceMode == PrefsManager.VOICE_ENGLISH || !teluguAvailable) {
            speakText("Hello! One, Two, Three. DialLearn voice is ready!", flush = true, forceEnglish = true)
        } else {
            speakText("నమస్కారం! నాన్న ఫోన్ నంబర్ కొట్టు!", flush = true, forceEnglish = false)
            speakText("One, Two, Three!", flush = false, forceEnglish = true)
        }
    }

    fun shutdown() {
        stopMediaPlayer()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
