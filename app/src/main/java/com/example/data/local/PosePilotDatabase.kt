package com.example.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

@Entity(tableName = "shot_lists")
data class ShotListEntity(
    @PrimaryKey val id: String,
    val title: String,
    val environmentName: String?,
    val createdAtMs: Long
)

@Entity(
    tableName = "shot_list_items",
    foreignKeys = [
        ForeignKey(
            entity = ShotListEntity::class,
            parentColumns = ["id"],
            childColumns = ["shotListId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["shotListId"])]
)
data class ShotListItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val shotListId: String,
    val poseId: String,
    val displayOrder: Int,
    val completed: Boolean = false,
    val capturedPhotoId: Long? = null
)

data class ShotListWithItems(
    @Embedded val shotList: ShotListEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "shotListId"
    )
    val items: List<ShotListItemEntity>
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

@Dao
interface ShotListDao {
    @Transaction
    @Query("SELECT * FROM shot_lists ORDER BY createdAtMs DESC")
    fun observeAllShotLists(): Flow<List<ShotListWithItems>>

    @Transaction
    @Query("SELECT * FROM shot_lists WHERE id = :id LIMIT 1")
    suspend fun getShotListWithItems(id: String): ShotListWithItems?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShotList(list: ShotListEntity)

    @Query("UPDATE shot_lists SET title = :title, environmentName = :environmentName WHERE id = :id")
    suspend fun updateShotListMetadata(id: String, title: String, environmentName: String?)

    @Query("DELETE FROM shot_lists WHERE id = :id")
    suspend fun deleteShotList(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: ShotListItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<ShotListItemEntity>)

    @Query("SELECT * FROM shot_list_items WHERE shotListId = :shotListId ORDER BY displayOrder ASC, id ASC")
    suspend fun getItemsForList(shotListId: String): List<ShotListItemEntity>

    @Query("DELETE FROM shot_list_items WHERE id = :itemId")
    suspend fun deleteItem(itemId: Long)

    @Query("UPDATE shot_list_items SET displayOrder = :displayOrder WHERE id = :itemId AND shotListId = :shotListId")
    suspend fun updateItemOrder(shotListId: String, itemId: Long, displayOrder: Int)

    @Transaction
    suspend fun reorderItems(shotListId: String, orderedItemIds: List<Long>) {
        orderedItemIds.forEachIndexed { index, itemId ->
            updateItemOrder(shotListId, itemId, index)
        }
    }

    @Query("UPDATE shot_list_items SET completed = :completed, capturedPhotoId = :capturedPhotoId WHERE id = :itemId")
    suspend fun updateItemCompletion(itemId: Long, completed: Boolean, capturedPhotoId: Long?)

    @Query("UPDATE shot_list_items SET completed = 0, capturedPhotoId = NULL WHERE shotListId = :shotListId")
    suspend fun resetShoot(shotListId: String)

    @Query("UPDATE shot_list_items SET capturedPhotoId = NULL WHERE capturedPhotoId IN (:photoIds)")
    suspend fun clearPhotoLinks(photoIds: List<Long>)
}

@Database(
    entities = [
        CustomPoseEntity::class,
        PoseMetaEntity::class,
        CapturedPhotoEntity::class,
        ShotListEntity::class,
        ShotListItemEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class PosePilotDatabase : RoomDatabase() {
    abstract fun poseDao(): PoseDao
    abstract fun photoDao(): PhotoDao
    abstract fun shotListDao(): ShotListDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `shot_lists` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `environmentName` TEXT,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `shot_list_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `shotListId` TEXT NOT NULL,
                        `poseId` TEXT NOT NULL,
                        `displayOrder` INTEGER NOT NULL,
                        `completed` INTEGER NOT NULL,
                        `capturedPhotoId` INTEGER,
                        FOREIGN KEY(`shotListId`) REFERENCES `shot_lists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_shot_list_items_shotListId` ON `shot_list_items` (`shotListId`)"
                )
            }
        }
    }
}
