package com.example.data.starter

import com.example.domain.model.LandmarkIndices
import com.example.domain.model.PoseCategory
import com.example.domain.model.PoseDefinition
import com.example.domain.model.PoseDifficulty
import com.example.domain.model.PoseEnvironment
import com.example.domain.model.PoseFraming
import com.example.domain.model.PoseLandmark
import com.example.domain.model.PoseOrientation
import com.example.domain.model.PosePosture
import com.example.domain.model.PoseSetting

/**
 * Curated collection of 36 genuinely distinct starter poses spanning all 18 categories.
 * Every pose supplies validated 33-point MediaPipe BlazePose normalized coordinates [0..1]
 * so vector previews, interactive tutorials, and live matching share exact geometry.
 */
object StarterPoses {

    private fun lm(x: Float, y: Float, z: Float = 0f, v: Float = 1f) = PoseLandmark(x, y, z, v)

    /**
     * Parametric anatomical 33-point skeleton builder.
     * Coordinates use normalized canvas space where (0.5, 0.5) is center and +Y points downward.
     */
    private fun buildPose(
        headX: Float = 0.50f, headY: Float = 0.16f,
        lShX: Float = 0.59f, lShY: Float = 0.27f,
        rShX: Float = 0.41f, rShY: Float = 0.27f,
        lElX: Float = 0.64f, lElY: Float = 0.40f,
        rElX: Float = 0.36f, rElY: Float = 0.40f,
        lWrX: Float = 0.64f, lWrY: Float = 0.52f,
        rWrX: Float = 0.36f, rWrY: Float = 0.52f,
        lHipX: Float = 0.56f, lHipY: Float = 0.52f,
        rHipX: Float = 0.44f, rHipY: Float = 0.52f,
        lKnX: Float = 0.56f, lKnY: Float = 0.71f,
        rKnX: Float = 0.44f, rKnY: Float = 0.71f,
        lAnX: Float = 0.56f, lAnY: Float = 0.89f,
        rAnX: Float = 0.44f, rAnY: Float = 0.89f,
        shZ: Float = 0f,
        lowerVis: Float = 1f
    ): List<PoseLandmark> {
        val out = MutableList(33) { lm(0.5f, 0.5f, 0f, 0.5f) }
        out[LandmarkIndices.NOSE] = lm(headX, headY)
        out[LandmarkIndices.LEFT_EYE_INNER] = lm(headX + 0.015f, headY - 0.018f)
        out[LandmarkIndices.LEFT_EYE] = lm(headX + 0.025f, headY - 0.018f)
        out[LandmarkIndices.LEFT_EYE_OUTER] = lm(headX + 0.033f, headY - 0.016f)
        out[LandmarkIndices.RIGHT_EYE_INNER] = lm(headX - 0.015f, headY - 0.018f)
        out[LandmarkIndices.RIGHT_EYE] = lm(headX - 0.025f, headY - 0.018f)
        out[LandmarkIndices.RIGHT_EYE_OUTER] = lm(headX - 0.033f, headY - 0.016f)
        out[LandmarkIndices.LEFT_EAR] = lm(headX + 0.044f, headY - 0.006f)
        out[LandmarkIndices.RIGHT_EAR] = lm(headX - 0.044f, headY - 0.006f)
        out[LandmarkIndices.MOUTH_LEFT] = lm(headX + 0.016f, headY + 0.018f)
        out[LandmarkIndices.MOUTH_RIGHT] = lm(headX - 0.016f, headY + 0.018f)

        out[LandmarkIndices.LEFT_SHOULDER] = lm(lShX, lShY, shZ)
        out[LandmarkIndices.RIGHT_SHOULDER] = lm(rShX, rShY, -shZ)
        out[LandmarkIndices.LEFT_ELBOW] = lm(lElX, lElY, shZ * 0.6f)
        out[LandmarkIndices.RIGHT_ELBOW] = lm(rElX, rElY, -shZ * 0.6f)
        out[LandmarkIndices.LEFT_WRIST] = lm(lWrX, lWrY, shZ * 0.4f)
        out[LandmarkIndices.RIGHT_WRIST] = lm(rWrX, rWrY, -shZ * 0.4f)
        out[LandmarkIndices.LEFT_PINKY] = lm(lWrX + 0.01f, lWrY + 0.022f, shZ * 0.3f)
        out[LandmarkIndices.RIGHT_PINKY] = lm(rWrX - 0.01f, rWrY + 0.022f, -shZ * 0.3f)
        out[LandmarkIndices.LEFT_INDEX] = lm(lWrX + 0.004f, lWrY + 0.028f, shZ * 0.3f)
        out[LandmarkIndices.RIGHT_INDEX] = lm(rWrX - 0.004f, rWrY + 0.028f, -shZ * 0.3f)
        out[LandmarkIndices.LEFT_THUMB] = lm(lWrX - 0.008f, lWrY + 0.016f, shZ * 0.3f)
        out[LandmarkIndices.RIGHT_THUMB] = lm(rWrX + 0.008f, rWrY + 0.016f, -shZ * 0.3f)

        out[LandmarkIndices.LEFT_HIP] = lm(lHipX, lHipY, shZ * 0.4f)
        out[LandmarkIndices.RIGHT_HIP] = lm(rHipX, rHipY, -shZ * 0.4f)
        out[LandmarkIndices.LEFT_KNEE] = lm(lKnX, lKnY, 0f, lowerVis)
        out[LandmarkIndices.RIGHT_KNEE] = lm(rKnX, rKnY, 0f, lowerVis)
        out[LandmarkIndices.LEFT_ANKLE] = lm(lAnX, lAnY, 0f, lowerVis)
        out[LandmarkIndices.RIGHT_ANKLE] = lm(rAnX, rAnY, 0f, lowerVis)
        out[LandmarkIndices.LEFT_HEEL] = lm(lAnX + 0.005f, (lAnY + 0.025f).coerceAtMost(0.98f), 0f, lowerVis)
        out[LandmarkIndices.RIGHT_HEEL] = lm(rAnX - 0.005f, (rAnY + 0.025f).coerceAtMost(0.98f), 0f, lowerVis)
        out[LandmarkIndices.LEFT_FOOT_INDEX] = lm(lAnX + 0.026f, (lAnY + 0.028f).coerceAtMost(0.98f), 0f, lowerVis)
        out[LandmarkIndices.RIGHT_FOOT_INDEX] = lm(rAnX - 0.026f, (rAnY + 0.028f).coerceAtMost(0.98f), 0f, lowerVis)
        return out
    }

