package de.hstre.korrekturspiegel.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Das Loeschen temporaerer Daten ist eine Datenschutzzusage der App und muss
 * belegbar funktionieren.
 */
class CacheCleanerTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun file(parent: File, name: String, lastModified: Long? = null): File =
        File(parent, name).apply {
            parentFile?.mkdirs()
            writeText("inhalt")
            lastModified?.let { setLastModified(it) }
        }

    @Test
    fun `clearDirectories loescht Inhalte und behaelt die Verzeichnisse`() {
        val images = temporaryFolder.newFolder("bilder")
        val sessions = temporaryFolder.newFolder("sitzung")
        file(images, "seite.jpg")
        file(images, "verkleinert.jpg")
        file(sessions, "sitzung.json")

        val deleted = CacheCleaner.clearDirectories(images, sessions)

        assertEquals(3, deleted)
        assertTrue(images.isDirectory)
        assertTrue(sessions.isDirectory)
        assertEquals(0, images.listFiles()!!.size)
        assertEquals(0, sessions.listFiles()!!.size)
    }

    @Test
    fun `clearDirectories loescht auch Unterverzeichnisse`() {
        val cache = temporaryFolder.newFolder("cache")
        file(File(cache, "tief/tiefer"), "datei.bin")

        val deleted = CacheCleaner.clearDirectories(cache)

        // Zwei Verzeichnisse und eine Datei.
        assertEquals(3, deleted)
        assertTrue(cache.isDirectory)
        assertEquals(0, cache.listFiles()!!.size)
    }

    @Test
    fun `clearDirectories toleriert fehlende Verzeichnisse`() {
        val missing = File(temporaryFolder.root, "gibt-es-nicht")

        assertEquals(0, CacheCleaner.clearDirectories(missing))
    }

    @Test
    fun `removeStaleFiles loescht nur alte Dateien`() {
        val cache = temporaryFolder.newFolder("cache")
        val now = 1_700_000_000_000
        val alt = file(cache, "alt.jpg", lastModified = now - 48 * 60 * 60 * 1000)
        val neu = file(cache, "neu.jpg", lastModified = now - 60 * 1000)

        val deleted = CacheCleaner.removeStaleFiles(
            directory = cache,
            maxAgeMillis = CacheCleaner.DEFAULT_MAX_AGE_MILLIS,
            now = now,
        )

        assertEquals(1, deleted)
        assertFalse(alt.exists())
        assertTrue(neu.exists())
    }

    @Test
    fun `removeStaleFiles arbeitet rekursiv`() {
        val cache = temporaryFolder.newFolder("cache")
        val now = 1_700_000_000_000
        val alt = file(File(cache, "unterordner"), "alt.jpg", lastModified = now - 72L * 3600 * 1000)

        val deleted = CacheCleaner.removeStaleFiles(cache, now = now)

        assertEquals(1, deleted)
        assertFalse(alt.exists())
        // Das Verzeichnis selbst bleibt bestehen.
        assertTrue(File(cache, "unterordner").isDirectory)
    }
}
