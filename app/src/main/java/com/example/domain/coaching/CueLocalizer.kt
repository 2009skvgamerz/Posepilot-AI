package com.example.domain.coaching

/**
 * Strongly typed identifiers for every spoken coaching prompt, live camera banner cue,
 * composition tip, group framing hint, and countdown label.
 */
enum class CueId {
    // Presence & Low Light
    NO_PERSON,
    STEP_INTO_FRAME_BEGIN,
    NO_PERSON_LOW_LIGHT,
    NO_PERSON_GROUP,
    NO_PERSON_PHOTOGRAPHER,
    NO_PERSON_FULL_BODY,
    NO_PERSON_DEFAULT,
    PICK_POSE_GUIDE,

    // Pose Matching & Joint Hints
    STEP_INTO_FRAME_BODY,
    LOW_LIGHT_FACE_SOURCE,
    SHOW_BOTH_SHOULDERS,
    STEP_BACK_FULL_BODY,
    KEEP_HANDS_VISIBLE,
    STEP_BACK_HOLD_STILL,
    IMPROVE_LIGHTING_TRACKING,
    HOLD_READY_TO_CAPTURE,
    KEEP_WHOLE_POSE_IN_FRAME,
    HOLD_STILL,
    TURN_SHOULDERS_SIDEWAYS,
    TURN_SHOULDERS_CAMERA,
    BEND_ELBOW,
    STRAIGHTEN_ELBOW,
    RAISE_HAND,
    LOWER_HAND,
    BEND_KNEE,
    STRAIGHTEN_KNEE,
    STEP_LEG_OUTWARD,
    BRING_LEG_CLOSER,
    ADJUST_ELBOW_DEFAULT,
    ADJUST_ARM_DEFAULT,
    ADJUST_HIP_DEFAULT,
    ADJUST_KNEE_DEFAULT,

    // Spoken Prompts & Countdown
    VOICE_POSE_READY,
    VOICE_PHOTO_CAPTURED,
    COUNTDOWN_NUMBER,
    GET_READY,
    HOLD_STEADY,
    SAVE_POSE_IN,
    HOLD_YOUR_POSE,

    // Photographer Mode Tips
    COMP_DIM_LIGHT,
    COMP_BRIGHT_HIGHLIGHTS,
    COMP_POINT_AT_SUBJECT,
    COMP_STEP_BACK_SUBJECT,
    COMP_TILT_UP_HEADROOM,
    COMP_FEET_CUT_OFF,
    COMP_EXCESSIVE_HEADROOM,
    COMP_MOVE_CLOSER,
    COMP_SHIFT_IN_FRAME,
    COMP_MOVE_CAMERA,
    COMP_STEP_BALANCE,
    COMP_PAN_BALANCE,
    COMP_LOW_LIGHT_FACE,
    COMP_VERY_BRIGHT_EXPOSURE,
    COMP_BALANCED_READY,
    COMP_LEVEL_HORIZON,

    // Group Mode Tips
    GROUP_EDGE_CLIPPED,
    GROUP_LOW_LIGHT_COUNT,
    GROUP_COUNT_PARTIAL,
    GROUP_ALL_FRAMED,
    MULTI_PERSON_PREFIX,
    MULTI_PERSON_EDGE,
    MULTI_ALL_READY
}

enum class CueSide {
    LEFT,
    RIGHT
}

data class CoachCue(
    val id: CueId,
    val side: CueSide? = null,
    val count: Int? = null,
    val expected: Int? = null,
    val person: Int? = null
)

data class SupportedSpeechLocale(
    val tag: String,
    val languageCode: String,
    val displayName: String,
    val chipLabel: String
)

/**
 * 100% offline cue localizer covering English (US/UK/IN), Tamil, Hindi, Spanish,
 * French, and German. Every cue ID has an entry in all six base languages and falls
 * back cleanly to English for unknown tags.
 *
 * NOTE: Non-English translations are drafted for offline v2.0 coaching and should be
 * reviewed by native speakers before wide distribution.
 */
object CueLocalizer {

    const val DEFAULT_LOCALE_TAG = "en-US"

    val supportedLocales: List<SupportedSpeechLocale> = listOf(
        SupportedSpeechLocale("en-US", "en", "English (US)", "EN (US)"),
        SupportedSpeechLocale("en-GB", "en", "English (UK)", "EN (UK)"),
        SupportedSpeechLocale("en-IN", "en", "English (India)", "EN (IN)"),
        SupportedSpeechLocale("ta-IN", "ta", "Tamil (தமிழ்)", "தமிழ்"),
        SupportedSpeechLocale("hi-IN", "hi", "Hindi (हिन्दी)", "हिन्दी"),
        SupportedSpeechLocale("es-ES", "es", "Spanish (Español)", "Español"),
        SupportedSpeechLocale("fr-FR", "fr", "French (Français)", "Français"),
        SupportedSpeechLocale("de-DE", "de", "German (Deutsch)", "Deutsch")
    )

    val supportedBaseLanguages: List<String> = listOf("en", "ta", "hi", "es", "fr", "de")

    fun baseLanguageOf(localeTag: String): String {
        val code = localeTag.trim().substringBefore('-').substringBefore('_').lowercase()
        return if (code in supportedBaseLanguages) code else "en"
    }

    fun format(cue: CoachCue, localeTag: String = DEFAULT_LOCALE_TAG): String {
        val lang = baseLanguageOf(localeTag)
        val template = lookupTemplate(cue.id, lang) ?: lookupTemplate(cue.id, "en").orEmpty()
        if (cue.id == CueId.COUNTDOWN_NUMBER) {
            return formatCountdownNumber(cue.count ?: 0, lang)
        }
        val sideWord = localizeSide(cue.side ?: CueSide.LEFT, lang)
        val countVal = (cue.count ?: 0).toString()
        val expectedVal = (cue.expected ?: 0).toString()
        val personVal = (cue.person ?: 1).toString()
        return template
            .replace("{side}", sideWord)
            .replace("{count}", countVal)
            .replace("{expected}", expectedVal)
            .replace("{person}", personVal)
    }

    fun format(id: CueId, localeTag: String = DEFAULT_LOCALE_TAG): String =
        format(CoachCue(id), localeTag)

