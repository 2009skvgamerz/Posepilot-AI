package com.example

import com.example.ai.OfflineVoiceSelector
import com.example.ai.TtsVoiceDescriptor
import com.example.ai.VoicePackAvailability
import com.example.domain.coaching.CoachCue
import com.example.domain.coaching.CoachEngine
import com.example.domain.coaching.CueId
import com.example.domain.coaching.CueLocalizer
import com.example.domain.coaching.CueSide
import com.example.domain.model.AlignmentStage
import com.example.domain.model.PoseMatchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase6V2CueTests {

    @Test
    fun everyCueExistsAndFormatsCleanlyAcrossAllSupportedLanguages() {
        assertEquals(6, CueLocalizer.supportedBaseLanguages.size)
        assertEquals(8, CueLocalizer.supportedLocales.size)

        for (lang in CueLocalizer.supportedBaseLanguages) {
            val localeTag = CueLocalizer.supportedLocales.first { it.languageCode == lang }.tag
            for (cueId in CueId.entries) {
                assertTrue(
                    "Missing translation for $cueId in base language '$lang'",
                    CueLocalizer.hasTranslation(cueId, lang)
                )
                val cue = CoachCue(id = cueId, side = CueSide.LEFT, count = 2, expected = 4, person = 2)
                val formatted = CueLocalizer.format(cue, localeTag)
                assertTrue(
                    "Blank formatted cue for $cueId in '$localeTag'",
                    formatted.isNotBlank()
                )
                assertFalse(
                    "Unresolved placeholder {side} for $cueId in '$localeTag': $formatted",
                    formatted.contains("{side}")
                )
                assertFalse(
                    "Unresolved placeholder {count} for $cueId in '$localeTag': $formatted",
                    formatted.contains("{count}")
                )
                assertFalse(
                    "Unresolved placeholder {expected} for $cueId in '$localeTag': $formatted",
                    formatted.contains("{expected}")
                )
                assertFalse(
                    "Unresolved placeholder {person} for $cueId in '$localeTag': $formatted",
                    formatted.contains("{person}")
                )
            }
        }
    }

    @Test
    fun englishCueStringsMatchOriginalV1Wording() {
        assertEquals("No person detected", CueLocalizer.format(CueId.NO_PERSON, "en-US"))
        assertEquals("Your pose is ready.", CueLocalizer.format(CueId.VOICE_POSE_READY, "en-US"))
        assertEquals("Photo captured.", CueLocalizer.format(CueId.VOICE_PHOTO_CAPTURED, "en-US"))
        assertEquals(
            "Bend your left elbow slightly.",
            CueLocalizer.format(CoachCue(CueId.BEND_ELBOW, side = CueSide.LEFT), "en-US")
        )
        assertEquals(
            "Bend your right elbow slightly.",
            CueLocalizer.format(CoachCue(CueId.BEND_ELBOW, side = CueSide.RIGHT), "en-US")
        )
        assertEquals(
            "Raise your right hand slightly.",
            CueLocalizer.format(CoachCue(CueId.RAISE_HAND, side = CueSide.RIGHT), "en-US")
        )
        assertEquals(
            "Level horizon — tilt camera slightly left.",
            CueLocalizer.format(CoachCue(CueId.COMP_LEVEL_HORIZON, side = CueSide.LEFT), "en-US")
        )
        assertEquals(
            "Level horizon — tilt camera slightly right.",
            CueLocalizer.format(CoachCue(CueId.COMP_LEVEL_HORIZON, side = CueSide.RIGHT), "en-US")
        )
        assertEquals(
            "Detected 2 of 4 people. Move into frame.",
            CueLocalizer.format(CoachCue(CueId.GROUP_COUNT_PARTIAL, count = 2, expected = 4), "en-US")
        )
        assertEquals(
            "All 3 people framed clearly.",
            CueLocalizer.format(CoachCue(CueId.GROUP_ALL_FRAMED, count = 3), "en-US")
        )
        assertEquals(
            "3",
            CueLocalizer.format(CoachCue(CueId.COUNTDOWN_NUMBER, count = 3), "en-US")
        )
    }

    @Test
    fun localizedParameterizedCuesAndCountdownWordsFormatCorrectly() {
        val tamilBend = CueLocalizer.format(CoachCue(CueId.BEND_ELBOW, side = CueSide.LEFT), "ta-IN")
        assertTrue(tamilBend.contains("இடது"))
        assertFalse(tamilBend.contains("{side}"))

        val hindiGroup = CueLocalizer.format(CoachCue(CueId.GROUP_COUNT_PARTIAL, count = 2, expected = 5), "hi-IN")
        assertTrue(hindiGroup.contains("2"))
        assertTrue(hindiGroup.contains("5"))

        val spanishGroup = CueLocalizer.format(CoachCue(CueId.GROUP_ALL_FRAMED, count = 4), "es-ES")
        assertTrue(spanishGroup.contains("4"))

        val frenchRaise = CueLocalizer.format(CoachCue(CueId.RAISE_HAND, side = CueSide.RIGHT), "fr-FR")
        assertTrue(frenchRaise.contains("droite"))

        val germanLevel = CueLocalizer.format(CoachCue(CueId.COMP_LEVEL_HORIZON, side = CueSide.LEFT), "de-DE")
        assertTrue(germanLevel.contains("linke"))

        assertEquals("மூன்று", CueLocalizer.format(CoachCue(CueId.COUNTDOWN_NUMBER, count = 3), "ta-IN"))
        assertEquals("दो", CueLocalizer.format(CoachCue(CueId.COUNTDOWN_NUMBER, count = 2), "hi-IN"))
        assertEquals("uno", CueLocalizer.format(CoachCue(CueId.COUNTDOWN_NUMBER, count = 1), "es-ES"))
        assertEquals("trois", CueLocalizer.format(CoachCue(CueId.COUNTDOWN_NUMBER, count = 3), "fr-FR"))
        assertEquals("eins", CueLocalizer.format(CoachCue(CueId.COUNTDOWN_NUMBER, count = 1), "de-DE"))
        assertEquals("9", CueLocalizer.format(CoachCue(CueId.COUNTDOWN_NUMBER, count = 9), "de-DE"))

        // Unknown locale tag falls back to English.
        assertEquals(
            "Photo captured.",
            CueLocalizer.format(CueId.VOICE_PHOTO_CAPTURED, "xx-ZZ")
        )
    }

    @Test
    fun offlineVoiceSelectorSkipsNetworkRequiredVoicesAndFallsBackToEnglish() {
        val voices = listOf(
            TtsVoiceDescriptor("ta-in-network", "ta", "IN", isNetworkConnectionRequired = true, isInstalled = true),
            TtsVoiceDescriptor("en-us-local", "en", "US", isNetworkConnectionRequired = false, isInstalled = true)
        )

        assertNull(OfflineVoiceSelector.pickBestOfflineVoice(voices, "ta-IN"))
        assertEquals(VoicePackAvailability.PACK_NEEDED, OfflineVoiceSelector.resolveAvailability(voices, "ta-IN"))
        assertEquals("en-US", OfflineVoiceSelector.resolveEffectiveLocaleTag(voices, "ta-IN"))
    }

    @Test
    fun offlineVoiceSelectorPicksInstalledOfflineVoiceAndPrefersExactCountry() {
        val voices = listOf(
            TtsVoiceDescriptor("ta-in-network", "ta", "IN", isNetworkConnectionRequired = true, isInstalled = true),
            TtsVoiceDescriptor("ta-in-local", "ta", "IN", isNetworkConnectionRequired = false, isInstalled = true),
            TtsVoiceDescriptor("hi-in-missing", "hi", "IN", isNetworkConnectionRequired = false, isInstalled = false),
            TtsVoiceDescriptor("en-us-local", "en", "US", isNetworkConnectionRequired = false, isInstalled = true),
            TtsVoiceDescriptor("en-in-local", "en", "IN", isNetworkConnectionRequired = false, isInstalled = true)
        )

        val tamil = OfflineVoiceSelector.pickBestOfflineVoice(voices, "ta-IN")
        assertNotNull(tamil)
        assertEquals("ta-in-local", tamil?.name)
        assertEquals(VoicePackAvailability.INSTALLED, OfflineVoiceSelector.resolveAvailability(voices, "ta-IN"))
        assertEquals("ta-IN", OfflineVoiceSelector.resolveEffectiveLocaleTag(voices, "ta-IN"))

        // Uninstalled offline voice must be skipped.
        assertNull(OfflineVoiceSelector.pickBestOfflineVoice(voices, "hi-IN"))
        assertEquals(VoicePackAvailability.PACK_NEEDED, OfflineVoiceSelector.resolveAvailability(voices, "hi-IN"))

        // Exact country match beats another country of the same language.
        val enIn = OfflineVoiceSelector.pickBestOfflineVoice(voices, "en-IN")
        assertEquals("en-in-local", enIn?.name)

        // Falls back to another offline voice for the same language when exact country is absent.
        val enGb = OfflineVoiceSelector.pickBestOfflineVoice(voices, "en-GB")
        assertEquals("en-us-local", enGb?.name)
    }

    @Test
    fun coachEngineTracksCueIdAndLocalizesOutput() {
        val coach = CoachEngine(instructionCooldownMs = 1800L, repeatSpeechCooldownMs = 4500L)
        val cue = CoachCue(CueId.RAISE_HAND, side = CueSide.RIGHT)
        val result = PoseMatchResult(
            stage = AlignmentStage.GETTING_STARTED,
            recommendedCorrection = CueLocalizer.format(cue, "en-US"),
            correctionCue = cue
        )

        val outEn = coach.process(result, nowMs = 2000L, localeTag = "en-US")
        assertEquals(cue, outEn.cue)
        assertEquals("Raise your right hand slightly.", outEn.instruction)
        assertTrue(outEn.shouldSpeak)

        // Within cooldown, switching effective locale still returns the same cue localized consistently.
        val outTa = coach.process(result, nowMs = 2500L, localeTag = "ta-IN")
        assertEquals(cue, outTa.cue)
        assertEquals(CueLocalizer.format(cue, "ta-IN"), outTa.instruction)
        assertFalse(outTa.shouldSpeak)
    }
}
