package de.hstre.korrekturspiegel.util

import java.io.File

/**
 * Loeschen temporaerer Sitzungsdaten.
 *
 * Reine Dateisystem-Operationen ohne Android-Abhaengigkeit, damit sie in
 * Unit-Tests gegen ein temporaeres Verzeichnis geprueft werden koennen.
 */
object CacheCleaner {

    /** Standardalter, ab dem beim App-Start aufgeraeumt wird: 24 Stunden. */
    const val DEFAULT_MAX_AGE_MILLIS = 24L * 60L * 60L * 1000L

    /**
     * Loescht den kompletten Inhalt der uebergebenen Verzeichnisse, die
     * Verzeichnisse selbst bleiben bestehen.
     *
     * @return Anzahl geloeschter Dateien.
     */
    fun clearDirectories(vararg directories: File): Int =
        directories.sumOf { clearDirectory(it) }

    private fun clearDirectory(directory: File): Int {
        if (!directory.isDirectory) return 0
        var deleted = 0
        directory.listFiles()?.forEach { entry ->
            deleted += if (entry.isDirectory) {
                val inner = clearDirectory(entry)
                if (entry.delete()) inner + 1 else inner
            } else {
                if (entry.delete()) 1 else 0
            }
        }
        return deleted
    }

    /**
     * Loescht Dateien, deren letzte Aenderung laenger als [maxAgeMillis]
     * zurueckliegt.
     *
     * @param now Zeitstempel, gegen den geprueft wird (injizierbar fuer Tests).
     * @return Anzahl geloeschter Dateien.
     */
    fun removeStaleFiles(
        directory: File,
        maxAgeMillis: Long = DEFAULT_MAX_AGE_MILLIS,
        now: Long = System.currentTimeMillis(),
    ): Int {
        if (!directory.isDirectory) return 0
        var deleted = 0
        directory.listFiles()?.forEach { entry ->
            if (entry.isDirectory) {
                deleted += removeStaleFiles(entry, maxAgeMillis, now)
            } else if (now - entry.lastModified() > maxAgeMillis) {
                if (entry.delete()) deleted++
            }
        }
        return deleted
    }
}