    fun hasTranslation(id: CueId, baseLanguage: String): Boolean =
        when (baseLanguage.lowercase()) {
            "en" -> ENGLISH.containsKey(id)
            "ta" -> TAMIL.containsKey(id)
            "hi" -> HINDI.containsKey(id)
            "es" -> SPANISH.containsKey(id)
            "fr" -> FRENCH.containsKey(id)
            "de" -> GERMAN.containsKey(id)
            else -> false
        }

    private fun lookupTemplate(id: CueId, lang: String): String? = when (lang) {
        "ta" -> TAMIL[id]
        "hi" -> HINDI[id]
        "es" -> SPANISH[id]
        "fr" -> FRENCH[id]
        "de" -> GERMAN[id]
        else -> ENGLISH[id]
    }

    private fun formatCountdownNumber(n: Int, lang: String): String {
        if (lang == "en") return n.toString()
        val words = when (lang) {
            "ta" -> listOf("", "ஒன்று", "இரண்டு", "மூன்று", "நான்கு", "ஐந்து")
            "hi" -> listOf("", "एक", "दो", "तीन", "चार", "पाँच")
            "es" -> listOf("", "uno", "dos", "tres", "cuatro", "cinco")
            "fr" -> listOf("", "un", "deux", "trois", "quatre", "cinq")
            "de" -> listOf("", "eins", "zwei", "drei", "vier", "fünf")
            else -> emptyList()
        }
        return words.getOrNull(n)?.takeIf { it.isNotBlank() } ?: n.toString()
    }

    private fun localizeSide(side: CueSide, lang: String): String = when (lang) {
        "ta" -> if (side == CueSide.LEFT) "இடது" else "வலது"
        "hi" -> if (side == CueSide.LEFT) "बाएँ" else "दाएँ"
        "es" -> if (side == CueSide.LEFT) "izquierda" else "derecha"
        "fr" -> if (side == CueSide.LEFT) "gauche" else "droite"
        "de" -> if (side == CueSide.LEFT) "linke" else "rechte"
        else -> if (side == CueSide.LEFT) "left" else "right"
    }

    private val ENGLISH: Map<CueId, String> = mapOf(
        CueId.NO_PERSON to "No person detected",
        CueId.STEP_INTO_FRAME_BEGIN to "Step into the frame to begin.",
        CueId.NO_PERSON_LOW_LIGHT to "Lighting is dim or backlit — face a light source.",
        CueId.NO_PERSON_GROUP to "Step back so everyone fits inside the frame.",
        CueId.NO_PERSON_PHOTOGRAPHER to "Point the camera at your subject to start framing tips.",
        CueId.NO_PERSON_FULL_BODY to "Step back so your full body fits inside the frame.",
        CueId.NO_PERSON_DEFAULT to "Move into view — keep your head and shoulders clear.",
        CueId.PICK_POSE_GUIDE to "Pick a pose guide to start alignment coaching.",

        CueId.STEP_INTO_FRAME_BODY to "Step into the frame so your body is clearly visible.",
        CueId.LOW_LIGHT_FACE_SOURCE to "Lighting is low — face a light source or move somewhere brighter.",
        CueId.SHOW_BOTH_SHOULDERS to "Make sure both shoulders are inside the frame.",
        CueId.STEP_BACK_FULL_BODY to "Move slightly farther back so your full body fits in frame.",
        CueId.KEEP_HANDS_VISIBLE to "Keep your hands visible inside the frame.",
        CueId.STEP_BACK_HOLD_STILL to "Step back slightly and hold still for a moment.",
        CueId.IMPROVE_LIGHTING_TRACKING to "Improve lighting for steadier tracking.",
        CueId.HOLD_READY_TO_CAPTURE to "Hold your current position — ready to capture.",
        CueId.KEEP_WHOLE_POSE_IN_FRAME to "Keep your whole pose inside the frame.",
        CueId.HOLD_STILL to "Hold still for a moment.",
        CueId.TURN_SHOULDERS_SIDEWAYS to "Turn your shoulders slightly sideways.",
        CueId.TURN_SHOULDERS_CAMERA to "Turn your shoulders slightly toward the camera.",
        CueId.BEND_ELBOW to "Bend your {side} elbow slightly.",
        CueId.STRAIGHTEN_ELBOW to "Straighten your {side} elbow a little.",
        CueId.RAISE_HAND to "Raise your {side} hand slightly.",
        CueId.LOWER_HAND to "Lower your {side} hand slightly.",
        CueId.BEND_KNEE to "Bend your {side} knee slightly.",
        CueId.STRAIGHTEN_KNEE to "Straighten your {side} knee slightly.",
        CueId.STEP_LEG_OUTWARD to "Step your {side} leg slightly outward.",
        CueId.BRING_LEG_CLOSER to "Bring your {side} leg slightly closer.",
        CueId.ADJUST_ELBOW_DEFAULT to "Adjust your {side} elbow angle slightly.",
        CueId.ADJUST_ARM_DEFAULT to "Raise or lower your {side} arm to match.",
        CueId.ADJUST_HIP_DEFAULT to "Shift your {side} leg stance slightly.",
        CueId.ADJUST_KNEE_DEFAULT to "Bend or straighten your {side} knee slightly.",

        CueId.VOICE_POSE_READY to "Your pose is ready.",
        CueId.VOICE_PHOTO_CAPTURED to "Photo captured.",
        CueId.COUNTDOWN_NUMBER to "{count}",
        CueId.GET_READY to "Get ready",
        CueId.HOLD_STEADY to "Hold steady",
        CueId.SAVE_POSE_IN to "Save pose in",
        CueId.HOLD_YOUR_POSE to "Hold your pose",

        CueId.COMP_DIM_LIGHT to "Lighting is dim — move toward a light source.",
        CueId.COMP_BRIGHT_HIGHLIGHTS to "Highlights look bright — avoid direct glare.",
        CueId.COMP_POINT_AT_SUBJECT to "Point the camera so your subject fits inside the frame.",
        CueId.COMP_STEP_BACK_SUBJECT to "Step back slightly so the full subject is visible.",
        CueId.COMP_TILT_UP_HEADROOM to "Tilt slightly up — leave a little headroom.",
        CueId.COMP_FEET_CUT_OFF to "Avoid cutting off the feet — step back slightly.",
        CueId.COMP_EXCESSIVE_HEADROOM to "Reduce excessive headroom above the subject.",
        CueId.COMP_MOVE_CLOSER to "Move closer to fill more of the frame.",
        CueId.COMP_SHIFT_IN_FRAME to "Shift slightly {side} to stay in frame.",
        CueId.COMP_MOVE_CAMERA to "Move the camera slightly {side}.",
        CueId.COMP_STEP_BALANCE to "Step slightly {side} to balance framing.",
        CueId.COMP_PAN_BALANCE to "Pan slightly {side} to balance framing.",
        CueId.COMP_LOW_LIGHT_FACE to "Low light detected — face your subject toward light.",
        CueId.COMP_VERY_BRIGHT_EXPOSURE to "Scene is very bright — tap to lower exposure.",
        CueId.COMP_BALANCED_READY to "Composition looks balanced — ready to shoot.",
        CueId.COMP_LEVEL_HORIZON to "Level horizon — tilt camera slightly {side}.",

        CueId.GROUP_EDGE_CLIPPED to "Someone is close to the frame edge — step back slightly.",
        CueId.GROUP_LOW_LIGHT_COUNT to "Low light — detected {count} of {expected} people. Add light or step closer.",
        CueId.GROUP_COUNT_PARTIAL to "Detected {count} of {expected} people. Move into frame.",
        CueId.GROUP_ALL_FRAMED to "All {count} people framed clearly.",
        CueId.MULTI_PERSON_PREFIX to "Person {person}: ",
        CueId.MULTI_PERSON_EDGE to "Person {person} is close to the edge — step back slightly.",
        CueId.MULTI_ALL_READY to "Everyone aligned — ready to capture."
    )

