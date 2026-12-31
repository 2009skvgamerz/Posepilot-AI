package com.example.domain.coaching

import com.example.domain.model.AlignmentStage
import com.example.domain.model.PoseMatchResult

data class CoachOutput(
    val instruction: String,
    val shouldSpeak: Boolean,
    val stage: AlignmentStage,
    val cue: CoachCue? = null
)

/**
 * Stabilizes live pose coaching into calm, single-instruction guidance.
 * Uses cooldown + hysteresis so messages never flicker rapidly.
 */
class CoachEngine(
    private val instructionCooldownMs: Long = 1800L,
    private val repeatSpeechCooldownMs: Long = 4500L
) {
    private var lastInstruction: String = ""
    private var lastCue: CoachCue? = null
    private var lastChangeTimeMs: Long = 0L
    private var lastSpokenKey: String = ""
    private var lastSpokenTimeMs: Long = 0L

    fun reset() {
        lastInstruction = ""
        lastCue = null
        lastChangeTimeMs = 0L
        lastSpokenKey = ""
        lastSpokenTimeMs = 0L
    }

    fun process(
        result: PoseMatchResult,
        nowMs: Long,
        localeTag: String = CueLocalizer.DEFAULT_LOCALE_TAG
    ): CoachOutput {
        val candidateCue = result.correctionCue ?: if (result.recommendedCorrection.isBlank()) {
            CoachCue(CueId.HOLD_STILL)
        } else {
            null
        }
        val candidateKey = candidateCue?.toString()
            ?: result.recommendedCorrection.ifBlank { CueLocalizer.format(CueId.HOLD_STILL) }
        val candidateText = if (result.recommendedCorrection.isNotBlank() && result.correctionCue == null) {
            result.recommendedCorrection
        } else if (candidateCue != null) {
            CueLocalizer.format(candidateCue, localeTag)
        } else {
            CueLocalizer.format(CueId.HOLD_STILL, localeTag)
        }

        val isUrgentStage = result.stage == AlignmentStage.READY_TO_CAPTURE ||
            result.stage == AlignmentStage.NO_SUBJECT ||
            result.stage == AlignmentStage.LOW_CONFIDENCE

        val elapsed = nowMs - lastChangeTimeMs
        val activeInstruction: String
        val activeCue: CoachCue?
        if (lastInstruction.isEmpty() || isUrgentStage || elapsed >= instructionCooldownMs) {
            val previousKey = lastCue?.toString() ?: lastInstruction
            if (candidateKey != previousKey || candidateText != lastInstruction) {
                lastChangeTimeMs = nowMs
            }
            lastInstruction = candidateText
            lastCue = candidateCue
            activeInstruction = candidateText
            activeCue = candidateCue
        } else {
            activeCue = lastCue
            activeInstruction = lastCue?.let { CueLocalizer.format(it, localeTag) } ?: lastInstruction
        }

        val activeKey = activeCue?.toString() ?: activeInstruction
        val speechElapsed = nowMs - lastSpokenTimeMs
        val shouldSpeak = when {
            result.stage == AlignmentStage.NO_SUBJECT -> false
            activeInstruction.isBlank() -> false
            activeKey != lastSpokenKey && speechElapsed >= 1600L -> true
            activeKey == lastSpokenKey && speechElapsed >= repeatSpeechCooldownMs &&
                result.stage != AlignmentStage.READY_TO_CAPTURE -> true
            else -> false
        }

        if (shouldSpeak) {
            lastSpokenKey = activeKey
            lastSpokenTimeMs = nowMs
        }

        return CoachOutput(
            instruction = activeInstruction,
            shouldSpeak = shouldSpeak,
            stage = result.stage,
            cue = activeCue
        )
    }
}
