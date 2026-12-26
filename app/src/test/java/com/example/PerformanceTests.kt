package com.example

import com.example.ai.FrameGate
import com.example.data.starter.StarterPoses
import com.example.domain.gallery.BestShotEvaluator
import com.example.domain.matching.CoordMapper
import com.example.domain.matching.PoseMatcher
import com.example.domain.matching.PreviewScaleMode
import com.example.domain.model.PerformanceMode
import com.example.domain.model.PoseFraming
import com.example.ui.viewmodel.CameraUiState
import com.example.ui.viewmodel.LivePoseUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM performance and frame-gating verification tests.
 * Note: These measure pure Kotlin CPU pipelines on the JVM host, NOT physical Android device
 * camera FPS, SurfaceView latency, MediaPipe JNI inference, or Compose frame times.
 */
class PerformanceTests {

    @Test
    fun frameGate_skipsThrottledAndInFlightFramesAcrossModesAndThermals() {
        // Verify FPS intervals match each PerformanceMode
        assertEquals(1000L / PerformanceMode.PERFORMANCE.targetFps, FrameGate.minIntervalMs(PerformanceMode.PERFORMANCE, false))
        assertEquals(1000L / PerformanceMode.BALANCED.targetFps, FrameGate.minIntervalMs(PerformanceMode.BALANCED, false))
        assertEquals(1000L / PerformanceMode.BATTERY_SAVER.targetFps, FrameGate.minIntervalMs(PerformanceMode.BATTERY_SAVER, false))

        // Thermal throttling caps FPS at THERMAL_FPS_CAP
        val throttledFps = FrameGate.effectiveFps(PerformanceMode.PERFORMANCE, thermallyThrottled = true)
        assertTrue("Thermal cap must reduce FPS to <= ${FrameGate.THERMAL_FPS_CAP}", throttledFps <= FrameGate.THERMAL_FPS_CAP)

        // Simulate 30fps camera stream over 2 seconds (60 frames) with 65ms simulated inference time
        val mode = PerformanceMode.BALANCED
        val minInterval = FrameGate.minIntervalMs(mode, false)
        var lastSubmit = 0L
        var lastStart = 0L
        var accepted = 0
        var skipped = 0

        for (frame in 0 until 60) {
            val nowMs = 1000L + frame * 33L
            val inFlight = lastStart > 0L && (nowMs - lastStart) < 65L
            val shouldRun = FrameGate.canSubmitFrame(
                nowMs = nowMs,
                lastSubmitMs = lastSubmit,
                isInFlight = inFlight,
                lastStartUptimeMs = lastStart,
                performanceMode = mode,
                thermallyThrottled = false
            )
            if (shouldRun) {
                accepted++
                lastSubmit = nowMs
                lastStart = nowMs
            } else {
                skipped++
            }
        }

        assertTrue("Expected most 30fps frames to be skipped before decode (skipped=$skipped, accepted=$accepted)", skipped > accepted)
        assertTrue("Accepted frames should not exceed theoretical FPS cap", accepted <= (2000L / minInterval) + 1)

        // In-flight timeout failsafe allows recovery after 2500ms if a native callback dropped
        assertFalse(
            FrameGate.canSubmitFrame(
                nowMs = 3000L,
                lastSubmitMs = 1000L,
                isInFlight = true,
                lastStartUptimeMs = 1000L,
                performanceMode = PerformanceMode.PERFORMANCE,
                thermallyThrottled = false
            )
        )
        assertTrue(
            FrameGate.canSubmitFrame(
                nowMs = 3600L,
                lastSubmitMs = 1000L,
                isInFlight = true,
                lastStartUptimeMs = 1000L,
                performanceMode = PerformanceMode.PERFORMANCE,
                thermallyThrottled = false
            )
        )
        println("[PERF-JVM] FrameGate 60-frame 30fps sim (${mode.name}): accepted=$accepted skipped=$skipped")
    }

