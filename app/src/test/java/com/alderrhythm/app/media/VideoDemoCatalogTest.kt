package com.alderrhythm.app.media

import com.alderrhythm.app.catalog.ReferenceCatalog
import com.alderrhythm.app.engine.movements
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoDemoCatalogTest {
    private val assets = listOf(File("src/main/assets"), File("app/src/main/assets"))
        .first(File::isDirectory)

    @Test
    fun youtubeCatalogCoversAll200CuratedExercisesWithValidLoops() {
        val file = File(assets, VideoDemoCatalog.ASSET_PATH)
        assertTrue("Missing ${file.path}", file.isFile)
        val catalog = VideoDemoCatalog.read(file.inputStream())
        val reference = ReferenceCatalog.read(File(assets, ReferenceCatalog.ASSET_PATH).inputStream())
        val expectedIds = movements.map { it.exercise.id }.toSet() +
            reference.browse().flatMap { it.exercises }.map { it.id }.toSet()

        assertEquals(200, expectedIds.size)
        assertEquals(200, catalog.size)
        assertEquals(expectedIds, catalog.exerciseIds)

        val planTitles = movements.associate { it.exercise.id to it.exercise.name }
        for (id in expectedIds) {
            val demo = requireNotNull(catalog.find(id)) { "Missing video demo for $id" }
            val expectedTitle = planTitles[id] ?: reference.find(id)?.name
            assertNotNull("Unknown title for $id", expectedTitle)
            assertEquals(id, expectedTitle, demo.title)
            assertTrue("Loop too short for $id: ${demo.startSec}..${demo.endSec}", demo.endSec - demo.startSec >= 2.9)
            assertTrue("Clip window too long for $id: ${demo.startSec}..${demo.endSec}", demo.endSec - demo.startSec <= 30)
            assertTrue("Blank channel for $id", demo.channel.isNotBlank())
            assertTrue("Blank videoTitle for $id", demo.videoTitle.isNotBlank())
        }
        val uniqueIds = expectedIds.map { catalog.find(it)!!.videoId }.toSet()
        assertTrue("Too many duplicate videos: ${uniqueIds.size}/200", uniqueIds.size >= 195)
    }
}
