package com.alderrhythm.app.media

import com.alderrhythm.app.catalog.ReferenceCatalog
import com.alderrhythm.app.engine.movements
import com.alderrhythm.app.engine.swapPool
import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoDemoCatalogTest {
    private val assets = listOf(File("src/main/assets"), File("app/src/main/assets"))
        .first(File::isDirectory)

    @Test
    fun existingYoutubeEntriesKeepTheirTitlesAndValidLoops() {
        val file = File(assets, VideoDemoCatalog.ASSET_PATH)
        assertTrue("Missing ${file.path}", file.isFile)
        val catalog = VideoDemoCatalog.read(file.inputStream())
        val reference = ReferenceCatalog.read(File(assets, ReferenceCatalog.ASSET_PATH).inputStream())
        val knownIds = (movements + swapPool).map { it.exercise.id }.toSet() +
            reference.browse().flatMap { it.exercises }.map { it.id }.toSet()

        // Keep the existing clips. New exercises may use the authored offline coach;
        // adding a plausible-looking video ID does not establish a matching demo.
        assertEquals(225, catalog.size)
        assertTrue("Unknown video exercise IDs: ${catalog.exerciseIds - knownIds}",
            knownIds.containsAll(catalog.exerciseIds))

        val planTitles = (movements + swapPool).associate { it.exercise.id to it.exercise.name }
        for (id in catalog.exerciseIds) {
            val demo = requireNotNull(catalog.find(id)) { "Missing video demo for $id" }
            val expectedTitle = planTitles[id] ?: reference.find(id)?.name
            assertNotNull("Unknown title for $id", expectedTitle)
            assertEquals(id, expectedTitle, demo.title)
            assertTrue("Loop too short for $id: ${demo.startSec}..${demo.endSec}", demo.endSec - demo.startSec >= 2.7)
            assertTrue("Clip window too long for $id: ${demo.startSec}..${demo.endSec}", demo.endSec - demo.startSec <= 30)
            assertTrue("Blank channel for $id", demo.channel.isNotBlank())
            assertTrue("Blank videoTitle for $id", demo.videoTitle.isNotBlank())
        }
        val uniqueIds = catalog.exerciseIds.map { catalog.find(it)!!.videoId }.toSet()
        assertTrue("Too many duplicate videos: ${uniqueIds.size}/225", uniqueIds.size >= 220)
    }

    @Test
    fun invalidVideoMetadataIsRejected() {
        // Use an existing catalog ID only as a parser fixture; no network access.
        val valid = """{"demo":{"title":"Demo","videoId":"hWlfednM-S4","channel":"Source","videoTitle":"Movement","startSec":1.0,"endSec":4.0}}"""
        val invalid = listOf(
            valid.replace("hWlfednM-S4", "not-an-id"),
            valid.replace("\"channel\":\"Source\"", "\"channel\":\"\""),
            valid.replace("\"title\":\"Demo\"", "\"title\":\"\""),
            valid.replace("\"startSec\":1.0", "\"startSec\":-1.0"),
            valid.replace("\"endSec\":4.0", "\"endSec\":1.0"),
            valid.replace("\"endSec\":4.0", "\"endSec\":1e309"),
            valid.replace("\"endSec\":4.0", "\"endSec\":4.0,\"thumb\":\"unknown\""),
        )
        for (json in invalid) {
            assertThrows(IllegalArgumentException::class.java) {
                VideoDemoCatalog.read(ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)))
            }
        }
    }

    @Test
    fun emptyCatalogAndUnknownIdsDoNotInventVideoMatches() {
        val catalog = VideoDemoCatalog.read(ByteArrayInputStream("{}".toByteArray()))
        assertTrue(catalog.exerciseIds.isEmpty())
        assertNull(catalog.find("home-gym-lat-pulldown"))
        assertNull(catalog.find("unknown-exercise"))
    }
}
