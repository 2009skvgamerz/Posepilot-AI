package com.example.domain.model

import com.example.domain.coaching.CoachCue
import com.example.domain.coaching.CueId
import com.example.domain.coaching.CueLocalizer

import com.squareup.moshi.JsonClass

/**
 * Standard MediaPipe BlazePose 33-point landmark indices.
 */
object LandmarkIndices {
    const val NOSE = 0
    const val LEFT_EYE_INNER = 1
    const val LEFT_EYE = 2
    const val LEFT_EYE_OUTER = 3
    const val RIGHT_EYE_INNER = 4
    const val RIGHT_EYE = 5
    const val RIGHT_EYE_OUTER = 6
    const val LEFT_EAR = 7
    const val RIGHT_EAR = 8
    const val MOUTH_LEFT = 9
    const val MOUTH_RIGHT = 10
    const val LEFT_SHOULDER = 11
    const val RIGHT_SHOULDER = 12
    const val LEFT_ELBOW = 13
    const val RIGHT_ELBOW = 14
    const val LEFT_WRIST = 15
    const val RIGHT_WRIST = 16
    const val LEFT_PINKY = 17
    const val RIGHT_PINKY = 18
    const val LEFT_INDEX = 19
    const val RIGHT_INDEX = 20
    const val LEFT_THUMB = 21
    const val RIGHT_THUMB = 22
    const val LEFT_HIP = 23
    const val RIGHT_HIP = 24
    const val LEFT_KNEE = 25
    const val RIGHT_KNEE = 26
    const val LEFT_ANKLE = 27
    const val RIGHT_ANKLE = 28
    const val LEFT_HEEL = 29
    const val RIGHT_HEEL = 30
    const val LEFT_FOOT_INDEX = 31
    const val RIGHT_FOOT_INDEX = 32

    val CORE_UPPER = listOf(NOSE, LEFT_SHOULDER, RIGHT_SHOULDER, LEFT_ELBOW, RIGHT_ELBOW, LEFT_WRIST, RIGHT_WRIST, LEFT_HIP, RIGHT_HIP)
    val CORE_FULL = CORE_UPPER + listOf(LEFT_KNEE, RIGHT_KNEE, LEFT_ANKLE, RIGHT_ANKLE)

    val SKELETON_BONES: List<Pair<Int, Int>> = listOf(
        LEFT_SHOULDER to RIGHT_SHOULDER,
        LEFT_SHOULDER to LEFT_ELBOW,
        LEFT_ELBOW to LEFT_WRIST,
        RIGHT_SHOULDER to RIGHT_ELBOW,
        RIGHT_ELBOW to RIGHT_WRIST,
        LEFT_SHOULDER to LEFT_HIP,
        RIGHT_SHOULDER to RIGHT_HIP,
        LEFT_HIP to RIGHT_HIP,
        LEFT_HIP to LEFT_KNEE,
        LEFT_KNEE to LEFT_ANKLE,
        RIGHT_HIP to RIGHT_KNEE,
        RIGHT_KNEE to RIGHT_ANKLE
    )
}

@JsonClass(generateAdapter = true)
data class PoseLandmark(
    val x: Float,
    val y: Float,
    val z: Float = 0f,
    val visibility: Float = 1f,
    val presence: Float = 1f
)

enum class PoseCategory(val label: String) {
    CASUAL("Casual"),
    CINEMATIC("Cinematic"),
    STREET("Street Photography"),
    FASHION("Fashion"),
    PORTRAIT("Portrait"),
    SITTING("Sitting"),
    STANDING("Standing"),
    WALKING("Walking"),
    TRAVEL("Travel"),
    NATURE("Nature"),
    BEACH("Beach"),
    TRADITIONAL_INDIAN("Traditional Indian"),
    COUPLE("Couple"),
    GROUP("Group"),
    SELFIE("Selfie"),
    PROFESSIONAL("Professional"),
    CREATIVE("Creative"),
    NIGHT("Night Photography")
}

enum class PoseDifficulty(val label: String) {
    EASY("Easy"),
    MEDIUM("Medium"),
    ADVANCED("Advanced")
}

