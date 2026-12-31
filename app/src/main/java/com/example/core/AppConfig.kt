package com.example.core

/**
 * Centralized, configurable branding and asset constants for PosePilot.
 * Change name, tagline, or verified model metadata here without editing screens.
 */
object AppConfig {
    const val APP_NAME = "PosePilot"
    const val APP_TAGLINE = "Pose Better. Capture Better."
    const val APP_VERSION = "2.0.0"

    // Bundled offline MediaPipe Pose Landmarker Lite model metadata (verified at build time).
    const val POSE_MODEL_ASSET = "pose_landmarker_lite.task"
    const val POSE_MODEL_EXPECTED_BYTES = 5777746L
    const val POSE_MODEL_EXPECTED_SHA256 =
        "59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a"

    // Minimum free disk space required before taking a photo (25 MB).
    const val MIN_FREE_STORAGE_BYTES = 25L * 1024L * 1024L

    // Brief splash duration so launch feels crisp and immediate.
    const val SPLASH_DURATION_MS = 950L
}
