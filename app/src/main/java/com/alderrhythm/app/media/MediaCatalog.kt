package com.alderrhythm.app.media

import java.io.InputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

@Serializable
internal data class ExerciseMedia(
    val title: String,
    val frames: List<String>,
    val frameLabels: List<String>,
    val source: String,
    val generated: Boolean = true,
)

internal class MediaCatalog private constructor(private val entries: Map<String, ExerciseMedia>) {
    val exerciseIds: Set<String> get() = entries.keys
    val exerciseCount: Int get() = entries.size
    val imageCount: Int = entries.values.flatMap(ExerciseMedia::frames).distinct().size

    fun find(exerciseId: String): ExerciseMedia? = entries[exerciseId]

    companion object {
        const val ASSET_PATH = "media/index.json"
        private val framePath = Regex("""media/images/[a-z0-9-]+/(start|mid|end|hold)\.jpg""")

        fun read(input: InputStream): MediaCatalog {
            val data = input.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val entries = Json.decodeFromString<Map<String, ExerciseMedia>>(data)
            for ((id, media) in entries) {
                require(id.isNotBlank() && media.title.isNotBlank() && media.source.isNotBlank()) {
                    "An exercise illustration has missing metadata."
                }
                require(media.frames.isNotEmpty() && media.frames.size == media.frameLabels.size) {
                    "Illustrations and position labels do not line up for $id."
                }
                require(media.frames.distinct().size == media.frames.size &&
                    media.frames.all(framePath::matches) && media.frameLabels.none(String::isBlank)
                ) {
                    "An illustration path or position label is invalid for $id."
                }
            }
            return MediaCatalog(entries)
        }
    }
}
