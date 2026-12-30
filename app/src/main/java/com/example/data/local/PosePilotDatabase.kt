package com.example.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "custom_poses")
data class CustomPoseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categoryName: String,
    val difficultyName: String,
    val framingName: String,
    val postureName: String,
    val orientationName: String,
    val settingName: String,
    val summary: String,
    val stepsJoined: String,
    val environmentsJoined: String,
    val landmarksJson: String,
    val createdAtMs: Long
)

@Entity(tableName = "pose_meta")
data class PoseMetaEntity(
    @PrimaryKey val poseId: String,
    val isFavourite: Boolean = false,
    val lastUsedAtMs: Long = 0L
)

@Entity(tableName = "captured_photos")
data class CapturedPhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val filePath: String,
    val timestampMs: Long,
    val poseId: String?,
    val poseName: String?,
    val alignmentPercent: Int?,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val sharpnessScore: Float?,
    val exposureScore: Float?,
    val framingScore: Float?,
    val isBurstBest: Boolean,
    val burstGroupId: String?
)

@Dao
interface PoseDao {
    @Query("SELECT * FROM custom_poses ORDER BY createdAtMs DESC")
    fun observeCustomPoses(): Flow<List<CustomPoseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomPose(pose: CustomPoseEntity)

    @Query("DELETE FROM custom_poses WHERE id = :id")
    suspend fun deleteCustomPose(id: String)

    @Query("DELETE FROM custom_poses")
    suspend fun clearAllCustomPoses()

    @Query("SELECT * FROM pose_meta")
    fun observePoseMeta(): Flow<List<PoseMetaEntity>>

    @Query("SELECT * FROM pose_meta WHERE poseId = :poseId LIMIT 1")
    suspend fun getMeta(poseId: String): PoseMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeta(meta: PoseMetaEntity)

    @Query("DELETE FROM pose_meta WHERE poseId = :poseId")
    suspend fun deleteMeta(poseId: String)
}

@Dao
interface PhotoDao {
    @Query("SELECT * FROM captured_photos ORDER BY timestampMs DESC")
    fun observeAllPhotos(): Flow<List<CapturedPhotoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhoto(photo: CapturedPhotoEntity): Long

    @Query("DELETE FROM captured_photos WHERE id IN (:ids)")
    suspend fun deletePhotosByIds(ids: List<Long>)

    @Query("SELECT * FROM captured_photos WHERE id IN (:ids)")
    suspend fun getPhotosByIds(ids: List<Long>): List<CapturedPhotoEntity>

    @Query("SELECT * FROM captured_photos WHERE burstGroupId = :burstGroupId ORDER BY timestampMs ASC, id ASC")
    suspend fun getPhotosByBurstGroupId(burstGroupId: String): List<CapturedPhotoEntity>

    @Query("UPDATE captured_photos SET isBurstBest = 0 WHERE burstGroupId = :burstGroupId")
    suspend fun clearBurstBestForGroup(burstGroupId: String)

    @Query("UPDATE captured_photos SET isBurstBest = 1 WHERE id = :photoId AND burstGroupId = :burstGroupId")
    suspend fun setBurstBestPhoto(burstGroupId: String, photoId: Long): Int

    @Transaction
    suspend fun markBurstBest(burstGroupId: String, photoId: Long) {
        val belongsToGroup = getPhotosByBurstGroupId(burstGroupId).any { it.id == photoId }
        if (!belongsToGroup) return
        clearBurstBestForGroup(burstGroupId)
        setBurstBestPhoto(burstGroupId, photoId)
    }

    @Query("DELETE FROM captured_photos")
    suspend fun deleteAll()
}

@Database(
    entities = [CustomPoseEntity::class, PoseMetaEntity::class, CapturedPhotoEntity::class],
    version = 1,
    exportSchema = false
)
abstract class PosePilotDatabase : RoomDatabase() {
    abstract fun poseDao(): PoseDao
    abstract fun photoDao(): PhotoDao
}
