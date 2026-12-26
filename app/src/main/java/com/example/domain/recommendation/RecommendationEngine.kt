package com.example.domain.recommendation

import com.example.domain.model.PoseDefinition
import com.example.domain.model.PoseEnvironment
import com.example.domain.model.PoseSetting

/**
 * Local, rule-based smart pose recommendation engine.
 * Designed with clean boundaries so optional on-device scene classification can plug in later.
 */
object RecommendationEngine {

    fun recommend(
        allPoses: List<PoseDefinition>,
        environment: PoseEnvironment,
        limit: Int = 8,
        preferEasyForBeginners: Boolean = true
    ): List<PoseDefinition> {
        if (allPoses.isEmpty()) return emptyList()

        val scored = allPoses.map { pose ->
            var score = 0
            if (pose.environments.contains(environment)) score += 60
            // Companion environment affinities
            if (isIndoorEnv(environment) && (pose.setting == PoseSetting.INDOOR || pose.setting == PoseSetting.BOTH)) {
                score += 18
            } else if (!isIndoorEnv(environment) && (pose.setting == PoseSetting.OUTDOOR || pose.setting == PoseSetting.BOTH)) {
                score += 18
            }
            if (preferEasyForBeginners) {
                score += when (pose.difficulty.name) {
                    "EASY" -> 14
                    "MEDIUM" -> 8
                    else -> 2
                }
            }
            if (pose.isFavourite) score += 10
            if (pose.lastUsedAt > 0L) score += 4
            pose to score
        }

        return scored
            .sortedWith(compareByDescending<Pair<PoseDefinition, Int>> { it.second }.thenBy { it.first.name })
            .map { it.first }
            .take(limit)
    }

    private fun isIndoorEnv(env: PoseEnvironment): Boolean =
        env == PoseEnvironment.CAFE || env == PoseEnvironment.HOME || env == PoseEnvironment.STUDIO
}
