package com.example.ai

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.example.domain.coaching.CoachCue
import com.example.domain.coaching.CueId
import com.example.domain.coaching.CueLocalizer
import com.example.domain.coaching.SupportedSpeechLocale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class VoicePackAvailability {
    CHECKING,
    INSTALLED,
    PACK_NEEDED
}

data class SpeechLocaleOption(
    val locale: SupportedSpeechLocale,
    val availability: VoicePackAvailability
)

/**
 * Pure descriptor allowing unit tests to verify offline voice filtering
 * without relying on an Android device TTS engine.
 */
data class TtsVoiceDescriptor(
    val name: String,
    val language: String,
    val country: String,
    val isNetworkConnectionRequired: Boolean,
    val isInstalled: Boolean = true
)

/**
 * Pure-Kotlin voice selection rules ensuring PosePilot stays 100% offline
 * (Airplane Mode safe) by strictly skipping network-required TTS voices.
 */
object OfflineVoiceSelector {

    fun pickBestOfflineVoice(
        voices: List<TtsVoiceDescriptor>,
        requestedTag: String
    ): TtsVoiceDescriptor? {
        val targetLocale = Locale.forLanguageTag(requestedTag)
        val targetLang = targetLocale.language.lowercase()
        val targetCountry = targetLocale.country.uppercase()
        if (targetLang.isBlank()) return null

        val offlineMatches = voices.filter { voice ->
            !voice.isNetworkConnectionRequired &&
                voice.isInstalled &&
                voice.language.lowercase() == targetLang
        }
        if (offlineMatches.isEmpty()) return null

        return offlineMatches.firstOrNull {
            targetCountry.isNotBlank() && it.country.uppercase() == targetCountry
        } ?: offlineMatches.first()
    }

    fun resolveAvailability(
        voices: List<TtsVoiceDescriptor>,
        requestedTag: String
    ): VoicePackAvailability {
        return if (pickBestOfflineVoice(voices, requestedTag) != null) {
            VoicePackAvailability.INSTALLED
        } else {
            VoicePackAvailability.PACK_NEEDED
        }
    }

    fun resolveEffectiveLocaleTag(
        voices: List<TtsVoiceDescriptor>,
        requestedTag: String
    ): String {
        if (pickBestOfflineVoice(voices, requestedTag) != null) {
            return requestedTag
        }
        // Fallback strictly to an offline English voice/locale so text and speech stay paired.
        val englishCandidates = listOf("en-US", "en-GB", "en-IN")
        return englishCandidates.firstOrNull { pickBestOfflineVoice(voices, it) != null }
            ?: CueLocalizer.DEFAULT_LOCALE_TAG
    }
}

/**
 * Offline Android TextToSpeech coach with configurable speech rate, volume, multilingual
 * cue localization, strict offline-voice filtering, and countdown beep feedback.
 */