    @Test
    fun poseMatcher_sustainsHighThroughputAndAccurateEmaConvergence() {
        val pose = StarterPoses.all.first { it.framing == PoseFraming.FULL_BODY }
        val matcher = PoseMatcher(emaAlpha = 0.30f)

        // Warmup
        repeat(25) { matcher.evaluate(pose.landmarks, pose, allowAutoMirror = true) }
        matcher.resetSmoothing()

        val iterations = 300
        val startNs = System.nanoTime()
        var lastResult = matcher.evaluate(pose.landmarks, pose, allowAutoMirror = true)
        repeat(iterations - 1) {
            lastResult = matcher.evaluate(pose.landmarks, pose, allowAutoMirror = true)
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        val avgMs = elapsedMs / iterations

        assertTrue("Exact pose should converge >= 95% after EMA warmup, was ${lastResult.alignmentPercent}%", lastResult.alignmentPercent >= 95)
        assertTrue("PoseMatcher JVM avg time (${avgMs}ms) unexpectedly slow", avgMs < 5.0)
        println("[PERF-JVM] PoseMatcher ($iterations frames w/ auto-mirror): total=${"%.2f".format(elapsedMs)}ms avg=${"%.4f".format(avgMs)}ms/frame")
    }

    @Test
    fun bestShotEvaluator_64x64_benchmark() {
        val w = 64
        val h = 64
        val grid = ByteArray(w * h) { i ->
            val x = i % w
            val y = i / w
            (((x * 7 + y * 13) % 256)).toByte()
        }

        // Warmup
        repeat(20) { BestShotEvaluator.evaluate(grid, w, h) }

        val iterations = 200
        val startNs = System.nanoTime()
        var scoreSum = 0.0
        repeat(iterations) {
            scoreSum += BestShotEvaluator.evaluate(grid, w, h).totalScore
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        val avgMs = elapsedMs / iterations

        assertTrue(scoreSum > 0.0)
        assertTrue("BestShotEvaluator 64x64 avg time (${avgMs}ms) unexpectedly slow", avgMs < 2.0)
        println("[PERF-JVM] BestShotEvaluator 64x64 ($iterations iters): total=${"%.2f".format(elapsedMs)}ms avg=${"%.4f".format(avgMs)}ms/iter")
    }

    @Test
    fun coordMapper_landmarkTransformThroughput() {
        val pose = StarterPoses.all.first().landmarks
        // Warmup
        repeat(50) {
            for (lm in pose) {
                CoordMapper.mapLandmarkToView(lm, 480, 640, 1080f, 2400f, true, PreviewScaleMode.FILL_CENTER)
            }
        }

        val frames = 1000
        val startNs = System.nanoTime()
        var checksum = 0f
        repeat(frames) {
            for (lm in pose) {
                val p = CoordMapper.mapLandmarkToView(lm, 480, 640, 1080f, 2400f, true, PreviewScaleMode.FILL_CENTER)
                checksum += p.x + p.y
            }
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        val avgPerFrameMs = elapsedMs / frames

        assertTrue(checksum != 0f)
        assertTrue("CoordMapper 33-pt frame avg (${avgPerFrameMs}ms) unexpectedly slow", avgPerFrameMs < 1.0)
        println("[PERF-JVM] CoordMapper ($frames x 33 landmarks): total=${"%.2f".format(elapsedMs)}ms avg=${"%.5f".format(avgPerFrameMs)}ms/frame")
    }

    @Test
    fun uiStateIsolation_liveStateUpdatesDoNotMutateCameraUiState() {
        val staticControls = CameraUiState(showGrid = true, voiceEnabled = false)
        val liveA = LivePoseUiState(coachInstruction = "Step back slightly.", autoCaptureProgress = 0.25f)
        val liveB = liveA.copy(coachInstruction = "Hold steady!", autoCaptureProgress = 0.75f, autoCaptureArmed = true)

        assertTrue(liveA != liveB)
        assertEquals(CameraUiState(showGrid = true, voiceEnabled = false), staticControls)
    }
}
