package com.example.data.local

import com.example.domain.model.PoseLandmark
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

/**
 * Pure-Kotlin Moshi serializer for storing normalized 33-point landmarks safely in Room.
 */
object LandmarkSerializer {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val listType = Types.newParameterizedType(List::class.java, PoseLandmark::class.java)
    private val adapter = moshi.adapter<List<PoseLandmark>>(listType)

    fun toJson(landmarks: List<PoseLandmark>): String = adapter.toJson(landmarks)

    fun fromJson(json: String): List<PoseLandmark> =
        runCatching { adapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())
}