    private val TAMIL: Map<CueId, String> = mapOf(
        CueId.NO_PERSON to "நபர் கண்டறியப்படவில்லை",
        CueId.STEP_INTO_FRAME_BEGIN to "தொடங்க சட்டத்திற்குள் வாருங்கள்.",
        CueId.NO_PERSON_LOW_LIGHT to "வெளிச்சம் குறைவாக உள்ளது — ஒளி இருக்கும் பக்கம் திரும்புங்கள்.",
        CueId.NO_PERSON_GROUP to "அனைவரும் சட்டத்தில் தெரிய பின்னால் செல்லுங்கள்.",
        CueId.NO_PERSON_PHOTOGRAPHER to "வழிகாட்டுதலுக்கு கேமராவை நபரை நோக்கிப் பிடியுங்கள்.",
        CueId.NO_PERSON_FULL_BODY to "முழு உடலும் தெரிய சிறிது பின்னால் செல்லுங்கள்.",
        CueId.NO_PERSON_DEFAULT to "தலை மற்றும் தோள்கள் தெளிவாகத் தெரிய உள்ளே வாருங்கள்.",
        CueId.PICK_POSE_GUIDE to "பயிற்சியைத் தொடங்க ஒரு போஸைத் தேர்ந்தெடுக்கவும்.",

        CueId.STEP_INTO_FRAME_BODY to "உடல் தெளிவாகத் தெரிய சட்டத்திற்குள் வாருங்கள்.",
        CueId.LOW_LIGHT_FACE_SOURCE to "வெளிச்சம் குறைவாக உள்ளது — ஒளி உள்ள இடத்திற்குச் செல்லுங்கள்.",
        CueId.SHOW_BOTH_SHOULDERS to "இரு தோள்களும் சட்டத்திற்குள் இருப்பதை உறுதி செய்யுங்கள்.",
        CueId.STEP_BACK_FULL_BODY to "முழு உடலும் பொருந்த சிறிது பின்னால் செல்லுங்கள்.",
        CueId.KEEP_HANDS_VISIBLE to "கைகளைச் சட்டத்திற்குள் தெளிவாக வைத்திருங்கள்.",
        CueId.STEP_BACK_HOLD_STILL to "சிறிது பின்னால் சென்று அசையாமல் நில்லுங்கள்.",
        CueId.IMPROVE_LIGHTING_TRACKING to "சிறந்த கண்காணிப்புக்கு வெளிச்சத்தை அதிகரியுங்கள்.",
        CueId.HOLD_READY_TO_CAPTURE to "இந்த நிலையிலேயே இருங்கள் — படம் எடுக்கத் தயார்.",
        CueId.KEEP_WHOLE_POSE_IN_FRAME to "முழு போஸையும் சட்டத்திற்குள் வைத்திருங்கள்.",
        CueId.HOLD_STILL to "சிறிது நேரம் அசையாமல் இருங்கள்.",
        CueId.TURN_SHOULDERS_SIDEWAYS to "தோள்களைச் சிறிது பக்கவாட்டில் திருப்புங்கள்.",
        CueId.TURN_SHOULDERS_CAMERA to "தோள்களைச் சிறிது கேமராவை நோக்கித் திருப்புங்கள்.",
        CueId.BEND_ELBOW to "{side} முழங்கையைச் சிறிது வளைக்கவும்.",
        CueId.STRAIGHTEN_ELBOW to "{side} முழங்கையைச் சிறிது நேராக்கவும்.",
        CueId.RAISE_HAND to "{side} கையைச் சிறிது உயர்த்தவும்.",
        CueId.LOWER_HAND to "{side} கையைச் சிறிது தாழ்த்தவும்.",
        CueId.BEND_KNEE to "{side} முழங்காலைச் சிறிது வளைக்கவும்.",
        CueId.STRAIGHTEN_KNEE to "{side} முழங்காலைச் சிறிது நேராக்கவும்.",
        CueId.STEP_LEG_OUTWARD to "{side} காலைச் சிறிது வெளியே வைக்கவும்.",
        CueId.BRING_LEG_CLOSER to "{side} காலைச் சிறிது அருகில் கொண்டு வாருங்கள்.",
        CueId.ADJUST_ELBOW_DEFAULT to "{side} முழங்கை கோணத்தைச் சிறிது சரிசெய்யவும்.",
        CueId.ADJUST_ARM_DEFAULT to "{side} கையைப் பொருந்த உயர்த்தவும் அல்லது தாழ்த்தவும்.",
        CueId.ADJUST_HIP_DEFAULT to "{side} கால் நிலையைச் சிறிது மாற்றவும்.",
        CueId.ADJUST_KNEE_DEFAULT to "{side} முழங்காலைச் சிறிது வளைக்கவும் அல்லது நேராக்கவும்.",

        CueId.VOICE_POSE_READY to "உங்கள் போஸ் தயாராக உள்ளது.",
        CueId.VOICE_PHOTO_CAPTURED to "புகைப்படம் எடுக்கப்பட்டது.",
        CueId.COUNTDOWN_NUMBER to "{count}",
        CueId.GET_READY to "தயாராகுங்கள்",
        CueId.HOLD_STEADY to "அசையாமல் இருங்கள்",
        CueId.SAVE_POSE_IN to "போஸ் சேமிக்க",
        CueId.HOLD_YOUR_POSE to "போஸை அப்படியே பிடியுங்கள்",

        CueId.COMP_DIM_LIGHT to "வெளிச்சம் குறைவாக உள்ளது — ஒளிக்கு அருகில் செல்லுங்கள்.",
        CueId.COMP_BRIGHT_HIGHLIGHTS to "ஒளி மிக அதிகமாக உள்ளது — நேரடிப் பிரகாசத்தைத் தவிர்க்கவும்.",
        CueId.COMP_POINT_AT_SUBJECT to "நபர் சட்டத்தில் தெரியும்படி கேமராவைத் திருப்புங்கள்.",
        CueId.COMP_STEP_BACK_SUBJECT to "முழு நபரும் தெரிய சிறிது பின்னால் செல்லுங்கள்.",
        CueId.COMP_TILT_UP_HEADROOM to "தலைக்கு மேல் இடம் விட கேமராவைச் சிறிது உயர்த்துங்கள்.",
        CueId.COMP_FEET_CUT_OFF to "கால்கள் வெட்டப்படாமல் இருக்கச் சிறிது பின்னால் செல்லுங்கள்.",
        CueId.COMP_EXCESSIVE_HEADROOM to "தலைக்கு மேலே உள்ள அதிக இடத்தைக் குறைக்கவும்.",
        CueId.COMP_MOVE_CLOSER to "சட்டத்தை நன்றாக நிரப்ப அருகில் செல்லுங்கள்.",
        CueId.COMP_SHIFT_IN_FRAME to "சட்டத்தில் இருக்க {side} பக்கம் சிறிது நகரவும்.",
        CueId.COMP_MOVE_CAMERA to "கேமராவை {side} பக்கம் சிறிது நகர்த்தவும்.",
        CueId.COMP_STEP_BALANCE to "சமநிலைக்கு {side} பக்கம் சிறிது அடி எடுத்து வைக்கவும்.",
        CueId.COMP_PAN_BALANCE to "சமநிலைக்கு கேமராவை {side} பக்கம் திருப்பவும்.",
        CueId.COMP_LOW_LIGHT_FACE to "குறைந்த வெளிச்சம் — நபரை ஒளி நோக்கித் திருப்பவும்.",
        CueId.COMP_VERY_BRIGHT_EXPOSURE to "காட்சி மிகப் பிரகாசம் — ஒளியைக் குறைக்கத் தட்டவும்.",
        CueId.COMP_BALANCED_READY to "அமைப்பு சீராக உள்ளது — படம் எடுக்கத் தயார்.",
        CueId.COMP_LEVEL_HORIZON to "கேமராவை நேராக்க {side} பக்கம் சிறிது சாய்க்கவும்.",

        CueId.GROUP_EDGE_CLIPPED to "ஒருவர் விளிம்பிற்கு அருகில் உள்ளார் — சிறிது பின்னால் செல்லுங்கள்.",
        CueId.GROUP_LOW_LIGHT_COUNT to "குறைந்த வெளிச்சம் — {expected} பேரில் {count} பேர் தெரிகிறார்கள்.",
        CueId.GROUP_COUNT_PARTIAL to "{expected} பேரில் {count} பேர் தெரிகிறார்கள். சட்டத்திற்குள் வாருங்கள்.",
        CueId.GROUP_ALL_FRAMED to "{count} பேரும் தெளிவாகச் சட்டத்தில் உள்ளனர்.",
        CueId.MULTI_PERSON_PREFIX to "நபர் {person}: ",
        CueId.MULTI_PERSON_EDGE to "நபர் {person} விளிம்பிற்கு அருகில் உள்ளார் — சிறிது பின்னால் செல்லுங்கள்.",
        CueId.MULTI_ALL_READY to "அனைவரும் சீராக உள்ளனர் — படம் எடுக்கத் தயார்."
    )

