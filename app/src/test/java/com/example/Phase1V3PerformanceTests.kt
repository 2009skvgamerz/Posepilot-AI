package com.example

import com.example.ai.AdaptiveFpsGovernor
import com.example.ai.BitmapSlotTracker
import com.example.ai.FrameGate
import com.example.ai.ThermalLevel
import com.example.domain.model.AppPreferences
import com.example.domain.model.PerformanceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for PosePilot v3.0 Phase 1:
 * - AdaptiveFpsGovernor (budget-phone inference pacing, hysteresis, lite resolution, reset)
 * - BitmapSlotTracker (race-free double-buffered bitmap ownership & safe retirement)
 * - AppPreferences Phase 1 defaults
 */
class Phase1V3PerformanceTests {

    @Test
    fun adaptiveGovernor_waitsForMinimumSamplesBeforeSteppingDown() {
        val gov = AdaptiveFpsGovernor()
        gov.recordInference(220L, nowMs = 1000L)
        gov.recordInference(220L, nowMs = 1200L)

        val snap = gov.evaluate(
            performanceMode = PerformanceMode.BALANCED,
            thermalLevel = ThermalLevel.NORMAL,
            adaptiveEnabled = true,
            nowMs = 1200L
        )
        assertEquals(PerformanceMode.BALANCED.targetFps, snap.effectiveFps)
        assertFalse(snap.isLiteSpeedActive)
        assertEquals(AdaptiveFpsGovernor.STANDARD_ANALYSIS_DIM, snap.recommendedMaxDim)
    }

    @Test
    fun adaptiveGovernor_stepsDownAndSwitchesToLiteResolutionOnSlowPhone() {
        val gov = AdaptiveFpsGovernor()
        repeat(4) { i ->
            gov.recordInference(180L, nowMs = 1000L + i * 200L)
        }

        val snap = gov.evaluate(
            performanceMode = PerformanceMode.BALANCED,
            thermalLevel = ThermalLevel.NORMAL,
            adaptiveEnabled = true,
            nowMs = 1800L
        )
        assertTrue("Expected FPS below Balanced (14), got ${snap.effectiveFps}", snap.effectiveFps < PerformanceMode.BALANCED.targetFps)
        assertTrue("Expected FPS >= MIN_ADAPTIVE_FPS, got ${snap.effectiveFps}", snap.effectiveFps >= AdaptiveFpsGovernor.MIN_ADAPTIVE_FPS)
        assertTrue(snap.isLiteSpeedActive)
        assertEquals(AdaptiveFpsGovernor.LITE_ANALYSIS_DIM, snap.recommendedMaxDim)
    }

    @Test
    fun adaptiveGovernor_respectsDisabledFlagAndUsesBaseFps() {
        val gov = AdaptiveFpsGovernor()
        repeat(5) { i ->
            gov.recordInference(260L, nowMs = 1000L + i * 250L)
        }

        val snap = gov.evaluate(
            performanceMode = PerformanceMode.PERFORMANCE,
            thermalLevel = ThermalLevel.NORMAL,
            adaptiveEnabled = false,
            liteResolutionRequested = false,
            nowMs = 2250L
        )
        assertEquals(PerformanceMode.PERFORMANCE.targetFps, snap.effectiveFps)
        assertFalse(snap.isLiteSpeedActive)
        assertEquals(AdaptiveFpsGovernor.STANDARD_ANALYSIS_DIM, snap.recommendedMaxDim)
    }

    @Test
    fun adaptiveGovernor_usesHysteresisBeforeSteppingBackUp() {
        val gov = AdaptiveFpsGovernor()
        // Step down under heavy load
        repeat(4) { i ->
            gov.recordInference(160L, nowMs = 1000L + i * 160L)
        }
        val throttled = gov.evaluate(
            performanceMode = PerformanceMode.BALANCED,
            thermalLevel = ThermalLevel.NORMAL,
            adaptiveEnabled = true,
            nowMs = 2000L
        )
        assertTrue(throttled.isLiteSpeedActive)

        // Feed fast samples right after step-down (cooldown NOT elapsed yet)
        repeat(8) { i ->
            gov.recordInference(20L, nowMs = 2500L + i * 50L)
        }
        val beforeCooldown = gov.evaluate(
            performanceMode = PerformanceMode.BALANCED,
            thermalLevel = ThermalLevel.NORMAL,
            adaptiveEnabled = true,
            nowMs = 3000L
        )
        assertEquals("Should hold throttled FPS before cooldown expires", throttled.effectiveFps, beforeCooldown.effectiveFps)

        // After cooldown expires with fast average, step up gently
        val afterCooldown = gov.evaluate(
            performanceMode = PerformanceMode.BALANCED,
            thermalLevel = ThermalLevel.NORMAL,
            adaptiveEnabled = true,
            nowMs = 2000L + AdaptiveFpsGovernor.STEP_UP_COOLDOWN_MS + 100L
        )
        assertEquals(
            minOf(PerformanceMode.BALANCED.targetFps, throttled.effectiveFps + AdaptiveFpsGovernor.STEP_UP_INCREMENT_FPS),
            afterCooldown.effectiveFps
        )
    }

