package com.example.data.local

import com.example.data.starter.StarterPoses
import com.example.domain.model.PoseCategory
import com.example.domain.model.PoseDefinition
import com.example.domain.model.PoseDifficulty
import com.example.domain.model.PoseEnvironment
import com.example.domain.model.PoseFraming
import com.example.domain.model.PoseOrientation
import com.example.domain.model.PosePosture
import com.example.domain.model.PoseSetting
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class PoseRepository(private val poseDao: PoseDao) {

    val allPoses: Flow<List<PoseDefinition>> = combine(
        poseDao.observeCustomPoses(),
        poseDao.observePoseMeta()
    ) { customEntities, metaList ->
        val metaMap = metaList.associateBy { it.poseId }

        val customPoses = customEntities.mapNotNull { entity ->
            val landmarks = LandmarkSerializer.fromJson(entity.landmarksJson)
            if (landmarks.size < 33) return@mapNotNull null
            val meta = metaMap[entity.id]
            PoseDefinition(
                id = entity.id,
                name = entity.name,
                category = enumOrDefault(entity.categoryName, PoseCategory.CASUAL),
                difficulty = enumOrDefault(entity.difficultyName, PoseDifficulty.MEDIUM),
                environments = entity.environmentsJoined.split(",")
                    .mapNotNull { runCatching { enumValueOf<PoseEnvironment>(it.trim()) }.getOrNull() }
                    .ifEmpty { listOf(PoseEnvironment.STUDIO) },
                orientation = enumOrDefault(entity.orientationName, PoseOrientation.PORTRAIT),
                framing = enumOrDefault(entity.framingName, PoseFraming.FULL_BODY),
                posture = enumOrDefault(entity.postureName, PosePosture.STANDING),
                setting = enumOrDefault(entity.settingName, PoseSetting.BOTH),
                summary = entity.summary,
                steps = entity.stepsJoined.split("\n").filter { it.isNotBlank() },
                landmarks = landmarks,
                isCustom = true,
                isFavourite = meta?.isFavourite ?: false,
                lastUsedAt = meta?.lastUsedAtMs ?: 0L
            )
        }

        val starters = StarterPoses.all.map { pose ->
            val meta = metaMap[pose.id]
            pose.copy(
                isFavourite = meta?.isFavourite ?: false,
                lastUsedAt = meta?.lastUsedAtMs ?: 0L
            )
        }

        customPoses + starters
    }

    suspend fun toggleFavourite(poseId: String) {
        val current = poseDao.getMeta(poseId)
        val next = (current ?: PoseMetaEntity(poseId = poseId)).copy(
            isFavourite = !(current?.isFavourite ?: false)
        )
        poseDao.upsertMeta(next)
    }

    suspend fun markUsed(poseId: String, nowMs: Long = System.currentTimeMillis()) {
        val current = poseDao.getMeta(poseId)
        val next = (current ?: PoseMetaEntity(poseId = poseId)).copy(lastUsedAtMs = nowMs)
        poseDao.upsertMeta(next)
    }

    suspend fun saveCustomPose(pose: PoseDefinition) {
        poseDao.upsertCustomPose(
            CustomPoseEntity(
                id = pose.id,
                name = pose.name.trim(),
                categoryName = pose.category.name,
                difficultyName = pose.difficulty.name,
                framingName = pose.framing.name,
                postureName = pose.posture.name,
                orientationName = pose.orientation.name,
                settingName = pose.setting.name,
                summary = pose.summary,
                stepsJoined = pose.steps.joinToString("\n"),
                environmentsJoined = pose.environments.joinToString(",") { it.name },
                landmarksJson = LandmarkSerializer.toJson(pose.landmarks),
                createdAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteCustomPose(id: String) {
        poseDao.deleteCustomPose(id)
        poseDao.deleteMeta(id)
    }

    suspend fun deleteAllCustomPoses() {
        poseDao.clearAllCustomPoses()
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, fallback: T): T =
        runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)
}