    private val HINDI: Map<CueId, String> = mapOf(
        CueId.NO_PERSON to "कोई व्यक्ति नहीं दिखा",
        CueId.STEP_INTO_FRAME_BEGIN to "शुरू करने के लिए फ़्रेम में आएँ।",
        CueId.NO_PERSON_LOW_LIGHT to "रोशनी कम है — रोशनी की ओर मुख करें।",
        CueId.NO_PERSON_GROUP to "सभी को फ़्रेम में लाने के लिए पीछे हटें।",
        CueId.NO_PERSON_PHOTOGRAPHER to "टिप्स के लिए कैमरा विषय की ओर रखें।",
        CueId.NO_PERSON_FULL_BODY to "पूरा शरीर दिखाने के लिए थोड़ा पीछे हटें।",
        CueId.NO_PERSON_DEFAULT to "सिर और कंधे साफ़ दिखने के लिए सामने आएँ।",
        CueId.PICK_POSE_GUIDE to "कोचिंग शुरू करने के लिए एक पोज़ चुनें।",

        CueId.STEP_INTO_FRAME_BODY to "शरीर साफ़ दिखने के लिए फ़्रेम में आएँ।",
        CueId.LOW_LIGHT_FACE_SOURCE to "रोशनी कम है — रोशनी की ओर जाएँ या उजाली जगह चुनें।",
        CueId.SHOW_BOTH_SHOULDERS to "सुनिश्चित करें कि दोनों कंधे फ़्रेम के अंदर हों।",
        CueId.STEP_BACK_FULL_BODY to "पूरा शरीर फ़्रेम में लाने के लिए थोड़ा पीछे हटें।",
        CueId.KEEP_HANDS_VISIBLE to "अपने हाथ फ़्रेम के अंदर साफ़ रखें।",
        CueId.STEP_BACK_HOLD_STILL to "थोड़ा पीछे हटें और एक पल स्थिर रहें।",
        CueId.IMPROVE_LIGHTING_TRACKING to "बेहतर ट्रैकिंग के लिए रोशनी बढ़ाएँ।",
        CueId.HOLD_READY_TO_CAPTURE to "इसी स्थिति में रुकें — फोटो के लिए तैयार।",
        CueId.KEEP_WHOLE_POSE_IN_FRAME to "पूरा पोज़ फ़्रेम के अंदर रखें।",
        CueId.HOLD_STILL to "एक पल के लिए स्थिर रहें।",
        CueId.TURN_SHOULDERS_SIDEWAYS to "कंधे थोड़ा तिरछे करें।",
        CueId.TURN_SHOULDERS_CAMERA to "कंधे थोड़ा कैमरे की ओर घुमाएँ।",
        CueId.BEND_ELBOW to "{side} कोहनी को थोड़ा मोड़ें।",
        CueId.STRAIGHTEN_ELBOW to "{side} कोहनी को थोड़ा सीधा करें।",
        CueId.RAISE_HAND to "{side} हाथ को थोड़ा ऊपर उठाएँ।",
        CueId.LOWER_HAND to "{side} हाथ को थोड़ा नीचे करें।",
        CueId.BEND_KNEE to "{side} घुटने को थोड़ा मोड़ें।",
        CueId.STRAIGHTEN_KNEE to "{side} घुटने को थोड़ा सीधा करें।",
        CueId.STEP_LEG_OUTWARD to "{side} पैर को थोड़ा बाहर रखें।",
        CueId.BRING_LEG_CLOSER to "{side} पैर को थोड़ा पास लाएँ।",
        CueId.ADJUST_ELBOW_DEFAULT to "{side} कोहनी का कोण थोड़ा ठीक करें।",
        CueId.ADJUST_ARM_DEFAULT to "मिलान के लिए {side} बाँह ऊपर या नीचे करें।",
        CueId.ADJUST_HIP_DEFAULT to "{side} पैर की स्थिति थोड़ा बदलें।",
        CueId.ADJUST_KNEE_DEFAULT to "{side} घुटने को थोड़ा मोड़ें या सीधा करें।",

        CueId.VOICE_POSE_READY to "आपका पोज़ तैयार है।",
        CueId.VOICE_PHOTO_CAPTURED to "फोटो कैप्चर हो गई।",
        CueId.COUNTDOWN_NUMBER to "{count}",
        CueId.GET_READY to "तैयार रहें",
        CueId.HOLD_STEADY to "स्थिर रहें",
        CueId.SAVE_POSE_IN to "पोज़ सेव होगा",
        CueId.HOLD_YOUR_POSE to "अपना पोज़ बनाए रखें",

        CueId.COMP_DIM_LIGHT to "रोशनी कम है — प्रकाश के पास जाएँ।",
        CueId.COMP_BRIGHT_HIGHLIGHTS to "तेज़ रोशनी है — सीधी चमक से बचें।",
        CueId.COMP_POINT_AT_SUBJECT to "कैमरा विषय की ओर करें ताकि वह फ़्रेम में आए।",
        CueId.COMP_STEP_BACK_SUBJECT to "पूरा विषय दिखाने के लिए थोड़ा पीछे हटें।",
        CueId.COMP_TILT_UP_HEADROOM to "सिर के ऊपर जगह छोड़ने के लिए कैमरा थोड़ा ऊपर करें।",
        CueId.COMP_FEET_CUT_OFF to "पैर न कटें — थोड़ा पीछे हटें।",
        CueId.COMP_EXCESSIVE_HEADROOM to "सिर के ऊपर अतिरिक्त जगह कम करें।",
        CueId.COMP_MOVE_CLOSER to "फ़्रेम भरने के लिए थोड़ा पास जाएँ।",
        CueId.COMP_SHIFT_IN_FRAME to "फ़्रेम में रहने के लिए थोड़ा {side} खिसकें।",
        CueId.COMP_MOVE_CAMERA to "कैमरा थोड़ा {side} करें।",
        CueId.COMP_STEP_BALANCE to "संतुलन के लिए थोड़ा {side} हटें।",
        CueId.COMP_PAN_BALANCE to "संतुलन के लिए कैमरा थोड़ा {side} घुमाएँ।",
        CueId.COMP_LOW_LIGHT_FACE to "कम रोशनी — विषय का मुख रोशनी की ओर रखें।",
        CueId.COMP_VERY_BRIGHT_EXPOSURE to "दृश्य बहुत उजला है — एक्सपोज़र कम करने के लिए टैप करें।",
        CueId.COMP_BALANCED_READY to "फ़्रेमिंग संतुलित है — शूट करने के लिए तैयार।",
        CueId.COMP_LEVEL_HORIZON to "सीधा रखने के लिए कैमरा थोड़ा {side} झुकाएँ।",

        CueId.GROUP_EDGE_CLIPPED to "कोई किनारे के बहुत पास है — थोड़ा पीछे हटें।",
        CueId.GROUP_LOW_LIGHT_COUNT to "कम रोशनी — {expected} में से {count} लोग दिख रहे हैं।",
        CueId.GROUP_COUNT_PARTIAL to "{expected} में से {count} लोग दिख रहे हैं। फ़्रेम में आएँ।",
        CueId.GROUP_ALL_FRAMED to "सभी {count} लोग साफ़ फ़्रेम में हैं।",
        CueId.MULTI_PERSON_PREFIX to "व्यक्ति {person}: ",
        CueId.MULTI_PERSON_EDGE to "व्यक्ति {person} किनारे के पास है — थोड़ा पीछे हटें।",
        CueId.MULTI_ALL_READY to "सभी सही स्थिति में हैं — फ़ोटो लेने के लिए तैयार।"
    )