enum class PoseEnvironment(val label: String) {
    STREET("Street"),
    PARK("Park"),
    BEACH("Beach"),
    MOUNTAIN("Mountain"),
    CAFE("Cafe"),
    HOME("Home"),
    STUDIO("Studio"),
    TRADITIONAL("Traditional"),
    NIGHT_CITY("Night City"),
    TRAVEL("Travel")
}

enum class PoseOrientation(val label: String) {
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape"),
    BOTH("Any")
}

enum class PoseFraming(val label: String) {
    FULL_BODY("Full Body"),
    UPPER_BODY("Upper Body")
}

enum class PosePosture(val label: String) {
    STANDING("Standing"),
    SITTING("Sitting"),
    WALKING("Walking"),
    DYNAMIC("Dynamic")
}

enum class PoseSetting(val label: String) {
    INDOOR("Indoor"),
    OUTDOOR("Outdoor"),
    BOTH("Indoor & Outdoor")
}

enum class OverlayStyle(val label: String) {
    SKELETON("Skeleton"),
    SILHOUETTE("Silhouette"),
    JOINT_POINT("Joint Points")
}

enum class ThemeOption(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

enum class AccentOption(val label: String) {
    ELECTRIC_BLUE("Electric Blue"),
    STUDIO_VIOLET("Studio Violet"),
    CYAN_ICE("Cyan Ice")
}

enum class PerformanceMode(val label: String, val targetFps: Int, val description: String) {
    PERFORMANCE("Performance", 24, "Highest tracking speed, higher battery use"),
    BALANCED("Balanced", 14, "Smooth coaching tuned for everyday phones"),
    BATTERY_SAVER("Battery Saver", 7, "Cooler & lighter for affordable hardware")
}

enum class ImageQualityOption(val label: String, val jpegQuality: Int) {
    MAXIMUM("Maximum", 98),
    HIGH("High", 94),
    BALANCED("Balanced", 88)
}

enum class AspectRatioOption(val label: String) {
    RATIO_4_3("4:3"),
    RATIO_16_9("16:9"),
    RATIO_1_1("1:1")
}

enum class CameraMode(val label: String) {
    POSE_COACH("Pose Coach"),
    PHOTOGRAPHER("Photographer"),
    SELF("Self Timer"),
    GROUP("Group (Exp.)")
}

enum class AlignmentStage(val label: String) {
    NO_SUBJECT("No person detected"),
    LOW_CONFIDENCE("Adjust Framing"),
    GETTING_STARTED("Getting Started"),
    ALMOST_ALIGNED("Almost Aligned"),
    GOOD_ALIGNMENT("Good Alignment"),
    READY_TO_CAPTURE("Ready to Capture")
}

sealed class ModelStatus {
    data object Loading : ModelStatus()
    data class Ready(val bytesVerified: Long, val sha256Prefix: String) : ModelStatus()
    data class Unavailable(val reason: String, val code: String) : ModelStatus()
}

data class PoseDefinition(
    val id: String,
    val name: String,
    val category: PoseCategory,
    val difficulty: PoseDifficulty,
    val environments: List<PoseEnvironment>,
    val orientation: PoseOrientation,
    val framing: PoseFraming,
    val posture: PosePosture,
    val setting: PoseSetting,
    val summary: String,
    val steps: List<String>,
    val landmarks: List<PoseLandmark>,
    val isCustom: Boolean = false,
    val isFavourite: Boolean = false,
    val lastUsedAt: Long = 0L,
    val expectedPeople: Int = 1,
    val isMirroredAllowed: Boolean = true,
    val tip: String = "",
    val extraFigures: List<List<PoseLandmark>> = emptyList()
) {
    val allFigures: List<List<PoseLandmark>>
        get() = if (extraFigures.isEmpty()) listOf(landmarks) else listOf(landmarks) + extraFigures

    val isMultiPersonPose: Boolean
        get() = extraFigures.isNotEmpty()
}

data class CapturedPhoto(
    val id: Long = 0L,
    val filePath: String,
    val timestampMs: Long,
    val poseId: String? = null,
    val poseName: String? = null,
    val alignmentPercent: Int? = null,
    val width: Int = 0,
    val height: Int = 0,
    val fileSizeBytes: Long = 0L,
    val sharpnessScore: Float? = null,
    val exposureScore: Float? = null,
    val framingScore: Float? = null,
    val isBurstBest: Boolean = false,
    val burstGroupId: String? = null
)

data class AppPreferences(
    val onboardingCompleted: Boolean = false,
    val themeOption: ThemeOption = ThemeOption.DARK,
    val accentOption: AccentOption = AccentOption.ELECTRIC_BLUE,
    val defaultUseFrontCamera: Boolean = false,
    val gridVisible: Boolean = true,
    val defaultTimerSeconds: Int = 0,
    val captureSoundEnabled: Boolean = true,
    val imageQuality: ImageQualityOption = ImageQualityOption.MAXIMUM,
    val guidanceEnabled: Boolean = true,
    val showAlignmentPercent: Boolean = true,
    val overlayStyle: OverlayStyle = OverlayStyle.SKELETON,
    val overlayOpacity: Float = 0.78f,
    val voiceEnabled: Boolean = false,
    val speechRate: Float = 1.0f,
    val speechVolume: Float = 1.0f,
    val speechLanguageTag: String = "en-US",
    val autoCaptureEnabled: Boolean = false,
    val autoStabilitySeconds: Float = 1.6f,
    val autoThresholdPercent: Int = 82,
    val performanceMode: PerformanceMode = PerformanceMode.BALANCED,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val gestureShutterEnabled: Boolean = false,
    val adaptivePerformanceEnabled: Boolean = true,
    val liteAnalysisResolution: Boolean = false
)

data class JointScore(
    val name: String,
    val landmarkIndex: Int,
    val angleErrorDeg: Float,
    val positionError: Float,
    val matched: Boolean,
    val hint: String,
    val hintCue: CoachCue? = null
)

data class PoseMatchResult(
    val alignmentScore: Float = 0f,
    val alignmentPercent: Int = 0,
    val stage: AlignmentStage = AlignmentStage.NO_SUBJECT,
    val detectionConfidence: Float = 0f,
    val matchedJoints: List<String> = emptyList(),
    val unmatchedJoints: List<JointScore> = emptyList(),
    val missingLandmarks: List<Int> = emptyList(),
    val usedMirroring: Boolean = false,
    val bodyOrientationScore: Float = 0f,
    val recommendedCorrection: String = CueLocalizer.format(CueId.STEP_INTO_FRAME_BEGIN),
    val correctionCue: CoachCue? = null,
    val captureReady: Boolean = false,
    val lowLightWarning: Boolean = false
)

data class CompositionMetrics(
    val hasSubject: Boolean = false,
    val subjectLeft: Float = 0f,
    val subjectTop: Float = 0f,
    val subjectRight: Float = 0f,
    val subjectBottom: Float = 0f,
    val headroomRatio: Float = 0f,
    val feetCutOff: Boolean = false,
    val headCutOff: Boolean = false,
    val horizontalOffset: Float = 0f,
    val meanLuminance: Float = 128f,
    val brightnessStatus: String = "Balanced",
    val horizonRollDeg: Float = 0f,
    val isHorizonLevel: Boolean = true,
    val primaryTip: String = "Frame your subject clearly.",
    val primaryTipCue: CoachCue? = null
)

data class PersonMatchEntry(
    val slotIndex: Int,
    val box: NormalizedRect,
    val alignmentPercent: Int,
    val stage: AlignmentStage,
    val isClipped: Boolean,
    val captureReady: Boolean,
    val tip: String,
    val tipCue: CoachCue? = null
)

data class MultiPersonResult(
    val detectedCount: Int = 0,
    val expectedCount: Int = 2,
    val boxes: List<NormalizedRect> = emptyList(),
    val clippedCount: Int = 0,
    val statusMessage: String = "Position everyone inside the frame.",
    val statusCue: CoachCue? = null,
    val personMatches: List<PersonMatchEntry> = emptyList(),
    val overallPercent: Int = 0,
    val captureReady: Boolean = false,
    val isMultiPoseScoring: Boolean = false
)

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class BestShotMetrics(
    val sharpnessScore: Float,
    val exposureScore: Float,
    val framingScore: Float,
    val totalScore: Float
)

data class OverlayTransform(
    val opacity: Float = 0.78f,
    val scale: Float = 1.0f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val mirrored: Boolean = false,
    val visible: Boolean = true,
    val style: OverlayStyle = OverlayStyle.SKELETON
)
