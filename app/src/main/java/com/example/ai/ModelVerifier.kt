package com.example.ai

import android.content.Context
import com.example.core.AppConfig
import com.example.domain.model.ModelStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.security.MessageDigest

/**
 * Pure-Kotlin integrity checker helper + Android AssetManager verifier
 * for the bundled offline MediaPipe Pose Landmarker Lite model.
 */
object ModelIntegrity {
    fun computeSha256Hex(stream: InputStream): Pair<Long, String> {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
            total += read
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        return total to hex
    }

    fun verifyDigest(
        actualBytes: Long,
        actualSha256: String,
        expectedBytes: Long = AppConfig.POSE_MODEL_EXPECTED_BYTES,
        expectedSha256: String = AppConfig.POSE_MODEL_EXPECTED_SHA256
    ): ModelStatus {
        return when {
            actualBytes <= 0L ->
                ModelStatus.Unavailable("Bundled pose model asset is empty.", "MODEL_EMPTY")
            actualBytes != expectedBytes ->
                ModelStatus.Unavailable(
                    "Bundled pose model size mismatch ($actualBytes bytes).",
                    "MODEL_SIZE_MISMATCH"
                )
            !actualSha256.equals(expectedSha256, ignoreCase = true) ->
                ModelStatus.Unavailable(
                    "Bundled pose model checksum verification failed.",
                    "MODEL_CHECKSUM_MISMATCH"
                )
            else ->
                ModelStatus.Ready(
                    bytesVerified = actualBytes,
                    sha256Prefix = actualSha256.take(12)
                )
        }
    }
}

class ModelVerifier(private val context: Context) {

    @Volatile
    private var cachedStatus: ModelStatus? = null

    suspend fun verifyBundledModel(forceRecheck: Boolean = false): ModelStatus = withContext(Dispatchers.IO) {
        if (!forceRecheck) cachedStatus?.let { return@withContext it }

        val status = runCatching {
            context.assets.open(AppConfig.POSE_MODEL_ASSET).use { stream ->
                val (bytes, sha) = ModelIntegrity.computeSha256Hex(stream)
                ModelIntegrity.verifyDigest(bytes, sha)
            }
        }.getOrElse { e ->
            ModelStatus.Unavailable(
                reason = "Offline pose model unavailable: ${e.message ?: "missing asset"}",
                code = "MODEL_MISSING"
            )
        }
        cachedStatus = status
        status
    }
}