    val all: List<PoseDefinition> = listOf(
        // 1. CASUAL
        PoseDefinition(
            id = "casual_pocket_stand",
            name = "Relaxed Pocket Stand",
            category = PoseCategory.CASUAL,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.STREET, PoseEnvironment.PARK, PoseEnvironment.CAFE, PoseEnvironment.HOME),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Effortless everyday stance with one hand tucked casually and weight shifted onto your back leg.",
            steps = listOf(
                "Stand comfortably with feet slightly wider than hips.",
                "Turn your shoulders gently 20° to the side.",
                "Slide your left hand into your pocket while relaxing the right arm.",
                "Shift weight onto your right leg and soften your left knee.",
                "Look warmly toward the camera and hold steady."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.16f,
                lShX = 0.58f, lShY = 0.27f, rShX = 0.41f, rShY = 0.28f,
                lElX = 0.65f, lElY = 0.41f, rElX = 0.36f, rElY = 0.42f,
                lWrX = 0.57f, lWrY = 0.52f, rWrX = 0.35f, rWrY = 0.55f,
                lHipX = 0.55f, lHipY = 0.51f, rHipX = 0.43f, rHipY = 0.52f,
                lKnX = 0.59f, lKnY = 0.70f, rKnX = 0.43f, rKnY = 0.71f,
                lAnX = 0.61f, lAnY = 0.89f, rAnX = 0.44f, rAnY = 0.90f, shZ = 0.08f
            ),
            tip = "Keep your shoulders down away from your ears for a relaxed vibe."
        ),
        PoseDefinition(
            id = "casual_cross_arm_lean",
            name = "Easy Cross-Arm Chill",
            category = PoseCategory.CASUAL,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.CAFE, PoseEnvironment.HOME, PoseEnvironment.STREET),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.UPPER_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Loose, approachable upper-body pose with lightly folded forearms and a subtle head tilt.",
            steps = listOf(
                "Angle your torso slightly to the left of the lens.",
                "Fold your forearms gently in front of your waist without squeezing.",
                "Tilt your head slightly toward your front shoulder.",
                "Relax your jaw and give a natural half-smile."
            ),
            landmarks = buildPose(
                headX = 0.49f, headY = 0.18f,
                lShX = 0.61f, lShY = 0.31f, rShX = 0.39f, rShY = 0.30f,
                lElX = 0.67f, lElY = 0.48f, rElX = 0.34f, rElY = 0.48f,
                lWrX = 0.45f, lWrY = 0.50f, rWrX = 0.55f, rWrY = 0.47f,
                lHipX = 0.58f, lHipY = 0.62f, rHipX = 0.42f, rHipY = 0.62f,
                lKnX = 0.58f, lKnY = 0.80f, rKnX = 0.42f, rKnY = 0.80f,
                lAnX = 0.58f, lAnY = 0.94f, rAnX = 0.42f, rAnY = 0.94f, lowerVis = 0.4f
            )
        ),

        // 2. CINEMATIC
        PoseDefinition(
            id = "cinematic_over_shoulder",
            name = "Over-the-Shoulder Glance",
            category = PoseCategory.CINEMATIC,
            difficulty = PoseDifficulty.MEDIUM,
            environments = listOf(PoseEnvironment.STREET, PoseEnvironment.NIGHT_CITY, PoseEnvironment.TRAVEL, PoseEnvironment.MOUNTAIN),
            orientation = PoseOrientation.BOTH,
            framing = PoseFraming.UPPER_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.OUTDOOR,
            summary = "Story-driven movie frame looking calmly back over a lowered shoulder.",
            steps = listOf(
                "Turn your torso 60° away from the camera.",
                "Drop your front shoulder slightly so it frames the lower edge.",
                "Turn only your head back toward the lens or past it.",
                "Keep both arms relaxed along your sides."
            ),
            landmarks = buildPose(
                headX = 0.52f, headY = 0.17f,
                lShX = 0.56f, lShY = 0.29f, rShX = 0.43f, rShY = 0.32f,
                lElX = 0.61f, lElY = 0.46f, rElX = 0.39f, rElY = 0.49f,
                lWrX = 0.60f, lWrY = 0.61f, rWrX = 0.40f, rWrY = 0.63f,
                lHipX = 0.56f, lHipY = 0.61f, rHipX = 0.45f, rHipY = 0.61f,
                lKnX = 0.56f, lKnY = 0.79f, rKnX = 0.45f, rKnY = 0.79f,
                lAnX = 0.56f, lAnY = 0.94f, rAnX = 0.45f, rAnY = 0.94f, shZ = 0.16f, lowerVis = 0.4f
            )
        ),
        PoseDefinition(
            id = "cinematic_silhouette_horizon",
            name = "Horizon Look-Away",
            category = PoseCategory.CINEMATIC,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.MOUNTAIN, PoseEnvironment.BEACH, PoseEnvironment.NIGHT_CITY, PoseEnvironment.TRAVEL),
            orientation = PoseOrientation.LANDSCAPE,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.OUTDOOR,
            summary = "Calm profile silhouette gazing toward open scenery with poised balance.",
            steps = listOf(
                "Stand sideways to the camera facing the light or view.",
                "Bring one arm slightly forward as if holding a rail or collar.",
                "Lift your chin slightly toward the horizon.",
                "Hold completely still for crisp low-light detail."
            ),
            landmarks = buildPose(
                headX = 0.54f, headY = 0.16f,
                lShX = 0.54f, lShY = 0.27f, rShX = 0.46f, rShY = 0.28f,
                lElX = 0.60f, lElY = 0.39f, rElX = 0.42f, rElY = 0.41f,
                lWrX = 0.66f, lWrY = 0.33f, rWrX = 0.43f, rWrY = 0.54f,
                lHipX = 0.53f, lHipY = 0.52f, rHipX = 0.46f, rHipY = 0.52f,
                lKnX = 0.56f, lKnY = 0.70f, rKnX = 0.43f, rKnY = 0.70f,
                lAnX = 0.59f, lAnY = 0.89f, rAnX = 0.40f, rAnY = 0.89f, shZ = 0.18f
            )
        ),

        // 3. STREET PHOTOGRAPHY
        PoseDefinition(
            id = "street_jacket_adjust",
            name = "Jacket Collar Adjust",
            category = PoseCategory.STREET,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.STREET, PoseEnvironment.NIGHT_CITY, PoseEnvironment.TRAVEL),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.OUTDOOR,
            summary = "Candid urban energy captured mid-motion while adjusting a jacket or collar.",
            steps = listOf(
                "Step forward slightly with your left foot.",
                "Raise your right hand up to touch your collar or lapel.",
                "Keep your left arm relaxed near your waist or pocket.",
                "Look just slightly off-camera for an unforced street shot."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.16f,
                lShX = 0.59f, lShY = 0.27f, rShX = 0.40f, rShY = 0.26f,
                lElX = 0.65f, lElY = 0.41f, rElX = 0.30f, rElY = 0.37f,
                lWrX = 0.60f, lWrY = 0.53f, rWrX = 0.45f, rWrY = 0.27f,
                lHipX = 0.56f, lHipY = 0.52f, rHipX = 0.44f, rHipY = 0.52f,
                lKnX = 0.58f, lKnY = 0.70f, rKnX = 0.41f, rKnY = 0.71f,
                lAnX = 0.60f, lAnY = 0.89f, rAnX = 0.39f, rAnY = 0.88f
            )
        ),
        PoseDefinition(
            id = "street_wide_stance",
            name = "Crosswalk Confident Stance",
            category = PoseCategory.STREET,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.STREET, PoseEnvironment.NIGHT_CITY),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.OUTDOOR,
            summary = "Strong wide urban stance centered cleanly against architectural lines.",
            steps = listOf(
                "Plant your feet firmly wider than shoulder width.",
                "Place both hands near belt loops or pockets.",
                "Lift your chest slightly and keep shoulders square.",
                "Look straight ahead into the lens."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.15f,
                lShX = 0.60f, lShY = 0.27f, rShX = 0.40f, rShY = 0.27f,
                lElX = 0.68f, lElY = 0.40f, rElX = 0.32f, rElY = 0.40f,
                lWrX = 0.59f, lWrY = 0.51f, rWrX = 0.41f, rWrY = 0.51f,
                lHipX = 0.57f, lHipY = 0.51f, rHipX = 0.43f, rHipY = 0.51f,
                lKnX = 0.61f, lKnY = 0.70f, rKnX = 0.39f, rKnY = 0.70f,
                lAnX = 0.65f, lAnY = 0.89f, rAnX = 0.35f, rAnY = 0.89f
            )
        ),

        // 4. FASHION
        PoseDefinition(
            id = "fashion_editorial_hip",
            name = "Editorial Hip Pop",
            category = PoseCategory.FASHION,
            difficulty = PoseDifficulty.MEDIUM,
            environments = listOf(PoseEnvironment.STUDIO, PoseEnvironment.STREET, PoseEnvironment.TRAVEL),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Classic runway geometry creating clean diagonal triangles with arms and legs.",
            steps = listOf(
                "Push weight firmly onto your right hip.",
                "Place your left hand firmly on your waist with elbow pointing out.",
                "Step your left foot slightly forward with a gentle knee bend.",
                "Angle your chin slightly up for crisp editorial presence."
            ),
            landmarks = buildPose(
                headX = 0.49f, headY = 0.15f,
                lShX = 0.58f, lShY = 0.26f, rShX = 0.39f, rShY = 0.28f,
                lElX = 0.72f, lElY = 0.39f, rElX = 0.35f, rElY = 0.43f,
                lWrX = 0.58f, lWrY = 0.48f, rWrX = 0.34f, rWrY = 0.56f,
                lHipX = 0.54f, lHipY = 0.50f, rHipX = 0.40f, rHipY = 0.52f,
                lKnX = 0.60f, lKnY = 0.69f, rKnX = 0.42f, rKnY = 0.71f,
                lAnX = 0.58f, lAnY = 0.89f, rAnX = 0.43f, rAnY = 0.90f
            )
        ),
        PoseDefinition(
            id = "fashion_power_frame",
            name = "High-Fashion Double Frame",
            category = PoseCategory.FASHION,
            difficulty = PoseDifficulty.ADVANCED,
            environments = listOf(PoseEnvironment.STUDIO, PoseEnvironment.STREET, PoseEnvironment.NIGHT_CITY),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Bold symmetrical silhouette with raised frame arms accentuating structured outfits.",
            steps = listOf(
                "Stand tall with legs slightly apart and angled toes.",
                "Bend both elbows outward symmetrically with hands at waist or ribs.",
                "Draw shoulder blades gently back to elongate posture.",
                "Hold a calm, steady editorial gaze."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.15f,
                lShX = 0.60f, lShY = 0.26f, rShX = 0.40f, rShY = 0.26f,
                lElX = 0.75f, lElY = 0.36f, rElX = 0.25f, rElY = 0.36f,
                lWrX = 0.61f, lWrY = 0.43f, rWrX = 0.39f, rWrY = 0.43f,
                lHipX = 0.56f, lHipY = 0.51f, rHipX = 0.44f, rHipY = 0.51f,
                lKnX = 0.59f, lKnY = 0.70f, rKnX = 0.41f, rKnY = 0.70f,
                lAnX = 0.61f, lAnY = 0.89f, rAnX = 0.39f, rAnY = 0.89f
            )
        ),

        // 5. PORTRAIT
        PoseDefinition(
            id = "portrait_soft_chin_touch",
            name = "Soft Hand-Near-Chin",
            category = PoseCategory.PORTRAIT,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.STUDIO, PoseEnvironment.CAFE, PoseEnvironment.HOME, PoseEnvironment.PARK),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.UPPER_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Flattering close-up framing with one relaxed hand softly near the jawline.",
            steps = listOf(
                "Turn your shoulders slightly sideways while keeping your face forward.",
                "Lift your left elbow gently and rest fingertips lightly below your cheek.",
                "Keep your wrist straight and fingers soft — never press on your face.",
                "Relax your eyes toward the top third of the frame."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.20f,
                lShX = 0.62f, lShY = 0.34f, rShX = 0.38f, rShY = 0.35f,
                lElX = 0.69f, lElY = 0.52f, rElX = 0.34f, rElY = 0.55f,
                lWrX = 0.55f, lWrY = 0.27f, rWrX = 0.36f, rWrY = 0.69f,
                lHipX = 0.59f, lHipY = 0.66f, rHipX = 0.41f, rHipY = 0.66f,
                lKnX = 0.59f, lKnY = 0.83f, rKnX = 0.41f, rKnY = 0.83f,
                lAnX = 0.59f, lAnY = 0.95f, rAnX = 0.41f, rAnY = 0.95f, lowerVis = 0.4f
            )
        ),
        PoseDefinition(
            id = "portrait_classic_three_quarter",
            name = "Classic Three-Quarter",
            category = PoseCategory.PORTRAIT,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.STUDIO, PoseEnvironment.HOME, PoseEnvironment.PARK, PoseEnvironment.CAFE),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.UPPER_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Timeless balanced portrait with shoulders at a gentle angle and chin slightly forward.",
            steps = listOf(
                "Rotate your torso 30° away from straight-on.",
                "Drop your front shoulder slightly lower than the back one.",
                "Extend your head slightly forward and down by a tiny nod.",
                "Breathe out gently before the shutter clicks."
            ),
            landmarks = buildPose(
                headX = 0.49f, headY = 0.19f,
                lShX = 0.60f, lShY = 0.33f, rShX = 0.40f, rShY = 0.35f,
                lElX = 0.66f, lElY = 0.52f, rElX = 0.36f, rElY = 0.54f,
                lWrX = 0.63f, lWrY = 0.68f, rWrX = 0.38f, rWrY = 0.69f,
                lHipX = 0.58f, lHipY = 0.65f, rHipX = 0.42f, rHipY = 0.65f,
                lKnX = 0.58f, lKnY = 0.82f, rKnX = 0.42f, rKnY = 0.82f,
                lAnX = 0.58f, lAnY = 0.95f, rAnX = 0.42f, rAnY = 0.95f, shZ = 0.10f, lowerVis = 0.4f
            )
        ),

        // 6. SITTING
        PoseDefinition(
            id = "sitting_cafe_lean",
            name = "Cafe Forward Lean",
            category = PoseCategory.SITTING,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.CAFE, PoseEnvironment.HOME, PoseEnvironment.STUDIO),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.SITTING,
            setting = PoseSetting.INDOOR,
            summary = "Engaged seated posture leaning slightly forward with elbows resting comfortably.",
            steps = listOf(
                "Sit toward the front edge of the chair or bench.",
                "Keep your back straight and lean forward slightly from the hips.",
                "Rest your forearms loosely together near your knees.",
                "Place one foot slightly ahead of the other for depth."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.22f,
                lShX = 0.59f, lShY = 0.34f, rShX = 0.41f, rShY = 0.34f,
                lElX = 0.64f, lElY = 0.50f, rElX = 0.36f, rElY = 0.50f,
                lWrX = 0.53f, lWrY = 0.56f, rWrX = 0.47f, rWrY = 0.56f,
                lHipX = 0.57f, lHipY = 0.60f, rHipX = 0.43f, rHipY = 0.60f,
                lKnX = 0.66f, lKnY = 0.68f, rKnX = 0.35f, rKnY = 0.67f,
                lAnX = 0.63f, lAnY = 0.87f, rAnX = 0.39f, rAnY = 0.86f
            )
        ),
        PoseDefinition(
            id = "sitting_bench_relaxed",
            name = "Bench Side-Crossed Sit",
            category = PoseCategory.SITTING,
            difficulty = PoseDifficulty.MEDIUM,
            environments = listOf(PoseEnvironment.PARK, PoseEnvironment.STREET, PoseEnvironment.CAFE, PoseEnvironment.TRAVEL),
            orientation = PoseOrientation.BOTH,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.SITTING,
            setting = PoseSetting.BOTH,
            summary = "Relaxed diagonal bench sit creating clean elongated lines across the frame.",
            steps = listOf(
                "Sit angled 45° along the bench or steps.",
                "Support your torso loosely with one hand planted beside your hip.",
                "Rest your other forearm smoothly across your thigh.",
                "Slide your feet apart diagonally for a casual look."
            ),
            landmarks = buildPose(
                headX = 0.46f, headY = 0.21f,
                lShX = 0.56f, lShY = 0.33f, rShX = 0.38f, rShY = 0.35f,
                lElX = 0.64f, lElY = 0.47f, rElX = 0.31f, rElY = 0.49f,
                lWrX = 0.59f, lWrY = 0.60f, rWrX = 0.27f, rWrY = 0.62f,
                lHipX = 0.54f, lHipY = 0.60f, rHipX = 0.40f, rHipY = 0.61f,
                lKnX = 0.67f, lKnY = 0.67f, rKnX = 0.52f, rKnY = 0.72f,
                lAnX = 0.69f, lAnY = 0.87f, rAnX = 0.56f, rAnY = 0.90f
            )
        ),

        // 7. STANDING
        PoseDefinition(
            id = "standing_balanced_triangle",
            name = "Triangle Arm Stand",
            category = PoseCategory.STANDING,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.STUDIO, PoseEnvironment.HOME, PoseEnvironment.PARK, PoseEnvironment.TRAVEL),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Clean beginner-friendly stance that creates subtle negative space around the waist.",
            steps = listOf(
                "Stand tall with weight mostly on one leg.",
                "Place your right hand lightly at your waist to open a triangle shape.",
                "Let your left arm drop softly along your thigh.",
                "Relax your knees and look straight ahead."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.16f,
                lShX = 0.59f, lShY = 0.27f, rShX = 0.41f, rShY = 0.27f,
                lElX = 0.64f, lElY = 0.41f, rElX = 0.28f, rElY = 0.40f,
                lWrX = 0.63f, lWrY = 0.55f, rWrX = 0.42f, rWrY = 0.49f,
                lHipX = 0.56f, lHipY = 0.52f, rHipX = 0.44f, rHipY = 0.52f,
                lKnX = 0.56f, lKnY = 0.71f, rKnX = 0.42f, rKnY = 0.70f,
                lAnX = 0.56f, lAnY = 0.89f, rAnX = 0.40f, rAnY = 0.89f
            )
        ),
        PoseDefinition(
            id = "standing_crossed_ankle",
            name = "Crossed-Ankle Poise",
            category = PoseCategory.STANDING,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.STREET, PoseEnvironment.PARK, PoseEnvironment.HOME, PoseEnvironment.CAFE),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Slender, balanced stance gently crossing the front ankle over the back leg.",
            steps = listOf(
                "Stand straight facing 15° to the side.",
                "Cross your right ankle lightly in front of your left.",
                "Clasp your hands softly in front of your hips.",
                "Smile naturally with level shoulders."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.16f,
                lShX = 0.59f, lShY = 0.27f, rShX = 0.41f, rShY = 0.27f,
                lElX = 0.64f, lElY = 0.42f, rElX = 0.36f, rElY = 0.42f,
                lWrX = 0.53f, lWrY = 0.53f, rWrX = 0.47f, rWrY = 0.53f,
                lHipX = 0.56f, lHipY = 0.52f, rHipX = 0.44f, rHipY = 0.52f,
                lKnX = 0.54f, lKnY = 0.71f, rKnX = 0.49f, rKnY = 0.70f,
                lAnX = 0.51f, lAnY = 0.89f, rAnX = 0.56f, rAnY = 0.89f
            )
        ),

        // 8. WALKING
        PoseDefinition(
            id = "walking_natural_stride",
            name = "Natural Mid-Stride",
            category = PoseCategory.WALKING,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.STREET, PoseEnvironment.PARK, PoseEnvironment.TRAVEL, PoseEnvironment.BEACH),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.WALKING,
            setting = PoseSetting.OUTDOOR,
            summary = "Authentic forward motion pose simulating a calm slow walk toward the camera.",
            steps = listOf(
                "Step one foot cleanly ahead while letting the back heel rise slightly.",
                "Swing the opposite arm naturally forward.",
                "Keep your posture tall and relaxed.",
                "Look slightly down or directly ahead with a soft smile."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.16f,
                lShX = 0.59f, lShY = 0.27f, rShX = 0.41f, rShY = 0.27f,
                lElX = 0.67f, lElY = 0.39f, rElX = 0.34f, rElY = 0.42f,
                lWrX = 0.71f, lWrY = 0.50f, rWrX = 0.31f, rWrY = 0.53f,
                lHipX = 0.56f, lHipY = 0.51f, rHipX = 0.44f, rHipY = 0.52f,
                lKnX = 0.51f, lKnY = 0.69f, rKnX = 0.59f, rKnY = 0.70f,
                lAnX = 0.41f, lAnY = 0.88f, rAnX = 0.66f, rAnY = 0.88f
            )
        ),
        PoseDefinition(
            id = "walking_turn_back",
            name = "Walk & Look Back",
            category = PoseCategory.WALKING,
            difficulty = PoseDifficulty.MEDIUM,
            environments = listOf(PoseEnvironment.STREET, PoseEnvironment.TRAVEL, PoseEnvironment.PARK, PoseEnvironment.NIGHT_CITY),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.WALKING,
            setting = PoseSetting.OUTDOOR,
            summary = "Dynamic candid motion glancing back over your shoulder mid-step.",
            steps = listOf(
                "Begin walking at a slight diagonal across the frame.",
                "Pause with legs parted mid-stride for stability.",
                "Let your arms swing gently out from your torso.",
                "Turn your head back toward the photographer."
            ),
            landmarks = buildPose(
                headX = 0.47f, headY = 0.16f,
                lShX = 0.58f, lShY = 0.28f, rShX = 0.41f, rShY = 0.29f,
                lElX = 0.66f, lElY = 0.42f, rElX = 0.31f, rElY = 0.40f,
                lWrX = 0.69f, lWrY = 0.54f, rWrX = 0.27f, rWrY = 0.49f,
                lHipX = 0.55f, lHipY = 0.52f, rHipX = 0.44f, rHipY = 0.52f,
                lKnX = 0.63f, lKnY = 0.70f, rKnX = 0.38f, rKnY = 0.70f,
                lAnX = 0.69f, lAnY = 0.89f, rAnX = 0.34f, rAnY = 0.88f, shZ = 0.12f
            )
        ),

        // 9. TRAVEL
        PoseDefinition(
            id = "travel_landmark_arms_wide",
            name = "Open Arms Vista",
            category = PoseCategory.TRAVEL,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.MOUNTAIN, PoseEnvironment.TRAVEL, PoseEnvironment.BEACH, PoseEnvironment.PARK),
            orientation = PoseOrientation.LANDSCAPE,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.OUTDOOR,
            summary = "Joyful wide-open stance capturing expansive mountains, skylines, or viewpoints.",
            steps = listOf(
                "Plant your feet firmly slightly wider than shoulders.",
                "Raise both arms outward and slightly upward with relaxed palms.",
                "Lift your chin slightly toward the sky or scenery.",
                "Keep the horizon level in the lower or upper third."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.16f,
                lShX = 0.59f, lShY = 0.27f, rShX = 0.41f, rShY = 0.27f,
                lElX = 0.73f, lElY = 0.25f, rElX = 0.27f, rElY = 0.25f,
                lWrX = 0.86f, lWrY = 0.19f, rWrX = 0.14f, rWrY = 0.19f,
                lHipX = 0.56f, lHipY = 0.52f, rHipX = 0.44f, rHipY = 0.52f,
                lKnX = 0.58f, lKnY = 0.70f, rKnX = 0.42f, rKnY = 0.70f,
                lAnX = 0.60f, lAnY = 0.89f, rAnX = 0.40f, rAnY = 0.89f
            )
        ),
        PoseDefinition(
            id = "travel_explorer_point",
            name = "Scenic Explorer",
            category = PoseCategory.TRAVEL,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.TRAVEL, PoseEnvironment.MOUNTAIN, PoseEnvironment.STREET),
            orientation = PoseOrientation.BOTH,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.OUTDOOR,
            summary = "Storytelling travel shot with one hand on your hip and the other gesturing toward the view.",
            steps = listOf(
                "Stand with shoulders turned slightly toward the landmark.",
                "Place your right hand casually on your hip or backpack strap.",
                "Extend your left arm gently outward toward the scenic view.",
                "Turn your smile either toward the view or back at the camera."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.16f,
                lShX = 0.59f, lShY = 0.27f, rShX = 0.41f, rShY = 0.27f,
                lElX = 0.72f, lElY = 0.29f, rElX = 0.30f, rElY = 0.40f,
                lWrX = 0.84f, lWrY = 0.24f, rWrX = 0.41f, rWrY = 0.50f,
                lHipX = 0.56f, lHipY = 0.52f, rHipX = 0.44f, rHipY = 0.52f,
                lKnX = 0.58f, lKnY = 0.70f, rKnX = 0.42f, rKnY = 0.70f,
                lAnX = 0.60f, lAnY = 0.89f, rAnX = 0.41f, rAnY = 0.89f
            )
        ),

        // 10. NATURE
        PoseDefinition(
            id = "nature_sunlight_reach",
            name = "Sunbeam Reach",
            category = PoseCategory.NATURE,
            difficulty = PoseDifficulty.MEDIUM,
            environments = listOf(PoseEnvironment.PARK, PoseEnvironment.MOUNTAIN, PoseEnvironment.TRAVEL),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.OUTDOOR,
            summary = "Soft sunlit pose raising one hand gently as if shading or catching golden-hour light.",
            steps = listOf(
                "Turn slightly toward warm side lighting.",
                "Lift your left arm gracefully with wrist open near shoulder/head height.",
                "Keep your right arm trailing gently downward.",
                "Soften your back knee and exhale naturally."
            ),
            landmarks = buildPose(
                headX = 0.49f, headY = 0.16f,
                lShX = 0.58f, lShY = 0.27f, rShX = 0.40f, rShY = 0.28f,
                lElX = 0.68f, lElY = 0.21f, rElX = 0.34f, rElY = 0.43f,
                lWrX = 0.74f, lWrY = 0.10f, rWrX = 0.32f, rWrY = 0.56f,
                lHipX = 0.55f, lHipY = 0.52f, rHipX = 0.43f, rHipY = 0.52f,
                lKnX = 0.57f, lKnY = 0.70f, rKnX = 0.41f, rKnY = 0.71f,
                lAnX = 0.59f, lAnY = 0.89f, rAnX = 0.40f, rAnY = 0.89f
            )
        ),
        PoseDefinition(
            id = "nature_meadow_breeze",
            name = "Quiet Trail Pause",
            category = PoseCategory.NATURE,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.PARK, PoseEnvironment.MOUNTAIN, PoseEnvironment.TRAVEL),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.OUTDOOR,
            summary = "Grounded calm pose placing hands softly together in front of greenery.",
            steps = listOf(
                "Stand relaxed along a trail or open lawn.",
                "Bring both hands gently together just below your chest.",
                "Relax your shoulders and shift weight onto one foot.",
                "Look softly off to the side or at the camera."
            ),
            landmarks = buildPose(
                headX = 0.51f, headY = 0.16f,
                lShX = 0.59f, lShY = 0.27f, rShX = 0.41f, rShY = 0.27f,
                lElX = 0.65f, lElY = 0.41f, rElX = 0.35f, rElY = 0.41f,
                lWrX = 0.52f, lWrY = 0.46f, rWrX = 0.48f, rWrY = 0.46f,
                lHipX = 0.56f, lHipY = 0.52f, rHipX = 0.44f, rHipY = 0.52f,
                lKnX = 0.57f, lKnY = 0.70f, rKnX = 0.43f, rKnY = 0.71f,
                lAnX = 0.57f, lAnY = 0.89f, rAnX = 0.44f, rAnY = 0.89f
            )
        ),

        // 11. BEACH
        PoseDefinition(
            id = "beach_sunset_wave",
            name = "Shoreline Breeze Stand",
            category = PoseCategory.BEACH,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.BEACH, PoseEnvironment.TRAVEL),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.OUTDOOR,
            summary = "Airy coastal pose with one hand brushing wind-blown hair near the ear.",
            steps = listOf(
                "Stand near the water's edge angled slightly toward the horizon.",
                "Lift your left hand gently behind your ear as if tucking hair.",
                "Relax your right arm wide slightly away from your hip.",
                "Step one foot lightly forward into the sand."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.16f,
                lShX = 0.59f, lShY = 0.27f, rShX = 0.41f, rShY = 0.27f,
                lElX = 0.70f, lElY = 0.28f, rElX = 0.33f, rElY = 0.41f,
                lWrX = 0.56f, lWrY = 0.17f, rWrX = 0.26f, rWrY = 0.53f,
                lHipX = 0.56f, lHipY = 0.52f, rHipX = 0.44f, rHipY = 0.52f,
                lKnX = 0.58f, lKnY = 0.70f, rKnX = 0.41f, rKnY = 0.71f,
                lAnX = 0.60f, lAnY = 0.89f, rAnX = 0.40f, rAnY = 0.89f
            )
        ),
        PoseDefinition(
            id = "beach_joyful_stride",
            name = "Coastal Carefree Step",
            category = PoseCategory.BEACH,
            difficulty = PoseDifficulty.MEDIUM,
            environments = listOf(PoseEnvironment.BEACH, PoseEnvironment.PARK, PoseEnvironment.TRAVEL),
            orientation = PoseOrientation.LANDSCAPE,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.DYNAMIC,
            setting = PoseSetting.OUTDOOR,
            summary = "Playful diagonal beach step lifting one heel and letting arms float lightly outward.",
            steps = listOf(
                "Angle your body diagonally along the shoreline.",
                "Lift both arms softly out to shoulder-waist height for balance.",
                "Raise your trailing knee slightly in a buoyant step.",
                "Keep your eyes bright and smiling."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.16f,
                lShX = 0.59f, lShY = 0.27f, rShX = 0.41f, rShY = 0.27f,
                lElX = 0.71f, lElY = 0.34f, rElX = 0.29f, rElY = 0.35f,
                lWrX = 0.81f, lWrY = 0.42f, rWrX = 0.19f, rWrY = 0.43f,
                lHipX = 0.56f, lHipY = 0.51f, rHipX = 0.44f, rHipY = 0.52f,
                lKnX = 0.64f, lKnY = 0.66f, rKnX = 0.42f, rKnY = 0.71f,
                lAnX = 0.58f, lAnY = 0.81f, rAnX = 0.41f, rAnY = 0.89f
            )
        ),

        // 12. TRADITIONAL INDIAN
        PoseDefinition(
            id = "traditional_namaste_grace",
            name = "Graceful Namaste",
            category = PoseCategory.TRADITIONAL_INDIAN,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.TRADITIONAL, PoseEnvironment.HOME, PoseEnvironment.STUDIO, PoseEnvironment.PARK),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Warm, dignified festive greeting posture with centered palms and calm upright poise.",
            steps = listOf(
                "Stand tall with feet together or slightly staggered.",
                "Bring both palms gently together at the center of your chest.",
                "Keep elbows relaxed softly downward and outward.",
                "Give a gentle head bow or warm smile straight to camera."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.16f,
                lShX = 0.59f, lShY = 0.27f, rShX = 0.41f, rShY = 0.27f,
                lElX = 0.65f, lElY = 0.41f, rElX = 0.35f, rElY = 0.41f,
                lWrX = 0.515f, lWrY = 0.38f, rWrX = 0.485f, rWrY = 0.38f,
                lHipX = 0.56f, lHipY = 0.52f, rHipX = 0.44f, rHipY = 0.52f,
                lKnX = 0.55f, lKnY = 0.71f, rKnX = 0.45f, rKnY = 0.71f,
                lAnX = 0.54f, lAnY = 0.89f, rAnX = 0.46f, rAnY = 0.89f
            )
        ),
        PoseDefinition(
            id = "traditional_festive_twirl",
            name = "Festive Drape Hold",
            category = PoseCategory.TRADITIONAL_INDIAN,
            difficulty = PoseDifficulty.MEDIUM,
            environments = listOf(PoseEnvironment.TRADITIONAL, PoseEnvironment.HOME, PoseEnvironment.STUDIO, PoseEnvironment.NIGHT_CITY),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Classic festive ethnic wear stance framing a dupatta, saree pallu, or kurta cleanly.",
            steps = listOf(
                "Angle your shoulders 25° to showcase embroidery or drape lines.",
                "Lift your left hand softly outward at hip-waist level to hold the drape.",
                "Rest your right hand lightly near your waist or forearm.",
                "Place one foot subtly ahead and hold a poised expression."
            ),
            landmarks = buildPose(
                headX = 0.49f, headY = 0.16f,
                lShX = 0.58f, lShY = 0.27f, rShX = 0.40f, rShY = 0.28f,
                lElX = 0.69f, lElY = 0.38f, rElX = 0.32f, rElY = 0.42f,
                lWrX = 0.74f, lWrY = 0.48f, rWrX = 0.43f, rWrY = 0.48f,
                lHipX = 0.55f, lHipY = 0.52f, rHipX = 0.43f, rHipY = 0.52f,
                lKnX = 0.58f, lKnY = 0.70f, rKnX = 0.42f, rKnY = 0.71f,
                lAnX = 0.60f, lAnY = 0.89f, rAnX = 0.42f, rAnY = 0.89f, shZ = 0.09f
            )
        ),

        // 13. COUPLE (Expected 2 — full left-to-right reference figures for multi-person scoring)
        PoseDefinition(
            id = "couple_shoulder_lean",
            name = "Close Shoulder Lean",
            category = PoseCategory.COUPLE,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.PARK, PoseEnvironment.BEACH, PoseEnvironment.STREET, PoseEnvironment.TRADITIONAL),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Stand side-by-side leaning gently inward so heads and shoulders form a warm triangle.",
            steps = listOf(
                "Stand shoulder-to-shoulder angled subtly toward each other.",
                "Let the closer arm wrap lightly around your partner's waist or arm.",
                "Keep outer arms relaxed near pockets or softly clasped.",
                "Tilt heads gently inward and keep both faces well lit."
            ),
            landmarks = buildPose(
                headX = 0.36f, headY = 0.17f,
                lShX = 0.43f, lShY = 0.28f, rShX = 0.27f, rShY = 0.27f,
                lElX = 0.50f, lElY = 0.39f, rElX = 0.22f, rElY = 0.41f,
                lWrX = 0.57f, lWrY = 0.44f, rWrX = 0.24f, rWrY = 0.53f,
                lHipX = 0.41f, lHipY = 0.52f, rHipX = 0.30f, rHipY = 0.52f,
                lKnX = 0.42f, lKnY = 0.71f, rKnX = 0.29f, rKnY = 0.71f,
                lAnX = 0.43f, lAnY = 0.89f, rAnX = 0.29f, rAnY = 0.89f
            ),
            extraFigures = listOf(
                buildPose(
                    headX = 0.64f, headY = 0.18f,
                    lShX = 0.73f, lShY = 0.28f, rShX = 0.57f, rShY = 0.29f,
                    lElX = 0.78f, lElY = 0.41f, rElX = 0.50f, rElY = 0.40f,
                    lWrX = 0.76f, lWrY = 0.53f, rWrX = 0.44f, rWrY = 0.45f,
                    lHipX = 0.70f, lHipY = 0.53f, rHipX = 0.59f, rHipY = 0.53f,
                    lKnX = 0.71f, lKnY = 0.71f, rKnX = 0.58f, rKnY = 0.71f,
                    lAnX = 0.71f, lAnY = 0.89f, rAnX = 0.57f, rAnY = 0.89f
                )
            ),
            expectedPeople = 2
        ),
        PoseDefinition(
            id = "couple_hand_in_hand",
            name = "Hand-in-Hand Lead",
            category = PoseCategory.COUPLE,
            difficulty = PoseDifficulty.MEDIUM,
            environments = listOf(PoseEnvironment.TRAVEL, PoseEnvironment.BEACH, PoseEnvironment.STREET, PoseEnvironment.PARK),
            orientation = PoseOrientation.LANDSCAPE,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.WALKING,
            setting = PoseSetting.OUTDOOR,
            summary = "Classic couple travel pose reaching back with an extended hand to invite motion.",
            steps = listOf(
                "One partner stands slightly ahead angled toward the lens.",
                "Extend your connecting hand smoothly sideways to meet your partner.",
                "Step gently forward to keep natural energy in the frame.",
                "Leave space around both silhouettes in the background."
            ),
            landmarks = buildPose(
                headX = 0.30f, headY = 0.17f,
                lShX = 0.38f, lShY = 0.28f, rShX = 0.22f, rShY = 0.28f,
                lElX = 0.45f, lElY = 0.38f, rElX = 0.18f, rElY = 0.42f,
                lWrX = 0.50f, lWrY = 0.46f, rWrX = 0.17f, rWrY = 0.54f,
                lHipX = 0.36f, lHipY = 0.52f, rHipX = 0.25f, rHipY = 0.52f,
                lKnX = 0.40f, lKnY = 0.70f, rKnX = 0.23f, rKnY = 0.71f,
                lAnX = 0.43f, lAnY = 0.89f, rAnX = 0.21f, rAnY = 0.89f
            ),
            extraFigures = listOf(
                buildPose(
                    headX = 0.70f, headY = 0.17f,
                    lShX = 0.78f, lShY = 0.28f, rShX = 0.62f, rShY = 0.28f,
                    lElX = 0.82f, lElY = 0.42f, rElX = 0.55f, rElY = 0.38f,
                    lWrX = 0.83f, lWrY = 0.54f, rWrX = 0.50f, rWrY = 0.46f,
                    lHipX = 0.75f, lHipY = 0.52f, rHipX = 0.64f, rHipY = 0.52f,
                    lKnX = 0.77f, lKnY = 0.71f, rKnX = 0.60f, rKnY = 0.70f,
                    lAnX = 0.79f, lAnY = 0.89f, rAnX = 0.57f, rAnY = 0.89f
                )
            ),
            expectedPeople = 2
        ),

        // 14. GROUP (Expected 3 — full left-to-right reference figures for multi-person scoring)
        PoseDefinition(
            id = "group_staggered_line",
            name = "Staggered Friends Triangle",
            category = PoseCategory.GROUP,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.TRAVEL, PoseEnvironment.PARK, PoseEnvironment.STREET, PoseEnvironment.TRADITIONAL),
            orientation = PoseOrientation.LANDSCAPE,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Balanced multi-person layout avoiding stiff flat rows by staggering shoulders and depth.",
            steps = listOf(
                "Switch to landscape orientation so everyone fits with breathing room.",
                "Arrange the group in a subtle shallow V shape — avoid standing in a flat line.",
                "Connect shoulders or hands casually without blocking anyone's face.",
                "Verify every person's head and feet stay inside the grid margin."
            ),
            landmarks = buildPose(
                headX = 0.21f, headY = 0.21f,
                lShX = 0.28f, lShY = 0.31f, rShX = 0.14f, rShY = 0.31f,
                lElX = 0.33f, lElY = 0.41f, rElX = 0.10f, rElY = 0.43f,
                lWrX = 0.37f, lWrY = 0.45f, rWrX = 0.11f, rWrY = 0.54f,
                lHipX = 0.26f, lHipY = 0.54f, rHipX = 0.16f, rHipY = 0.54f,
                lKnX = 0.27f, lKnY = 0.72f, rKnX = 0.16f, rKnY = 0.72f,
                lAnX = 0.28f, lAnY = 0.89f, rAnX = 0.15f, rAnY = 0.89f
            ),
            extraFigures = listOf(
                buildPose(
                    headX = 0.50f, headY = 0.16f,
                    lShX = 0.58f, lShY = 0.27f, rShX = 0.42f, rShY = 0.27f,
                    lElX = 0.65f, lElY = 0.34f, rElX = 0.35f, rElY = 0.34f,
                    lWrX = 0.70f, lWrY = 0.36f, rWrX = 0.30f, rWrY = 0.36f,
                    lHipX = 0.56f, lHipY = 0.52f, rHipX = 0.44f, rHipY = 0.52f,
                    lKnX = 0.57f, lKnY = 0.71f, rKnX = 0.43f, rKnY = 0.71f,
                    lAnX = 0.58f, lAnY = 0.89f, rAnX = 0.42f, rAnY = 0.89f
                ),
                buildPose(
                    headX = 0.79f, headY = 0.21f,
                    lShX = 0.86f, lShY = 0.31f, rShX = 0.72f, rShY = 0.31f,
                    lElX = 0.90f, lElY = 0.43f, rElX = 0.67f, rElY = 0.41f,
                    lWrX = 0.89f, lWrY = 0.54f, rWrX = 0.63f, rWrY = 0.45f,
                    lHipX = 0.84f, lHipY = 0.54f, rHipX = 0.74f, rHipY = 0.54f,
                    lKnX = 0.84f, lKnY = 0.72f, rKnX = 0.73f, rKnY = 0.72f,
                    lAnX = 0.85f, lAnY = 0.89f, rAnX = 0.72f, rAnY = 0.89f
                )
            ),
            expectedPeople = 3
        ),
        PoseDefinition(
            id = "group_cheer_huddle",
            name = "Celebration Huddle",
            category = PoseCategory.GROUP,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.BEACH, PoseEnvironment.PARK, PoseEnvironment.NIGHT_CITY, PoseEnvironment.HOME),
            orientation = PoseOrientation.LANDSCAPE,
            framing = PoseFraming.UPPER_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "High-energy close group framing with arms lifted together for celebrations.",
            steps = listOf(
                "Step slightly closer so shoulders overlap comfortably.",
                "Place outer arms raised lightly or cheering near shoulder height.",
                "Keep shorter members slightly forward so all faces are clear.",
                "Use a 5-second timer so the photographer can join in."
            ),
            landmarks = buildPose(
                headX = 0.22f, headY = 0.24f,
                lShX = 0.29f, lShY = 0.36f, rShX = 0.14f, rShY = 0.36f,
                lElX = 0.34f, lElY = 0.46f, rElX = 0.08f, rElY = 0.30f,
                lWrX = 0.39f, lWrY = 0.43f, rWrX = 0.06f, rWrY = 0.17f,
                lHipX = 0.27f, lHipY = 0.64f, rHipX = 0.16f, rHipY = 0.64f,
                lKnX = 0.27f, lKnY = 0.81f, rKnX = 0.16f, rKnY = 0.81f,
                lAnX = 0.27f, lAnY = 0.94f, rAnX = 0.16f, rAnY = 0.94f, lowerVis = 0.4f
            ),
            extraFigures = listOf(
                buildPose(
                    headX = 0.50f, headY = 0.20f,
                    lShX = 0.58f, lShY = 0.32f, rShX = 0.42f, rShY = 0.32f,
                    lElX = 0.66f, lElY = 0.26f, rElX = 0.34f, rElY = 0.26f,
                    lWrX = 0.69f, lWrY = 0.14f, rWrX = 0.31f, rWrY = 0.14f,
                    lHipX = 0.56f, lHipY = 0.61f, rHipX = 0.44f, rHipY = 0.61f,
                    lKnX = 0.56f, lKnY = 0.80f, rKnX = 0.44f, rKnY = 0.80f,
                    lAnX = 0.56f, lAnY = 0.94f, rAnX = 0.44f, rAnY = 0.94f, lowerVis = 0.4f
                ),
                buildPose(
                    headX = 0.78f, headY = 0.24f,
                    lShX = 0.86f, lShY = 0.36f, rShX = 0.71f, rShY = 0.36f,
                    lElX = 0.92f, lElY = 0.30f, rElX = 0.66f, rElY = 0.46f,
                    lWrX = 0.94f, lWrY = 0.17f, rWrX = 0.61f, rWrY = 0.43f,
                    lHipX = 0.84f, lHipY = 0.64f, rHipX = 0.73f, rHipY = 0.64f,
                    lKnX = 0.84f, lKnY = 0.81f, rKnX = 0.73f, rKnY = 0.81f,
                    lAnX = 0.84f, lAnY = 0.94f, rAnX = 0.73f, rAnY = 0.94f, lowerVis = 0.4f
                )
            ),
            expectedPeople = 3
        ),

        // 15. SELFIE
        PoseDefinition(
            id = "selfie_high_angle",
            name = "Elevated Classic Selfie",
            category = PoseCategory.SELFIE,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.HOME, PoseEnvironment.CAFE, PoseEnvironment.TRAVEL, PoseEnvironment.STREET),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.UPPER_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Clean front-camera pose holding your phone slightly above eye level with relaxed shoulders.",
            steps = listOf(
                "Raise the front camera slightly above your eye line.",
                "Turn your shoulders 20° to avoid straight-on flatness.",
                "Relax your free hand near your collarbone or chin.",
                "Look directly into the lens rather than the preview screen."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.22f,
                lShX = 0.62f, lShY = 0.37f, rShX = 0.38f, rShY = 0.35f,
                lElX = 0.69f, lElY = 0.55f, rElX = 0.29f, rElY = 0.47f,
                lWrX = 0.67f, lWrY = 0.70f, rWrX = 0.40f, rWrY = 0.35f,
                lHipX = 0.59f, lHipY = 0.69f, rHipX = 0.41f, rHipY = 0.69f,
                lKnX = 0.59f, lKnY = 0.84f, rKnX = 0.41f, rKnY = 0.84f,
                lAnX = 0.59f, lAnY = 0.95f, rAnX = 0.41f, rAnY = 0.95f, lowerVis = 0.4f
            )
        ),
        PoseDefinition(
            id = "selfie_peace_playful",
            name = "Playful Peace Sign",
            category = PoseCategory.SELFIE,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.CAFE, PoseEnvironment.HOME, PoseEnvironment.PARK, PoseEnvironment.NIGHT_CITY),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.UPPER_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Fun lighthearted selfie placing a relaxed gesture near your temple with a gentle head tilt.",
            steps = listOf(
                "Tilt your head gently toward your raised hand.",
                "Bring your hand up beside your cheek without blocking your face.",
                "Keep your shoulders relaxed and uneven.",
                "Flash a genuine smile and tap shutter or hold steady."
            ),
            landmarks = buildPose(
                headX = 0.51f, headY = 0.22f,
                lShX = 0.63f, lShY = 0.36f, rShX = 0.39f, rShY = 0.38f,
                lElX = 0.72f, lElY = 0.42f, rElX = 0.34f, rElY = 0.56f,
                lWrX = 0.62f, lWrY = 0.26f, rWrX = 0.35f, rWrY = 0.70f,
                lHipX = 0.59f, lHipY = 0.68f, rHipX = 0.41f, rHipY = 0.68f,
                lKnX = 0.59f, lKnY = 0.84f, rKnX = 0.41f, rKnY = 0.84f,
                lAnX = 0.59f, lAnY = 0.95f, rAnX = 0.41f, rAnY = 0.95f, lowerVis = 0.4f
            )
        ),

        // 16. PROFESSIONAL
        PoseDefinition(
            id = "professional_headshot",
            name = "Executive Headshot",
            category = PoseCategory.PROFESSIONAL,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.STUDIO, PoseEnvironment.HOME, PoseEnvironment.CAFE),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.UPPER_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.INDOOR,
            summary = "Clean, trustworthy profile headshot ready for resumes, portfolios, and work profiles.",
            steps = listOf(
                "Stand tall with your torso turned 25° sideways.",
                "Keep shoulders level, relaxed, and open.",
                "Bring your chin gently forward and slightly downward.",
                "Hold direct, confident eye contact with the camera."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.19f,
                lShX = 0.62f, lShY = 0.33f, rShX = 0.38f, rShY = 0.33f,
                lElX = 0.68f, lElY = 0.51f, rElX = 0.32f, rElY = 0.51f,
                lWrX = 0.67f, lWrY = 0.67f, rWrX = 0.33f, rWrY = 0.67f,
                lHipX = 0.59f, lHipY = 0.65f, rHipX = 0.41f, rHipY = 0.65f,
                lKnX = 0.59f, lKnY = 0.82f, rKnX = 0.41f, rKnY = 0.82f,
                lAnX = 0.59f, lAnY = 0.95f, rAnX = 0.41f, rAnY = 0.95f, shZ = 0.07f, lowerVis = 0.4f
            )
        ),
        PoseDefinition(
            id = "professional_folded_arms",
            name = "Confident Founder Pose",
            category = PoseCategory.PROFESSIONAL,
            difficulty = PoseDifficulty.MEDIUM,
            environments = listOf(PoseEnvironment.STUDIO, PoseEnvironment.HOME, PoseEnvironment.STREET),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.UPPER_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Strong yet approachable business portrait with gently folded arms and tall posture.",
            steps = listOf(
                "Square your shoulders slightly off-axis from the lens.",
                "Cross arms lightly around your lower ribs — avoid tensing your fists.",
                "Tuck thumbs softly or rest fingers visibly on your sleeves.",
                "Offer a warm, composed smile."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.18f,
                lShX = 0.62f, lShY = 0.31f, rShX = 0.38f, rShY = 0.31f,
                lElX = 0.69f, lElY = 0.46f, rElX = 0.31f, rElY = 0.46f,
                lWrX = 0.44f, lWrY = 0.46f, rWrX = 0.56f, rWrY = 0.43f,
                lHipX = 0.58f, lHipY = 0.63f, rHipX = 0.42f, rHipY = 0.63f,
                lKnX = 0.58f, lKnY = 0.81f, rKnX = 0.42f, rKnY = 0.81f,
                lAnX = 0.58f, lAnY = 0.95f, rAnX = 0.42f, rAnY = 0.95f, lowerVis = 0.4f
            )
        ),

        // 17. CREATIVE
        PoseDefinition(
            id = "creative_geometric_frame",
            name = "Hand Frame Portrait",
            category = PoseCategory.CREATIVE,
            difficulty = PoseDifficulty.MEDIUM,
            environments = listOf(PoseEnvironment.STUDIO, PoseEnvironment.STREET, PoseEnvironment.NIGHT_CITY, PoseEnvironment.HOME),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.UPPER_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Artistic framing using both hands to create sharp geometric diagonals near the face.",
            steps = listOf(
                "Raise both elbows cleanly outward near shoulder height.",
                "Bring left hand near your upper temple and right hand near your jawline.",
                "Keep fingers clean and uncrowded so eyes stay clearly visible.",
                "Experiment with directional side lighting."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.20f,
                lShX = 0.61f, lShY = 0.34f, rShX = 0.39f, rShY = 0.34f,
                lElX = 0.76f, lElY = 0.30f, rElX = 0.24f, rElY = 0.37f,
                lWrX = 0.58f, lWrY = 0.16f, rWrX = 0.42f, rWrY = 0.25f,
                lHipX = 0.58f, lHipY = 0.65f, rHipX = 0.42f, rHipY = 0.65f,
                lKnX = 0.58f, lKnY = 0.82f, rKnX = 0.42f, rKnY = 0.82f,
                lAnX = 0.58f, lAnY = 0.95f, rAnX = 0.42f, rAnY = 0.95f, lowerVis = 0.4f
            )
        ),
        PoseDefinition(
            id = "creative_diagonal_lean",
            name = "Dynamic Diagonal Reach",
            category = PoseCategory.CREATIVE,
            difficulty = PoseDifficulty.ADVANCED,
            environments = listOf(PoseEnvironment.STUDIO, PoseEnvironment.STREET, PoseEnvironment.MOUNTAIN),
            orientation = PoseOrientation.BOTH,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.DYNAMIC,
            setting = PoseSetting.BOTH,
            summary = "Asymmetric artistic composition leaning sharply along a clean diagonal axis.",
            steps = listOf(
                "Step wide with your right knee bent deeply and left leg extended.",
                "Tilt your torso cleanly toward the left side.",
                "Reach your left arm diagonally upward while balancing with the right.",
                "Hold steady against strong light or minimalist architecture."
            ),
            landmarks = buildPose(
                headX = 0.44f, headY = 0.18f,
                lShX = 0.54f, lShY = 0.26f, rShX = 0.38f, rShY = 0.31f,
                lElX = 0.67f, lElY = 0.21f, rElX = 0.27f, rElY = 0.41f,
                lWrX = 0.80f, lWrY = 0.14f, rWrX = 0.20f, rWrY = 0.53f,
                lHipX = 0.55f, lHipY = 0.52f, rHipX = 0.43f, rHipY = 0.53f,
                lKnX = 0.62f, lKnY = 0.70f, rKnX = 0.33f, rKnY = 0.69f,
                lAnX = 0.69f, lAnY = 0.89f, rAnX = 0.31f, rAnY = 0.89f
            )
        ),

        // 18. NIGHT PHOTOGRAPHY
        PoseDefinition(
            id = "night_neon_profile",
            name = "Neon Side Profile",
            category = PoseCategory.NIGHT,
            difficulty = PoseDifficulty.EASY,
            environments = listOf(PoseEnvironment.NIGHT_CITY, PoseEnvironment.STREET),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.UPPER_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.OUTDOOR,
            summary = "Crisp night-city portrait angled cleanly to catch neon or streetlight rim highlights.",
            steps = listOf(
                "Stand near a bright shopfront, neon sign, or streetlamp.",
                "Turn your shoulders sideways and face toward the light source.",
                "Rest hands lightly in coat pockets to minimize motion blur.",
                "Hold completely still for 1–2 seconds for sharp night exposure."
            ),
            landmarks = buildPose(
                headX = 0.52f, headY = 0.18f,
                lShX = 0.56f, lShY = 0.31f, rShX = 0.42f, rShY = 0.31f,
                lElX = 0.62f, lElY = 0.48f, rElX = 0.37f, rElY = 0.49f,
                lWrX = 0.56f, lWrY = 0.60f, rWrX = 0.43f, rWrY = 0.61f,
                lHipX = 0.55f, lHipY = 0.62f, rHipX = 0.44f, rHipY = 0.62f,
                lKnX = 0.55f, lKnY = 0.80f, rKnX = 0.44f, rKnY = 0.80f,
                lAnX = 0.55f, lAnY = 0.94f, rAnX = 0.44f, rAnY = 0.94f, shZ = 0.15f, lowerVis = 0.4f
            )
        ),
        PoseDefinition(
            id = "night_still_lantern",
            name = "Evening City Stillness",
            category = PoseCategory.NIGHT,
            difficulty = PoseDifficulty.MEDIUM,
            environments = listOf(PoseEnvironment.NIGHT_CITY, PoseEnvironment.TRADITIONAL, PoseEnvironment.STREET),
            orientation = PoseOrientation.PORTRAIT,
            framing = PoseFraming.FULL_BODY,
            posture = PosePosture.STANDING,
            setting = PoseSetting.OUTDOOR,
            summary = "Balanced full-body evening stance with feet grounded and soft warm ambient lighting.",
            steps = listOf(
                "Plant both feet securely shoulder-width apart to stay sharp in low light.",
                "Lift both forearms gently together as if holding a phone, coffee, or lantern.",
                "Keep shoulders angled slightly toward the background bokeh lights.",
                "Wait for the countdown finish before moving."
            ),
            landmarks = buildPose(
                headX = 0.50f, headY = 0.16f,
                lShX = 0.59f, lShY = 0.27f, rShX = 0.41f, rShY = 0.27f,
                lElX = 0.65f, lElY = 0.40f, rElX = 0.35f, rElY = 0.40f,
                lWrX = 0.54f, lWrY = 0.41f, rWrX = 0.46f, rWrY = 0.41f,
                lHipX = 0.56f, lHipY = 0.52f, rHipX = 0.44f, rHipY = 0.52f,
                lKnX = 0.56f, lKnY = 0.71f, rKnX = 0.44f, rKnY = 0.71f,
                lAnX = 0.57f, lAnY = 0.89f, rAnX = 0.43f, rAnY = 0.89f
            )
        )
    )
}
