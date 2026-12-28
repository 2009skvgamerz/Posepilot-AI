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
import com.example.domain.gallery.BestShotEvaluator
import com.example.domain.model.BestShotMetrics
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

/**
 * Pure JVM-testable storage path, EXIF dimension, and free-space guards for captured photos.
 */
object PhotoStorageGuards {
    fun isPathInsideDir(baseDir: File, candidate: File): Boolean {
        return runCatching {
            val baseCanonical = baseDir.canonicalFile.toPath()
            val candidateCanonical = candidate.canonicalFile.toPath()
            candidateCanonical.startsWith(baseCanonical)
        }.getOrDefault(false)
    }

    fun hasEnoughBytes(availableBytes: Long, minRequiredBytes: Long): Boolean {
        return availableBytes >= minRequiredBytes && availableBytes > 0L
    }

    fun swapDimensionsForExif(width: Int, height: Int, exifOrientation: Int): Pair<Int, Int> {
        val safeW = width.coerceAtLeast(0)
        val safeH = height.coerceAtLeast(0)
        return if (exifOrientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            exifOrientation == ExifInterface.ORIENTATION_ROTATE_270
        ) {
            safeH to safeW
        } else {
            safeW to safeH
        }
    }

    fun buildExportFileName(timestampMs: Long): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timestampMs))
        return "PosePilot_${stamp}.jpg"
    }
}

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
            PhotoStorageGuards.hasEnoughBytes(stat.availableBytes, minBytes)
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
        require(file.exists() && file.length() > 0L) { "Captured photo file is missing or empty." }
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
            val swapped = PhotoStorageGuards.swapDimensionsForExif(w, h, orientation)
            w = swapped.first
            h = swapped.second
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

    /**
     * Evaluates technical sharpness and exposure directly from a saved JPEG file
     * (downsampled safely to ~192px max side to avoid memory spikes).
     */
    suspend fun evaluateSavedJpeg(
        file: File,
        framingCompleteness: Float = 0.8f
    ): BestShotMetrics? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L) return@withContext null
        runCatching {
            val targetMax = 192
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW < 8 || srcH < 8) return@runCatching null

            var sampleSize = 1
            var longest = maxOf(srcW, srcH)
            while (longest / 2 >= targetMax) {
                sampleSize *= 2
                longest /= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@runCatching null
            try {
                val w = bitmap.width
                val h = bitmap.height
                val pixels = IntArray(w * h)
                bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                val luma = ByteArray(pixels.size)
                for (i in pixels.indices) {
                    val p = pixels[i]
                    val r = (p shr 16) and 0xFF
                    val g = (p shr 8) and 0xFF
                    val b = p and 0xFF
                    luma[i] = ((r * 77 + g * 150 + b * 29) shr 8).coerceIn(0, 255).toByte()
                }
                BestShotEvaluator.evaluate(luma, w, h, framingCompleteness)
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }.getOrNull()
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

            val fileName = PhotoStorageGuards.buildExportFileName(photo.timestampMs)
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

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(source).use { inp -> inp.copyTo(out) }
                } ?: error("Unable to write exported photo.")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
            } catch (e: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
            uri
        }
    }

    fun createShareIntent(photo: CapturedPhoto): Intent? {
        val source = File(photo.filePath)
        if (!source.exists() || !PhotoStorageGuards.isPathInsideDir(photosDir, source)) return null
        val uri = runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                source
            )
        }.getOrNull() ?: return null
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
