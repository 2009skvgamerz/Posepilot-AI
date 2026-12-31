package com.example

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CapturedPhotoEntity
import com.example.data.local.GalleryRepository
import com.example.data.local.PosePilotDatabase
import com.example.data.local.ShotListEntity
import com.example.data.local.ShotListItemEntity
import com.example.data.local.ShotListRepository
import com.example.domain.model.PoseEnvironment
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phase 5 v2.0 tests covering Room v1 -> v2 migration safety against exported
 * schema JSONs (1.json & 2.json), Shot List CRUD, persisted up/down reordering,
 * shoot completion & reset, deleted-pose skipping, deleted-photo link cleanup,
 * and foreign-key cascade deletion.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase5V2ShotListTests {

    private lateinit var context: Context
    private lateinit var db: PosePilotDatabase
    private lateinit var shotListRepo: ShotListRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PosePilotDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        shotListRepo = ShotListRepository(db.shotListDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun loadSchemaJson(version: Int): JSONObject {
        val path = "com.example.data.local.PosePilotDatabase/$version.json"
        val stream = checkNotNull(javaClass.classLoader?.getResourceAsStream(path)) {
            "Missing exported Room schema resource: $path"
        }
        return stream.bufferedReader().use { JSONObject(it.readText()) }
    }

    @Test
    fun migrate1To2_preservesExistingV1DataAndEnablesShotLists() = runBlocking {
        val dbName = "posepilot_migration_test.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Confirm both exported schema JSON files exist with expected versions.
        val v1Schema = loadSchemaJson(1).getJSONObject("database")
        val v2Schema = loadSchemaJson(2).getJSONObject("database")
        assertEquals(1, v1Schema.getInt("version"))
        assertEquals(2, v2Schema.getInt("version"))

        // Build an authentic Room v1 database straight from 1.json.
        val rawV1 = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        rawV1.version = 1
        val entities = v1Schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val tableName = entity.getString("tableName")
            val createSql = entity.getString("createSql").replace("\${TABLE_NAME}", tableName)
            rawV1.execSQL(createSql)
            if (entity.has("indices")) {
                val indices = entity.getJSONArray("indices")
                for (j in 0 until indices.length()) {
                    val idxSql = indices.getJSONObject(j)
                        .getString("createSql")
                        .replace("\${TABLE_NAME}", tableName)
                    rawV1.execSQL(idxSql)
                }
            }
        }
        val setupQueries = v1Schema.getJSONArray("setupQueries")
        for (i in 0 until setupQueries.length()) {
            rawV1.execSQL(setupQueries.getString(i))
        }

        // Seed all 3 v1 tables.
        rawV1.insertOrThrow(
            "custom_poses",
            null,
            ContentValues().apply {
                put("id", "custom_v1")
                put("name", "Sunset Lean")
                put("categoryName", "PORTRAIT")
                put("difficultyName", "EASY")
                put("framingName", "HALF_BODY")
                put("postureName", "STANDING")
                put("orientationName", "FRONT")
                put("settingName", "OUTDOOR")
                put("summary", "Lean casually against railing")
                put("stepsJoined", "Step 1||Step 2")
                put("environmentsJoined", "OUTDOOR")
                put("landmarksJson", "[]")
                put("createdAtMs", 123456L)
            }
        )
        rawV1.insertOrThrow(
            "pose_meta",
            null,
            ContentValues().apply {
                put("poseId", "custom_v1")
                put("isFavourite", 1)
                put("lastUsedAtMs", 987654L)
            }
        )
        rawV1.insertOrThrow(
            "captured_photos",
            null,
            ContentValues().apply {
                put("id", 7L)
                put("filePath", "/tmp/v1_shot.jpg")
                put("timestampMs", 555666L)
                put("poseId", "custom_v1")
                put("poseName", "Sunset Lean")
                put("alignmentPercent", 91)
                put("width", 1080)
                put("height", 1440)
                put("fileSizeBytes", 20480L)
                put("sharpnessScore", 84.5f)
                put("exposureScore", 78.0f)
                put("framingScore", 92.0f)
                put("isBurstBest", 1)
                put("burstGroupId", "burst_v1")
            }
        )
        rawV1.close()

        // Open with Room v2 + MIGRATION_1_2 (no destructive fallback!).
        // Touching writableDatabase runs MIGRATION_1_2 AND Room's strict v2 schema validation.
        val migratedDb = Room.databaseBuilder(context, PosePilotDatabase::class.java, dbName)
            .addMigrations(PosePilotDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            val openSqlite = migratedDb.openHelper.writableDatabase
            assertEquals(2, openSqlite.version)

            // Verify all v1 data survived intact via real Room DAOs.
            val customPoses = migratedDb.poseDao().observeCustomPoses().first()
            assertEquals(1, customPoses.size)
            assertEquals("custom_v1", customPoses.first().id)
            assertEquals("Sunset Lean", customPoses.first().name)
            assertEquals(123456L, customPoses.first().createdAtMs)

            val meta = migratedDb.poseDao().getMeta("custom_v1")
            assertNotNull(meta)
            assertTrue(meta!!.isFavourite)
            assertEquals(987654L, meta.lastUsedAtMs)

            val photos = migratedDb.photoDao().observeAllPhotos().first()
            assertEquals(1, photos.size)
            assertEquals(7L, photos.first().id)
            assertEquals("/tmp/v1_shot.jpg", photos.first().filePath)
            assertEquals(91, photos.first().alignmentPercent)
            assertTrue(photos.first().isBurstBest)
            assertEquals("burst_v1", photos.first().burstGroupId)

            // Verify new v2 Shot Lists tables accept writes & reads.
            migratedDb.shotListDao().insertShotList(
                ShotListEntity(
                    id = "sl_1",
                    title = "Golden Hour",
                    environmentName = "BEACH",
                    createdAtMs = 1000L
                )
            )
            migratedDb.shotListDao().insertItem(
                ShotListItemEntity(
                    shotListId = "sl_1",
                    poseId = "custom_v1",
                    displayOrder = 0,
                    completed = true,
                    capturedPhotoId = 7L
                )
            )
            val savedList = migratedDb.shotListDao().getShotListWithItems("sl_1")
            assertNotNull(savedList)
            assertEquals("Golden Hour", savedList!!.shotList.title)
            assertEquals(1, savedList.items.size)
            assertEquals(7L, savedList.items.first().capturedPhotoId)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun shotList_createReorderCompleteAndReset() = runBlocking {
        val created = shotListRepo.createShotList(
            title = "City Night Shoot",
            environment = PoseEnvironment.STREET,
            initialPoseIds = listOf("p1", "p2", "p3")
        )
        assertEquals("City Night Shoot", created.title)
        assertEquals(PoseEnvironment.STREET, created.environment)
        assertEquals(listOf("p1", "p2", "p3"), created.items.map { it.poseId })

        val p3Item = created.items[2]
        shotListRepo.moveItem(created.id, p3Item.id, delta = -1)
        shotListRepo.moveItem(created.id, p3Item.id, delta = -1)

        val reordered = shotListRepo.getShotList(created.id)!!
        assertEquals(listOf("p3", "p1", "p2"), reordered.items.map { it.poseId })
        assertEquals(listOf(0, 1, 2), reordered.items.map { it.displayOrder })

        val firstItem = reordered.items[0]
        shotListRepo.setItemCompleted(firstItem.id, completed = true, capturedPhotoId = 42L)
        val afterCheck = shotListRepo.getShotList(created.id)!!
        assertEquals(1, afterCheck.completedCount)
        assertEquals(3, afterCheck.totalCount)
        assertEquals(42L, afterCheck.items[0].capturedPhotoId)
        assertEquals("p1", afterCheck.nextPendingItem(setOf("p1", "p2", "p3"), afterItemId = firstItem.id)?.poseId)

        shotListRepo.resetShoot(created.id)
        val afterReset = shotListRepo.getShotList(created.id)!!
        assertEquals(0, afterReset.completedCount)
        assertTrue(afterReset.items.all { !it.completed && it.capturedPhotoId == null })
    }

    @Test
    fun shotList_skipsDeletedPosesGracefully() = runBlocking {
        val created = shotListRepo.createShotList(
            title = "Mix",
            initialPoseIds = listOf("deleted_custom", "live_pose_1", "live_pose_2")
        )
        val available = setOf("live_pose_1", "live_pose_2")
        assertEquals(listOf("live_pose_1", "live_pose_2"), created.availableItems(available).map { it.poseId })
        assertEquals("live_pose_1", created.nextPendingItem(available)?.poseId)

        shotListRepo.setItemCompleted(created.items[1].id, completed = true, capturedPhotoId = 10L)
        val updated = shotListRepo.getShotList(created.id)!!
        assertEquals("live_pose_2", updated.nextPendingItem(available, afterItemId = created.items[1].id)?.poseId)
        assertFalse(updated.isComplete)
    }

    @Test
    fun deletePhoto_clearsShotListPhotoLinkWithoutCrash() = runBlocking {
        val photoId = db.photoDao().insertPhoto(
            CapturedPhotoEntity(
                filePath = "/tmp/linked_photo.jpg",
                timestampMs = 1000L,
                poseId = "p1",
                poseName = "Hero",
                alignmentPercent = 90,
                width = 1080,
                height = 1440,
                fileSizeBytes = 1024L,
                sharpnessScore = 80f,
                exposureScore = 80f,
                framingScore = 80f,
                isBurstBest = false,
                burstGroupId = null
            )
        )
        val list = shotListRepo.createShotList("Gallery Link", initialPoseIds = listOf("p1"))
        val item = list.items.first()
        shotListRepo.setItemCompleted(item.id, completed = true, capturedPhotoId = photoId)

        val galleryRepo = GalleryRepository(context, db.photoDao(), db.shotListDao())
        galleryRepo.deletePhotos(listOf(photoId))

        val afterDelete = shotListRepo.getShotList(list.id)!!
        assertTrue(afterDelete.items.first().completed)
        assertNull(afterDelete.items.first().capturedPhotoId)
    }

    @Test
    fun deleteShotList_cascadesToItems() = runBlocking {
        val list = shotListRepo.createShotList("Cascade Test", initialPoseIds = listOf("a", "b"))
        assertEquals(2, db.shotListDao().getItemsForList(list.id).size)

        shotListRepo.deleteShotList(list.id)
        assertNull(shotListRepo.getShotList(list.id))
        assertEquals(0, db.shotListDao().getItemsForList(list.id).size)
    }
}
