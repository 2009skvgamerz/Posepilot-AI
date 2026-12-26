package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.example.core.AppConfig
import com.example.domain.model.CapturedPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StorageInfo(
    val photosBytes: Long,
    val cacheBytes: Long,
    val freeBytes: Long,
    val photoCount: Int
)

class GalleryRepository(
    private val context: Context,
    private val photoDao: PhotoDao
) {
    private val photosDir: File
        get() = File(context.filesDir, "photos").apply { mkdirs() }

    private val shareCacheDir: File
        get() = File(context.cacheDir, "share").apply { mkdirs() }

    val photosFlow: Flow<List<CapturedPhoto>> = photoDao.observeAllPhotos().map { list ->
        list.mapNotNull { entity ->
            if (!File(entity.filePath).exists()) return@mapNotNull null
            CapturedPhoto(
                id = entity.id,
                filePath = entity.filePath,
                timestampMs = entity.timestampMs,
                poseId = entity.poseId,
                poseName = entity.poseName,
                alignmentPercent = entity.alignmentPercent,
                width = entity.width,
                height = entity.height,
                fileSizeBytes = entity.fileSizeBytes,
                sharpnessScore = entity.sharpnessScore,
                exposureScore = entity.exposureScore,
                framingScore = entity.framingScore,
                isBurstBest = entity.isBurstBest,
                burstGroupId = entity.burstGroupId
            )
        }
    }

    fun hasSufficientStorage(minBytes: Long = AppConfig.MIN_FREE_STORAGE_BYTES): Boolean {
        return runCatching {
            val stat = StatFs(photosDir.absolutePath)
            stat.availableBytes >= minBytes
        }.getOrDefault(false)
    }

    fun createOutputFile(suffix: String = ""): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        return File(photosDir, "POSEPILOT_${stamp}${suffix}.jpg")
    }

    suspend fun recordCapturedPhoto(
        file: File,
        poseId: String?,
        poseName: String?,
        alignmentPercent: Int?,
        sharpnessScore: Float? = null,
        exposureScore: Float? = null,
        framingScore: Float? = null,
        isBurstBest: Boolean = false,
        burstGroupId: String? = null
    ): CapturedPhoto = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var w = bounds.outWidth.coerceAtLeast(0)
        var h = bounds.outHeight.coerceAtLeast(0)

        // Respect EXIF orientation so reported dimensions reflect upright saved photo.
        runCatching {
            val exif = ExifInterface(file.absolutePath)
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                orientation == ExifInterface.ORIENTATION_ROTATE_270
            ) {
                val tmp = w
                w = h
                h = tmp
            }
        }

        val size = file.length()
        val now = System.currentTimeMillis()
        val id = photoDao.insertPhoto(
            CapturedPhotoEntity(
                filePath = file.absolutePath,
                timestampMs = now,
                poseId = poseId,
                poseName = poseName,
                alignmentPercent = alignmentPercent,
                width = w,
                height = h,
                fileSizeBytes = size,
                sharpnessScore = sharpnessScore,
                exposureScore = exposureScore,
                framingScore = framingScore,
                isBurstBest = isBurstBest,
                burstGroupId = burstGroupId
            )
        )
        CapturedPhoto(
            id = id,
            filePath = file.absolutePath,
            timestampMs = now,
            poseId = poseId,
            poseName = poseName,
            alignmentPercent = alignmentPercent,
            width = w,
            height = h,
            fileSizeBytes = size,
            sharpnessScore = sharpnessScore,
            exposureScore = exposureScore,
            framingScore = framingScore,
            isBurstBest = isBurstBest,
            burstGroupId = burstGroupId
        )
    }

    suspend fun deletePhotos(ids: List<Long>) = withContext(Dispatchers.IO) {
        val items = photoDao.getPhotosByIds(ids)
        items.forEach { entity ->
            runCatching { File(entity.filePath).delete() }
        }
        photoDao.deletePhotosByIds(ids)
    }

    suspend fun exportToDeviceGallery(photo: CapturedPhoto): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val source = File(photo.filePath)
            require(source.exists()) { "Photo file no longer exists on device." }

            val fileName = "PosePilot_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(photo.timestampMs))}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PosePilot")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Unable to create gallery entry.")

            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(source).use { inp -> inp.copyTo(out) }
            } ?: error("Unable to write exported photo.")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        }
    }

    fun createShareIntent(photo: CapturedPhoto): Intent? {
        val source = File(photo.filePath)
        if (!source.exists()) return null
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            source
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun getStorageInfo(): StorageInfo = withContext(Dispatchers.IO) {
        val photosFiles = photosDir.listFiles().orEmpty()
        val photosBytes = photosFiles.sumOf { it.length() }
        val cacheBytes = dirSize(context.cacheDir)
        val freeBytes = runCatching { StatFs(photosDir.absolutePath).availableBytes }.getOrDefault(0L)
        StorageInfo(
            photosBytes = photosBytes,
            cacheBytes = cacheBytes,
            freeBytes = freeBytes,
            photoCount = photosFiles.size
        )
    }

    suspend fun clearCache(): Long = withContext(Dispatchers.IO) {
        val before = dirSize(context.cacheDir)
        context.cacheDir.listFiles()?.forEach { file ->
            runCatching { file.deleteRecursively() }
        }
        shareCacheDir.mkdirs()
        before
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
