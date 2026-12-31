package com.example.domain.model

data class ShotListItem(
    val id: Long = 0L,
    val shotListId: String,
    val poseId: String,
    val displayOrder: Int,
    val completed: Boolean = false,
    val capturedPhotoId: Long? = null
)

data class ShotList(
    val id: String,
    val title: String,
    val environment: PoseEnvironment? = null,
    val createdAtMs: Long,
    val items: List<ShotListItem> = emptyList()
) {
    val totalCount: Int get() = items.size
    val completedCount: Int get() = items.count { it.completed }
    val isComplete: Boolean get() = items.isNotEmpty() && completedCount == totalCount

    /**
     * Returns only items whose referenced pose still exists in [availablePoseIds].
     */
    fun availableItems(availablePoseIds: Set<String>): List<ShotListItem> =
        items.filter { it.poseId in availablePoseIds }

    /**
     * Returns the next uncompleted item whose pose still exists, preferring items after [afterItemId].
     */
    fun nextPendingItem(
        availablePoseIds: Set<String>,
        afterItemId: Long? = null
    ): ShotListItem? {
        val valid = availableItems(availablePoseIds)
        if (valid.isEmpty()) return null
        if (afterItemId != null) {
            val startIdx = valid.indexOfFirst { it.id == afterItemId }
            if (startIdx >= 0) {
                for (offset in 1..valid.size) {
                    val candidate = valid[(startIdx + offset) % valid.size]
                    if (!candidate.completed) return candidate
                }
                return null
            }
        }
        return valid.firstOrNull { !it.completed }
    }
}