    private val SPANISH: Map<CueId, String> = mapOf(
        CueId.NO_PERSON to "No se detecta ninguna persona",
        CueId.STEP_INTO_FRAME_BEGIN to "Entra en el encuadre para empezar.",
        CueId.NO_PERSON_LOW_LIGHT to "Poca luz o contraluz — mira hacia una fuente de luz.",
        CueId.NO_PERSON_GROUP to "Aléjate para que todos quepan en el encuadre.",
        CueId.NO_PERSON_PHOTOGRAPHER to "Apunta la cámara al sujeto para recibir consejos.",
        CueId.NO_PERSON_FULL_BODY to "Aléjate para que todo tu cuerpo entre en el encuadre.",
        CueId.NO_PERSON_DEFAULT to "Entra en vista — mantén cabeza y hombros despejados.",
        CueId.PICK_POSE_GUIDE to "Elige una guía de pose para empezar.",

        CueId.STEP_INTO_FRAME_BODY to "Entra en el encuadre para ver tu cuerpo con claridad.",
        CueId.LOW_LIGHT_FACE_SOURCE to "Poca luz — acércate a una fuente de luz.",
        CueId.SHOW_BOTH_SHOULDERS to "Asegúrate de que ambos hombros estén en el encuadre.",
        CueId.STEP_BACK_FULL_BODY to "Da un paso atrás para encuadrar todo el cuerpo.",
        CueId.KEEP_HANDS_VISIBLE to "Mantén las manos visibles dentro del encuadre.",
        CueId.STEP_BACK_HOLD_STILL to "Aléjate un poco y quédate quieto un momento.",
        CueId.IMPROVE_LIGHTING_TRACKING to "Mejora la luz para un seguimiento más estable.",
        CueId.HOLD_READY_TO_CAPTURE to "Mantén esa postura — listo para capturar.",
        CueId.KEEP_WHOLE_POSE_IN_FRAME to "Mantén toda la pose dentro del encuadre.",
        CueId.HOLD_STILL to "Quédate quieto un momento.",
        CueId.TURN_SHOULDERS_SIDEWAYS to "Gira los hombros ligeramente de lado.",
        CueId.TURN_SHOULDERS_CAMERA to "Gira los hombros ligeramente hacia la cámara.",
        CueId.BEND_ELBOW to "Flexiona un poco el codo {side}.",
        CueId.STRAIGHTEN_ELBOW to "Estira un poco el codo {side}.",
        CueId.RAISE_HAND to "Levanta un poco la mano {side}.",
        CueId.LOWER_HAND to "Baja un poco la mano {side}.",
        CueId.BEND_KNEE to "Flexiona un poco la rodilla {side}.",
        CueId.STRAIGHTEN_KNEE to "Estira un poco la rodilla {side}.",
        CueId.STEP_LEG_OUTWARD to "Separa un poco la pierna {side}.",
        CueId.BRING_LEG_CLOSER to "Acerca un poco la pierna {side}.",
        CueId.ADJUST_ELBOW_DEFAULT to "Ajusta el ángulo del codo {side}.",
        CueId.ADJUST_ARM_DEFAULT to "Sube o baja el brazo {side} para igualar.",
        CueId.ADJUST_HIP_DEFAULT to "Ajusta ligeramente la pierna {side}.",
        CueId.ADJUST_KNEE_DEFAULT to "Flexiona o estira la rodilla {side}.",

        CueId.VOICE_POSE_READY to "Tu pose está lista.",
        CueId.VOICE_PHOTO_CAPTURED to "Foto capturada.",
        CueId.COUNTDOWN_NUMBER to "{count}",
        CueId.GET_READY to "Prepárate",
        CueId.HOLD_STEADY to "Mantente quieto",
        CueId.SAVE_POSE_IN to "Guardar pose en",
        CueId.HOLD_YOUR_POSE to "Mantén tu pose",

        CueId.COMP_DIM_LIGHT to "Poca luz — muévete hacia una fuente de luz.",
        CueId.COMP_BRIGHT_HIGHLIGHTS to "Hay demasiada luz — evita el deslumbramiento.",
        CueId.COMP_POINT_AT_SUBJECT to "Apunta la cámara para encuadrar al sujeto.",
        CueId.COMP_STEP_BACK_SUBJECT to "Aléjate un poco para ver al sujeto completo.",
        CueId.COMP_TILT_UP_HEADROOM to "Inclina un poco arriba para dejar aire sobre la cabeza.",
        CueId.COMP_FEET_CUT_OFF to "Evita cortar los pies — aléjate un poco.",
        CueId.COMP_EXCESSIVE_HEADROOM to "Reduce el espacio vacío sobre la cabeza.",
        CueId.COMP_MOVE_CLOSER to "Acércate para llenar mejor el encuadre.",
        CueId.COMP_SHIFT_IN_FRAME to "Muévete un poco a la {side} para seguir en cuadro.",
        CueId.COMP_MOVE_CAMERA to "Mueve la cámara un poco a la {side}.",
        CueId.COMP_STEP_BALANCE to "Da un paso a la {side} para equilibrar.",
        CueId.COMP_PAN_BALANCE to "Gira la cámara un poco a la {side} para equilibrar.",
        CueId.COMP_LOW_LIGHT_FACE to "Poca luz — orienta al sujeto hacia la luz.",
        CueId.COMP_VERY_BRIGHT_EXPOSURE to "Escena muy brillante — toca para bajar la exposición.",
        CueId.COMP_BALANCED_READY to "Composición equilibrada — listo para disparar.",
        CueId.COMP_LEVEL_HORIZON to "Nivela el horizonte — inclina la cámara a la {side}.",

        CueId.GROUP_EDGE_CLIPPED to "Alguien está cerca del borde — aléjate un poco.",
        CueId.GROUP_LOW_LIGHT_COUNT to "Poca luz — se detectan {count} de {expected} personas.",
        CueId.GROUP_COUNT_PARTIAL to "Detectadas {count} de {expected} personas. Entra en el encuadre.",
        CueId.GROUP_ALL_FRAMED to "Las {count} personas están bien encuadradas.",
        CueId.MULTI_PERSON_PREFIX to "Persona {person}: ",
        CueId.MULTI_PERSON_EDGE to "La persona {person} está cerca del borde — aléjate un poco.",
        CueId.MULTI_ALL_READY to "Todos alineados — listo para capturar."
    )

