package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CapturedPhotoEntity
import com.example.data.local.GalleryRepository
import com.example.data.local.PosePilotDatabase
import com.example.domain.gallery.BurstGrouping
import com.example.domain.model.CapturedPhoto
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phase 3 v2.0 tests covering burst grouping logic, filmstrip ordering,
 * runner-up deletion IDs, overall score math, atomic markBurstBest DAO
 * transactions, and burst-best reconciliation on deletion.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase3V2GalleryTests {

    private lateinit var context: Context
    private lateinit var db: PosePilotDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PosePilotDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun samplePhoto(
        id: Long,
        timestampMs: Long,
        burstGroupId: String? = null,
        isBurstBest: Boolean = false,
        sharpness: Float? = 80f,
        exposure: Float? = 70f,
        framing: Float? = 90f
    ) = CapturedPhoto(
        id = id,
        filePath = "/tmp/p_$id.jpg",
        timestampMs = timestampMs,
        sharpnessScore = sharpness,
        exposureScore = exposure,
        framingScore = framing,
        isBurstBest = isBurstBest,
        burstGroupId = burstGroupId
    )

    private suspend fun insertEntity(
        burstGroupId: String?,
        timestampMs: Long,
        isBurstBest: Boolean = false,
        sharpness: Float? = 75f,
        exposure: Float? = 75f,
        framing: Float? = 75f
    ): Long = db.photoDao().insertPhoto(
        CapturedPhotoEntity(
            filePath = "/tmp/db_${burstGroupId}_${timestampMs}.jpg",
            timestampMs = timestampMs,
            poseId = "pose_1",
            poseName = "Hero Stand",
            alignmentPercent = 88,
            width = 1080,
            height = 1440,
            fileSizeBytes = 1000L,
            sharpnessScore = sharpness,
            exposureScore = exposure,
            framingScore = framing,
            isBurstBest = isBurstBest,
            burstGroupId = burstGroupId
        )
    )

    @Test
    fun groupPhotos_collapsesBurstsAndPreservesNewestFirstOrder() {
        val input = listOf(
            samplePhoto(id = 10, timestampMs = 5000L, burstGroupId = null),
            samplePhoto(id = 9, timestampMs = 4200L, burstGroupId = "b1"),
            samplePhoto(id = 8, timestampMs = 4100L, burstGroupId = "b1", isBurstBest = true),
            samplePhoto(id = 7, timestampMs = 4000L, burstGroupId = "b1"),
            samplePhoto(id = 6, timestampMs = 3000L, burstGroupId = null)
        )

        val entries = BurstGrouping.groupPhotos(input)

        assertEquals(3, entries.size)
        assertEquals("photo_10", entries[0].key)
        assertFalse(entries[0].isBurstStack)

        assertEquals("burst_b1", entries[1].key)
        assertTrue(entries[1].isBurstStack)
        assertEquals(3, entries[1].shotCount)
        assertEquals(listOf(7L, 8L, 9L), entries[1].allIds)
        assertEquals(8L, entries[1].cover.id)

        assertEquals("photo_6", entries[2].key)
        assertFalse(entries[2].isBurstStack)
    }

    @Test
    fun groupPhotos_singleShotAndLoneBurstRenderAsNormalTiles() {
        val input = listOf(
            samplePhoto(id = 1, timestampMs = 2000L, burstGroupId = null),
            samplePhoto(id = 2, timestampMs = 1000L, burstGroupId = "solo_burst", isBurstBest = true)
        )

        val entries = BurstGrouping.groupPhotos(input)

        assertEquals(2, entries.size)
        assertFalse(entries[0].isBurstStack)
        assertNull(entries[0].burstGroupId)
        assertFalse(entries[1].isBurstStack)
        assertNull(entries[1].burstGroupId)
    }

    @Test
    fun runnerUpIds_excludesOnlyKeptId() {
        val burst = listOf(
            samplePhoto(id = 11, timestampMs = 1000L, burstGroupId = "b"),
            samplePhoto(id = 12, timestampMs = 1100L, burstGroupId = "b"),
            samplePhoto(id = 13, timestampMs = 1200L, burstGroupId = "b")
        )
        assertEquals(listOf(11L, 13L), BurstGrouping.runnerUpIds(burst, keepId = 12L))
        assertEquals(emptyList<Long>(), BurstGrouping.runnerUpIds(listOf(burst.first()), keepId = 11L))
    }

    @Test
    fun overallScore_matchesWeightedFormulaAndHandlesMissingValues() {
        val full = samplePhoto(id = 1, timestampMs = 1L, sharpness = 90f, exposure = 80f, framing = 70f)
        // 90*0.45 + 80*0.30 + 70*0.25 = 40.5 + 24.0 + 17.5 = 82
        assertEquals(82, BurstGrouping.overallScore(full))

        val defaultFraming = samplePhoto(id = 2, timestampMs = 1L, sharpness = 80f, exposure = 60f, framing = null)
        // 80*0.45 + 60*0.30 + 80*0.25 = 36 + 18 + 20 = 74
        assertEquals(74, BurstGrouping.overallScore(defaultFraming))

        assertNull(BurstGrouping.overallScore(samplePhoto(id = 3, timestampMs = 1L, sharpness = null, exposure = 70f)))
        assertNull(BurstGrouping.overallScore(samplePhoto(id = 4, timestampMs = 1L, sharpness = 70f, exposure = null)))
    }

    @Test
    fun photoDao_markBurstBestKeepsOnlyOneBestAndGuardsCrossGroupIds() = runBlocking {
        val b1a = insertEntity("b1", 1000L, isBurstBest = true)
        val b1b = insertEntity("b1", 1100L, isBurstBest = false)
        val b1c = insertEntity("b1", 1200L, isBurstBest = false)

        val b2a = insertEntity("b2", 2000L, isBurstBest = true)
        val b2b = insertEntity("b2", 2100L, isBurstBest = false)

        val dao = db.photoDao()
        dao.markBurstBest("b1", b1c)

        val b1After = dao.getPhotosByBurstGroupId("b1")
        assertEquals(1, b1After.count { it.isBurstBest })
        assertEquals(b1c, b1After.first { it.isBurstBest }.id)
        assertFalse(b1After.first { it.id == b1a }.isBurstBest)
        assertFalse(b1After.first { it.id == b1b }.isBurstBest)

        val b2After = dao.getPhotosByBurstGroupId("b2")
        assertEquals(1, b2After.count { it.isBurstBest })
        assertEquals(b2a, b2After.first { it.isBurstBest }.id)

        // Passing a photoId from b2 into markBurstBest("b1", ...) must leave both groups unchanged.
        dao.markBurstBest("b1", b2b)
        assertEquals(b1c, dao.getPhotosByBurstGroupId("b1").first { it.isBurstBest }.id)
        assertEquals(b2a, dao.getPhotosByBurstGroupId("b2").first { it.isBurstBest }.id)
        assertFalse(dao.getPhotosByBurstGroupId("b2").first { it.id == b2b }.isBurstBest)
    }

    @Test
    fun repositoryDeletePhotos_clearsOrphanBestWhenOneLeftAndPromotesWhenBestRemoved() = runBlocking {
        val repo = GalleryRepository(context, db.photoDao())
        val dao = db.photoDao()

        val idLow = insertEntity("g1", 1000L, isBurstBest = false, sharpness = 50f, exposure = 50f, framing = 50f)
        val idBest = insertEntity("g1", 1100L, isBurstBest = true, sharpness = 95f, exposure = 90f, framing = 90f)
        val idHigh = insertEntity("g1", 1200L, isBurstBest = false, sharpness = 85f, exposure = 85f, framing = 85f)

        // Delete the current best shot -> highest remaining (idHigh) is promoted.
        repo.deletePhotos(listOf(idBest))
        val twoLeft = dao.getPhotosByBurstGroupId("g1")
        assertEquals(2, twoLeft.size)
        assertEquals(1, twoLeft.count { it.isBurstBest })
        assertEquals(idHigh, twoLeft.first { it.isBurstBest }.id)

        // Delete the runner-up -> lone survivor has orphan isBurstBest cleared.
        repo.deletePhotos(listOf(idLow))
        val oneLeft = dao.getPhotosByBurstGroupId("g1")
        assertEquals(1, oneLeft.size)
        assertFalse("Lone survivor should not retain orphan isBurstBest flag", oneLeft.first().isBurstBest)
    }
}
