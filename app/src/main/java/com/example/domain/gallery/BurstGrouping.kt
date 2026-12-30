package com.example.domain.gallery

import com.example.domain.model.CapturedPhoto

/**
 * Represents a single tile in the Gallery grid: either an individual photo
 * or a collapsed burst stack sharing the same non-empty [burstGroupId].
 */
data class GalleryEntry(
    val key: String,
    val cover: CapturedPhoto,
    val photos: List<CapturedPhoto>,
    val burstGroupId: String?
) {
    val isBurstStack: Boolean get() = burstGroupId != null && photos.size > 1
    val shotCount: Int get() = photos.size
    val allIds: List<Long> get() = photos.map { it.id }
}

/**
 * Pure-Kotlin helpers for collapsing burst photos into stacks,
 * ordering filmstrip frames chronologically, and picking runner-ups for deletion.
 */
object BurstGrouping {

    /**
     * Groups photos by [CapturedPhoto.burstGroupId] while preserving the input's
     * newest-first slot order. A burst with only 1 remaining photo renders as a
     * standard single photo tile so it opens the regular fullscreen preview.
     */
    fun groupPhotos(photos: List<CapturedPhoto>): List<GalleryEntry> {
        if (photos.isEmpty()) return emptyList()

        val groupedByBurst = photos
            .filter { !it.burstGroupId.isNullOrBlank() }
            .groupBy { it.burstGroupId.orEmpty() }

        val emittedGroups = HashSet<String>()
        val entries = ArrayList<GalleryEntry>(photos.size)

        for (photo in photos) {
            val groupId = photo.burstGroupId?.takeIf { it.isNotBlank() }
            if (groupId == null) {
                entries += GalleryEntry(
                    key = "photo_${photo.id}",
                    cover = photo,
                    photos = listOf(photo),
                    burstGroupId = null
                )
            } else if (emittedGroups.add(groupId)) {
                val members = groupedByBurst[groupId].orEmpty()
                    .sortedWith(compareBy<CapturedPhoto>({ it.timestampMs }, { it.id }))
                if (members.size == 1) {
                    val only = members.first()
                    entries += GalleryEntry(
                        key = "photo_${only.id}",
                        cover = only,
                        photos = members,
                        burstGroupId = null
                    )
                } else {
                    val cover = members.firstOrNull { it.isBurstBest } ?: members.first()
                    entries += GalleryEntry(
                        key = "burst_$groupId",
                        cover = cover,
                        photos = members,
                        burstGroupId = groupId
                    )
                }
            }
        }
        return entries
    }

    /**
     * Returns all photo IDs inside [photos] except [keepId].
     */
    fun runnerUpIds(photos: List<CapturedPhoto>, keepId: Long): List<Long> =
        photos.asSequence()
            .map { it.id }
            .filter { it != keepId }
            .toList()

    /**
     * Computes a compact 0..100 display score matching [BestShotEvaluator] weights.
     */
    fun overallScore(photo: CapturedPhoto): Int? {
        val sharp = photo.sharpnessScore ?: return null
        val exp = photo.exposureScore ?: return null
        val frame = photo.framingScore ?: 80f
        return (sharp * 0.45f + exp * 0.30f + frame * 0.25f).toInt().coerceIn(0, 100)
    }
}
