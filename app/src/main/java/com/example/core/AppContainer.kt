package com.example.core

import android.content.Context
import androidx.room.Room
import com.example.ai.ModelVerifier
import com.example.ai.PoseDetectorEngine
import com.example.ai.VoiceCoach
import com.example.data.local.GalleryRepository
import com.example.data.local.PosePilotDatabase
import com.example.data.local.PoseRepository
import com.example.data.local.PreferencesStore
import com.example.data.local.ShotListRepository

/**
 * Manual dependency container keeping PosePilot lightweight and free of DI codegen overhead.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: PosePilotDatabase = Room.databaseBuilder(
        appContext,
        PosePilotDatabase::class.java,
        "posepilot_local.db"
    )
        .addMigrations(PosePilotDatabase.MIGRATION_1_2)
        .build()

    val preferencesStore = PreferencesStore(appContext)
    val poseRepository = PoseRepository(database.poseDao())
    val shotListRepository = ShotListRepository(database.shotListDao())
    val galleryRepository = GalleryRepository(appContext, database.photoDao(), database.shotListDao())
    val modelVerifier = ModelVerifier(appContext)
    val poseDetectorEngine = PoseDetectorEngine(appContext, modelVerifier)
    val voiceCoach = VoiceCoach(appContext)

    fun dispose() {
        poseDetectorEngine.stopThermalMonitoring()
        poseDetectorEngine.closeLive()
        voiceCoach.shutdown()
    }
}