class VoiceCoach(context: Context) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var initRequested = false
    @Volatile
    private var ready = false
    private var currentLocaleTag = CueLocalizer.DEFAULT_LOCALE_TAG
    private var currentRate = 1.0f
    private var currentVolume = 1.0f
    private var toneGenerator: ToneGenerator? = null

    private val _ttsReady = MutableStateFlow(false)
    val ttsReady: StateFlow<Boolean> = _ttsReady.asStateFlow()

    private val _localeStatuses = MutableStateFlow(
        CueLocalizer.supportedLocales.map {
            SpeechLocaleOption(it, VoicePackAvailability.CHECKING)
        }
    )
    val localeStatuses: StateFlow<List<SpeechLocaleOption>> = _localeStatuses.asStateFlow()

    private val _effectiveLocaleTag = MutableStateFlow(CueLocalizer.DEFAULT_LOCALE_TAG)
    val effectiveLocaleTag: StateFlow<String> = _effectiveLocaleTag.asStateFlow()

    @Synchronized
    fun ensureInitialized() {
        if (tts != null || initRequested) return
        initRequested = true
        runCatching {
            tts = TextToSpeech(appContext, this)
        }.onFailure {
            initRequested = false
            ready = false
            _ttsReady.value = false
        }
    }

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        _ttsReady.value = ready
        if (ready) {
            refreshLocaleAvailability()
            applyConfig(currentLocaleTag, currentRate, currentVolume, initIfNeeded = false)
        } else {
            _localeStatuses.value = CueLocalizer.supportedLocales.map {
                SpeechLocaleOption(it, VoicePackAvailability.PACK_NEEDED)
            }
            _effectiveLocaleTag.value = CueLocalizer.DEFAULT_LOCALE_TAG
        }
    }

    fun refreshLocaleAvailability() {
        ensureInitialized()
        if (!ready) return
        val descriptors = queryOfflineVoiceDescriptors()
        _localeStatuses.value = CueLocalizer.supportedLocales.map { supported ->
            val status = if (descriptors.isNotEmpty()) {
                OfflineVoiceSelector.resolveAvailability(descriptors, supported.tag)
            } else {
                fallbackAvailabilityCheck(supported.tag)
            }
            SpeechLocaleOption(supported, status)
        }
        applyEffectiveLocale(currentLocaleTag, descriptors)
    }

    fun applyConfig(localeTag: String, rate: Float, volume: Float, initIfNeeded: Boolean = true) {
        currentLocaleTag = localeTag
        currentRate = rate.coerceIn(0.6f, 1.5f)
        currentVolume = volume.coerceIn(0.1f, 1.0f)
        if (initIfNeeded) ensureInitialized()
        if (!ready) return
        val descriptors = queryOfflineVoiceDescriptors()
        applyEffectiveLocale(localeTag, descriptors)
        runCatching { tts?.setSpeechRate(currentRate) }
    }

    private fun applyEffectiveLocale(requestedTag: String, descriptors: List<TtsVoiceDescriptor>) {
        if (!ready) {
            _effectiveLocaleTag.value = CueLocalizer.DEFAULT_LOCALE_TAG
            return
        }
        val engineVoices = runCatching { tts?.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val effectiveTag = if (descriptors.isNotEmpty()) {
            OfflineVoiceSelector.resolveEffectiveLocaleTag(descriptors, requestedTag)
        } else {
            if (fallbackAvailabilityCheck(requestedTag) == VoicePackAvailability.INSTALLED) {
                requestedTag
            } else {
                CueLocalizer.DEFAULT_LOCALE_TAG
            }
        }
        _effectiveLocaleTag.value = effectiveTag

        val chosenDescriptor = OfflineVoiceSelector.pickBestOfflineVoice(descriptors, effectiveTag)
        val chosenVoice: Voice? = chosenDescriptor?.let { desc ->
            engineVoices.firstOrNull { !it.isNetworkConnectionRequired && it.name == desc.name }
        }

        runCatching {
            if (chosenVoice != null) {
                tts?.voice = chosenVoice
            } else {
                val loc = Locale.forLanguageTag(effectiveTag)
                    .takeIf { it.language.isNotBlank() } ?: Locale.US
                val result = tts?.setLanguage(loc)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale.US)
                    _effectiveLocaleTag.value = CueLocalizer.DEFAULT_LOCALE_TAG
                }
            }
        }
    }

    private fun queryOfflineVoiceDescriptors(): List<TtsVoiceDescriptor> {
        val rawVoices = runCatching { tts?.voices }.getOrNull() ?: return emptyList()
        return rawVoices.map { voice ->
            val features = voice.features
            val installed = features == null ||
                !features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            TtsVoiceDescriptor(
                name = voice.name.orEmpty(),
                language = voice.locale?.language.orEmpty(),
                country = voice.locale?.country.orEmpty(),
                isNetworkConnectionRequired = voice.isNetworkConnectionRequired,
                isInstalled = installed
            )
        }
    }

    private fun fallbackAvailabilityCheck(localeTag: String): VoicePackAvailability {
        val loc = Locale.forLanguageTag(localeTag)
        val availability = runCatching { tts?.isLanguageAvailable(loc) ?: TextToSpeech.LANG_MISSING_DATA }
            .getOrDefault(TextToSpeech.LANG_MISSING_DATA)
        return if (availability >= TextToSpeech.LANG_AVAILABLE) {
            VoicePackAvailability.INSTALLED
        } else {
            VoicePackAvailability.PACK_NEEDED
        }
    }

    fun availableEnglishOrLocales(): List<Pair<String, String>> =
        _localeStatuses.value.map { it.locale.tag to it.locale.displayName }

    fun speakCue(cue: CoachCue, flush: Boolean = false) {
        val localized = CueLocalizer.format(cue, _effectiveLocaleTag.value)
        speak(localized, flush = flush)
    }

    fun speakSampleCue() {
        speakCue(CoachCue(CueId.VOICE_POSE_READY), flush = true)
    }

    fun speak(message: String, flush: Boolean = false) {
        if (message.isBlank()) return
        ensureInitialized()
        if (!ready) return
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
        initRequested = false
        ready = false
        _ttsReady.value = false
    }
}