    private val FRENCH: Map<CueId, String> = mapOf(
        CueId.NO_PERSON to "Aucune personne détectée",
        CueId.STEP_INTO_FRAME_BEGIN to "Entrez dans le cadre pour commencer.",
        CueId.NO_PERSON_LOW_LIGHT to "Lumière faible — tournez-vous vers la lumière.",
        CueId.NO_PERSON_GROUP to "Reculez pour que tout le monde tienne dans le cadre.",
        CueId.NO_PERSON_PHOTOGRAPHER to "Pointez la caméra vers le sujet pour les conseils.",
        CueId.NO_PERSON_FULL_BODY to "Reculez pour cadrer tout votre corps.",
        CueId.NO_PERSON_DEFAULT to "Avancez — gardez la tête et les épaules dégagées.",
        CueId.PICK_POSE_GUIDE to "Choisissez une pose pour commencer le coaching.",

        CueId.STEP_INTO_FRAME_BODY to "Entrez dans le cadre pour être bien visible.",
        CueId.LOW_LIGHT_FACE_SOURCE to "Lumière faible — rapprochez-vous d'une source de lumière.",
        CueId.SHOW_BOTH_SHOULDERS to "Gardez les deux épaules dans le cadre.",
        CueId.STEP_BACK_FULL_BODY to "Reculez un peu pour cadrer tout le corps.",
        CueId.KEEP_HANDS_VISIBLE to "Gardez les mains visibles dans le cadre.",
        CueId.STEP_BACK_HOLD_STILL to "Reculez légèrement et restez immobile.",
        CueId.IMPROVE_LIGHTING_TRACKING to "Ajoutez de la lumière pour un suivi plus stable.",
        CueId.HOLD_READY_TO_CAPTURE to "Gardez cette position — prêt à capturer.",
        CueId.KEEP_WHOLE_POSE_IN_FRAME to "Gardez toute la pose dans le cadre.",
        CueId.HOLD_STILL to "Restez immobile un instant.",
        CueId.TURN_SHOULDERS_SIDEWAYS to "Tournez légèrement les épaules de côté.",
        CueId.TURN_SHOULDERS_CAMERA to "Tournez légèrement les épaules vers la caméra.",
        CueId.BEND_ELBOW to "Pliez légèrement le coude {side}.",
        CueId.STRAIGHTEN_ELBOW to "Tendez légèrement le coude {side}.",
        CueId.RAISE_HAND to "Levez légèrement la main {side}.",
        CueId.LOWER_HAND to "Baissez légèrement la main {side}.",
        CueId.BEND_KNEE to "Pliez légèrement le genou {side}.",
        CueId.STRAIGHTEN_KNEE to "Tendez légèrement le genou {side}.",
        CueId.STEP_LEG_OUTWARD to "Écartez légèrement la jambe {side}.",
        CueId.BRING_LEG_CLOSER to "Rapprochez légèrement la jambe {side}.",
        CueId.ADJUST_ELBOW_DEFAULT to "Ajustez l'angle du coude {side}.",
        CueId.ADJUST_ARM_DEFAULT to "Levez ou baissez le bras {side}.",
        CueId.ADJUST_HIP_DEFAULT to "Ajustez la position de la jambe {side}.",
        CueId.ADJUST_KNEE_DEFAULT to "Pliez ou tendez le genou {side}.",

        CueId.VOICE_POSE_READY to "Votre pose est prête.",
        CueId.VOICE_PHOTO_CAPTURED to "Photo prise.",
        CueId.COUNTDOWN_NUMBER to "{count}",
        CueId.GET_READY to "Préparez-vous",
        CueId.HOLD_STEADY to "Restez stable",
        CueId.SAVE_POSE_IN to "Enregistrer dans",
        CueId.HOLD_YOUR_POSE to "Gardez votre pose",

        CueId.COMP_DIM_LIGHT to "Lumière faible — approchez d'une source de lumière.",
        CueId.COMP_BRIGHT_HIGHLIGHTS to "Image très claire — évitez les reflets directs.",
        CueId.COMP_POINT_AT_SUBJECT to "Pointez la caméra pour cadrer le sujet.",
        CueId.COMP_STEP_BACK_SUBJECT to "Reculez légèrement pour voir tout le sujet.",
        CueId.COMP_TILT_UP_HEADROOM to "Inclinez vers le haut pour laisser de l'espace au-dessus.",
        CueId.COMP_FEET_CUT_OFF to "Évitez de couper les pieds — reculez légèrement.",
        CueId.COMP_EXCESSIVE_HEADROOM to "Réduisez l'espace vide au-dessus de la tête.",
        CueId.COMP_MOVE_CLOSER to "Rapprochez-vous pour remplir le cadre.",
        CueId.COMP_SHIFT_IN_FRAME to "Décalez-vous à {side} pour rester dans le cadre.",
        CueId.COMP_MOVE_CAMERA to "Déplacez la caméra vers la {side}.",
        CueId.COMP_STEP_BALANCE to "Faites un pas à {side} pour équilibrer.",
        CueId.COMP_PAN_BALANCE to "Tournez légèrement à {side} pour équilibrer.",
        CueId.COMP_LOW_LIGHT_FACE to "Lumière faible — orientez le sujet vers la lumière.",
        CueId.COMP_VERY_BRIGHT_EXPOSURE to "Scène très lumineuse — touchez pour baisser l'exposition.",
        CueId.COMP_BALANCED_READY to "Cadrage équilibré — prêt à photographier.",
        CueId.COMP_LEVEL_HORIZON to "Redressez l'horizon — inclinez vers la {side}.",

        CueId.GROUP_EDGE_CLIPPED to "Quelqu'un est près du bord — reculez un peu.",
        CueId.GROUP_LOW_LIGHT_COUNT to "Lumière faible — {count} sur {expected} personnes détectées.",
        CueId.GROUP_COUNT_PARTIAL to "{count} sur {expected} personnes détectées. Entrez dans le cadre.",
        CueId.GROUP_ALL_FRAMED to "Les {count} personnes sont bien cadrées.",
        CueId.MULTI_PERSON_PREFIX to "Personne {person} : ",
        CueId.MULTI_PERSON_EDGE to "La personne {person} est près du bord — reculez un peu.",
        CueId.MULTI_ALL_READY to "Tout le monde est aligné — prêt à capturer."
    )

