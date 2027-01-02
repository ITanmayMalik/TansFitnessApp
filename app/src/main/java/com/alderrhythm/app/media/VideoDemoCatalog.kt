package com.alderrhythm.app.media

import java.io.InputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

@Serializable
internal data class ExerciseVideoDemo(
    val title: String,
    val videoId: String,
    val channel: String,
    val videoTitle: String,
    /** Loop points sit inside the movement itself, clear of any title card or outro. */
    val startSec: Double,
    val endSec: Double,
    /** YouTube still to show. Set when the default one is a title card; empty when no still shows the movement. */
    val thumb: String = "mqdefault",
    /** True only for a clip checked to be upright, which gets a tall video box. */
    val portrait: Boolean = false,
) {
    val thumbKey: String get() = if (thumb == "mqdefault") videoId else "${videoId}_$thumb"
}

internal class VideoDemoCatalog private constructor(private val entries: Map<String, ExerciseVideoDemo>) {
    val exerciseIds: Set<String> get() = entries.keys
    val size: Int get() = entries.size

    fun find(exerciseId: String): ExerciseVideoDemo? = entries[exerciseId]

    companion object {
        const val ASSET_PATH = "media/youtube_demos.json"
        private val thumbs = setOf("mqdefault", "mq1", "mq2", "mq3", "")
        private val videoIdPattern = Regex("""[A-Za-z0-9_-]{11}""")

        fun read(input: InputStream): VideoDemoCatalog {
            val data = input.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val entries = Json.decodeFromString<Map<String, ExerciseVideoDemo>>(data)
            for ((id, demo) in entries) {
                require(id.isNotBlank() && demo.title.isNotBlank()) {
                    "Video demo metadata is missing for $id."
                }
                require(videoIdPattern.matches(demo.videoId)) {
                    "Invalid YouTube video ID for $id: ${demo.videoId}"
                }
                require(demo.channel.isNotBlank() && demo.videoTitle.isNotBlank()) {
                    "Video demo attribution is missing for $id."
                }
                require(demo.thumb in thumbs) { "Unknown thumbnail for $id: ${demo.thumb}" }
                require(demo.startSec.isFinite() && demo.endSec.isFinite() &&
                    demo.startSec >= 0.0 && demo.endSec > demo.startSec
                ) {
                    "Invalid loop range for $id: ${demo.startSec}..${demo.endSec}"
                }
            }
            return VideoDemoCatalog(entries)
        }
    }
}
