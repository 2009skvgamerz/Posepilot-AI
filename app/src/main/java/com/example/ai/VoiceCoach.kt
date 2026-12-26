package com.example.ai

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Offline Android TextToSpeech coach with configurable speech rate, volume, locale,
 * and optional short countdown beep feedback for self-photography mode.
 */
class VoiceCoach(context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var ready = false
    private var currentLocaleTag = "en-US"
    private var currentRate = 1.0f
    private var currentVolume = 1.0f
    private var toneGenerator: ToneGenerator? = null

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        if (ready) {
            applyConfig(currentLocaleTag, currentRate, currentVolume)
        }
    }

    fun applyConfig(localeTag: String, rate: Float, volume: Float) {
        currentLocaleTag = localeTag
        currentRate = rate.coerceIn(0.6f, 1.5f)
        currentVolume = volume.coerceIn(0.1f, 1.0f)
        if (!ready) return
        val locale = Locale.forLanguageTag(localeTag).takeIf { it.language.isNotBlank() } ?: Locale.US
        runCatching {
            val result = tts?.setLanguage(locale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.US)
            }
            tts?.setSpeechRate(currentRate)
        }
    }

    fun availableEnglishOrLocales(): List<Pair<String, String>> {
        val defaults = listOf(
            "en-US" to "English (US)",
            "en-GB" to "English (UK)",
            "en-IN" to "English (India)"
        )
        if (!ready) return defaults
        return defaults.filter { (tag, _) ->
            val loc = Locale.forLanguageTag(tag)
            val availability = runCatching { tts?.isLanguageAvailable(loc) ?: -1 }.getOrDefault(-1)
            availability >= TextToSpeech.LANG_AVAILABLE
        }.ifEmpty { defaults }
    }

    fun speak(message: String, flush: Boolean = false) {
        if (!ready || message.isBlank()) return
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, currentVolume)
        }
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        runCatching {
            tts?.speak(message, mode, params, "posepilot_${System.currentTimeMillis()}")
        }
    }

    fun playCountdownTick(finalTick: Boolean = false) {
        runCatching {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 65)
            }
            val tone = if (finalTick) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_BEEP
            toneGenerator?.startTone(tone, if (finalTick) 160 else 80)
        }
    }

    fun playShutterSound() {
        runCatching {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 75)
            }
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 90)
        }
    }

    fun stop() {
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
            tts = null
            toneGenerator?.release()
            toneGenerator = null
        }
        ready = false
    }
}