    private val GERMAN: Map<CueId, String> = mapOf(
        CueId.NO_PERSON to "Keine Person erkannt",
        CueId.STEP_INTO_FRAME_BEGIN to "Tritt ins Bild, um zu beginnen.",
        CueId.NO_PERSON_LOW_LIGHT to "Zu dunkel oder Gegenlicht — dreh dich zum Licht.",
        CueId.NO_PERSON_GROUP to "Geh zurück, damit alle ins Bild passen.",
        CueId.NO_PERSON_PHOTOGRAPHER to "Richte die Kamera auf dein Motiv für Tipps.",
        CueId.NO_PERSON_FULL_BODY to "Geh zurück, damit der ganze Körper im Bild ist.",
        CueId.NO_PERSON_DEFAULT to "Komm ins Bild — Kopf und Schultern freihalten.",
        CueId.PICK_POSE_GUIDE to "Wähle eine Pose aus, um zu starten.",

        CueId.STEP_INTO_FRAME_BODY to "Tritt ins Bild, damit dein Körper klar sichtbar ist.",
        CueId.LOW_LIGHT_FACE_SOURCE to "Wenig Licht — geh näher ans Licht.",
        CueId.SHOW_BOTH_SHOULDERS to "Achte darauf, dass beide Schultern im Bild sind.",
        CueId.STEP_BACK_FULL_BODY to "Geh etwas zurück für den ganzen Körper.",
        CueId.KEEP_HANDS_VISIBLE to "Halte deine Hände sichtbar im Bild.",
        CueId.STEP_BACK_HOLD_STILL to "Geh etwas zurück und halte kurz still.",
        CueId.IMPROVE_LIGHTING_TRACKING to "Mehr Licht sorgt für ruhigeres Tracking.",
        CueId.HOLD_READY_TO_CAPTURE to "Halte diese Position — bereit für die Aufnahme.",
        CueId.KEEP_WHOLE_POSE_IN_FRAME to "Halte die ganze Pose im Bild.",
        CueId.HOLD_STILL to "Halte einen Moment still.",
        CueId.TURN_SHOULDERS_SIDEWAYS to "Dreh deine Schultern leicht zur Seite.",
        CueId.TURN_SHOULDERS_CAMERA to "Dreh deine Schultern leicht zur Kamera.",
        CueId.BEND_ELBOW to "Beuge den {side}n Ellbogen leicht.",
        CueId.STRAIGHTEN_ELBOW to "Strecke den {side}n Ellbogen leicht.",
        CueId.RAISE_HAND to "Heb die {side} Hand leicht an.",
        CueId.LOWER_HAND to "Senke die {side} Hand leicht ab.",
        CueId.BEND_KNEE to "Beuge das {side} Knie leicht.",
        CueId.STRAIGHTEN_KNEE to "Strecke das {side} Knie leicht.",
        CueId.STEP_LEG_OUTWARD to "Setz das {side} Bein etwas nach außen.",
        CueId.BRING_LEG_CLOSER to "Bring das {side} Bein etwas näher.",
        CueId.ADJUST_ELBOW_DEFAULT to "Passe den Winkel des {side}n Ellbogens an.",
        CueId.ADJUST_ARM_DEFAULT to "Heb oder senke den {side}n Arm passend.",
        CueId.ADJUST_HIP_DEFAULT to "Verändere den Stand des {side}n Beins leicht.",
        CueId.ADJUST_KNEE_DEFAULT to "Beuge oder strecke das {side} Knie leicht.",

        CueId.VOICE_POSE_READY to "Deine Pose ist bereit.",
        CueId.VOICE_PHOTO_CAPTURED to "Foto aufgenommen.",
        CueId.COUNTDOWN_NUMBER to "{count}",
        CueId.GET_READY to "Mach dich bereit",
        CueId.HOLD_STEADY to "Ruhig halten",
        CueId.SAVE_POSE_IN to "Pose speichern in",
        CueId.HOLD_YOUR_POSE to "Halte deine Pose",

        CueId.COMP_DIM_LIGHT to "Wenig Licht — beweg dich Richtung Lichtquelle.",
        CueId.COMP_BRIGHT_HIGHLIGHTS to "Sehr hell — vermeide direkte Blendung.",
        CueId.COMP_POINT_AT_SUBJECT to "Richte die Kamera auf dein Motiv.",
        CueId.COMP_STEP_BACK_SUBJECT to "Geh etwas zurück für das ganze Motiv.",
        CueId.COMP_TILT_UP_HEADROOM to "Neige leicht nach oben für etwas Kopffreiheit.",
        CueId.COMP_FEET_CUT_OFF to "Füße nicht abschneiden — geh etwas zurück.",
        CueId.COMP_EXCESSIVE_HEADROOM to "Weniger freien Platz über dem Kopf lassen.",
        CueId.COMP_MOVE_CLOSER to "Geh näher ran, um das Bild besser zu füllen.",
        CueId.COMP_SHIFT_IN_FRAME to "Geh leicht auf die {side} Seite ins Bild.",
        CueId.COMP_MOVE_CAMERA to "Beweg die Kamera leicht nach {side}.",
        CueId.COMP_STEP_BALANCE to "Tritt leicht auf die {side} Seite für Balance.",
        CueId.COMP_PAN_BALANCE to "Schwenk leicht auf die {side} Seite für Balance.",
        CueId.COMP_LOW_LIGHT_FACE to "Wenig Licht — dreh das Motiv zum Licht.",
        CueId.COMP_VERY_BRIGHT_EXPOSURE to "Szene sehr hell — tippe zum Abdunkeln.",
        CueId.COMP_BALANCED_READY to "Bildaufbau ausgewogen — bereit zum Auslösen.",
        CueId.COMP_LEVEL_HORIZON to "Horizont ausrichten — Kamera leicht nach {side} neigen.",

        CueId.GROUP_EDGE_CLIPPED to "Jemand ist nah am Bildrand — geh etwas zurück.",
        CueId.GROUP_LOW_LIGHT_COUNT to "Wenig Licht — {count} von {expected} Personen erkannt.",
        CueId.GROUP_COUNT_PARTIAL to "{count} von {expected} Personen erkannt. Ins Bild kommen.",
        CueId.GROUP_ALL_FRAMED to "Alle {count} Personen klar im Bild.",
        CueId.MULTI_PERSON_PREFIX to "Person {person}: ",
        CueId.MULTI_PERSON_EDGE to "Person {person} ist nah am Rand — geh etwas zurück.",
        CueId.MULTI_ALL_READY to "Alle ausgerichtet — bereit zur Aufnahme."
    )
}