    @Test
    fun adaptiveGovernor_honorsManualLiteResolutionAndMultiPersonCap() {
        val gov = AdaptiveFpsGovernor()
        val liteSnap = gov.evaluate(
            performanceMode = PerformanceMode.BALANCED,
            thermalLevel = ThermalLevel.NORMAL,
            maxPoses = 3,
            adaptiveEnabled = true,
            liteResolutionRequested = true,
            nowMs = 1000L
        )
        assertEquals(FrameGate.MULTI_PERSON_3_PLUS_FPS_CAP, liteSnap.effectiveFps)
        assertTrue(liteSnap.isLiteSpeedActive)
        assertEquals(AdaptiveFpsGovernor.LITE_ANALYSIS_DIM, liteSnap.recommendedMaxDim)
    }

    @Test
    fun adaptiveGovernor_resetClearsHistory() {
        val gov = AdaptiveFpsGovernor()
        repeat(5) { gov.recordInference(250L, nowMs = 1000L) }
        val throttled = gov.evaluate(PerformanceMode.BALANCED, ThermalLevel.NORMAL, nowMs = 2000L)
        assertTrue(throttled.isLiteSpeedActive)

        gov.reset()
        assertEquals(0f, gov.averageInferenceMs(), 0.001f)
        val restored = gov.evaluate(PerformanceMode.BALANCED, ThermalLevel.NORMAL, nowMs = 3000L)
        assertEquals(PerformanceMode.BALANCED.targetFps, restored.effectiveFps)
        assertFalse(restored.isLiteSpeedActive)
    }

    @Test
    fun bitmapSlotTracker_neverOverwritesInFlightSlot() {
        val tracker = BitmapSlotTracker(capacity = 2)
        val first = tracker.acquire()
        val second = tracker.acquire()
        assertEquals(0, first)
        assertEquals(1, second)
        assertEquals(2, tracker.inUseCount())

        // Pool full — must refuse instead of overwriting an in-flight MediaPipe bitmap.
        assertEquals(-1, tracker.acquire())

        // Releasing slot 0 makes only slot 0 available again.
        assertFalse(tracker.release(first))
        assertTrue(tracker.isSlotInUse(second))
        val reacquired = tracker.acquire()
        assertEquals(0, reacquired)
        assertEquals(-1, tracker.acquire())
    }

    @Test
    fun bitmapSlotTracker_defersRecycleUntilInFlightSlotReleased() {
        val tracker = BitmapSlotTracker(capacity = 2)
        val busy = tracker.acquire() // slot 0 in use, slot 1 idle
        assertEquals(0, busy)

        val recycleNow = tracker.requestRetireAll()
        assertEquals(listOf(1), recycleNow)

        // Busy slot 0 must not be re-acquired while retirement is pending; only retired idle slot 1 is free.
        val nextSlot = tracker.acquire()
        assertEquals(1, nextSlot)
        assertTrue(tracker.isSlotInUse(busy))
        assertEquals(-1, tracker.acquire())

        // Releasing busy slot 0 signals safe immediate recycle of its bitmap.
        assertTrue(tracker.release(busy))
        assertFalse(tracker.release(nextSlot))
        // Subsequent acquire reuses slot 0 cleanly once released & recycled.
        assertEquals(0, tracker.acquire())
    }

    @Test
    fun appPreferences_defaultsEnableAdaptivePerformanceSafely() {
        val prefs = AppPreferences()
        assertTrue(prefs.adaptivePerformanceEnabled)
        assertFalse(prefs.liteAnalysisResolution)
    }
}
