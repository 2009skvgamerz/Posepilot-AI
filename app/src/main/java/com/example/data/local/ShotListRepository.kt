package com.example.data.local

import com.example.domain.model.PoseEnvironment
import com.example.domain.model.ShotList
import com.example.domain.model.ShotListItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class ShotListRepository(
    private val shotListDao: ShotListDao
) {
    val shotListsFlow: Flow<List<ShotList>> = shotListDao.observeAllShotLists().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun getShotList(id: String): ShotList? = withContext(Dispatchers.IO) {
        shotListDao.getShotListWithItems(id)?.toDomain()
    }

    suspend fun createShotList(
        title: String,
        environment: PoseEnvironment? = null,
        initialPoseIds: List<String> = emptyList()
    ): ShotList = withContext(Dispatchers.IO) {
        val id = "shotlist_${UUID.randomUUID().toString().take(8)}"
        val cleanTitle = title.trim().ifBlank { "Untitled Shoot" }
        val now = System.currentTimeMillis()
        shotListDao.insertShotList(
            ShotListEntity(
                id = id,
                title = cleanTitle,
                environmentName = environment?.name,
                createdAtMs = now
            )
        )
        if (initialPoseIds.isNotEmpty()) {
            shotListDao.insertItems(
                initialPoseIds.mapIndexed { index, poseId ->
                    ShotListItemEntity(
                        shotListId = id,
                        poseId = poseId,
                        displayOrder = index
                    )
                }
            )
        }
        shotListDao.getShotListWithItems(id)?.toDomain()
            ?: ShotList(id = id, title = cleanTitle, environment = environment, createdAtMs = now)
    }

    suspend fun renameShotList(
        id: String,
        title: String,
        environment: PoseEnvironment?
    ) = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim().ifBlank { "Untitled Shoot" }
        shotListDao.updateShotListMetadata(id, cleanTitle, environment?.name)
    }

    suspend fun deleteShotList(id: String) = withContext(Dispatchers.IO) {
        shotListDao.deleteShotList(id)
    }

    suspend fun addPose(shotListId: String, poseId: String) = withContext(Dispatchers.IO) {
        val existing = shotListDao.getItemsForList(shotListId)
        val nextOrder = (existing.maxOfOrNull { it.displayOrder } ?: -1) + 1
        shotListDao.insertItem(
            ShotListItemEntity(
                shotListId = shotListId,
                poseId = poseId,
                displayOrder = nextOrder
            )
        )
    }

    suspend fun removeItem(itemId: Long) = withContext(Dispatchers.IO) {
        shotListDao.deleteItem(itemId)
    }

    suspend fun moveItem(shotListId: String, itemId: Long, delta: Int) = withContext(Dispatchers.IO) {
        if (delta == 0) return@withContext
        val ordered = shotListDao.getItemsForList(shotListId).map { it.id }.toMutableList()
        val fromIdx = ordered.indexOf(itemId)
        if (fromIdx < 0) return@withContext
        val toIdx = (fromIdx + delta).coerceIn(0, ordered.lastIndex)
        if (toIdx == fromIdx) return@withContext
        val moved = ordered.removeAt(fromIdx)
        ordered.add(toIdx, moved)
        shotListDao.reorderItems(shotListId, ordered)
    }

    suspend fun setItemCompleted(
        itemId: Long,
        completed: Boolean,
        capturedPhotoId: Long? = null
    ) = withContext(Dispatchers.IO) {
        shotListDao.updateItemCompletion(
            itemId = itemId,
            completed = completed,
            capturedPhotoId = if (completed) capturedPhotoId else null
        )
    }

    suspend fun resetShoot(shotListId: String) = withContext(Dispatchers.IO) {
        shotListDao.resetShoot(shotListId)
    }

    suspend fun clearPhotoLinks(photoIds: List<Long>) = withContext(Dispatchers.IO) {
        if (photoIds.isEmpty()) return@withContext
        shotListDao.clearPhotoLinks(photoIds)
    }

    private fun ShotListWithItems.toDomain(): ShotList {
        val env = shotList.environmentName?.let { name ->
            runCatching { PoseEnvironment.valueOf(name) }.getOrNull()
        }
        val sortedItems = items
            .sortedWith(compareBy<ShotListItemEntity>({ it.displayOrder }, { it.id }))
            .map { entity ->
                ShotListItem(
                    id = entity.id,
                    shotListId = entity.shotListId,
                    poseId = entity.poseId,
                    displayOrder = entity.displayOrder,
                    completed = entity.completed,
                    capturedPhotoId = entity.capturedPhotoId
                )
            }
        return ShotList(
            id = shotList.id,
            title = shotList.title,
            environment = env,
            createdAtMs = shotList.createdAtMs,
            items = sortedItems
        )
    }
}
