package com.example.domain.matching

import com.example.domain.camera.NormalizedCropRect
import com.example.domain.coaching.CoachCue
import com.example.domain.coaching.CueId
import com.example.domain.coaching.CueLocalizer
import com.example.domain.model.AlignmentStage
import com.example.domain.model.CameraMode
import com.example.domain.model.LandmarkIndices
import com.example.domain.model.MultiPersonResult
import com.example.domain.model.NormalizedRect
import com.example.domain.model.PersonMatchEntry
import com.example.domain.model.PoseDefinition
import com.example.domain.model.PoseLandmark
import com.example.domain.photography.GroupFramingEvaluation
import com.example.domain.photography.GroupFramingEvaluator

/**
 * Pure-Kotlin multi-person pose scorer for Couple (2) and Group (3) poses.
 *
 * - Pairs detected subjects against the reference pose's figures left-to-right
 *   as seen on screen (mirrors horizontal order when using the front camera).
 * - Maintains an independent [PoseMatcher] per slot so temporal EMA smoothing
 *   never bleeds across people.
 * - Never invents scores for missing people; capture readiness turns true only
 *   when ALL expected subjects are detected, unclipped, well-lit, and aligned.
 */
class MultiPersonMatcher(
    private val emaAlpha: Float = 0.25f
) {
    private val slotMatchers = Array(GroupFramingEvaluator.MAX_SUPPORTED_PEOPLE) {
        PoseMatcher(emaAlpha = emaAlpha)
    }
    private var lastPoseId: String? = null

    fun resetSmoothing() {
        slotMatchers.forEach { it.resetSmoothing() }
        lastPoseId = null
    }

    fun evaluate(
        confirmedPoses: List<List<PoseLandmark>>,
        referencePose: PoseDefinition,
        isFrontCamera: Boolean = false,
        forceMirror: Boolean = false,
        lowLight: Boolean = false,
        captureThresholdPercent: Int = 82,
        imageWidth: Int = 0,
        imageHeight: Int = 0,
        cropRect: NormalizedCropRect = NormalizedCropRect.FULL,
        localeTag: String = CueLocalizer.DEFAULT_LOCALE_TAG
    ): GroupFramingEvaluation {
        if (lastPoseId != referencePose.id) {
            resetSmoothing()
            lastPoseId = referencePose.id
        }

        val figures = referencePose.allFigures.take(GroupFramingEvaluator.MAX_SUPPORTED_PEOPLE)
        val expectedCount = figures.size.coerceAtLeast(2)

        if (confirmedPoses.isEmpty()) {
            slotMatchers.forEach { it.resetSmoothing() }
            val cue = HumanPresenceValidator.noPersonHintCue(
                lowLight = lowLight,
                mode = CameraMode.GROUP,
                activeFraming = referencePose.framing
            )
            return GroupFramingEvaluation(
                result = MultiPersonResult(
                    detectedCount = 0,
                    expectedCount = expectedCount,
                    boxes = emptyList(),
                    clippedCount = 0,
                    statusMessage = CueLocalizer.format(cue, localeTag),
                    statusCue = cue,
                    personMatches = emptyList(),
                    overallPercent = 0,
                    captureReady = false,
                    isMultiPoseScoring = true
                ),
                framingCompleteness = 0.25f
            )
        }

        // Sort reference figures left-to-right as rendered on screen.
        val sortedFigures = figures.map { fig ->
            if (forceMirror) CoordMapper.mirrorLandmarksAnatomically(fig) else fig
        }.sortedBy { centerXOf(it) }

        // Sort detected people left-to-right as seen in the preview (front camera mirrors X).
        val sortedDetected = confirmedPoses
            .take(GroupFramingEvaluator.MAX_SUPPORTED_PEOPLE)
            .mapNotNull { person ->
                val box = computeBox(person) ?: return@mapNotNull null
                val screenX = screenCenterX(person, isFrontCamera)
                Triple(person, box, screenX)
            }
            .sortedBy { it.third }

        if (sortedDetected.isEmpty()) {
            slotMatchers.forEach { it.resetSmoothing() }
            val cue = CoachCue(CueId.NO_PERSON)
            return GroupFramingEvaluation(
                result = MultiPersonResult(
                    detectedCount = 0,
                    expectedCount = expectedCount,
                    boxes = emptyList(),
                    clippedCount = 0,
                    statusMessage = CueLocalizer.format(cue, localeTag),
                    statusCue = cue,
                    personMatches = emptyList(),
                    overallPercent = 0,
                    captureReady = false,
                    isMultiPoseScoring = true
                ),
                framingCompleteness = 0.25f
            )
        }

        // Pair strictly left-to-right up to min(detected, expected).
        val pairedCount = minOf(sortedDetected.size, sortedFigures.size)
        val personEntries = ArrayList<PersonMatchEntry>(pairedCount)
        val boxes = ArrayList<NormalizedRect>(sortedDetected.size)

        for (i in sortedDetected.indices) {
            boxes.add(sortedDetected[i].second)
        }

        for (i in 0 until pairedCount) {
            val (detected, box, _) = sortedDetected[i]
            val slotPose = referencePose.copy(
                id = "${referencePose.id}_slot_$i",
                landmarks = sortedFigures[i],
                extraFigures = emptyList(),
                expectedPeople = 1
            )
            val match = slotMatchers[i].evaluate(
                detectedRaw = detected,
                referencePose = slotPose,
                forceMirror = false,
                allowAutoMirror = false,
                lowLight = lowLight,
                captureThresholdPercent = captureThresholdPercent,
                imageWidth = imageWidth,
                imageHeight = imageHeight
            )
            val clipped = GroupFramingEvaluator.isClipped(box, cropRect)
            val entryCue = match.correctionCue ?: CoachCue(CueId.HOLD_STILL)
            personEntries.add(
                PersonMatchEntry(
                    slotIndex = i,
                    box = box,
                    alignmentPercent = match.alignmentPercent,
                    stage = match.stage,
                    isClipped = clipped,
                    captureReady = match.captureReady && !clipped,
                    tip = CueLocalizer.format(entryCue, localeTag),
                    tipCue = entryCue
                )
            )
        }

        // Reset smoothing for any unoccupied figure slots so stale EMA values never linger.
        for (i in pairedCount until slotMatchers.size) {
            slotMatchers[i].resetSmoothing()
        }

        val clippedCount = boxes.count { GroupFramingEvaluator.isClipped(it, cropRect) }
        val allPresent = sortedDetected.size >= expectedCount
        val allReady = allPresent &&
            !lowLight &&
            clippedCount == 0 &&
            personEntries.size == expectedCount &&
            personEntries.all { it.captureReady }

        // Only compute an overall score when every expected person is present (never invent scores).
        val overallPercent = if (allPresent && personEntries.isNotEmpty()) {
            personEntries.map { it.alignmentPercent }.average().toInt().coerceIn(0, 100)
        } else {
            0
        }

        val firstClippedPerson = personEntries.firstOrNull { it.isClipped }
        val lowestUnready = personEntries
            .filter { !it.captureReady }
            .minByOrNull { it.alignmentPercent }

        val statusCue: CoachCue
        val statusMessage: String
        when {
            firstClippedPerson != null -> {
                statusCue = CoachCue(CueId.MULTI_PERSON_EDGE, person = firstClippedPerson.slotIndex + 1)
                statusMessage = CueLocalizer.format(statusCue, localeTag)
            }
            clippedCount > 0 -> {
                statusCue = CoachCue(CueId.GROUP_EDGE_CLIPPED)
                statusMessage = CueLocalizer.format(statusCue, localeTag)
            }
            !allPresent && lowLight -> {
                statusCue = CoachCue(
                    CueId.GROUP_LOW_LIGHT_COUNT,
                    count = sortedDetected.size,
                    expected = expectedCount
                )
                statusMessage = CueLocalizer.format(statusCue, localeTag)
            }
            !allPresent -> {
                statusCue = CoachCue(
                    CueId.GROUP_COUNT_PARTIAL,
                    count = sortedDetected.size,
                    expected = expectedCount
                )
                statusMessage = CueLocalizer.format(statusCue, localeTag)
            }
            allReady -> {
                statusCue = CoachCue(CueId.MULTI_ALL_READY)
                statusMessage = CueLocalizer.format(statusCue, localeTag)
            }
            lowLight -> {
                statusCue = CoachCue(CueId.LOW_LIGHT_FACE_SOURCE)
                statusMessage = CueLocalizer.format(statusCue, localeTag)
            }
            lowestUnready != null && lowestUnready.tipCue != null -> {
                statusCue = lowestUnready.tipCue
                val prefix = CueLocalizer.format(
                    CoachCue(CueId.MULTI_PERSON_PREFIX, person = lowestUnready.slotIndex + 1),
                    localeTag
                )
                statusMessage = prefix + CueLocalizer.format(lowestUnready.tipCue, localeTag)
            }
            else -> {
                statusCue = CoachCue(CueId.HOLD_STILL)
                statusMessage = CueLocalizer.format(statusCue, localeTag)
            }
        }

        val coverage = (sortedDetected.size.toFloat() / expectedCount.toFloat()).coerceIn(0f, 1f)
        val clipPenalty = (clippedCount.toFloat() / boxes.size.toFloat()) * 0.35f
        val completeness = (coverage * 0.85f + 0.15f - clipPenalty).coerceIn(0.2f, 1f)

        return GroupFramingEvaluation(
            result = MultiPersonResult(
                detectedCount = sortedDetected.size,
                expectedCount = expectedCount,
                boxes = boxes,
                clippedCount = clippedCount,
                statusMessage = statusMessage,
                statusCue = statusCue,
                personMatches = personEntries,
                overallPercent = overallPercent,
                captureReady = allReady,
                isMultiPoseScoring = true
            ),
            framingCompleteness = completeness
        )
    }

    companion object {
        internal fun centerXOf(landmarks: List<PoseLandmark>): Float {
            if (landmarks.size > LandmarkIndices.RIGHT_SHOULDER) {
                val ls = landmarks[LandmarkIndices.LEFT_SHOULDER]
                val rs = landmarks[LandmarkIndices.RIGHT_SHOULDER]
                return (ls.x + rs.x) * 0.5f
            }
            if (landmarks.isNotEmpty()) {
                return landmarks[LandmarkIndices.NOSE].x
            }
            return 0.5f
        }

        internal fun screenCenterX(landmarks: List<PoseLandmark>, isFrontCamera: Boolean): Float {
            val raw = centerXOf(landmarks)
            return if (isFrontCamera) 1f - raw else raw
        }

        private fun computeBox(person: List<PoseLandmark>): NormalizedRect? {
            val anchors = HumanPresenceValidator.boxAnchorLandmarks(person)
            if (anchors.size < 4) return null
            return NormalizedRect(
                left = anchors.minOf { it.x }.coerceIn(0f, 1f),
                top = anchors.minOf { it.y }.coerceIn(0f, 1f),
                right = anchors.maxOf { it.x }.coerceIn(0f, 1f),
                bottom = anchors.maxOf { it.y }.coerceIn(0f, 1f)
            )
        }
    }
}
