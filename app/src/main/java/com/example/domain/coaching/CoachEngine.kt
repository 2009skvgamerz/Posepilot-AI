package com.example.domain.coaching

import com.example.domain.model.AlignmentStage
import com.example.domain.model.PoseMatchResult

data class CoachOutput(
    val instruction: String,
    val shouldSpeak: Boolean,
    val stage: AlignmentStage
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
    private var lastChangeTimeMs: Long = 0L
    private var lastSpokenInstruction: String = ""
    private var lastSpokenTimeMs: Long = 0L

    fun reset() {
        lastInstruction = ""
        lastChangeTimeMs = 0L
        lastSpokenInstruction = ""
        lastSpokenTimeMs = 0L
    }

    fun process(result: PoseMatchResult, nowMs: Long): CoachOutput {
        val candidate = result.recommendedCorrection.ifBlank { "Hold still for a moment." }

        val isUrgentStage = result.stage == AlignmentStage.READY_TO_CAPTURE ||
            result.stage == AlignmentStage.NO_SUBJECT ||
            result.stage == AlignmentStage.LOW_CONFIDENCE

        val elapsed = nowMs - lastChangeTimeMs
        val activeInstruction = if (lastInstruction.isEmpty() || isUrgentStage || elapsed >= instructionCooldownMs) {
            if (candidate != lastInstruction) {
                lastInstruction = candidate
                lastChangeTimeMs = nowMs
            }
            candidate
        } else {
            lastInstruction
        }

        val speechElapsed = nowMs - lastSpokenTimeMs
        val shouldSpeak = when {
            result.stage == AlignmentStage.NO_SUBJECT -> false
            activeInstruction.isBlank() -> false
            activeInstruction != lastSpokenInstruction && speechElapsed >= 1600L -> true
            activeInstruction == lastSpokenInstruction && speechElapsed >= repeatSpeechCooldownMs &&
                result.stage != AlignmentStage.READY_TO_CAPTURE -> true
            else -> false
        }

        if (shouldSpeak) {
            lastSpokenInstruction = activeInstruction
            lastSpokenTimeMs = nowMs
        }

        return CoachOutput(
            instruction = activeInstruction,
            shouldSpeak = shouldSpeak,
            stage = result.stage
        )
    }
}
